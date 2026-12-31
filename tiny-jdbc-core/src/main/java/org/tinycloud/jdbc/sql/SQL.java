package org.tinycloud.jdbc.sql;

import org.tinycloud.jdbc.annotation.Table;
import org.tinycloud.jdbc.criteria.TypeFunction;
import org.tinycloud.jdbc.exception.TinyJdbcException;
import org.tinycloud.jdbc.sql.enums.ClauseState;
import org.tinycloud.jdbc.sql.enums.Operation;
import org.tinycloud.jdbc.sql.enums.SqlJoinType;
import org.tinycloud.jdbc.support.SqlProvider;
import org.tinycloud.jdbc.util.LambdaUtils;
import org.tinycloud.jdbc.util.SqlIdentifierUtils;
import org.tinycloud.jdbc.util.TableInfo;
import org.tinycloud.jdbc.util.TableParserUtils;

import java.util.*;
import java.util.function.Consumer;

/**
 * <p>
 * SQL语句构建器
 * </p>
 * <p>
 * 支持 SELECT / INSERT / UPDATE / DELETE / REPLACE 等操作，以及子查询（from/in/exists）、
 * 真实 JOIN、SQL 函数（{@link FuncBuilder}）、别名、distinct、行锁等能力。
 * 最终通过 {@link #toSql()} 与 {@link #getParameters()} 交付给执行层。
 * </p>
 *
 * @author liuxingyu01
 * @since 2025-05-21 14:00
 */
public class SQL<T> {
    private final String table;
    private String tableAlias;
    private Operation operation;

    /**
     * 实体类型：仅 {@code SQL.table(Class)} / {@code SQL.table(Class, alias)} 时保留，
     * 供 {@link #logicDelete()} 读取 {@code @LogicDelete} 元数据；字符串表名或子查询主表时为 null。
     */
    private Class<?> entityClass;

    /**
     * 是否已通过 {@link #logicDelete()} 显式开启逻辑删除过滤。默认 false，不改变既有 SQL 构造行为。
     */
    private boolean logicDelete;

    /**
     * 逻辑删除列名（{@link #logicDelete()} 时从实体元数据解析）。
     */
    private String logicDeleteColumn;

    /**
     * 逻辑删除条件绑定的「未删除」值（{@link #logicDelete()} 时从实体元数据解析）。
     */
    private Object logicDeleteNotDeleteValue;
    private final List<SelectItem> selectItems = new ArrayList<>();
    private final List<String> insertColumns = new ArrayList<>();
    private final List<List<Object>> insertRows = new ArrayList<>();
    private final Map<String, Object> updateValues = new LinkedHashMap<>();
    private final ConditionGroup<T> whereCondition = new ConditionGroup<>();
    private final List<OrderBy> orderByClauses = new ArrayList<>();
    private final List<String> groupByColumns = new ArrayList<>();
    private final ConditionGroup<T> havingCondition = new ConditionGroup<>();
    private Integer limit;
    private Integer offset;

    // 子查询 FROM（派生表）
    private SQL<?> subQueryFrom;
    private String fromAsAlias;

    // JOIN
    private final List<Join> joins = new ArrayList<>();

    // select distinct
    private boolean distinct;

    // 行锁 / 其它
    private String lockClause;

    // INSERT 模式与 ON DUPLICATE KEY UPDATE
    private String insertMode = "INSERT";
    private final Map<String, Object> onDupUpdate = new LinkedHashMap<>();
    private final List<String> onDupUpdateValues = new ArrayList<>();

    // UNION / UNION ALL 管道（为 null 表示独立 SQL；共享同一列表则属于同一管道）
    private List<SQL<?>> unionParts;
    private String unionType;

    // 记录各子句的调用状态
    private volatile ClauseState whereState = ClauseState.NOT_CALLED;
    private volatile ClauseState havingState = ClauseState.NOT_CALLED;

    private SQL(String table) {
        SqlIdentifierUtils.checkTableName(table);
        this.table = table;
    }

    private SQL(String table, String alias) {
        SqlIdentifierUtils.checkTableName(table);
        if (alias != null && !alias.trim().isEmpty()) {
            SqlIdentifierUtils.checkAlias(alias);
        }
        this.table = table;
        this.tableAlias = alias;
    }

    public static <T> SQL<T> table(String table) {
        return new SQL<>(table);
    }

    public static <T> SQL<T> table(String table, String alias) {
        return new SQL<>(table, alias);
    }

    public static <T> SQL<T> table(Class<T> entityClass) {
        Table tableAnnotation = entityClass.getAnnotation(Table.class);
        if (tableAnnotation == null) {
            throw new TinyJdbcException("Class " + entityClass.getName() + " is missing the @Table annotation.");
        }
        SQL<T> sql = new SQL<>(tableAnnotation.value());
        sql.entityClass = entityClass;
        return sql;
    }

    public static <T> SQL<T> table(Class<T> entityClass, String alias) {
        Table tableAnnotation = entityClass.getAnnotation(Table.class);
        if (tableAnnotation == null) {
            throw new TinyJdbcException("Class " + entityClass.getName() + " is missing the @Table annotation.");
        }
        SQL<T> sql = new SQL<>(tableAnnotation.value(), alias);
        sql.entityClass = entityClass;
        return sql;
    }

    // ------------------------ 逻辑删除（显式开启） ------------------------

