package org.tinycloud.jdbc.support;

import java.lang.reflect.Field;

import org.springframework.core.GenericTypeResolver;
import org.springframework.jdbc.core.ArgumentPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SingleColumnRowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.util.ClassUtils;
import org.springframework.util.NumberUtils;
import org.tinycloud.jdbc.config.TinyJdbcRuntime;
import org.tinycloud.jdbc.criteria.query.LambdaQueryCriteria;
import org.tinycloud.jdbc.criteria.query.QueryCriteria;
import org.tinycloud.jdbc.criteria.update.LambdaUpdateCriteria;
import org.tinycloud.jdbc.criteria.update.UpdateCriteria;
import org.tinycloud.jdbc.exception.TinyJdbcException;
import org.tinycloud.jdbc.fill.FillMetaObject;
import org.tinycloud.jdbc.fill.MetaObjectHandler;
import org.tinycloud.jdbc.interceptor.*;
import org.tinycloud.jdbc.page.IPageHandle;
import org.tinycloud.jdbc.page.Page;
import org.tinycloud.jdbc.page.PageCheck;
import org.tinycloud.jdbc.page.PageHandleResult;
import org.tinycloud.jdbc.sql.SQL;
import org.tinycloud.jdbc.util.ArrayUtils;
import org.tinycloud.jdbc.util.CollectionUtils;
import org.tinycloud.jdbc.util.ReflectUtils;
import org.tinycloud.jdbc.util.TableInfo;
import org.tinycloud.jdbc.util.TableParserUtils;
import org.tinycloud.jdbc.util.TableRowMapper;

import java.io.Serializable;
import java.sql.PreparedStatement;
import java.util.*;

/**
 * jdbc抽象类，给出默认的支持
 *
 * @author liuxingyu01
 * @since 2022-03-11-16:49
 **/
public abstract class AbstractSqlSupport<T, ID extends Serializable> implements ISqlSupport<T, ID>, IObjectSupport<T, ID> {

    protected abstract JdbcTemplate getJdbcTemplate();

    protected abstract IPageHandle getPageHandle();

    protected abstract List<SqlInterceptor> getSqlInterceptors();

    protected abstract TinyJdbcRuntime getTinyJdbcRuntime();

    protected abstract NamedParameterJdbcTemplate getNamedParameterJdbcTemplate();

    /**
     * 泛型
     */
    private final Class<T> entityClass;

    /**
     * bean转换器
     */
    private final RowMapper<T> rowMapper;

    @SuppressWarnings("unchecked")
    public AbstractSqlSupport() {
        // 先剥离 CGLIB 代理层：若 DAO 被 @Transactional/@Async/切面等代理，
        // getClass() 会是 XxxDao$$EnhancerBySpringCGLIB 子类，其 getGenericSuperclass()
        // 不再是 ParameterizedType，直接用旧写法会 ClassCastException。
        Class<?> userClass = ClassUtils.getUserClass(getClass());
        // 沿继承链解析 AbstractSqlSupport 的泛型实参（T, ID），取第一个（T）作为实体类型
        Class<?>[] resolvedArgs = GenericTypeResolver.resolveTypeArguments(userClass, AbstractSqlSupport.class);
        if (resolvedArgs == null || resolvedArgs.length == 0 || resolvedArgs[0] == null) {
            throw new TinyJdbcException("Cannot resolve entity class from " + userClass.getName()
                    + ", please specify the generic type of the DAO explicitly");
        }
        Class<?> resolved = resolvedArgs[0];
        this.entityClass = (Class<T>) resolved;
        this.rowMapper = TableRowMapper.newInstance(this.entityClass);
    }

    // ======================== 抽离的私有工具方法（加do前缀） ========================

    /**
     * 私有工具方法：通过统一执行器执行 SQL 请求。
     *
     * @param request   SQL 请求
     * @param execution 最终数据库执行器
     * @param <R>       执行结果类型
     * @return SQL 执行结果
     */
    private <R> R doSqlExecute(SqlRequest<R> request, SqlExecution<R> execution) {
        return new SqlExecutor(this.getSqlInterceptors()).execute(request, execution);
    }

    /**
     * 私有工具方法：执行查询，返回指定类型的列表
     */
    private <F> List<F> doQuery(String sql, RowMapper<F> rowMapper, Object... params) {
        JdbcTemplate jdbcTemplate = this.getJdbcTemplate();
        SqlRequest<List<F>> request = new SqlRequest<>(sql, params, SqlType.QUERY);
        return this.doSqlExecute(request, invocation -> jdbcTemplate.query(invocation.getSql(), rowMapper, invocation.getArgs()));
    }

    /**
     * 私有工具方法：执行查询，返回Map列表
     */
    private List<Map<String, Object>> doQueryForList(String sql, Object... params) {
        JdbcTemplate jdbcTemplate = this.getJdbcTemplate();
        SqlRequest<List<Map<String, Object>>> request = new SqlRequest<>(sql, params, SqlType.QUERY);
        return this.doSqlExecute(request, invocation -> jdbcTemplate.queryForList(invocation.getSql(), invocation.getArgs()));
    }

