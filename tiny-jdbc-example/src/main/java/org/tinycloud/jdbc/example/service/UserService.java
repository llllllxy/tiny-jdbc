package org.tinycloud.jdbc.example.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.tinycloud.jdbc.JdbcTemplateHelper;
import org.tinycloud.jdbc.config.TinyJdbcRuntime;
import org.tinycloud.jdbc.criteria.query.LambdaQueryCriteria;
import org.tinycloud.jdbc.criteria.query.QueryCriteria;
import org.tinycloud.jdbc.criteria.update.LambdaUpdateCriteria;
import org.tinycloud.jdbc.criteria.update.UpdateCriteria;
import org.tinycloud.jdbc.example.dao.CustomIdUserDao;
import org.tinycloud.jdbc.example.dao.NanoIdUserDao;
import org.tinycloud.jdbc.example.dao.ObjectIdUserDao;
import org.tinycloud.jdbc.example.dao.SnowflakeIdUserDao;
import org.tinycloud.jdbc.example.dao.UlidUserDao;
import org.tinycloud.jdbc.example.dao.UserDao;
import org.tinycloud.jdbc.example.dao.UuidIdUserDao;
import org.tinycloud.jdbc.example.entity.CustomIdUser;
import org.tinycloud.jdbc.example.entity.NanoIdUser;
import org.tinycloud.jdbc.example.entity.ObjectIdUser;
import org.tinycloud.jdbc.example.entity.SnowflakeIdUser;
import org.tinycloud.jdbc.example.entity.UlidUser;
import org.tinycloud.jdbc.example.entity.User;
import org.tinycloud.jdbc.example.entity.UuidIdUser;
import org.tinycloud.jdbc.id.ObjectId;
import org.tinycloud.jdbc.id.generator.NanoIdGenerator;
import org.tinycloud.jdbc.id.generator.UlidGenerator;
import org.tinycloud.jdbc.id.generator.UuidGenerator;
import org.tinycloud.jdbc.page.Page;
import org.tinycloud.jdbc.sql.FuncBuilder;
import org.tinycloud.jdbc.sql.SQL;
import org.tinycloud.jdbc.support.BatchMode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * tiny-jdbc 核心用法全集（示例）。
 * <p>
 * 事务由业务层控制，框架不创建事务边界；所有示例方法均可通过 {@link UserController} 直接访问。
 * </p>
 */
@Service
public class UserService {
    private final UserDao userDao;
    private final CustomIdUserDao customIdUserDao;
    private final SnowflakeIdUserDao snowflakeIdUserDao;
    private final UuidIdUserDao uuidIdUserDao;
    private final ObjectIdUserDao objectIdUserDao;
    private final NanoIdUserDao nanoIdUserDao;
    private final UlidUserDao ulidUserDao;
    private final JdbcTemplateHelper jdbcHelper;
    private final TinyJdbcRuntime tinyJdbcRuntime;

    public UserService(UserDao userDao, CustomIdUserDao customIdUserDao,
                       SnowflakeIdUserDao snowflakeIdUserDao, UuidIdUserDao uuidIdUserDao,
                       ObjectIdUserDao objectIdUserDao, NanoIdUserDao nanoIdUserDao,
                       UlidUserDao ulidUserDao,
                       JdbcTemplateHelper jdbcHelper, TinyJdbcRuntime tinyJdbcRuntime) {
        this.userDao = userDao;
        this.customIdUserDao = customIdUserDao;
        this.snowflakeIdUserDao = snowflakeIdUserDao;
        this.uuidIdUserDao = uuidIdUserDao;
        this.objectIdUserDao = objectIdUserDao;
        this.nanoIdUserDao = nanoIdUserDao;
        this.ulidUserDao = ulidUserDao;
        this.jdbcHelper = jdbcHelper;
        this.tinyJdbcRuntime = tinyJdbcRuntime;
    }

    // ---------------- 基础 CRUD ----------------

    /** 插入实体（默认忽略 null 字段），自增主键回写 + 自动填充。 */
    public int insert(User user) {
        return this.userDao.insert(user);
    }

    /** 显式指定是否忽略 null 字段：false 时把 null 也写进 SQL。 */
    public int insertWithIgnoreNulls(User user, boolean ignoreNulls) {
        return this.userDao.insert(user, ignoreNulls);
    }

    public int updateById(User user) {
        return this.userDao.updateById(user);
    }

    public int deleteById(Long id) {
        return this.userDao.deleteById(id);
    }

