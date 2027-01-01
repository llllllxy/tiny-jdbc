package org.tinycloud.jdbc.support;

import org.tinycloud.jdbc.criteria.query.LambdaQueryCriteria;
import org.tinycloud.jdbc.criteria.query.QueryCriteria;
import org.tinycloud.jdbc.criteria.update.LambdaUpdateCriteria;
import org.tinycloud.jdbc.criteria.update.UpdateCriteria;
import org.tinycloud.jdbc.exception.TinyJdbcException;
import org.tinycloud.jdbc.page.Page;
import org.tinycloud.jdbc.util.ArrayUtils;
import org.tinycloud.jdbc.util.DataAccessUtils;

import java.io.Serializable;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * <p>
 * 对象操作接口，传入要执行的实例，操纵数据库，执行增、删、改、查操作，
 * 前提是传入的实例中用@Table指定了数据库表，用@Column指定了表字段
 * 对象操作只支持对单表的增、删、改、查。多表查询和存储过程等请使用sql操作接口或JdbcTemplate原生接口
 * </p>
 *
 * @author liuxingyu01
 * @since 2023-07-28-16:49
 **/
public interface IObjectSupport<T, ID extends Serializable> {
    /**
     * 持久化插入给定的实例（默认忽略null值，仅插入非空字段）
     *
     * @param entity 实例
     * @return int 受影响的行数
     */
    int insert(T entity);

    /**
     * 持久化插入给定的实例
     *
     * @param entity      实例
     * @param ignoreNulls 是否忽略null值，true忽略，false不忽略
     * @return int 受影响的行数
     */
    int insert(T entity, boolean ignoreNulls);

    /**
     * 持久化更新给定的实例（默认忽略null值，仅更新非空字段），根据主键值更新
     *
     * @param entity 实例
     * @return int 受影响的行数
     */
    int updateById(T entity);

    /**
     * 持久化更新给定的实例，根据主键值更新
     *
     * @param entity      实例
     * @param ignoreNulls 是否忽略null值，true忽略，false不忽略
     * @return int 受影响的行数
     */
    int updateById(T entity, boolean ignoreNulls);

    /**
     * 持久化更新给定的实例（完全使用构造器）
     *
     * @param criteria 条件构造器
     * @return int 受影响的行数
     */
    int update(UpdateCriteria<T> criteria);

    /**
     * 持久化更新给定的实例（完全使用构造器）
     *
     * @param lambdaCriteria 条件构造器(lambda版)
     * @return int 受影响的行数
     */
    int update(LambdaUpdateCriteria<T> lambdaCriteria);

    /**
     * 按主键集合更新实体中的非空字段。
     * <p>
     * 生成单条 {@code UPDATE ... SET 非空列=? WHERE id IN (?,...) [AND deleted = notDeleteValue]}，
     * 返回总受影响行数。主键、逻辑删除列、删除时间列的实体值不参与 SET。
     * </p>
     *
     * @param ids    主键集合，支持任意 {@link Collection}（如 List / Set），不能为 null、空或含 null 元素
     * @param entity 提供待更新非空字段的实体，不能为 null
     * @return int 受影响行数
     */
    int updateByIds(Collection<? extends ID> ids, T entity);

    /**
     * 批量按主键更新实体（默认忽略 null 字段，使用运行时默认 {@code BatchMode}）。
     *
     * <p>返回数组长度与实体集合一致，每个元素为对应实体的真实受影响行数；无内部事务边界，见
     * {@link #updateBatch(Collection, boolean)}。</p>
     *
     * @param entities 待更新实体集合，不能为 null、空或含 null 元素，且每个实体主键不能为空
     * @return 逐实体受影响行数数组
     */
    default int[] updateBatch(Collection<T> entities) {
        return this.updateBatch(entities, true);
    }

    /**
     * 批量按主键更新实体，可指定是否忽略 null 字段。
     *
     * <p>返回数组长度与实体集合一致，每个元素为对应实体的真实受影响行数（0 表示该主键未命中，不抛异常）。
     * 该操作<b>不提供内部事务边界</b>：逐条/分批执行中途失败时，已执行的行不会自动回滚，
     * 需要原子性请由业务层加 {@code @Transactional}。</p>
     *
     * @param entities    待更新实体集合，不能为 null、空或含 null 元素，且每个实体主键不能为空
     * @param ignoreNulls 是否忽略 null 字段（true 只更新非空字段，false 包含 null 字段）
     * @return 逐实体受影响行数数组
     */
    int[] updateBatch(Collection<T> entities, boolean ignoreNulls);

    /**
     * 持久化删除给定的实例
     *
     * @param entity 实例
     * @return int 受影响的行数
     */
    int delete(T entity);

    /**
     * 持久化删除给定的实例
     *
     * @param criteria 条件构造器
     * @return int 受影响的行数
     */
    int delete(UpdateCriteria<T> criteria);