    /**
     * 为当前 SQL 显式开启逻辑删除过滤（默认关闭，不调用即不改变原有行为）。
     * <p>
     * 仅支持<b>单表</b> {@code SELECT / UPDATE / DELETE}：渲染时把用户 WHERE 条件整体加括号后追加
     * {@code AND 逻辑删除列 = 未删除值}（与 {@code BaseDao} / {@code SqlAssembler} 的逻辑删除语义保持一致，
     * 用户条件里的 OR 不会绕过过滤）。遇到 JOIN、UNION、{@code from(subQuery)} 或 INSERT 时直接抛
     * {@link TinyJdbcException}，不做猜测性改写。UPDATE / DELETE 仍要求调用方给出 WHERE 条件。
     * </p>
     * <p>需要查询已删除数据时不要调用本方法；字符串表名（{@code table("t_user")}）没有实体元数据，不支持。</p>
     *
     * @return this，便于链式调用
     */
    public SQL<T> logicDelete() {
        if (this.entityClass == null) {
            throw new TinyJdbcException(
                    "logicDelete() requires SQL.table(EntityClass); table name string has no @LogicDelete metadata.");
        }
        TableInfo tableInfo = TableParserUtils.getTableInfo(this.entityClass);
        if (!tableInfo.isLogicDelete()) {
            throw new TinyJdbcException("Class " + this.entityClass.getName()
                    + " is not annotated with @LogicDelete, so logicDelete() cannot be applied.");
        }
        this.logicDelete = true;
        this.logicDeleteColumn = tableInfo.getLogicDeleteColumn();
        this.logicDeleteNotDeleteValue = tableInfo.getLogicNotDeleteValue();
        this.checkLogicDeleteSupported();
        return this;
    }

    /**
     * 校验 {@link #logicDelete()} 与复杂结构互斥：JOIN / UNION / FROM 子查询 / INSERT 一律拒绝。
     * 在 {@code logicDelete()} 时与每次渲染前各校验一次，避免「先调 logicDelete() 再追加 join」绕过。
     */
    private void checkLogicDeleteSupported() {
        if (!this.logicDelete) {
            return;
        }
        if (this.operation == Operation.INSERT) {
            throw new TinyJdbcException(
                    "logicDelete() does not support INSERT / REPLACE; the logic delete column is not auto-filled by the SQL builder.");
        }
        if (!this.joins.isEmpty() || this.subQueryFrom != null || this.unionParts != null) {
            throw new TinyJdbcException(
                    "logicDelete() only supports single-table SELECT / UPDATE / DELETE; "
                            + "JOIN / FROM(sub-query) / UNION are not supported, write the logic delete condition manually.");
        }
    }

    /**
     * 渲染逻辑删除条件的列引用：带表别名时用 {@code 别名.列名} 限定。
     */
    private String logicDeleteColumnRef() {
        if (this.tableAlias != null && !this.tableAlias.trim().isEmpty()) {
            return this.tableAlias + "." + this.logicDeleteColumn;
        }
        return this.logicDeleteColumn;
    }

    /**
     * 构造一段受信任的原始 SQL 标记。
     * <p>
     * 例如 {@code SQL.raw("FOR UPDATE")}。请务必仅用受信、常量内容包裹；
     * 不要在未经 {@link RawSql#wrap(String)} 显式授权时传入不受控输入。
     * </p>
     *
     * @param sql 原始 SQL 片段
     * @return 受信 SQL 标记
     */
    public static RawSql raw(String sql) {
        return RawSql.wrap(sql);
    }

    // ------------------------ SELECT ------------------------

    public SQL<T> select() {
        this.validateOperation(Operation.SELECT);
        this.selectItems.add(new SelectItem("*", Collections.emptyList()));
        return this;
    }

    public SQL<T> select(String... columns) {
        this.validateOperation(Operation.SELECT);
        for (String column : columns) {
            SqlIdentifierUtils.checkColumnRef(column);
            this.selectItems.add(new SelectItem(column, Collections.emptyList()));
        }
        return this;
    }

    @SafeVarargs
    public final SQL<T> select(TypeFunction<T, ?>... fields) {
        this.validateOperation(Operation.SELECT);
        for (TypeFunction<T, ?> field : fields) {
            this.selectItems.add(new SelectItem(LambdaUtils.getLambdaColumnName(field), Collections.emptyList()));
        }
        return this;
    }

    /**
     * 使用 SQL 函数表达式作为查询字段（支持嵌套与别名）。
     */
    public SQL<T> select(FuncExpr... expressions) {
        this.validateOperation(Operation.SELECT);
        for (FuncExpr expr : expressions) {
            this.selectItems.add(new SelectItem(expr.toSql(), expr.getParameters()));
        }
        return this;
    }

    public SQL<T> selectDistinct(Object... columns) {
        this.validateOperation(Operation.SELECT);
        this.distinct = true;
        if (columns == null || columns.length == 0) {
            this.selectItems.add(new SelectItem("*", Collections.emptyList()));
        } else {
            for (Object col : columns) {
                String column = String.valueOf(col);
                SqlIdentifierUtils.checkColumnRef(column);
                this.selectItems.add(new SelectItem(column, Collections.emptyList()));
            }
        }
        return this;
    }

    @SafeVarargs
    public final SQL<T> selectDistinct(TypeFunction<T, ?>... fields) {
        this.validateOperation(Operation.SELECT);
        this.distinct = true;
        for (TypeFunction<T, ?> field : fields) {
            this.selectItems.add(new SelectItem(LambdaUtils.getLambdaColumnName(field), Collections.emptyList()));
        }
        return this;
    }