    public User getById(Long id) {
        return this.userDao.selectById(id);
    }

    /** 传 List（2.0.3 起也可传 Set）。 */
    public List<User> getByIds() {
        return this.userDao.selectByIds(Arrays.asList(1L, 2L, 3L));
    }

    /** 传 Set：Collection<? extends ID> 入参，调用方无需手工转 List。 */
    public List<User> getByIdsAsSet() {
        Set<Long> ids = new LinkedHashSet<Long>(Arrays.asList(1L, 2L, 3L));
        return this.userDao.selectByIds(ids);
    }

    /** 可变参数重载仍然可用。 */
    public List<User> getByIdsVarargs() {
        return this.userDao.selectByIds(1L, 2L, 3L);
    }

    /** deleteByIds 同样接受任意 Collection。 */
    public int deleteByIdsAsSet(Set<Long> ids) {
        return this.userDao.deleteByIds(ids);
    }

    /** 实体非空属性作为查询条件。 */
    public List<User> selectByEntity(User query) {
        return this.userDao.select(query);
    }

    /** 实体查询 + 单结果语义：查到 0 条返回 null，查到多条抛异常。 */
    public User selectOneByEntity(User query) {
        return this.userDao.selectOne(query);
    }

    /** 无条件查询全部。 */
    public List<User> selectAll() {
        return this.userDao.selectAll();
    }

    /** 全表记录数：用空条件构造器。 */
    public Long countAll() {
        return this.userDao.selectCount(new QueryCriteria<User>());
    }

    /** exists 语义：内部走 COUNT(*)。 */
    public boolean existsById(Long id) {
        return this.userDao.exists(new LambdaQueryCriteria<User>().eq(User::getId, id));
    }

    // ---------------- Criteria 复杂用法 ----------------

    /** 字符串版：多条件 + IN + BETWEEN + 排序。 */
    public List<User> criteriaComplex() {
        return this.userDao.select(new QueryCriteria<User>()
                .gte("age", 18)
                .in("dept_id", Arrays.asList(1L, 2L))
                .between("age", 20, 40)
                .like("user_name", "a")
                .orderByDesc("age"));
    }

    /** Lambda 版：嵌套 AND/OR + 空值判断。 */
    public List<User> lambdaCriteriaNested() {
        return this.userDao.select(new LambdaQueryCriteria<User>()
                .and(g -> g.eq(User::getStatus, 1).or().gte(User::getAge, 40))
                .isNotNull(User::getDeptId)
                .orderByDesc(User::getId));
    }

    /** whether 开关：false 的条件直接跳过，适合可选筛选参数。 */
    public List<User> criteriaWithOptionalConditions(boolean applyAgeFilter) {
        return this.userDao.select(new QueryCriteria<User>()
                .eq("status", 1)
                .gte(applyAgeFilter, "age", 30)
                .in(false, "dept_id", Arrays.asList(999L))
                .orderByDesc("id"));
    }

    /** 字符串版 GROUP BY + HAVING。 */
    public List<User> groupByDeptWithHaving() {
        return this.userDao.select(new QueryCriteria<User>()
                .select("dept_id")
                .groupBy("dept_id")
                .having("COUNT(*) >= ?", 1));
    }

    /** Lambda 版 GROUP BY + HAVING（字段用方法引用，避免字符串拼写错误）。 */
    public List<User> groupByDeptWithHavingLambda() {
        return this.userDao.select(new LambdaQueryCriteria<User>()
                .select(User::getDeptId)
                .groupBy(User::getDeptId)
                .having("COUNT(*) >= ?", 1));
    }

    /** 条件构造器更新（字符串版）：只影响 WHERE 命中的行。 */
    public int updateByCriteria() {
        return this.userDao.update(new UpdateCriteria<User>()
                .set("status", 0)
                .eq("dept_id", 1L));
    }

    /** 条件构造器更新（Lambda 版）：字段用方法引用。 */
    public int updateByLambdaCriteria() {
        return this.userDao.update(new LambdaUpdateCriteria<User>()
                .set(User::getStatus, 1)
                .eq(User::getDeptId, 2L));
    }

    /** 字段自增/自减：不用先查出来再 +1。 */
    public int incrementAgeByCriteria() {
        return this.userDao.update(new UpdateCriteria<User>()
                .setIncrement("age", 1)
                .eq("dept_id", 3L));
    }