    /**
     * 持久化删除给定的实例
     *
     * @param criteria 条件构造器(lambda版)
     * @return int 受影响的行数
     */
    int delete(LambdaUpdateCriteria<T> criteria);

    /**
     * 根据ID进行删除
     *
     * @param id 主键id
     * @return T 对象
     */
    int deleteById(ID id);

    /**
     * 根据ID集合进行批量删除。
     * <p>
     * 采用 {@code Collection<? extends ID>} 而非 {@code Collection<ID>}：前者允许传入
     * 元素类型为主键类型子类型的集合（如主键声明为 {@code Serializable} 时传入 {@code Set<Long>}）。
     * </p>
     *
     * @param ids 主键id集合，任意 {@link Collection} 实现（如 {@code List}、{@code Set}），不能为 null 或空
     * @return int 删除数量
     */
    int deleteByIds(Collection<? extends ID> ids);

    /**
     * 按实体主键批量删除（内部提取各实体主键后等价于 {@link #deleteByIds(Collection)}）。
     * <p>
     * 逻辑删除实体转为单条 {@code UPDATE ... WHERE id IN (...) AND deleted = notDeleteValue}，
     * 物理删除实体执行单条 {@code DELETE ... WHERE id IN (...)}。只使用实体主键，不将其它字段作为条件；
     * 含 null 实体或 null 主键会直接抛异常。与 {@code batchInsert} 一样不提供内部事务边界。
     * </p>
     *
     * @param entities 实体集合，不能为 null、空或含 null 元素，且每个实体主键不能为空
     * @return int 受影响行数
     */
    int deleteBatch(Collection<T> entities);

    /**
     * 根据ID列表进行批量删除
     *
     * @param id 主键id列表
     * @return int 删除数量
     */
    @SuppressWarnings("unchecked")
    default int deleteByIds(ID... id) {
        if (ArrayUtils.isEmpty(id)) {
            throw new TinyJdbcException("deleteByIds ids cannot be null or empty");
        }
        return this.deleteByIds(Arrays.asList(id));
    }

    /**
     * 清空表
     * truncate table操作的返回值是0
     *
     */
    void truncate();

    /**
     * 批量持久化插入给定的实例集合。
     * <p>
     * 默认情况下会忽略实例中为 {@code null} 的属性，只插入非 {@code null} 的字段。
     * 生成的 SQL 会基于集合中实例的非 {@code null} 字段统一构建。
     * </p>
     *
     * <h3>注意事项：</h3>
     * <ol>
     *     <li>若希望包含 {@code null} 值字段，请调用 {@link #batchInsert(Collection, boolean)} 方法并传入 {@code false}。</li>
     *     <li>批量插入时，所有实例中非 {@code null} 的字段列必须一致，否则可能导致参数绑定错误或插入异常。</li>
     *     <li>返回数组的长度与传入集合长度相同。{@code JDBC_BATCH} 模式下每个元素是对应实例的真实受影响行数；
     *         {@code MULTI_VALUE} 模式下为单条多值 INSERT 的语句级影响行数（同一语句内各元素相同），
     *         需要逐行结果请改用 {@code JDBC_BATCH} 模式。</li>
     * </ol>
     *
     * @param collection 待插入的实例集合，不能为空或空集合
     * @return 一个数组，元素语义见「注意事项」中的模式说明
     * @throws TinyJdbcException 当集合为空或其他批量执行异常时抛出
     */
    default int[] batchInsert(Collection<T> collection) {
        return this.batchInsert(collection, true);
    }

    /**
     * 批量持久化插入给定的实例集合。
     * <p>
     * 可选择是否忽略实例中为 {@code null} 的字段，生成对应的 INSERT SQL 并执行批量插入操作。
     * 当 {@code ignoreNulls} 为 {@code true} 时，会忽略实例中为 {@code null} 的字段，仅插入非 {@code null} 的字段。
     * 当 {@code ignoreNulls} 为 {@code false} 时，会包含实例中所有字段构建INSERT SQL进行插入。
     * </p>
     *
     * <h3>注意事项：</h3>
     * <ol>
     *     <li>返回的数组长度与传入的实例集合长度相同。{@code JDBC_BATCH} 模式下每个元素是对应实例的真实受影响行数；
     *         {@code MULTI_VALUE} 模式下为单条多值 INSERT 的语句级影响行数（同一语句内各元素相同），
     *         需要逐行结果请改用 {@code JDBC_BATCH} 模式。</li>
     *     <li>当 {@code ignoreNulls} 为 {@code true} 时，会忽略实例中为 {@code null} 的字段。
     *         <ul>
     *             <li>此时批量插入会生成统一的 INSERT SQL，所有实例中非 {@code null} 的字段列必须一致，否则可能导致参数绑定错误或插入异常。</li>
     *         </ul>
     *     </li>
     *     <li>当 {@code ignoreNulls} 为 {@code false} 时，将包含 {@code null} 值字段进行插入。</li>
     * </ol>
     *
     * @param collection  待插入的实例集合，不能为空或空集合
     * @param ignoreNulls 是否忽略 {@code null} 字段，{@code true} 表示忽略，{@code false} 表示包含
     * @return 一个数组，元素语义见「注意事项」中的模式说明
     * @throws TinyJdbcException 当集合为空或批量执行异常时抛出
     */
    int[] batchInsert(Collection<T> collection, boolean ignoreNulls);