    public SQL<T> selectDistinct(FuncExpr... expressions) {
        this.validateOperation(Operation.SELECT);
        this.distinct = true;
        for (FuncExpr expr : expressions) {
            this.selectItems.add(new SelectItem(expr.toSql(), expr.getParameters()));
        }
        return this;
    }

    // ------------------------ 子查询 FROM ------------------------

    public SQL<T> from(SQL<?> subQuery) {
        return from(subQuery, null);
    }

    public SQL<T> from(SQL<?> subQuery, String alias) {
        if (this.operation != null && this.operation != Operation.SELECT) {
            throw new TinyJdbcException("FROM sub-query can only be used in SELECT statements.");
        }
        if (subQuery == null) {
            throw new TinyJdbcException("Sub-query cannot be null.");
        }
        this.operation = Operation.SELECT;
        this.subQueryFrom = subQuery;
        if (alias != null && !alias.trim().isEmpty()) {
            SqlIdentifierUtils.checkAlias(alias);
        }
        this.fromAsAlias = alias;
        return this;
    }

    // ------------------------ JOIN ------------------------

    public SQL<T> leftJoin(String table, String alias) {
        return join(SqlJoinType.LEFT, table, alias);
    }

    public SQL<T> leftJoin(String table, String alias, Consumer<Join> joinConsumer) {
        return join(SqlJoinType.LEFT, table, alias, joinConsumer);
    }

    public SQL<T> rightJoin(String table, String alias) {
        return join(SqlJoinType.RIGHT, table, alias);
    }

    public SQL<T> rightJoin(String table, String alias, Consumer<Join> joinConsumer) {
        return join(SqlJoinType.RIGHT, table, alias, joinConsumer);
    }

    public SQL<T> innerJoin(String table, String alias) {
        return join(SqlJoinType.INNER, table, alias);
    }

    public SQL<T> innerJoin(String table, String alias, Consumer<Join> joinConsumer) {
        return join(SqlJoinType.INNER, table, alias, joinConsumer);
    }

    public SQL<T> crossJoin(String table, String alias) {
        return join(SqlJoinType.CROSS, table, alias);
    }

    // ------ JOIN 表名支持实体类（通过 @Table 解析），ON 条件可用 Lambda ------

    public SQL<T> leftJoin(Class<?> entityClass, String alias) {
        return join(SqlJoinType.LEFT, resolveTable(entityClass), alias);
    }

    public SQL<T> leftJoin(Class<?> entityClass, String alias, Consumer<Join> joinConsumer) {
        return join(SqlJoinType.LEFT, resolveTable(entityClass), alias, joinConsumer);
    }

    public SQL<T> rightJoin(Class<?> entityClass, String alias) {
        return join(SqlJoinType.RIGHT, resolveTable(entityClass), alias);
    }

    public SQL<T> rightJoin(Class<?> entityClass, String alias, Consumer<Join> joinConsumer) {
        return join(SqlJoinType.RIGHT, resolveTable(entityClass), alias, joinConsumer);
    }

    public SQL<T> innerJoin(Class<?> entityClass, String alias) {
        return join(SqlJoinType.INNER, resolveTable(entityClass), alias);
    }

    public SQL<T> innerJoin(Class<?> entityClass, String alias, Consumer<Join> joinConsumer) {
        return join(SqlJoinType.INNER, resolveTable(entityClass), alias, joinConsumer);
    }

    public SQL<T> crossJoin(Class<?> entityClass, String alias) {
        return join(SqlJoinType.CROSS, resolveTable(entityClass), alias);
    }

    private static String resolveTable(Class<?> entityClass) {
        Table tableAnnotation = entityClass.getAnnotation(Table.class);
        if (tableAnnotation == null) {
            throw new TinyJdbcException("Class " + entityClass.getName() + " is missing the @Table annotation.");
        }
        return tableAnnotation.value();
    }

    private SQL<T> join(SqlJoinType type, String table, String alias) {
        this.ensureSelectOperation();
        this.joins.add(new Join(table, alias, type));
        return this;
    }

    private SQL<T> join(SqlJoinType type, String table, String alias, Consumer<Join> joinConsumer) {
        this.ensureSelectOperation();
        Join join = new Join(table, alias, type);
        joinConsumer.accept(join);
        this.joins.add(join);
        return this;
    }

    private void ensureSelectOperation() {
        if (this.operation == null) {
            this.operation = Operation.SELECT;
        } else if (this.operation != Operation.SELECT && this.operation != Operation.UPDATE) {
            throw new TinyJdbcException("JOIN can only be used in SELECT or UPDATE statements.");
        }
    }

    /**
     * 为最后一个 JOIN 添加列到列连接条件。
     */
    public SQL<T> on(String field1, String field2) {
        lastJoin().on(field1, field2);
        return this;
    }

    /**
     * 为最后一个 JOIN 添加带操作符的 ON 条件。
     */
    public SQL<T> on(String field1, String opt, Object value) {
        lastJoin().on(field1, opt, value);
        return this;
    }

    /**
     * 为最后一个 JOIN 添加带操作符的 ON 条件，并用 {@link RawSql} 显式授权操作符（跳过白名单）。
     */
    public SQL<T> on(String field1, RawSql opt, Object value) {
        lastJoin().on(field1, opt, value);
        return this;
    }