    /**
     * 条件构造器删除（字符串版）。
     * <p>注意：delete 接收的是 UpdateCriteria（只取 WHERE 条件，SET 部分会被忽略），
     * 不要误以为能传 QueryCriteria。</p>
     */
    public int deleteByCriteria() {
        return this.userDao.delete(new UpdateCriteria<User>()
                .eq("dept_id", 999L));
    }

    /** 条件构造器删除（Lambda 版）。 */
    public int deleteByLambdaCriteria() {
        return this.userDao.delete(new LambdaUpdateCriteria<User>()
                .eq(User::getStatus, 0)
                .lt(User::getAge, 18));
    }

    /** count 与条件存在性判断。 */
    public Long countEnabled() {
        return this.userDao.selectCount(new LambdaQueryCriteria<User>().eq(User::getStatus, 1));
    }

    // ---------------- 分页 ----------------

    /** 按条件构造器分页。 */
    public Page<User> page(int pageNo, int pageSize) {
        Page<User> page = new Page<User>((long) pageNo, (long) pageSize);
        return this.userDao.paginate(new LambdaQueryCriteria<User>()
                .orderByDesc(User::getId), page);
    }

    /** 按实体属性分页。 */
    public Page<User> pageByEntity(int pageNo, int pageSize) {
        User query = new User();
        query.setStatus(1);
        return this.userDao.paginate(query, new Page<User>((long) pageNo, (long) pageSize));
    }

    /** 按原生 SQL 分页：SQL 里写 ORDER BY，方言负责追加 LIMIT。 */
    public Page<User> pageBySql(int pageNo, int pageSize) {
        return this.userDao.paginate(
                "SELECT * FROM sys_user WHERE status = ? ORDER BY id",
                new Page<User>((long) pageNo, (long) pageSize), 1);
    }

    // ---------------- SQL 构造器 ----------------

    /** 链式 SQL 查询（参数化）。 */
    public List<User> sqlBuilderSelect() {
        return this.userDao.select(SQL.table(User.class)
                .select(User::getId, User::getUserName, User::getAge)
                .where(c -> c.ge(User::getAge, 18).eq(User::getStatus, 1))
                .orderBy(User::getAge)
                .limit(20));
    }

    /** DISTINCT 投影：只查部门列。 */
    public List<User> sqlBuilderSelectDistinct() {
        return this.userDao.select(SQL.table(User.class)
                .selectDistinct(User::getDeptId)
                .orderBy(User::getDeptId));
    }

    /** SQL 构造器插入（传 SQL 给 JdbcTemplateHelper.execute）。 */
    public int sqlBuilderInsert(String name) {
        return this.jdbcHelper.insert(SQL.table(User.class)
                .insert(User::getUserName, User::getAge, User::getStatus, User::getDeptId)
                .values(name, 26, 1, 3L));
    }

    /** SQL 构造器更新。 */
    public int sqlBuilderUpdate() {
        return this.jdbcHelper.update(SQL.table(User.class)
                .update()
                .set("status", 1)
                .where(c -> c.eq(User::getDeptId, 2L)));
    }

    /** SQL 构造器删除：演示带条件的删除。 */
    public int sqlBuilderDelete(String name) {
        return this.jdbcHelper.delete(SQL.table(User.class)
                .delete()
                .where(c -> c.eq(User::getUserName, name)));
    }

    /** SQL 构造器分页。 */
    public Page<User> sqlBuilderPage(int pageNo, int pageSize) {
        return this.userDao.paginate(SQL.table(User.class)
                .select(User::getId, User::getUserName, User::getAge)
                .where(c -> c.eq(User::getStatus, 1))
                .orderBy(User::getId),
                new Page<User>((long) pageNo, (long) pageSize));
    }

    /** JOIN / GROUP BY 用原生 SQL + JdbcTemplateHelper 返回 Map，避免为示例造部门实体。 */
    public List<Map<String, Object>> joinGroupCount() {
        return this.jdbcHelper.selectMap(
                "SELECT u.dept_id, COUNT(*) AS cnt FROM sys_user u "
                        + "WHERE u.status = ? GROUP BY u.dept_id ORDER BY cnt DESC", 1);
    }

    /** 单值查询：count / sum 等聚合结果。 */
    public Long rawCount() {
        return this.jdbcHelper.selectForObject("SELECT COUNT(*) FROM sys_user", Long.class);
    }

    // ---------------- 批量 ----------------

    /** JDBC_BATCH：走 JdbcTemplate.batchUpdate，需原子性时由业务层加事务。 */
    @Transactional(rollbackFor = Exception.class)
    public int[] batchInsertJdbcBatch(List<User> users) {
        return this.userDao.batchInsert(users, true, BatchMode.JDBC_BATCH);
    }