    /**
     * 私有工具方法：执行查询，返回单个对象
     */
    private <F> F doQueryForObject(String sql, Class<F> clazz, Object... params) {
        JdbcTemplate jdbcTemplate = this.getJdbcTemplate();
        SqlRequest<F> request = new SqlRequest<>(sql, params, SqlType.QUERY);
        return this.doSqlExecute(request, invocation -> jdbcTemplate.queryForObject(invocation.getSql(), clazz, invocation.getArgs()));
    }

    /**
     * 私有工具方法：执行增删改操作
     */
    private int doUpdate(String sql, Object... params) {
        JdbcTemplate jdbcTemplate = this.getJdbcTemplate();
        SqlRequest<Integer> request = new SqlRequest<>(sql, params, SqlType.UPDATE);
        return this.doSqlExecute(request, invocation -> jdbcTemplate.update(invocation.getSql(), invocation.getArgs()));
    }

    /**
     * 私有工具方法：执行增删改操作，返回自增主键执行结果
     */
    private AutoIncrementResult doUpdateReturnAutoIncrement(String sql, Object... params) {
        JdbcTemplate jdbcTemplate = this.getJdbcTemplate();
        SqlRequest<AutoIncrementResult> request = new SqlRequest<>(sql, params, SqlType.UPDATE);
        return this.doSqlExecute(request, invocation -> {
            KeyHolder keyHolder = new GeneratedKeyHolder();
            int affectedRows = jdbcTemplate.update(con -> {
                PreparedStatement ps = con.prepareStatement(invocation.getSql(), PreparedStatement.RETURN_GENERATED_KEYS);
                Object[] invocationArgs = invocation.getArgs();
                if (ArrayUtils.isNotEmpty(invocationArgs)) {
                    // 与普通 insert 使用同一套 Spring 参数绑定：null、日期、LOB、SqlParameterValue 等一致
                    new ArgumentPreparedStatementSetter(invocationArgs).setValues(ps);
                }
                return ps;
            }, keyHolder);
            // 框架只支持单主键，沿用 Spring 原生 getKey()：多列键由它直接报错，不做猜测性取值
            Number generatedKey = keyHolder.getKey();
            if (generatedKey == null) {
                throw new TinyJdbcException("INSERT executed but no generated key was returned; "
                        + "check the AUTO_INCREMENT mapping and driver support. The row may already be committed.");
            }
            return new AutoIncrementResult(affectedRows, generatedKey);
        });
    }

    /**
     * 私有工具方法：执行 DDL 语句（CREATE / ALTER / DROP / TRUNCATE 等）
     */
    private void doExecute(String sql) {
        JdbcTemplate jdbcTemplate = this.getJdbcTemplate();
        SqlRequest<Void> request = new SqlRequest<>(sql, null, SqlType.EXECUTE);
        this.doSqlExecute(request, invocation -> {
            jdbcTemplate.execute(invocation.getSql());
            return null;
        });
    }

    /**
     * 私有工具方法：执行新增前自动填充
     */
    private void doInsertFill(T entity) {
        if (entity == null) {
            return;
        }
        MetaObjectHandler metaObjectHandler = this.getTinyJdbcRuntime().getMetaObjectHandler();
        if (metaObjectHandler == null) {
            return;
        }
        metaObjectHandler.insertFill(new FillMetaObject(entity));
    }

    /**
     * 私有工具方法：执行更新前自动填充
     */
    private void doUpdateFill(T entity) {
        if (entity == null) {
            return;
        }
        MetaObjectHandler metaObjectHandler = this.getTinyJdbcRuntime().getMetaObjectHandler();
        if (metaObjectHandler == null) {
            return;
        }
        metaObjectHandler.updateFill(new FillMetaObject(entity));
    }

    /**
     * 私有工具方法：仅条件构造器更新前自动填充（字符串字段版）
     */
    private void doUpdateCriteriaFill(UpdateCriteria<T> criteria) {
        if (criteria == null) {
            return;
        }
        MetaObjectHandler metaObjectHandler = this.getTinyJdbcRuntime().getMetaObjectHandler();
        if (metaObjectHandler == null) {
            return;
        }
        metaObjectHandler.updateCriteriaFill(criteria, this.entityClass);
    }

    /**
     * 私有工具方法：仅条件构造器更新前自动填充（Lambda 字段版）
     */
    private void doUpdateLambdaCriteriaFill(LambdaUpdateCriteria<T> criteria) {
        if (criteria == null) {
            return;
        }
        MetaObjectHandler metaObjectHandler = this.getTinyJdbcRuntime().getMetaObjectHandler();
        if (metaObjectHandler == null) {
            return;
        }
        metaObjectHandler.updateLambdaCriteriaFill(criteria, this.entityClass);
    }