    private Join lastJoin() {
        if (this.joins.isEmpty()) {
            throw new TinyJdbcException("No JOIN to add ON condition to.");
        }
        return this.joins.get(this.joins.size() - 1);
    }

    public SQL<T> forUpdate() {
        this.lockClause = "FOR UPDATE";
        return this;
    }

    public SQL<T> lockInShareMode() {
        this.lockClause = "LOCK IN SHARE MODE";
        return this;
    }

    // ------------------------ 排序 / 分组 / 分页 ------------------------

    public SQL<T> orderBy(TypeFunction<T, ?> field) {
        if (this.operation != Operation.SELECT) {
            throw new TinyJdbcException("The ORDER BY clause can only be used in SELECT statements.");
        }
        String column = LambdaUtils.getLambdaColumnName(field);
        this.orderByClauses.add(new OrderBy(column, false));
        return this;
    }

    public SQL<T> orderBy(String column) {
        if (this.operation != Operation.SELECT) {
            throw new TinyJdbcException("The ORDER BY clause can only be used in SELECT statements.");
        }
        SqlIdentifierUtils.checkColumnRef(column);
        this.orderByClauses.add(new OrderBy(column, false));
        return this;
    }

    public SQL<T> groupBy(String... columns) {
        if (this.operation != Operation.SELECT) {
            throw new TinyJdbcException("The GROUP BY clause can only be used in SELECT statements.");
        }
        for (String column : columns) {
            SqlIdentifierUtils.checkColumnRef(column);
        }
        this.groupByColumns.addAll(Arrays.asList(columns));
        return this;
    }

    @SafeVarargs
    public final SQL<T> groupBy(TypeFunction<T, ?>... fields) {
        if (this.operation != Operation.SELECT) {
            throw new TinyJdbcException("The GROUP BY clause can only be used in SELECT statements.");
        }
        for (TypeFunction<T, ?> field : fields) {
            String column = LambdaUtils.getLambdaColumnName(field);
            this.groupByColumns.add(column);
        }
        return this;
    }

    public SQL<T> having(Consumer<ConditionGroup<T>> conditions) {
        if (this.operation != Operation.SELECT) {
            throw new TinyJdbcException("The HAVING clause can only be used in SELECT statements.");
        }
        if (this.havingState == ClauseState.CALLED) {
            throw new TinyJdbcException("The HAVING clause has already been called and cannot be called again.");
        }
        this.havingState = ClauseState.CALLED;
        conditions.accept(this.havingCondition);
        return this;
    }

    public SQL<T> desc() {
        if (this.operation != Operation.SELECT) {
            throw new TinyJdbcException("The DESC clause can only be used in SELECT statements.");
        }
        if (!this.orderByClauses.isEmpty()) {
            OrderBy lastOrder = this.orderByClauses.get(this.orderByClauses.size() - 1);
            this.orderByClauses.set(this.orderByClauses.size() - 1, new OrderBy(lastOrder.getColumn(), true));
        }
        return this;
    }

    public SQL<T> limit(int limit) {
        if (this.operation != Operation.SELECT) {
            throw new TinyJdbcException("The LIMIT clause can only be used in SELECT statements.");
        }
        if (limit < 0) {
            throw new TinyJdbcException("The LIMIT value cannot be negative: " + limit);
        }
        this.limit = limit;
        return this;
    }

    public SQL<T> offset(int offset) {
        if (this.operation != Operation.SELECT) {
            throw new TinyJdbcException("The OFFSET clause can only be used in SELECT statements.");
        }
        if (offset < 0) {
            throw new TinyJdbcException("The OFFSET value cannot be negative: " + offset);
        }
        this.offset = offset;
        return this;
    }

    // ------------------------ INSERT ------------------------

    public SQL<T> insert(String... columns) {
        this.validateOperation(Operation.INSERT);
        insertMode = "INSERT";
        for (String column : columns) {
            SqlIdentifierUtils.checkColumnName(column);
        }
        Collections.addAll(this.insertColumns, columns);
        return this;
    }

    public SQL<T> insertInto(String... columns) {
        return this.insert(columns);
    }

    public SQL<T> insertIgnoreInto(String... columns) {
        this.validateOperation(Operation.INSERT);
        insertMode = "INSERT IGNORE";
        for (String column : columns) {
            SqlIdentifierUtils.checkColumnName(column);
        }
        Collections.addAll(this.insertColumns, columns);
        return this;
    }

    public SQL<T> replaceInto(String... columns) {
        this.validateOperation(Operation.INSERT);
        insertMode = "REPLACE";
        for (String column : columns) {
            SqlIdentifierUtils.checkColumnName(column);
        }
        Collections.addAll(this.insertColumns, columns);
        return this;
    }

    @SafeVarargs
    public final SQL<T> insert(TypeFunction<T, ?>... fields) {
        this.validateOperation(Operation.INSERT);
        for (TypeFunction<T, ?> field : fields) {
            String columnName = LambdaUtils.getLambdaColumnName(field);
            this.insertColumns.add(columnName);
        }
        return this;
    }

    @SafeVarargs
    public final SQL<T> insertInto(TypeFunction<T, ?>... fields) {
        return this.insert(fields);
    }

    @SafeVarargs
    public final SQL<T> insertIgnoreInto(TypeFunction<T, ?>... fields) {
        this.validateOperation(Operation.INSERT);
        insertMode = "INSERT IGNORE";
        for (TypeFunction<T, ?> field : fields) {
            this.insertColumns.add(LambdaUtils.getLambdaColumnName(field));
        }
        return this;
    }