    /** MULTI_VALUE：多值 INSERT，少量行时减少网络往返。 */
    @Transactional(rollbackFor = Exception.class)
    public int[] batchInsertMultiValue(List<User> users) {
        return this.userDao.batchInsert(users, true, BatchMode.MULTI_VALUE);
    }

    /** 不显式指定模式：使用 TinyJdbcRuntime 中配置的默认模式。 */
    @Transactional(rollbackFor = Exception.class)
    public int[] batchInsertDefaultMode(List<User> users) {
        return this.userDao.batchInsert(users, true);
    }

    // ---------------- 自定义 ID / 手工获取 ID ----------------

    public int insertWithCustomId(String name) {
        CustomIdUser u = new CustomIdUser();
        u.setUserName(name);
        return this.customIdUserDao.insert(u);
    }

    public List<CustomIdUser> listCustomIdUsers() {
        return this.customIdUserDao.select(new LambdaQueryCriteria<CustomIdUser>()
                .orderByDesc(CustomIdUser::getUserCode));
    }

    /** 雪花 ID：与框架内部共用 TinyJdbcRuntime 中的同一个 SnowflakeId 实例。 */
    public long nextSnowflakeId() {
        return this.tinyJdbcRuntime.getSnowflakeId().nextId();
    }

    /** 其他 ID 入口：ObjectId / UUID / NanoId / ULID。 */
    public Map<String, String> nextOtherIds() {
        Map<String, String> ids = new LinkedHashMap<String, String>();
        ids.put("objectId", ObjectId.nextId());
        ids.put("uuid32", (String) new UuidGenerator().nextId((Object) null));
        ids.put("uuid36", UUID.randomUUID().toString());
        ids.put("nanoId", (String) new NanoIdGenerator().nextId((Object) null));
        ids.put("ulid", (String) new UlidGenerator().nextId((Object) null));
        return ids;
    }

    /** 内置策略 ASSIGN_ID：雪花算法生成 Long 主键并回写实体。 */
    public Long insertSnowflakeUser(String name) {
        SnowflakeIdUser user = new SnowflakeIdUser();
        user.setUserName(name);
        this.snowflakeIdUserDao.insert(user);
        return user.getId();
    }

    /** 内置策略 UUID：生成 32 位无连字符字符串主键。 */
    public String insertUuidUser(String name) {
        UuidIdUser user = new UuidIdUser();
        user.setUserName(name);
        this.uuidIdUserDao.insert(user);
        return user.getId();
    }

    /** 内置策略 OBJECT_ID：生成 24 位十六进制字符串主键。 */
    public String insertObjectIdUser(String name) {
        ObjectIdUser user = new ObjectIdUser();
        user.setUserName(name);
        this.objectIdUserDao.insert(user);
        return user.getId();
    }

    /** 内置策略 NANO_ID：生成 21 位字符串主键。 */
    public String insertNanoIdUser(String name) {
        NanoIdUser user = new NanoIdUser();
        user.setUserName(name);
        this.nanoIdUserDao.insert(user);
        return user.getId();
    }

    /** 内置策略 ULID：生成 26 位可排序字符串主键。 */
    public String insertUlidUser(String name) {
        UlidUser user = new UlidUser();
        user.setUserName(name);
        this.ulidUserDao.insert(user);
        return user.getId();
    }

    // ---------------- Criteria 高级筛选 ----------------

    /** 字符串版高级筛选：notIn / notBetween / isNotNull / 嵌套 OR。 */
    public List<User> criteriaAdvanced() {
        return this.userDao.select(new QueryCriteria<User>()
                .notIn("dept_id", Arrays.asList(3L))
                .notBetween("age", 10, 20)
                .isNotNull("user_name")
                .or(g -> g.eq("status", 1).lt("age", 18))
                .orderBy("age"));
    }

    /** Lambda 版高级筛选：字段用方法引用，避免字符串拼写错误。 */
    public List<User> lambdaAdvanced() {
        return this.userDao.select(new LambdaQueryCriteria<User>()
                .notIn(User::getDeptId, Arrays.asList(3L))
                .and(g -> g.eq(User::getStatus, 1).or().gte(User::getAge, 40))
                .isNotNull(User::getUserName)
                .orderByDesc(User::getId));
    }