    /**
     * 私有工具方法：读取实体字段值（兼容 private 字段，供 deleteBatch 提取主键使用）。
     */
    private static Object doReadField(Field field, Object target) {
        ReflectUtils.makeAccessible(field);
        try {
            return field.get(target);
        } catch (IllegalAccessException e) {
            throw new TinyJdbcException("get field value failed: " + field.getName(), e);
        }
    }

    /**
     * 私有工具方法：读取实体主键值，供批量删除使用。
     */
    private Object doReadPrimaryKey(TableInfo tableInfo, Object entity) {
        String primaryKeyColumn = tableInfo.getPrimaryKeyColumn();
        if (primaryKeyColumn == null) {
            return null;
        }
        Field primaryKeyField = tableInfo.getFieldByColumn(primaryKeyColumn);
        if (primaryKeyField == null) {
            return null;
        }
        return doReadField(primaryKeyField, entity);
    }


    // ======================== ISqlSupport（纯sql实现）实现开始 ========================

    @Override
    public List<T> select(String sql, Object... params) {
        // 调用加do前缀的方法
        return this.doQuery(sql, this.rowMapper, params);
    }

    @Override
    public <F> List<F> select(String sql, Class<F> clazz, Object... params) {
        return this.doQuery(sql, new TableRowMapper<>(clazz), params);
    }

    @Override
    public List<Map<String, Object>> selectMap(String sql, Object... params) {
        return this.doQueryForList(sql, params);
    }

    @Override
    public <F> List<F> selectSingleColumn(String sql, Class<F> clazz, Object... params) {
        return this.doQuery(sql, new SingleColumnRowMapper<>(clazz), params);
    }

    @Override
    public <F> F selectOneObject(String sql, Class<F> clazz, Object... params) {
        return this.doQueryForObject(sql, clazz, params);
    }

    @Override
    public Page<T> paginate(String sql, Page<T> page, final Object... params) {
        PageCheck.check(page);
        PageHandleResult handleResult = this.getPageHandle().handle(sql, page.getPageNum(), page.getPageSize());
        // 查询总共数量
        Long count = this.doQueryForObject(handleResult.getCountSql(), Long.class, params);
        List<T> records;
        if (count != null && count > 0L) {
            records = this.doQuery(handleResult.getPageSql(), this.rowMapper, ArrayUtils.mergeArrays(params, handleResult.getParameters()));
        } else {
            records = new ArrayList<>();
        }
        page.setRecords(records);
        page.setTotal(count);
        return page;
    }

    @Override
    public <F> Page<F> paginate(String sql, Class<F> clazz, Page<F> page, final Object... params) {
        PageCheck.check(page);
        PageHandleResult handleResult = this.getPageHandle().handle(sql, page.getPageNum(), page.getPageSize());
        // 查询总共数量
        Long count = this.doQueryForObject(handleResult.getCountSql(), Long.class, params);
        List<F> records;
        if (count != null && count > 0L) {
            records = this.doQuery(handleResult.getPageSql(), new TableRowMapper<>(clazz), ArrayUtils.mergeArrays(params, handleResult.getParameters()));
        } else {
            records = new ArrayList<>();
        }
        page.setRecords(records);
        page.setTotal(count);
        return page;
    }

    @Override
    public Page<Map<String, Object>> paginateMap(String sql, Page<Map<String, Object>> page, Object... params) {
        PageCheck.check(page);
        PageHandleResult handleResult = this.getPageHandle().handle(sql, page.getPageNum(), page.getPageSize());
        // 查询总共数量
        Long count = this.doQueryForObject(handleResult.getCountSql(), Long.class, params);
        List<Map<String, Object>> records;
        if (count != null && count > 0L) {
            records = this.doQueryForList(handleResult.getPageSql(), ArrayUtils.mergeArrays(params, handleResult.getParameters()));
        } else {
            records = new ArrayList<>();
        }
        page.setRecords(records);
        page.setTotal(count);
        return page;
    }

    @Override
    public int update(String sql, final Object... params) {
        return this.doUpdate(sql, params);
    }

    @Override
    public void execute(String sql) {
        this.doExecute(sql);
    }

    // ======================== ISqlSupport（SQL构造器实现）实现开始 ========================

    @Override
    public int update(SQL<T> sql) {
        SqlProvider provider = sql.toSqlProvider();
        return this.update(provider.getSql(), provider.getParameters().toArray());
    }

    @Override
    public List<T> select(SQL<T> sql) {
        SqlProvider provider = sql.toSqlProvider();
        return this.select(provider.getSql(), provider.getParameters().toArray());
    }

    @Override
    public <F> List<F> select(SQL<T> sql, Class<F> clazz) {
        SqlProvider provider = sql.toSqlProvider();
        return this.select(provider.getSql(), clazz, provider.getParameters().toArray());
    }