    @SafeVarargs
    public final SQL<T> replaceInto(TypeFunction<T, ?>... fields) {
        this.validateOperation(Operation.INSERT);
        insertMode = "REPLACE";
        for (TypeFunction<T, ?> field : fields) {
            this.insertColumns.add(LambdaUtils.getLambdaColumnName(field));
        }
        return this;
    }

    /**
     * MySQL 专有：INSERT ... ON DUPLICATE KEY UPDATE col = ?（右侧为值，参数化）。
     */
    public SQL<T> onDuplicateKeyUpdate(String column, Object value) {
        this.requireInsertOperation("onDuplicateKeyUpdate");
        SqlIdentifierUtils.checkColumnName(column);
        this.onDupUpdate.put(column, value);
        return this;
    }

    /**
     * MySQL 专有：INSERT ... ON DUPLICATE KEY UPDATE col = ?（Lambda 列，右侧为值，参数化）。
     */
    public SQL<T> onDuplicateKeyUpdate(TypeFunction<T, ?> field, Object value) {
        this.requireInsertOperation("onDuplicateKeyUpdate");
        this.onDupUpdate.put(LambdaUtils.getLambdaColumnName(field), value);
        return this;
    }

    /**
     * MySQL 专有：INSERT ... ON DUPLICATE KEY UPDATE col = VALUES(col)（无参数）。
     */
    public SQL<T> onDuplicateKeyUpdateValues(String... columns) {
        this.requireInsertOperation("onDuplicateKeyUpdateValues");
        for (String column : columns) {
            SqlIdentifierUtils.checkColumnName(column);
        }
        Collections.addAll(this.onDupUpdateValues, columns);
        return this;
    }

    /**
     * MySQL 专有：INSERT ... ON DUPLICATE KEY UPDATE col = VALUES(col)（Lambda 列，无参数）。
     */
    @SafeVarargs
    public final SQL<T> onDuplicateKeyUpdateValues(TypeFunction<T, ?>... fields) {
        this.requireInsertOperation("onDuplicateKeyUpdateValues");
        for (TypeFunction<T, ?> field : fields) {
            this.onDupUpdateValues.add(LambdaUtils.getLambdaColumnName(field));
        }
        return this;
    }

    private void requireInsertOperation(String method) {
        if (this.operation != Operation.INSERT) {
            throw new TinyJdbcException("The " + method + "() method can only be called after insert().");
        }
    }

    /**
     * 添加一行值。可多次调用以实现多行插入；每次调用值的数量必须与列的数量一致。
     */
    public SQL<T> values(Object... rowValues) {
        if (this.operation != Operation.INSERT) {
            throw new TinyJdbcException("The values() method can only be called after insert().");
        }
        if (this.insertColumns.isEmpty()) {
            throw new TinyJdbcException("Please call the insert() method first to specify the columns.");
        }
        if (rowValues.length != this.insertColumns.size()) {
            throw new TinyJdbcException("The number of values does not match the number of columns.");
        }
        this.insertRows.add(Arrays.asList(rowValues));
        return this;
    }

    // ------------------------ UPDATE ------------------------

    public SQL<T> update() {
        this.validateOperation(Operation.UPDATE);
        return this;
    }

    public SQL<T> set(String column, Object value) {
        if (this.operation != Operation.UPDATE) {
            throw new TinyJdbcException("The set() method can only be called after update().");
        }
        SqlIdentifierUtils.checkColumnRef(column);
        this.updateValues.put(column, value);
        return this;
    }

    public SQL<T> set(TypeFunction<T, ?> field, Object value) {
        if (this.operation != Operation.UPDATE) {
            throw new TinyJdbcException("The set() method can only be called after update().");
        }
        String column = LambdaUtils.getLambdaColumnName(field);
        this.updateValues.put(column, value);
        return this;
    }

    /**
     * 子查询赋值：UPDATE ... SET col = (SELECT ...)。
     */
    public SQL<T> set(String column, SQL<?> subQuery) {
        if (this.operation != Operation.UPDATE) {
            throw new TinyJdbcException("The set() method can only be called after update().");
        }
        SqlIdentifierUtils.checkColumnRef(column);
        this.updateValues.put(column, subQuery);
        return this;
    }

    /**
     * 子查询赋值：UPDATE ... SET col = (SELECT ...)。
     */
    public SQL<T> set(TypeFunction<T, ?> field, SQL<?> subQuery) {
        if (this.operation != Operation.UPDATE) {
            throw new TinyJdbcException("The set() method can only be called after update().");
        }
        String column = LambdaUtils.getLambdaColumnName(field);
        this.updateValues.put(column, subQuery);
        return this;
    }

    // ------------------------ DELETE ------------------------

    /**
     * 构建物理 {@code DELETE} 语句。
     *
     * <p><b>⚠️ 注意（逻辑删除场景）：</b>即使实体声明了 {@code @LogicDelete} 并调用了
     * {@link #logicDelete()}，本方法生成的仍是<b>物理 DELETE</b>，会直接从数据库删除行，
     * <b>不会</b>转为 {@code UPDATE ... SET deleted = 1}，也不会写入 deleteTimeField。
     * {@code logicDelete()} 仅在 WHERE 中追加 {@code AND deleted = 未删除值} 过滤条件。
     * 需要软删除请调用 {@code BaseDao.delete(...)}（或 {@code SqlAssembler.buildDelete*}），
     * 不要对启用了逻辑删除的实体使用 {@code SQL.delete()}。</p>
     *
     * @return this，便于链式调用
     */
    public SQL<T> delete() {
        this.validateOperation(Operation.DELETE);
        return this;
    }