    /** 投影查询：只查 id / user_name，减少回表字段。 */
    public List<User> criteriaProjection() {
        return this.userDao.select(new QueryCriteria<User>()
                .select("id", "user_name")
                .orderByDesc("id"));
    }

    // ---------------- SQL 构造器高级用法 ----------------

    /** SQL 构造器 LEFT JOIN：按部门名一起查用户。 */
    public List<User> sqlBuilderJoin() {
        // 主表加别名，JOIN 后 id / dept_id 都要限定，避免列名歧义
        return this.userDao.select(SQL.table(User.class, "u")
                .select("u.id", "u.user_name", "u.dept_id")
                .leftJoin("sys_dept", "d")
                .on("u.dept_id", "d.id")
                .where(c -> c.eq("u.status", 1))
                .orderBy("u.id"));
    }

    /** SQL 构造器 UNION：合并两个条件查询。 */
    public List<User> sqlBuilderUnion() {
        SQL<User> young = SQL.table(User.class)
                .select(User::getId, User::getUserName)
                .where(c -> c.lt(User::getAge, 25));
        SQL<User> old = SQL.table(User.class)
                .select(User::getId, User::getUserName)
                .where(c -> c.gt(User::getAge, 40));
        return this.userDao.select(young.union(old));
    }

    /** SQL 构造器 EXISTS 子查询。 */
    public List<User> sqlBuilderExists() {
        return this.userDao.select(SQL.table(User.class)
                .select(User::getId, User::getUserName)
                .where(c -> c.exists(SQL.table("sys_dept")
                        .select("id")
                        .where(c2 -> c2.eq("id", 1L)))));
    }

    /** SQL 构造器聚合：FuncBuilder.count() + selectOneObject。 */
    public Long sqlBuilderCount() {
        return this.userDao.selectOneObject(SQL.table(User.class)
                .select(FuncBuilder.count())
                .where(c -> c.eq(User::getStatus, 1)), Long.class);
    }

    // ---------------- 原生 SQL 辅助 ----------------

    /** 原生 SQL + 指定结果类型。 */
    public List<User> selectBySqlWithClass() {
        return this.userDao.select(
                "SELECT id, user_name FROM sys_user WHERE status = ? ORDER BY id",
                User.class, 1);
    }

    /** 原生 SQL 返回 Map 列表。 */
    public List<Map<String, Object>> selectMapRaw() {
        return this.userDao.selectMap(
                "SELECT status, COUNT(*) AS cnt FROM sys_user GROUP BY status ORDER BY status");
    }

    /** 原生 SQL 返回单列列表。 */
    public List<String> selectSingleColumnRaw() {
        return this.userDao.selectSingleColumn(
                "SELECT user_name FROM sys_user WHERE status = ? ORDER BY id", String.class, 1);
    }

    /** 原生 SQL 返回单个对象（count / sum 等）。 */
    public Long selectOneObjectRaw() {
        return this.userDao.selectOneObject("SELECT COUNT(*) FROM sys_user", Long.class);
    }

    /** 原生 SQL 分页返回 Map。 */
    public Page<Map<String, Object>> paginateMapRaw(int pageNo, int pageSize) {
        return this.userDao.paginateMap(
                "SELECT id, user_name FROM sys_user WHERE status = ? ORDER BY id",
                new Page<Map<String, Object>>((long) pageNo, (long) pageSize), 1);
    }

    /** 原生 SQL 更新：演示 update(sql, params)。 */
    public int updateRaw(Long id, Integer status) {
        return this.userDao.update("UPDATE sys_user SET status = ? WHERE id = ?", status, id);
    }

    // ---------------- 事务示例 ----------------

    /** 两次写操作共用事务，异常时整批回滚。 */
    @Transactional(rollbackFor = Exception.class)
    public void createWithAudit(User user) {
        this.userDao.insert(user);
        user.setUserName(user.getUserName() + "-confirmed");
        this.userDao.updateById(user);
    }

    /** 回滚示例：插入后抛异常，事务回滚，调用方 catch 后查不到该记录。 */
    @Transactional(rollbackFor = Exception.class)
    public void createWithAuditRollback(User user) {
        this.userDao.insert(user);
        throw new IllegalStateException("demo rollback");
    }

    public List<User> buildSampleUsers(int count) {
        List<User> users = new ArrayList<User>();
        for (int i = 0; i < count; i++) {
            User u = new User();
            u.setUserName("batch-user-" + i);
            u.setAge(20 + i % 30);
            u.setDeptId((long) (i % 3 + 1));
            users.add(u);
        }
        return users;
    }
}