    @Override
    public Page<T> paginate(SQL<T> sql, Page<T> page) {
        SqlProvider provider = sql.toSqlProvider();
        return this.paginate(provider.getSql(), page, provider.getParameters().toArray());
    }

    @Override
    public <F> Page<F> paginate(SQL<T> sql, Class<F> clazz, Page<F> page) {
        SqlProvider provider = sql.toSqlProvider();
        return this.paginate(provider.getSql(), clazz, page, provider.getParameters().toArray());
    }

    @Override
    public <F> F selectOneObject(SQL<T> sql, Class<F> clazz) {
        SqlProvider provider = sql.toSqlProvider();
        return this.selectOneObject(provider.getSql(), clazz, provider.getParameters().toArray());
    }

    // ======================== IObjectSupport实现开始 ========================

    @Override
    public T selectById(ID id) {
        if (id == null) {
            throw new TinyJdbcException("selectById id cannot be null");
        }
        SqlProvider sqlProvider = SqlAssembler.buildSelectByIdSql(id, this.entityClass);
        return this.selectOne(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public List<T> selectByIds(Collection<? extends ID> ids) {
        if (CollectionUtils.isEmpty(ids)) {
            throw new TinyJdbcException("selectByIds ids cannot be null or empty");
        }
        // Set 等无序集合的迭代顺序与插入顺序不同，生成的参数顺序随之变化（IN 语义不依赖顺序）
        SqlProvider sqlProvider = SqlAssembler.buildSelectByIdsSql(this.entityClass, new ArrayList<Object>(ids));
        return this.select(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public List<T> select(T entity) {
        if (entity == null) {
            throw new TinyJdbcException("select entity cannot be null");
        }
        SqlProvider sqlProvider = SqlAssembler.buildSelectSql(entity);
        return this.select(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public List<T> select(QueryCriteria<T> criteria) {
        if (criteria == null) {
            throw new TinyJdbcException("select criteria cannot be null");
        }
        SqlProvider sqlProvider = SqlAssembler.buildSelectCriteriaSql(criteria, this.entityClass);
        return this.select(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public List<T> select(LambdaQueryCriteria<T> lambdaCriteria) {
        if (lambdaCriteria == null) {
            throw new TinyJdbcException("select lambdaCriteria cannot be null");
        }
        SqlProvider sqlProvider = SqlAssembler.buildSelectLambdaCriteriaSql(lambdaCriteria, this.entityClass);
        return this.select(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public Page<T> paginate(T entity, Page<T> page) {
        if (entity == null) {
            throw new TinyJdbcException("paginate entity cannot be null");
        }
        SqlProvider sqlProvider = SqlAssembler.buildSelectSql(entity);
        return this.paginate(sqlProvider.getSql(), page, sqlProvider.getParameters().toArray());
    }

    @Override
    public Page<T> paginate(QueryCriteria<T> criteria, Page<T> page) {
        if (criteria == null) {
            throw new TinyJdbcException("paginate criteria cannot be null");
        }
        return this.paginateByCriteria(
                SqlAssembler.buildSelectCountCriteriaSql(criteria, this.entityClass),
                SqlAssembler.buildSelectCriteriaSql(criteria, this.entityClass), page, this.rowMapper);
    }

    @Override
    public Page<T> paginate(LambdaQueryCriteria<T> lambdaCriteria, Page<T> page) {
        if (lambdaCriteria == null) {
            throw new TinyJdbcException("paginate lambdaCriteria cannot be null");
        }
        return this.paginateByCriteria(
                SqlAssembler.buildSelectCountLambdaCriteriaSql(lambdaCriteria, this.entityClass),
                SqlAssembler.buildSelectLambdaCriteriaSql(lambdaCriteria, this.entityClass), page, this.rowMapper);
    }

    @Override
    public Long selectCount(QueryCriteria<T> criteria) {
        if (criteria == null) {
            throw new TinyJdbcException("criteria cannot be null");
        }
        SqlProvider sqlProvider = SqlAssembler.buildSelectCountCriteriaSql(criteria, this.entityClass);
        return this.selectOneObject(sqlProvider.getSql(), Long.class, sqlProvider.getParameters().toArray());
    }

    @Override
    public Long selectCount(LambdaQueryCriteria<T> lambdaCriteria) {
        if (lambdaCriteria == null) {
            throw new TinyJdbcException("lambdaCriteria cannot be null");
        }
        SqlProvider sqlProvider = SqlAssembler.buildSelectCountLambdaCriteriaSql(lambdaCriteria, this.entityClass);
        return this.selectOneObject(sqlProvider.getSql(), Long.class, sqlProvider.getParameters().toArray());
    }

    @Override
    public int insert(T entity) {
        return this.insert(entity, true);
    }

    @Override
    @SuppressWarnings("unchecked")
    public int insert(T entity, boolean ignoreNulls) {
        if (entity == null) {
            throw new TinyJdbcException("insert entity cannot be null");
        }
        this.doInsertFill(entity);
        SqlProvider sqlProvider = SqlAssembler.buildInsertSql(entity, ignoreNulls, this.getJdbcTemplate(), this.getTinyJdbcRuntime());
        if (CollectionUtils.isEmpty(sqlProvider.getParameters())) {
            throw new TinyJdbcException("insert parameters cannot be null");
        }
        if (sqlProvider.getAutoIncrementPrimaryKeyField() != null) {
            AutoIncrementResult result = this.doUpdateReturnAutoIncrement(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
            try {
                Field autoIncrementPrimaryKeyField = sqlProvider.getAutoIncrementPrimaryKeyField();
                Number generatedKey = result.getGeneratedKey();
                Number primaryKeyValue = generatedKey;
                Class<?> fieldType = ClassUtils.resolvePrimitiveIfNecessary(autoIncrementPrimaryKeyField.getType());
                // 生成键是驱动返回的原始数值类型，按实体主键字段类型转换后再回写，
                // 避免 Integer / int / Short / BigDecimal 等主键类型回写失败
                if (Number.class.isAssignableFrom(fieldType)) {
                    primaryKeyValue = NumberUtils.convertNumberToTargetClass(generatedKey, (Class<? extends Number>) fieldType);
                }
                autoIncrementPrimaryKeyField.set(entity, primaryKeyValue);
            } catch (IllegalAccessException | IllegalArgumentException e) {
                throw new TinyJdbcException("INSERT executed but failed to inject the generated key into the entity field; "
                        + "the row may already be committed", e);
            }
            return result.getAffectedRows();
        }
        return this.insert(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public int updateById(T entity) {
        return this.updateById(entity, true);
    }

    @Override
    public int updateById(T entity, boolean ignoreNulls) {
        if (entity == null) {
            throw new TinyJdbcException("update entity cannot be null");
        }
        this.doUpdateFill(entity);
        SqlProvider sqlProvider = SqlAssembler.buildUpdateByIdSql(entity, ignoreNulls);
        if (CollectionUtils.isEmpty(sqlProvider.getParameters())) {
            throw new TinyJdbcException("update parameters cannot be null");
        }
        return this.update(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public int update(UpdateCriteria<T> criteria) {
        if (criteria == null) {
            throw new TinyJdbcException("criteria cannot be null");
        }
        this.doUpdateCriteriaFill(criteria);
        SqlProvider sqlProvider = SqlAssembler.buildUpdateByCriteriaSql(criteria, this.entityClass);
        if (CollectionUtils.isEmpty(sqlProvider.getParameters())) {
            throw new TinyJdbcException("update parameters cannot be null");
        }
        return this.update(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public int update(LambdaUpdateCriteria<T> lambdaCriteria) {
        if (lambdaCriteria == null) {
            throw new TinyJdbcException("lambdaCriteria cannot be null");
        }
        this.doUpdateLambdaCriteriaFill(lambdaCriteria);
        SqlProvider sqlProvider = SqlAssembler.buildUpdateByLambdaCriteriaSql(lambdaCriteria, this.entityClass);
        if (CollectionUtils.isEmpty(sqlProvider.getParameters())) {
            throw new TinyJdbcException("update parameters cannot be null");
        }
        return this.update(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public int updateByIds(Collection<? extends ID> ids, T entity) {
        if (CollectionUtils.isEmpty(ids)) {
            throw new TinyJdbcException("updateByIds ids cannot be null or empty");
        }
        if (entity == null) {
            throw new TinyJdbcException("updateByIds entity cannot be null");
        }
        List<Object> idList = new ArrayList<>(ids.size());
        for (ID id : ids) {
            if (id == null) {
                throw new TinyJdbcException("updateByIds ids cannot contain null");
            }
            idList.add(id);
        }
        this.doUpdateFill(entity);
        SqlProvider sqlProvider = SqlAssembler.buildUpdateByIdsSql(this.entityClass, idList, entity);
        if (CollectionUtils.isEmpty(sqlProvider.getParameters())) {
            throw new TinyJdbcException("updateByIds parameters cannot be null");
        }
        return this.update(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public int[] updateBatch(Collection<T> entities, boolean ignoreNulls) {
        return this.updateBatch(entities, ignoreNulls, this.getTinyJdbcRuntime().getBatchMode());
    }

    /**
     * 批量按主键更新实体，显式指定执行模式。
     *
     * <p>返回值语义：</p>
     * <ul>
     *   <li>{@link BatchMode#JDBC_BATCH}：使用同一 UPDATE SQL 调用 {@code JdbcTemplate.batchUpdate}，
     *       返回数组每个元素是对应实体的真实受影响行数；集合内实体在 {@code ignoreNulls} 下生成的
     *       SET 列必须一致，否则抛异常（可改用 {@link BatchMode#MULTI_VALUE} 逐条执行）；</li>
     *   <li>{@link BatchMode#MULTI_VALUE}：标准 SQL 没有多值 {@code UPDATE ... VALUES} 形态，
     *       本模式退化为逐实体执行单条 UPDATE（允许各实体列集不同），返回数组每个元素同样是对应实体的
     *       真实受影响行数，不享受批量往返优化。</li>
     * </ul>
     *
     * <p>不提供内部事务边界：中途失败时已执行的行不会自动回滚，需要原子性请由业务层加
     * {@code @Transactional}。返回数组顺序与集合迭代顺序一致，元素为 0 表示该主键未命中
     * （不抛异常，由调用方根据返回值判断）。</p>
     *
     * @param entities    待更新实体集合
     * @param ignoreNulls 是否忽略 null 字段
     * @param mode        执行模式，null 时使用运行时默认模式
     * @return 逐实体真实受影响行数数组
     */
    public int[] updateBatch(Collection<T> entities, boolean ignoreNulls, BatchMode mode) {
        if (CollectionUtils.isEmpty(entities)) {
            throw new TinyJdbcException("updateBatch entities cannot be null or empty");
        }
        List<T> entityList = new ArrayList<>(entities.size());
        for (T entity : entities) {
            if (entity == null) {
                throw new TinyJdbcException("updateBatch entities cannot contain null");
            }
            entityList.add(entity);
        }
        BatchMode effectiveMode = mode == null ? this.getTinyJdbcRuntime().getBatchMode() : mode;
        if (effectiveMode == BatchMode.MULTI_VALUE) {
            return this.doUpdateBatchSequential(entityList, ignoreNulls);
        }
        return this.doUpdateBatchJdbc(entityList, ignoreNulls);
    }

    /**
     * JDBC 批量按主键更新：逐实体生成 UPDATE SQL，校验集合内 SQL 一致后收集参数，
     * 交给 {@code JdbcTemplate.batchUpdate} 统一提交。
     *
     * <p>要求所有实体在 {@code ignoreNulls} 下生成完全一致的 SQL（SET 列集相同），
     * 否则抛出异常，可改用 {@link BatchMode#MULTI_VALUE} 逐条执行；返回数组每个元素
     * 为对应实体的真实受影响行数。若 JDBC URL 未配置 {@code rewriteBatchedStatements=true}，
     * 底层实际仍是逐条往返。</p>
     */
    private int[] doUpdateBatchJdbc(List<T> entities, boolean ignoreNulls) {
        List<Object[]> batchArgs = new ArrayList<>(entities.size());
        String sql = null;
        for (T entity : entities) {
            this.doUpdateFill(entity);
            SqlProvider sqlProvider = SqlAssembler.buildUpdateByIdSql(entity, ignoreNulls);
            if (sql == null) {
                sql = sqlProvider.getSql();
            } else if (!sql.equals(sqlProvider.getSql())) {
                throw new TinyJdbcException("updateBatch requires the same SQL for all entities in JDBC_BATCH mode, first sql: "
                        + sql + ", current sql: " + sqlProvider.getSql()
                        + "; unify the non-null fields or use BatchMode.MULTI_VALUE");
            }
            batchArgs.add(sqlProvider.getParameters().toArray());
        }
        SqlRequest<int[]> request = SqlRequest.batch(sql, batchArgs);
        return this.doSqlExecute(request,
                invocation -> this.getJdbcTemplate().batchUpdate(invocation.getSql(), invocation.getBatchArgs()));
    }

    /**
     * 逐实体批量按主键更新：每个实体独立生成 UPDATE SQL 并单独执行。
     *
     * <p>标准 SQL 没有多值 {@code UPDATE ... VALUES} 形态，故 {@link BatchMode#MULTI_VALUE}
     * 模式退化为逐条执行，允许各实体的非空列集不同，但不享受批量往返优化；
     * 返回数组每个元素为对应实体的真实受影响行数。</p>
     */
    private int[] doUpdateBatchSequential(List<T> entities, boolean ignoreNulls) {
        int[] affected = new int[entities.size()];
        for (int i = 0; i < entities.size(); i++) {
            T entity = entities.get(i);
            this.doUpdateFill(entity);
            SqlProvider sqlProvider = SqlAssembler.buildUpdateByIdSql(entity, ignoreNulls);
            affected[i] = this.doUpdate(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
        }
        return affected;
    }

    @Override
    public int delete(T entity) {
        if (entity == null) {
            throw new TinyJdbcException("delete entity cannot be null");
        }
        SqlProvider sqlProvider = SqlAssembler.buildDeleteSql(entity);
        if (CollectionUtils.isEmpty(sqlProvider.getParameters())) {
            throw new TinyJdbcException("delete parameters cannot be null");
        }
        return this.delete(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public int delete(LambdaUpdateCriteria<T> criteria) {
        if (criteria == null) {
            throw new TinyJdbcException("delete lambdaCriteria cannot be null");
        }
        SqlProvider sqlProvider = SqlAssembler.buildDeleteLambdaCriteriaSql(criteria, this.entityClass);
        if (CollectionUtils.isEmpty(sqlProvider.getParameters())) {
            throw new TinyJdbcException("delete parameters cannot be null");
        }
        return this.delete(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public int delete(UpdateCriteria<T> criteria) {
        if (criteria == null) {
            throw new TinyJdbcException("delete criteria cannot be null");
        }
        SqlProvider sqlProvider = SqlAssembler.buildDeleteCriteriaSql(criteria, this.entityClass);
        if (CollectionUtils.isEmpty(sqlProvider.getParameters())) {
            throw new TinyJdbcException("delete parameters cannot be null");
        }
        return this.delete(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public int deleteById(ID id) {
        if (id == null) {
            throw new TinyJdbcException("deleteById id cannot be null");
        }
        SqlProvider sqlProvider = SqlAssembler.buildDeleteByIdSql(id, this.entityClass);
        if (CollectionUtils.isEmpty(sqlProvider.getParameters())) {
            throw new TinyJdbcException("deleteById parameters cannot be null");
        }
        return this.delete(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public int deleteByIds(Collection<? extends ID> ids) {
        if (CollectionUtils.isEmpty(ids)) {
            throw new TinyJdbcException("deleteByIds ids cannot be null or empty");
        }
        // Set 等无序集合的迭代顺序与插入顺序不同，生成的参数顺序随之变化（IN 语义不依赖顺序）
        SqlProvider sqlProvider = SqlAssembler.buildDeleteByIdsSql(this.entityClass, new ArrayList<Object>(ids));
        if (CollectionUtils.isEmpty(sqlProvider.getParameters())) {
            throw new TinyJdbcException("deleteById parameters cannot be null");
        }
        return this.delete(sqlProvider.getSql(), sqlProvider.getParameters().toArray());
    }

    @Override
    public int deleteBatch(Collection<T> entities) {
        if (CollectionUtils.isEmpty(entities)) {
            throw new TinyJdbcException("deleteBatch entities cannot be null or empty");
        }
        TableInfo tableInfo = TableParserUtils.getTableInfo(this.entityClass);
        List<ID> ids = new ArrayList<>(entities.size());
        for (T entity : entities) {
            if (entity == null) {
                throw new TinyJdbcException("deleteBatch entities cannot contain null");
            }
            Object id = this.doReadPrimaryKey(tableInfo, entity);
            if (id == null) {
                throw new TinyJdbcException("deleteBatch primary key cannot be null for entity " + this.entityClass.getName());
            }
            @SuppressWarnings("unchecked")
            ID typedId = (ID) id;
            ids.add(typedId);
        }
        return this.deleteByIds(ids);
    }

    @Override
    public int[] batchInsert(Collection<T> collection, boolean ignoreNulls) {
        return this.batchInsert(collection, ignoreNulls, this.getTinyJdbcRuntime().getBatchMode());
    }

    @Override
    public void truncate() {
        SqlProvider sqlProvider = SqlAssembler.buildTruncateSql(this.entityClass);
        this.execute(sqlProvider.getSql());
    }

    /**
     * 批量插入，显式指定执行模式。
     *
     * <p>返回数组长度与集合长度一致，但元素语义随模式不同：</p>
     * <ul>
     *   <li>{@link BatchMode#JDBC_BATCH}：每个元素为对应实体的真实受影响行数；</li>
     *   <li>{@link BatchMode#MULTI_VALUE}：单条多值 INSERT 只能取得语句级影响行数，
     *       因此同一语句内各元素都等于该语句的 JDBC 影响行数，<b>不能</b>对数组求和，
     *       也不能据此判断某一行是否插入成功；需要逐行结果时请改用
     *       {@link BatchMode#JDBC_BATCH}。</li>
     * </ul>
     *
     * @param collection  待插入实体集合
     * @param ignoreNulls 是否忽略 null 字段
     * @param mode        执行模式
     * @return 受影响行数数组，元素语义见上述模式说明
     */
    public int[] batchInsert(Collection<T> collection, boolean ignoreNulls, BatchMode mode) {
        if (CollectionUtils.isEmpty(collection)) {
            throw new TinyJdbcException("batchInsert collection cannot be null or empty");
        }
        BatchMode effective = mode == null ? this.getTinyJdbcRuntime().getBatchMode() : mode;
        if (effective == BatchMode.MULTI_VALUE) {
            return this.doBatchInsertMultiValue(collection, ignoreNulls);
        } else {
            return this.doBatchInsertJdbcBatch(collection, ignoreNulls);
        }
    }

    /**
     * JDBC 批量插入：逐实体生成 SQL，收集参数后交给 {@code JdbcTemplate.batchUpdate}。
     *
     * <p>要求所有实体生成完全一致的 SQL，否则抛出异常。自增主键不写回实体。
     * 若 JDBC URL 未配置 {@code rewriteBatchedStatements=true}，底层实际仍是逐条往返。</p>
     */
    private int[] doBatchInsertJdbcBatch(Collection<T> collection, boolean ignoreNulls) {
        List<Object[]> batchArgs = new ArrayList<>(collection.size());
        String sql = null;
        for (T t : collection) {
            this.doInsertFill(t);
            SqlProvider sqlProvider = SqlAssembler.buildInsertSql(t, ignoreNulls, this.getJdbcTemplate(), this.getTinyJdbcRuntime());
            if (sql == null || sql.isEmpty()) {
                sql = sqlProvider.getSql();
            } else if (!sql.equals(sqlProvider.getSql())) {
                throw new TinyJdbcException("batchInsert requires the same SQL for all entities, first sql: "
                        + sql + ", current sql: " + sqlProvider.getSql());
            }
            batchArgs.add(sqlProvider.getParameters().toArray());
        }
        SqlRequest<int[]> request = SqlRequest.batch(sql, batchArgs);
        return this.doSqlExecute(request, invocation -> this.getJdbcTemplate().batchUpdate(invocation.getSql(), invocation.getBatchArgs()));
    }

    /**
     * 多值批量插入：把集合切块，每块生成单条 {@code INSERT ... VALUES (...),(...)}。
     *
     * <p>注意：批量模式下自增主键不回写实体（无法可靠按行映射）；返回数组的每个元素为该行所在
     * 多值 INSERT 语句的 JDBC 影响行数，不能解读为真实逐行影响数。</p>
     */
    private int[] doBatchInsertMultiValue(Collection<T> collection, boolean ignoreNulls) {
        for (T t : collection) {
            this.doInsertFill(t);
        }
        BatchInsertSql batch = SqlAssembler.buildBatchInsert(collection, ignoreNulls, this.getJdbcTemplate(), this.getTinyJdbcRuntime());
        int batchSize = Math.max(1, this.getTinyJdbcRuntime().getBatchInsertSize());
        List<Object[]> rows = batch.getRows();
        int[] result = new int[rows.size()];
        String columnClause = String.join(", ", batch.getColumns());
        int index = 0;
        while (index < rows.size()) {
            int end = Math.min(index + batchSize, rows.size());
            StringBuilder sb = new StringBuilder("INSERT INTO ").append(batch.getTableName())
                    .append(" (").append(columnClause).append(") VALUES ");
            List<Object> params = new ArrayList<>();
            for (int i = index; i < end; i++) {
                Object[] row = rows.get(i);
                if (i > index) {
                    sb.append(", ");
                }
                sb.append("(");
                for (int j = 0; j < row.length; j++) {
                    if (j > 0) {
                        sb.append(", ");
                    }
                    sb.append("?");
                }
                sb.append(")");
                Collections.addAll(params, row);
            }
            String stmt = sb.toString();
            SqlRequest<Integer> request = new SqlRequest<>(stmt, params.toArray(), SqlType.UPDATE);
            int affected = this.doSqlExecute(request, invocation -> this.getJdbcTemplate().update(invocation.getSql(), invocation.getArgs()));
            for (int k = index; k < end; k++) {
                result[k] = affected;
            }
            index = end;
        }
        return result;
    }

    /**
     * 条件构造器分页：count 与数据查询分别取自条件构造器，避免把 ORDER BY / last()
     * 带进 COUNT 子查询。分页片段仍由 {@link IPageHandle} 追加。
     */
    private <F> Page<F> paginateByCriteria(SqlProvider countProvider, SqlProvider dataProvider,
                                           Page<F> page, RowMapper<F> mapper) {
        PageCheck.check(page);
        Long count = this.doQueryForObject(countProvider.getSql(), Long.class, countProvider.getParameters().toArray());
        List<F> records;
        if (count != null && count > 0L) {
            PageHandleResult handleResult = this.getPageHandle().handle(dataProvider.getSql(), page.getPageNum(), page.getPageSize());
            records = this.doQuery(handleResult.getPageSql(), mapper, ArrayUtils.mergeArrays(dataProvider.getParameters().toArray(), handleResult.getParameters()));
        } else {
            records = new ArrayList<>();
        }
        page.setRecords(records);
        page.setTotal(count);
        return page;
    }

    /**
     * 执行自增主键 INSERT 的结果。
     */
    private static final class AutoIncrementResult {
        private final int affectedRows;
        private final Number generatedKey;

        private AutoIncrementResult(int affectedRows, Number generatedKey) {
            this.affectedRows = affectedRows;
            this.generatedKey = generatedKey;
        }

        private int getAffectedRows() {
            return affectedRows;
        }

        private Number getGeneratedKey() {
            return generatedKey;
        }
    }
}