    // ------------------------ 条件（子查询等） ------------------------

    public SQL<T> where(Consumer<ConditionGroup<T>> conditions) {
        if (this.operation == null) {
            throw new TinyJdbcException("Please call the select(), update(), or delete() method first.");
        }
        if (this.operation == Operation.INSERT) {
            throw new TinyJdbcException("The WHERE clause cannot be used in an INSERT statement.");
        }
        if (this.whereState == ClauseState.CALLED) {
            throw new TinyJdbcException("The WHERE clause has already been called and cannot be called again.");
        }
        this.whereState = ClauseState.CALLED;
        conditions.accept(this.whereCondition);
        return this;
    }

    public SQL<T> in(String column, SQL<?> subQuery) {
        this.ensureWhereAvailable();
        this.whereCondition.in(column, subQuery);
        return this;
    }

    public SQL<T> notIn(String column, SQL<?> subQuery) {
        this.ensureWhereAvailable();
        this.whereCondition.notIn(column, subQuery);
        return this;
    }

    public SQL<T> exists(SQL<?> subQuery) {
        this.ensureWhereAvailable();
        this.whereCondition.exists(subQuery);
        return this;
    }

    public SQL<T> notExists(SQL<?> subQuery) {
        this.ensureWhereAvailable();
        this.whereCondition.notExists(subQuery);
        return this;
    }

    private void ensureWhereAvailable() {
        if (this.operation == null) {
            this.operation = Operation.SELECT;
        }
        if (this.operation == Operation.INSERT) {
            throw new TinyJdbcException("Sub-query condition cannot be used in an INSERT statement.");
        }
    }

    // ------------------------ UNION ------------------------

    /**
     * UNION 拼接一个后续 SELECT 片段。同管道所有片段共享 unionParts，渲染时按序拼接。
     * 返回 this，便于继续链式调用。
     */
    public SQL<T> union(SQL<?> next) {
        return mergeUnion("UNION", next);
    }

    /**
     * UNION ALL 拼接一个后续 SELECT 片段。
     */
    public SQL<T> unionAll(SQL<?> next) {
        return mergeUnion("UNION ALL", next);
    }

    private SQL<T> mergeUnion(String type, SQL<?> next) {
        if (next == null) {
            throw new TinyJdbcException("union()/unionAll() requires a non-null SQL segment.");
        }
        if (next == this) {
            throw new TinyJdbcException("union()/unionAll() cannot merge an SQL segment with itself.");
        }
        List<SQL<?>> pipeline;
        if (this.unionParts == null) {
            pipeline = new ArrayList<>();
            pipeline.add(this);
            this.unionParts = pipeline;
        } else {
            pipeline = this.unionParts;
        }
        // 已在同一管道的片段再次加入会形成重复遍历 / 自引用，渲染时死循环或 ConcurrentModification
        if (pipeline.contains(next)) {
            throw new TinyJdbcException(
                    "union()/unionAll() cannot merge an SQL segment that is already part of this UNION pipeline.");
        }
        // 目标片段已属于另一条管道时合并会产生交叉引用，同样拒绝
        if (next.unionParts != null && next.unionParts != pipeline) {
            throw new TinyJdbcException(
                    "union()/unionAll() cannot merge an SQL segment that already belongs to another UNION pipeline.");
        }
        next.unionType = type;
        next.unionParts = pipeline;
        pipeline.add(next);
        return this;
    }

    // ------------------------ 渲染 ------------------------

    public String toSql() {
        return render().sql();
    }

    public List<Object> getParameters() {
        return render().parameters();
    }

    /**
     * 一次性渲染 SQL 文本与参数，供框架内部同时需要两者时使用，避免重复渲染。
     * <p>
     * 不缓存渲染结果：每次调用都按当前状态重新渲染，因此不存在缓存失效问题，
     * 后续继续链式追加条件也不会读到过期内容。
     * </p>
     *
     * @return 包含 SQL 文本与参数列表的 {@link SqlProvider}
     */
    public SqlProvider toSqlProvider() {
        RenderedSql rendered = render();
        SqlProvider provider = new SqlProvider();
        provider.setSql(rendered.sql());
        provider.setParameters(rendered.parameters());
        return provider;
    }

    private RenderedSql render() {
        // UNION 管道：遍历所有片段，按序拼接；普通（无 union）SQL 仅渲染自身
        List<SQL<?>> pipeline = (this.unionParts == null) ? Collections.<SQL<?>>singletonList(this) : this.unionParts;
        boolean isUnion = pipeline.size() > 1;
        RenderedSql r = new RenderedSql();
        for (int i = 0; i < pipeline.size(); i++) {
            SQL<?> segment = pipeline.get(i);
            if (i > 0) {
                r.appendRaw(" ").appendRaw(segment.unionType).appendRaw(" ");
            }
            // union 时各片段不输出整体子句（ORDER BY / LIMIT / OFFSET / 行锁），由主查询统一追加
            RenderedSql single = segment.renderSingle(!isUnion);
            r.appendRaw(single.sql());
            r.params.addAll(single.parameters());
        }
        if (isUnion) {
            // 排序 / 分页 / 行锁作用于整个 UNION 结果
            appendTailClause(r);
        }
        return r;
    }