    /**
     * 查询给定的id，返回一个实例
     *
     * @param id 主键id
     * @return T 对象
     */
    T selectById(ID id);

    /**
     * 根据ID集合进行批量查询。
     * <p>
     * 采用 {@code Collection<? extends ID>} 而非 {@code Collection<ID>}：前者允许传入
     * 元素类型为主键类型子类型的集合（如主键声明为 {@code Serializable} 时传入 {@code Set<Long>}）。
     * </p>
     *
     * @param ids 主键id集合，任意 {@link Collection} 实现（如 {@code List}、{@code Set}），不能为 null 或空
     * @return List<T> 实例列表
     */
    List<T> selectByIds(Collection<? extends ID> ids);

    /**
     * 根据ID列表进行批量查询
     *
     * @param id 主键id列表
     * @return List<T> 实例列表
     */
    @SuppressWarnings("unchecked")
    default List<T> selectByIds(ID... id) {
        if (ArrayUtils.isEmpty(id)) {
            throw new TinyJdbcException("selectByIds ids cannot be null or empty");
        }
        return this.selectByIds(Arrays.asList(id));
    }

    /**
     * 查询给定的实例，返回实例列表
     *
     * @param entity 实例
     * @return List<T> 实例列表
     */
    List<T> select(T entity);

    /**
     * 查询给定的实例，返回实例列表
     *
     * @param criteria 条件构造器
     * @return List<T> 实例列表
     */
    List<T> select(QueryCriteria<T> criteria);


    /**
     * 查询给定的实例，返回全部实例列表
     *
     * @return List<T> 实例列表
     */
    default List<T> selectAll() {
        return this.select(new QueryCriteria<T>());
    }

    /**
     * 查询给定的实例，返回实例列表
     *
     * @param lambdaCriteria 条件构造器(lambda版)
     * @return List<T> 实例列表
     */
    List<T> select(LambdaQueryCriteria<T> lambdaCriteria);

    /**
     * 分页查询给定的实例，返回实例列表
     *
     * @param entity 实例
     * @param page   分页参数
     * @return List<T> 实例列表
     */
    Page<T> paginate(T entity, Page<T> page);

    /**
     * 分页查询给定的实例，返回实例列表
     *
     * @param criteria 条件构造器
     * @param page     分页参数
     * @return List<T> 实例列表
     */
    Page<T> paginate(QueryCriteria<T> criteria, Page<T> page);

    /**
     * 分页查询给定的实例，返回实例列表
     *
     * @param lambdaCriteria 条件构造器(lambda版)
     * @param page           分页参数
     * @return List<T> 实例列表
     */
    Page<T> paginate(LambdaQueryCriteria<T> lambdaCriteria, Page<T> page);

    /**
     * 查询给定的实例，返回一个实例
     *
     * @param entity 实例
     * @return T 实例
     */
    default T selectOne(T entity) {
        List<T> list = this.select(entity);
        return DataAccessUtils.singleResult(list);
    }

    /**
     * 查询给定的实例，返回一个实例
     *
     * @param criteria 条件构造器
     * @return T 实例
     */
    default T selectOne(QueryCriteria<T> criteria) {
        List<T> list = this.select(criteria);
        return DataAccessUtils.singleResult(list);
    }

    /**
     * 查询给定的实例，返回一个实例
     *
     * @param lambdaCriteria 条件构造器(lambda版)
     * @return T 实例
     */
    default T selectOne(LambdaQueryCriteria<T> lambdaCriteria) {
        List<T> list = this.select(lambdaCriteria);
        return DataAccessUtils.singleResult(list);
    }

    /**
     * 根据 criteria 条件，查询总记录数
     *
     * @param criteria 条件构造器
     * @return 总记录数
     */
    Long selectCount(QueryCriteria<T> criteria);

    /**
     * 根据 criteria 条件，查询总记录数
     *
     * @param lambdaCriteria 条件构造器(lambda版)
     * @return 总记录数
     */
    Long selectCount(LambdaQueryCriteria<T> lambdaCriteria);

    /**
     * 查询记录是否存在
     *
     * @param criteria 条件构造器
     * @return true存在，false不存在
     */
    default boolean exists(QueryCriteria<T> criteria) {
        Long count = this.selectCount(criteria);
        return null != count && count > 0L;
    }

    /**
     * 查询记录是否存在
     *
     * @param lambdaCriteria 条件构造器(lambda版)
     * @return true存在，false不存在
     */
    default boolean exists(LambdaQueryCriteria<T> lambdaCriteria) {
        Long count = this.selectCount(lambdaCriteria);
        return null != count && count > 0L;
    }
}