    private RenderedSql renderSingle() {
        return renderSingle(true);
    }

    private RenderedSql renderSingle(boolean includeTail) {
        if (this.operation == null) {
            throw new TinyJdbcException("Please call the select(), insert(), update(), or delete() method first.");
        }
        this.checkLogicDeleteSupported();
        switch (this.operation) {
            case SELECT:
                return renderSelect(includeTail);
            case INSERT:
                return renderInsert();
            case UPDATE:
                return renderUpdate();
            case DELETE:
                return renderDelete();
            default:
                throw new TinyJdbcException("Unsupported operation type: " + this.operation);
        }
    }

    private RenderedSql renderSelect(boolean includeTail) {
        RenderedSql r = new RenderedSql();
        r.appendRaw("SELECT ");
        if (this.distinct) {
            r.appendRaw("DISTINCT ");
        }
        if (this.selectItems.isEmpty()) {
            r.appendRaw("*");
        } else {
            for (int i = 0; i < this.selectItems.size(); i++) {
                if (i > 0) {
                    r.appendRaw(", ");
                }
                SelectItem item = this.selectItems.get(i);
                r.appendRaw(item.sql);
                r.params.addAll(item.params);
            }
        }
        // FROM
        r.appendRaw(" FROM ");
        if (this.subQueryFrom != null) {
            r.appendRaw("(");
            r.appendRaw(this.subQueryFrom.toSql());
            r.appendRaw(")");
            if (this.fromAsAlias != null && !this.fromAsAlias.trim().isEmpty()) {
                r.appendRaw(" ").appendRaw(this.fromAsAlias);
            } else {
                r.appendRaw(" ").appendRaw(this.subQueryFromTableAlias());
            }
            r.params.addAll(this.subQueryFrom.getParameters());
        } else {
            r.appendRaw(this.table);
            if (this.tableAlias != null && !this.tableAlias.trim().isEmpty()) {
                r.appendRaw(" ").appendRaw(this.tableAlias);
            }
        }
        // JOIN
        for (Join join : this.joins) {
            r.appendRaw(join.toSql());
            r.params.addAll(join.getParameters());
        }
        // WHERE
        if (!this.whereCondition.isEmpty() || this.logicDelete) {
            r.appendRaw(" WHERE ");
            if (!this.whereCondition.isEmpty()) {
                // 开启逻辑删除时把用户条件整体括起来，否则 OR 会因 AND 优先级更高而抢先结合
                if (this.logicDelete) {
                    r.appendRaw("(").appendRaw(this.whereCondition.toSql()).appendRaw(")");
                } else {
                    r.appendRaw(this.whereCondition.toSql());
                }
                r.params.addAll(this.whereCondition.getParameters());
                if (this.logicDelete) {
                    r.appendRaw(" AND ");
                }
            }
            if (this.logicDelete) {
                r.appendRaw(logicDeleteColumnRef()).appendRaw(" = ?");
                r.params.add(this.logicDeleteNotDeleteValue);
            }
        }
        // GROUP BY
        if (!this.groupByColumns.isEmpty()) {
            r.appendRaw(" GROUP BY ").appendRaw(String.join(", ", this.groupByColumns));
        }
        // HAVING
        if (!this.havingCondition.isEmpty()) {
            r.appendRaw(" HAVING ");
            r.appendRaw(this.havingCondition.toSql());
            r.params.addAll(this.havingCondition.getParameters());
        }
        if (includeTail) {
            appendTailClause(r);
        }
        return r;
    }

    /**
     * 追加"整体子句"（ORDER BY / LIMIT / OFFSET / 行锁）。普通 SELECT 在末尾输出；
     * UNION 时由主查询在所有片段拼接完成后统一调用，作用于整个 UNION 结果。
     */
    private void appendTailClause(RenderedSql r) {
        // ORDER BY
        if (!this.orderByClauses.isEmpty()) {
            r.appendRaw(" ORDER BY ");
            StringJoiner orderJoiner = new StringJoiner(", ");
            for (OrderBy order : this.orderByClauses) {
                orderJoiner.add(order.getColumn() + (order.isDesc() ? " DESC" : " ASC"));
            }
            r.appendRaw(orderJoiner.toString());
        }
        // LIMIT / OFFSET
        if (this.limit != null) {
            r.appendRaw(" LIMIT ").appendRaw(String.valueOf(this.limit));
        }
        if (this.offset != null) {
            r.appendRaw(" OFFSET ").appendRaw(String.valueOf(this.offset));
        }
        // 行锁
        if (this.lockClause != null) {
            r.appendRaw(" ").appendRaw(this.lockClause);
        }
    }

    private String subQueryFromTableAlias() {
        return fromAsAlias != null ? fromAsAlias : "t";
    }

    private RenderedSql renderInsert() {
        if (this.insertColumns.isEmpty() || this.insertRows.isEmpty()) {
            throw new TinyJdbcException("The INSERT statement requires columns and values to be specified.");
        }
        RenderedSql r = new RenderedSql();
        r.appendRaw(this.insertMode + " INTO " + this.table + " (");
        r.appendRaw(String.join(", ", this.insertColumns));
        r.appendRaw(") VALUES ");
        for (int i = 0; i < this.insertRows.size(); i++) {
            if (i > 0) {
                r.appendRaw(", ");
            }
            List<Object> row = this.insertRows.get(i);
            r.appendRaw("(");
            for (int j = 0; j < row.size(); j++) {
                if (j > 0) {
                    r.appendRaw(", ");
                }
                r.appendRaw("?");
            }
            r.appendRaw(")");
            r.params.addAll(row);
        }
        // ON DUPLICATE KEY UPDATE
        renderOnDuplicateKey(r);
        return r;
    }

    private void renderOnDuplicateKey(RenderedSql r) {
        if (this.onDupUpdate.isEmpty() && this.onDupUpdateValues.isEmpty()) {
            return;
        }
        r.appendRaw(" ON DUPLICATE KEY UPDATE ");
        StringJoiner joiner = new StringJoiner(", ");
        for (Map.Entry<String, Object> entry : this.onDupUpdate.entrySet()) {
            joiner.add(entry.getKey() + " = ?");
            r.params.add(entry.getValue());
        }
        for (String column : this.onDupUpdateValues) {
            joiner.add(column + " = VALUES(" + column + ")");
        }
        r.appendRaw(joiner.toString());
    }

    @SuppressWarnings("unchecked")
    private RenderedSql renderUpdate() {
        if (this.updateValues.isEmpty()) {
            throw new TinyJdbcException("The UPDATE statement requires at least one SET clause.");
        }
        RenderedSql r = new RenderedSql();
        r.appendRaw("UPDATE " + this.table);
        if (this.tableAlias != null && !this.tableAlias.trim().isEmpty()) {
            r.appendRaw(" ").appendRaw(this.tableAlias);
        }
        // JOIN（连接更新）
        for (Join join : this.joins) {
            r.appendRaw(join.toSql());
            r.params.addAll(join.getParameters());
        }
        r.appendRaw(" SET ");
        StringJoiner joiner = new StringJoiner(", ");
        for (Map.Entry<String, Object> entry : this.updateValues.entrySet()) {
            String col = entry.getKey();
            Object val = entry.getValue();
            if (val instanceof FieldReference) {
                joiner.add(col + " = " + ((FieldReference) val).getColumn());
            } else if (val instanceof SQL<?>) {
                SQL<?> sub = (SQL<?>) val;
                joiner.add(col + " = (" + sub.toSql() + ")");
                r.params.addAll(sub.getParameters());
            } else {
                joiner.add(col + " = ?");
                r.params.add(val);
            }
        }
        r.appendRaw(joiner.toString());
        if (this.whereCondition.isEmpty()) {
            throw new TinyJdbcException("The UPDATE statement requires a WHERE clause.");
        }
        r.appendRaw(" WHERE ");
        if (this.logicDelete) {
            r.appendRaw("(").appendRaw(this.whereCondition.toSql()).appendRaw(") AND ");
            r.params.addAll(this.whereCondition.getParameters());
            r.appendRaw(logicDeleteColumnRef()).appendRaw(" = ?");
            r.params.add(this.logicDeleteNotDeleteValue);
        } else {
            r.appendRaw(this.whereCondition.toSql());
            r.params.addAll(this.whereCondition.getParameters());
        }
        return r;
    }

    private RenderedSql renderDelete() {
        RenderedSql r = new RenderedSql();
        r.appendRaw("DELETE FROM " + this.table);
        if (this.tableAlias != null && !this.tableAlias.trim().isEmpty()) {
            r.appendRaw(" ").appendRaw(this.tableAlias);
        }
        if (this.whereCondition.isEmpty()) {
            throw new TinyJdbcException("The DELETE statement requires a WHERE clause.");
        }
        r.appendRaw(" WHERE ");
        if (this.logicDelete) {
            r.appendRaw("(").appendRaw(this.whereCondition.toSql()).appendRaw(") AND ");
            r.params.addAll(this.whereCondition.getParameters());
            r.appendRaw(logicDeleteColumnRef()).appendRaw(" = ?");
            r.params.add(this.logicDeleteNotDeleteValue);
        } else {
            r.appendRaw(this.whereCondition.toSql());
            r.params.addAll(this.whereCondition.getParameters());
        }
        return r;
    }

    // ------------------------ 私有方法 ------------------------

    private void validateOperation(Operation newOperation) {
        if (this.operation != null) {
            throw new TinyJdbcException("Cannot use " + this.operation + " and " + newOperation + " operations simultaneously.");
        }
        this.operation = newOperation;
    }

    // ------------------------ 内部结构 ------------------------

    /**
     * SELECT 字段：承载字段 SQL 及其携带的参数（函数表达式值参数）。
     */
    private static class SelectItem {
        final String sql;
        final List<Object> params;

        SelectItem(String sql, List<Object> params) {
            this.sql = sql;
            this.params = params;
        }
    }

    /**
     * 渲染产物：SQL 字符串 + 按 ? 顺序收集的参数。
     */
    private static class RenderedSql {
        final StringBuilder sb = new StringBuilder();
        final List<Object> params = new ArrayList<>();

        RenderedSql appendRaw(String sql) {
            sb.append(sql);
            return this;
        }

        RenderedSql append(String sql, List<Object> sqlParams) {
            sb.append(sql);
            if (sqlParams != null) {
                params.addAll(sqlParams);
            }
            return this;
        }

        String sql() {
            return sb.toString();
        }

        List<Object> parameters() {
            return params;
        }
    }
}
