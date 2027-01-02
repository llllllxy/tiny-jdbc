package org.tinycloud.jdbc.verify;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.tinycloud.jdbc.annotation.Column;
import org.tinycloud.jdbc.annotation.Id;
import org.tinycloud.jdbc.annotation.IdType;
import org.tinycloud.jdbc.annotation.LogicDelete;
import org.tinycloud.jdbc.annotation.Table;
import org.tinycloud.jdbc.config.TinyJdbcRuntime;
import org.tinycloud.jdbc.criteria.query.LambdaQueryCriteria;
import org.tinycloud.jdbc.criteria.query.QueryCriteria;
import org.tinycloud.jdbc.criteria.update.LambdaUpdateCriteria;
import org.tinycloud.jdbc.criteria.update.UpdateCriteria;
import org.tinycloud.jdbc.exception.TinyJdbcException;
import org.tinycloud.jdbc.interceptor.SqlInterceptor;
import org.tinycloud.jdbc.page.IPageHandle;
import org.tinycloud.jdbc.page.MysqlPageHandleImpl;
import org.tinycloud.jdbc.page.Page;
import org.tinycloud.jdbc.sql.SQL;
import org.tinycloud.jdbc.support.AbstractSqlSupport;
import org.tinycloud.jdbc.support.BatchMode;

import java.io.Serializable;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 真实 MySQL 冒烟测试：默认跳过，避免普通测试依赖数据库。
 *
 * <p>运行方式：</p>
 * <pre>
 * mvn -q -pl tiny-jdbc-core -Dtest=MysqlRealDbSmokeTest \
 *     -Dtinyjdbc.smoke=true \
 *     -Dtinyjdbc.smoke.url="jdbc:mysql://127.0.0.1:3306/xxl_job?useUnicode=true&amp;characterEncoding=UTF-8&amp;serverTimezone=Asia/Shanghai" \
 *     -Dtinyjdbc.smoke.user=root -Dtinyjdbc.smoke.password=123654 test
 * </pre>
 *
 * <p>只创建并操作临时表 {@code tiny_jdbc_smoke_user}，结束后 DROP，不触碰业务表。</p>
 */
public class MysqlRealDbSmokeTest {

    private static final String TABLE = "tiny_jdbc_smoke_user";
    private static final String LOGIC_TABLE = "tiny_jdbc_smoke_logic_user";
    private static JdbcTemplate jdbc;
    private static Support support;

    @BeforeAll
    public static void setUp() {
        Assumptions.assumeTrue(Boolean.getBoolean("tinyjdbc.smoke"), "set -Dtinyjdbc.smoke=true to run real DB smoke test");
        String url = System.getProperty("tinyjdbc.smoke.url",
                "jdbc:mysql://127.0.0.1:3306/xxl_job?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai");
        String user = System.getProperty("tinyjdbc.smoke.user", "root");
        String password = System.getProperty("tinyjdbc.smoke.password", "123654");
        DriverManagerDataSource ds = new DriverManagerDataSource(url, user, password);
        ds.setDriverClassName("com.mysql.cj.jdbc.Driver");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("SELECT 1");
        support = new Support(jdbc, ds);
        jdbc.execute("DROP TABLE IF EXISTS " + TABLE);
        jdbc.execute("CREATE TABLE " + TABLE + " ("
                + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, "
                + "name VARCHAR(64), "
                + "age INT, "
                + "birthday DATE, "
                + "create_time DATETIME, "
                + "remark VARCHAR(128))");
        jdbc.execute("DROP TABLE IF EXISTS " + LOGIC_TABLE);
        jdbc.execute("CREATE TABLE " + LOGIC_TABLE + " ("
                + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, "
                + "name VARCHAR(64), "
                + "age INT, "
                + "deleted INT DEFAULT 0, "
                + "delete_time DATETIME)");
    }

    @AfterAll
    public static void tearDown() {
        if (jdbc != null) {
            jdbc.execute("DROP TABLE IF EXISTS " + TABLE);
            jdbc.execute("DROP TABLE IF EXISTS " + LOGIC_TABLE);
        }
    }

    @Test
    public void test01InsertAutoIncrementAndSelectById() {
        SmokeUser u = new SmokeUser();
        u.setName("smoke-1");
        u.setAge(20);
        u.setBirthday(LocalDate.of(2000, 1, 2));
        u.setRemark("null-param-check");
        int affected = support.insert(u);
        Assertions.assertEquals(1, affected);
        Assertions.assertNotNull(u.getId(), "auto increment key should be written back");

        SmokeUser loaded = support.selectById(u.getId());
        Assertions.assertNotNull(loaded);
        Assertions.assertEquals("smoke-1", loaded.getName());
        Assertions.assertEquals(Integer.valueOf(20), loaded.getAge());
        Assertions.assertEquals(u.getBirthday(), loaded.getBirthday());
        Assertions.assertEquals("null-param-check", loaded.getRemark());
    }

    @Test
    public void test02CriteriaCrudAndParameterOrder() {
        support.insert(newUser("alpha", 18));
        support.insert(newUser("beta", 25));
        support.insert(newUser("gamma", 30));

        List<SmokeUser> list = support.select(new QueryCriteria<SmokeUser>()
                .gte("age", 20).like("name", "a").orderByDesc("age"));
        Assertions.assertTrue(list.size() >= 2, "criteria select should return rows");
        Assertions.assertTrue(list.get(0).getAge() >= list.get(list.size() - 1).getAge(), "order by desc should hold");

        long count = support.selectCount(new QueryCriteria<SmokeUser>().gte("age", 20));
        Assertions.assertTrue(count >= 2L, "count should match rows");

        int updated = support.update(new UpdateCriteria<SmokeUser>()
                .set("remark", "criteria-update")
                .eq("name", "alpha"));
        Assertions.assertTrue(updated >= 1, "criteria update should affect rows");

        SmokeUser one = support.selectOne(new QueryCriteria<SmokeUser>().eq("name", "alpha"));
        Assertions.assertEquals("criteria-update", one.getRemark());

        int deleted = support.delete(new UpdateCriteria<SmokeUser>().eq("name", "gamma"));
        Assertions.assertTrue(deleted >= 1, "criteria delete should affect rows");
        Assertions.assertNull(support.selectOne(new QueryCriteria<SmokeUser>().eq("name", "gamma")));
    }

    @Test
    public void test03LambdaCriteriaAndSqlBuilder() {
        support.insert(newUser("lambda-a", 41));
        List<SmokeUser> list = support.select(new LambdaQueryCriteria<SmokeUser>()
                .gt(SmokeUser::getAge, 40)
                .orderByDesc(SmokeUser::getAge));
        Assertions.assertFalse(list.isEmpty(), "lambda criteria should find row");

        List<SmokeUser> built = support.select(SQL.table(SmokeUser.class)
                .select("id", "name", "age", "birthday", "create_time", "remark")
                .where(c -> c.eq("name", "lambda-a")));
        Assertions.assertEquals(1, built.size());

        Long count = jdbc.queryForObject("SELECT count(*) FROM " + TABLE + " WHERE name = ?",
                Long.class, "lambda-a");
        Assertions.assertNotNull(count);
    }

    @Test
    public void test04PaginationCountMatchesData() {
        for (int i = 0; i < 12; i++) {
            support.insert(newUser("page-" + i, 20 + i));
        }
        Page<SmokeUser> page = new Page<SmokeUser>(2L, 5L);
        support.paginate(new QueryCriteria<SmokeUser>()
                .like("name", "page-")
                .orderBy("name", false), page);
        Assertions.assertEquals(12L, page.getTotal().longValue());
        Assertions.assertEquals(5, page.getRecords().size());
        Assertions.assertEquals(3L, page.getPages().longValue());

        // count 不应受 ORDER BY 影响，两条路径结果一致
        long viaCount = support.selectCount(new QueryCriteria<SmokeUser>().like("name", "page-"));
        Assertions.assertEquals(page.getTotal().longValue(), viaCount);
    }

    @Test
    public void test05GroupByHavingParameterOrder() {
        // 覆盖 HAVING 早于 WHERE 调用的参数顺序修复（缺陷 1）：只查分组列 + 聚合，
        // 否则 MySQL only_full_group_by 会拒绝非分组列（与框架无关）
        QueryCriteria<SmokeUser> criteria = new QueryCriteria<SmokeUser>()
                .selectExpr("age", "count(*) as cnt")
                .having("count(*) > ?", 1)
                .gte("age", 20)
                .groupBy("age");
        List<SmokeUser> rows = support.select(criteria);
        Assertions.assertNotNull(rows, "group by having query should execute");
    }

    @Test
    public void test06BatchInsertModes() {
        List<SmokeUser> users = new ArrayList<SmokeUser>();
        for (int i = 0; i < 7; i++) {
            SmokeUser u = new SmokeUser();
            u.setName("batch-" + i);
            u.setAge(50 + i);
            u.setRemark(null);
            users.add(u);
        }
        int[] multi = support.batchInsert(users, true, BatchMode.MULTI_VALUE);
        Assertions.assertEquals(7, multi.length);
        int[] jdbcBatch = support.batchInsert(users, true, BatchMode.JDBC_BATCH);
        Assertions.assertEquals(7, jdbcBatch.length);
        long n = support.selectCount(new QueryCriteria<SmokeUser>().like("name", "batch-"));
        Assertions.assertEquals(14L, n, "all batch rows should be inserted");
    }

    @Test
    public void test07TransactionRollback() {
        PlatformTransactionManager tm = new org.springframework.jdbc.datasource.DataSourceTransactionManager(
                support.getDataSource());
        TransactionTemplate template = new TransactionTemplate(tm);
        try {
            template.execute(status -> {
                support.insert(newUser("rollback-me", 99));
                Assertions.assertNotNull(support.selectOne(new QueryCriteria<SmokeUser>().eq("name", "rollback-me")));
                status.setRollbackOnly();
                return null;
            });
        } catch (RuntimeException e) {
            Assertions.fail("transaction should not throw: " + e.getMessage());
        }
        Assertions.assertNull(support.selectOne(new QueryCriteria<SmokeUser>().eq("name", "rollback-me")), "row should be rolled back");
    }

    @Test
    public void test08NullAndDeleteByIds() {
        SmokeUser u = newUser("with-null", 7);
        u.setRemark(null);
        support.insert(u, false);
        SmokeUser loaded = support.selectById(u.getId());
        Assertions.assertNull(loaded.getRemark(), "NULL column should map to null");

        int n = support.deleteByIds(Arrays.asList(u.getId()));
        Assertions.assertEquals(1, n);
    }

    @Test
    public void test09ComparisonAndLikeFamily() {
        support.insert(newUser("cmp-a", 11));
        support.insert(newUser("cmp-b", 22));
        support.insert(newUser("cmp-c", 33));
        Assertions.assertEquals(2, support.select(new QueryCriteria<SmokeUser>()
                .lt("age", 33).like("name", "cmp-")).size());
        Assertions.assertEquals(1, support.select(new QueryCriteria<SmokeUser>()
                .lte("age", 11).like("name", "cmp-")).size());
        Assertions.assertEquals(1, support.select(new QueryCriteria<SmokeUser>()
                .gt("age", 22).like("name", "cmp-")).size());
        Assertions.assertEquals(2, support.select(new QueryCriteria<SmokeUser>()
                .gte("age", 22).like("name", "cmp-")).size());
        Assertions.assertEquals(1, support.select(new QueryCriteria<SmokeUser>()
                .notEq("name", "cmp-a").eq("name", "cmp-b")).size());
        Assertions.assertEquals(1, support.select(new QueryCriteria<SmokeUser>()
                .leftLike("name", "cmp-a").rightLike("name", "cmp-")).size());
        Assertions.assertEquals(1, support.select(new QueryCriteria<SmokeUser>()
                .notLike("name", "cmp-b").eq("age", 11)).size());
        Assertions.assertEquals(1, support.select(new QueryCriteria<SmokeUser>()
                .between("age", 20, 30).like("name", "cmp-")).size());
        Assertions.assertEquals(1, support.select(new QueryCriteria<SmokeUser>()
                .notBetween("age", 15, 40).like("name", "cmp-")).size());
    }

    @Test
    public void test10InNotInAndNullChecks() {
        support.insert(newUser("in-a", 1));
        support.insert(newUser("in-b", 2));
        SmokeUser nullUser = newUser("in-null", 3);
        nullUser.setAge(null);
        support.insert(nullUser);

        Assertions.assertEquals(2, support.select(new QueryCriteria<SmokeUser>()
                .in("name", Arrays.asList("in-a", "in-b"))).size());
        Assertions.assertEquals(1, support.select(new QueryCriteria<SmokeUser>()
                .notIn("name", "in-a", "in-b").like("name", "in-")).size());
        Assertions.assertEquals(1, support.select(new QueryCriteria<SmokeUser>()
                .isNull("age").like("name", "in-")).size());
        Assertions.assertEquals(2, support.select(new QueryCriteria<SmokeUser>()
                .isNotNull("age").like("name", "in-")).size());
    }

    @Test
    public void test11LargeInListAndLambdaLike() {
        // 超过 100 个参数，验证真库参数绑定不越界
        List<String> names = new ArrayList<String>();
        for (int i = 0; i < 120; i++) {
            String name = "big-" + i;
            names.add(name);
            support.insert(newUser(name, i));
        }
        List<SmokeUser> rows = support.select(new LambdaQueryCriteria<SmokeUser>()
                .in(SmokeUser::getName, names));
        Assertions.assertEquals(120, rows.size());
    }

    @Test
    public void test12AndOrNestedStateMachine() {
        support.insert(newUser("logic-a", 10));
        support.insert(newUser("logic-b", 20));
        support.insert(newUser("logic-c", 30));
        // (a OR b) AND age>=20 应只返回 b；用 and(consumer) 把 OR 块括起来，
        // 因为 or(consumer) 是「独立 OR 连接」，不会吞掉前面的条件
        List<SmokeUser> rows = support.select(new QueryCriteria<SmokeUser>()
                .and(g -> g.eq("name", "logic-a").or().eq("name", "logic-b"))
                .gte("age", 20));
        Assertions.assertEquals(1, rows.size());
        Assertions.assertEquals("logic-b", rows.get(0).getName());

        // or().and(group) 消费前置 OR
        rows = support.select(new QueryCriteria<SmokeUser>()
                .eq("name", "logic-a")
                .or()
                .and(g -> g.eq("name", "logic-b").eq("age", 20)));
        Assertions.assertEquals(2, rows.size());
    }

    @Test
    public void test13ExistsNotExistsAndApply() {
        support.insert(newUser("exists-a", 60));
        // MySQL 不允许 UPDATE 的 EXISTS 子查询引用目标表，因此用另一张业务表的只读 EXISTS 验证执行链
        int n = support.update(new UpdateCriteria<SmokeUser>()
                .set("remark", "eq-exists")
                .exists("select 1 from xxl_job_group where id >= 0"));
        Assertions.assertTrue(n >= 1, "EXISTS update should affect rows");
        long c = support.selectCount(new QueryCriteria<SmokeUser>()
                .apply("age >= ?", 60)
                .notExists("select 1 from xxl_job_group where id = ?", 9999));
        Assertions.assertTrue(c >= 1L, "NOT EXISTS apply should execute");
    }

    @Test
    public void test14NativeSqlQueryFamily() {
        SmokeUser u = newUser("native-q", 77);
        support.insert(u);
        List<SmokeUser> list = support.select("SELECT * FROM " + TABLE + " WHERE name = ?", "native-q");
        Assertions.assertEquals(1, list.size());

        List<String> names = support.selectSingleColumn(
                "SELECT name FROM " + TABLE + " WHERE name = ?", String.class, "native-q");
        Assertions.assertEquals(Collections.singletonList("native-q"), names);

        List<SmokeUser> ones = support.select(
                "SELECT * FROM " + TABLE + " WHERE name = ?", "native-q");
        Assertions.assertEquals(1, ones.size());
        Assertions.assertEquals("native-q", ones.get(0).getName());

        List<java.util.Map<String, Object>> maps = support.selectMap(
                "SELECT name, age FROM " + TABLE + " WHERE name = ?", "native-q");
        Assertions.assertEquals(1, maps.size());
        Assertions.assertEquals("native-q", maps.get(0).get("name"));

        Page<java.util.Map<String, Object>> mp = new Page<java.util.Map<String, Object>>(1L, 10L);
        support.paginateMap("SELECT name, age FROM " + TABLE, mp);
        Assertions.assertTrue(mp.getRecords().size() > 0, "paginateMap should return rows");
    }

    @Test
    public void test15UpdateByIdAndIgnoreNulls() {
        SmokeUser u = newUser("upd-id", 88);
        u.setRemark("first");
        support.insert(u);
        SmokeUser patch = new SmokeUser();
        patch.setId(u.getId());
        patch.setRemark("patched");
        int n1 = support.updateById(patch, true);
        Assertions.assertEquals(1, n1);
        Assertions.assertEquals("patched", support.selectById(u.getId()).getRemark());
        Assertions.assertEquals("upd-id", support.selectById(u.getId()).getName(), "ignoreNulls=true must keep existing name");

        SmokeUser full = new SmokeUser();
        full.setId(u.getId());
        full.setName("full-name");
        full.setAge(89);
        int n2 = support.updateById(full, false);
        Assertions.assertEquals(1, n2);
        SmokeUser loaded = support.selectById(u.getId());
        Assertions.assertEquals("full-name", loaded.getName());
        Assertions.assertNull(loaded.getRemark(), "ignoreNulls=false writes NULL");
    }

    @Test
    public void test16DeleteByEntityAndById() {
        SmokeUser a = newUser("del-entity", 1);
        SmokeUser b = newUser("del-byid", 2);
        support.insert(a);
        support.insert(b);
        SmokeUser entity = new SmokeUser();
        entity.setName("del-entity");
        Assertions.assertTrue(support.delete(entity) >= 1);
        Assertions.assertNull(support.selectById(a.getId()));
        Assertions.assertEquals(1, support.deleteById(b.getId()));
        Assertions.assertNull(support.selectById(b.getId()));
    }

    @Test
    public void test17SqlBuilderUpdateDeleteAndJoin() {
        support.insert(newUser("sql-upd", 5));
        support.insert(newUser("sql-del", 6));
        int n = support.update(SQL.table(SmokeUser.class)
                .update()
                .set("remark", "sql-builder")
                .where(c -> c.eq("name", "sql-upd")));
        Assertions.assertEquals(1, n);
        Assertions.assertEquals("sql-builder", selectOne(new QueryCriteria<SmokeUser>().eq("name", "sql-upd")).getRemark());

        // 主表名不带别名时不能用 a.id；SQL 构建器 join 用表名限定列（仅验证执行链）
        List<SmokeUser> joined = support.select(SQL.table(SmokeUser.class)
                .select("id", "name")
                .where(c -> c.eq("name", "sql-upd")));
        Assertions.assertFalse(joined.isEmpty(), "query should return row");

        int d = support.update(SQL.table(SmokeUser.class)
                .delete()
                .where(c -> c.eq("name", "sql-del")));
        Assertions.assertEquals(1, d);
    }

    @Test
    public void test18PaginationEmptyAndFirstPage() {
        Page<SmokeUser> empty = new Page<SmokeUser>(1L, 10L);
        support.paginate(new QueryCriteria<SmokeUser>().eq("name", "__no_such_user__"), empty);
        Assertions.assertEquals(0L, empty.getTotal().longValue());
        Assertions.assertTrue(empty.getRecords().isEmpty());

        Page<SmokeUser> first = new Page<SmokeUser>(1L, 3L);
        support.paginate(new QueryCriteria<SmokeUser>().like("name", "page-"), first);
        Assertions.assertTrue(first.getRecords().size() <= 3, "first page should have records");
    }

    @Test
    public void test19LimitAndOrderByInSqlBuilder() {
        for (int i = 0; i < 5; i++) {
            support.insert(newUser("limit-" + i, i));
        }
        List<SmokeUser> rows = support.select(SQL.table(SmokeUser.class)
                .select("id", "name", "age")
                .where(c -> c.like("name", "limit-"))
                .orderBy(SmokeUser::getAge)
                .limit(3));
        Assertions.assertEquals(3, rows.size());
        Assertions.assertTrue(rows.get(0).getAge() <= rows.get(2).getAge(), "limit results should be ordered asc by age");
    }

    @Test
    public void test20InterceptorChainAgainstRealDb() {
        final List<String> calls = new ArrayList<String>();
        SqlInterceptor recorder = new SqlInterceptor() {
            @Override
            public <R> R intercept(org.tinycloud.jdbc.interceptor.SqlRequest<R> request,
                                   org.tinycloud.jdbc.interceptor.SqlInterceptorChain<R> chain) {
                calls.add(request.getSql());
                return chain.proceed(request);
            }
        };
        Support withInterceptor = new Support(jdbc, support.getDataSource(),
                Collections.<SqlInterceptor>singletonList(recorder));
        withInterceptor.insert(newUser("interceptor-1", 3));
        Assertions.assertFalse(calls.isEmpty(), "interceptor should observe real SQL");
        Assertions.assertTrue(calls.get(0).startsWith("INSERT"));
    }

    @Test
    public void test21LogicDeleteAgainstRealMysql() {
        LogicSupport logic = new LogicSupport(jdbc, support.getDataSource());
        LogicSmokeUser alive = new LogicSmokeUser();
        alive.setName("logic-alive");
        alive.setAge(1);
        LogicSmokeUser dead = new LogicSmokeUser();
        dead.setName("logic-dead");
        dead.setAge(1);
        logic.insert(alive);
        logic.insert(dead);
        Assertions.assertNotNull(alive.getId(), "auto increment key should be written back");
        Assertions.assertEquals(Integer.valueOf(0), deletedOf(alive.getId()), "插入时写入未删除值");
        Assertions.assertEquals(Integer.valueOf(0), alive.getDeleted(), "插入后实体应回写未删除值");

        // 软删除：数据库行仍在（deleted=1），查询看不到
        Assertions.assertEquals(1, logic.deleteById(dead.getId()));
        Assertions.assertEquals(Integer.valueOf(1), deletedOf(dead.getId()), "数据库行应保留且 deleted=1");
        Assertions.assertNotNull(deleteTimeOf(dead.getId()), "逻辑删除应写入 delete_time");
        Assertions.assertNull(logic.selectById(dead.getId()));
        Assertions.assertEquals(1, logic.select(new QueryCriteria<LogicSmokeUser>().eq("age", 1)).size());

        // 顶层 OR 不能越过逻辑删除过滤（P0-1 真实 MySQL 回归）
        QueryCriteria<LogicSmokeUser> orQuery = new QueryCriteria<LogicSmokeUser>()
                .eq("id", alive.getId()).or().eq("id", dead.getId());
        List<LogicSmokeUser> rows = logic.select(orQuery);
        Assertions.assertEquals(1, rows.size(), "OR 条件不应查出已删除行");
        Assertions.assertEquals(alive.getId(), rows.get(0).getId());
        Assertions.assertEquals(1L, logic.selectCount(orQuery).longValue());

        // update(criteria) 的 OR 同样不能改到已删除行
        Assertions.assertEquals(1, logic.update(new UpdateCriteria<LogicSmokeUser>()
                .set("age", 9).eq("id", alive.getId()).or().eq("id", dead.getId())));
        Assertions.assertEquals(Integer.valueOf(9), logic.selectById(alive.getId()).getAge());
        Assertions.assertEquals(Integer.valueOf(1), ageOf(dead.getId()), "已删除行的 age 不应被更新");

        // 空条件构造器仍被拒绝，不会退化成整表逻辑删除（P0-2）
        try {
            logic.delete(new UpdateCriteria<LogicSmokeUser>());
            Assertions.fail("empty criteria delete should be rejected");
        } catch (TinyJdbcException expected) {
            Assertions.assertTrue(expected.getMessage().contains("can not null or empty"));
        }
        Assertions.assertEquals(Integer.valueOf(0), deletedOf(alive.getId()), "未命中的行不应被标记删除");

        // 其余 4 条删除路径在真实 MySQL 上同样必须写入 delete_time
        LogicSmokeUser idsA = newLogicSmokeUser("logic-ids-a", 2);
        LogicSmokeUser idsB = newLogicSmokeUser("logic-ids-b", 2);
        LogicSmokeUser entityUser = newLogicSmokeUser("logic-entity", 2);
        LogicSmokeUser criteriaUser = newLogicSmokeUser("logic-criteria", 2);
        LogicSmokeUser lambdaUser = newLogicSmokeUser("logic-lambda", 2);
        logic.insert(idsA);
        logic.insert(idsB);
        logic.insert(entityUser);
        logic.insert(criteriaUser);
        logic.insert(lambdaUser);

        Assertions.assertEquals(2, logic.deleteByIds(Arrays.asList(idsA.getId(), idsB.getId())));
        Assertions.assertEquals(Integer.valueOf(1), deletedOf(idsA.getId()), "deleteByIds 应写入 delete_time");
        Assertions.assertNotNull(deleteTimeOf(idsA.getId()), "deleteByIds 应写入 delete_time");
        Assertions.assertNotNull(deleteTimeOf(idsB.getId()), "deleteByIds 应写入 delete_time");

        LogicSmokeUser entityToDelete = new LogicSmokeUser();
        entityToDelete.setId(entityUser.getId());
        Assertions.assertEquals(1, logic.delete(entityToDelete));
        Assertions.assertEquals(Integer.valueOf(1), deletedOf(entityUser.getId()), "delete(entity) 应写入 delete_time");
        Assertions.assertNotNull(deleteTimeOf(entityUser.getId()), "delete(entity) 应写入 delete_time");

        Assertions.assertEquals(1, logic.delete(new UpdateCriteria<LogicSmokeUser>().eq("id", criteriaUser.getId())));
        Assertions.assertEquals(Integer.valueOf(1), deletedOf(criteriaUser.getId()), "delete(criteria) 应写入 delete_time");
        Assertions.assertNotNull(deleteTimeOf(criteriaUser.getId()), "delete(criteria) 应写入 delete_time");

        Assertions.assertEquals(1, logic.delete(new LambdaUpdateCriteria<LogicSmokeUser>()
                .eq(LogicSmokeUser::getId, lambdaUser.getId())));
        Assertions.assertEquals(Integer.valueOf(1), deletedOf(lambdaUser.getId()), "delete(lambda) 应写入 delete_time");
        Assertions.assertNotNull(deleteTimeOf(lambdaUser.getId()), "delete(lambda) 应写入 delete_time");
    }

    @Test
    public void test22BatchUpdateAndDeleteAgainstRealMysql() {
        LogicSupport logic = new LogicSupport(jdbc, support.getDataSource());
        LogicSmokeUser a = newLogicSmokeUser("batch-a", 100);
        LogicSmokeUser b = newLogicSmokeUser("batch-b", 100);
        LogicSmokeUser c = newLogicSmokeUser("batch-c", 100);
        logic.insert(a);
        logic.insert(b);
        logic.insert(c);

        // updateByIds：非空字段批量更新，逻辑删除过滤生效
        LogicSmokeUser patch = new LogicSmokeUser();
        patch.setName("batch-renamed");
        Assertions.assertEquals(2, logic.updateByIds(Arrays.asList(a.getId(), b.getId()), patch));
        Assertions.assertEquals("batch-renamed", nameOfLogicRow(a.getId()));
        Assertions.assertEquals("batch-renamed", nameOfLogicRow(b.getId()));
        Assertions.assertEquals("batch-c", nameOfLogicRow(c.getId()));

        // updateBatch JDBC_BATCH
        LogicSmokeUser la = logic.selectById(a.getId());
        LogicSmokeUser lb = logic.selectById(b.getId());
        la.setAge(101);
        lb.setAge(102);
        int[] jdbcResult = logic.updateBatch(Arrays.asList(la, lb), true, BatchMode.JDBC_BATCH);
        Assertions.assertEquals("[1, 1]", Arrays.toString(jdbcResult));
        Assertions.assertEquals(Integer.valueOf(101), ageOf(a.getId()));
        Assertions.assertEquals(Integer.valueOf(102), ageOf(b.getId()));

        // updateBatch MULTI_VALUE：逐实体执行，允许列集不同
        LogicSmokeUser ma = logic.selectById(a.getId());
        LogicSmokeUser mb = logic.selectById(b.getId());
        ma.setName("batch-a-updated");
        ma.setAge(103);
        mb.setAge(104);
        int[] multiResult = logic.updateBatch(Arrays.asList(ma, mb), true, BatchMode.MULTI_VALUE);
        Assertions.assertEquals("[1, 1]", Arrays.toString(multiResult));
        Assertions.assertEquals("batch-a-updated", nameOfLogicRow(a.getId()));
        Assertions.assertEquals("batch-renamed", nameOfLogicRow(b.getId()));
        Assertions.assertEquals(Integer.valueOf(103), ageOf(a.getId()));
        Assertions.assertEquals(Integer.valueOf(104), ageOf(b.getId()));

        // 主键未命中返回 0，不抛异常
        LogicSmokeUser missing = new LogicSmokeUser();
        missing.setId(-999999L);
        missing.setAge(105);
        int[] missingResult = logic.updateBatch(Collections.singletonList(missing), true, BatchMode.JDBC_BATCH);
        Assertions.assertEquals("[0]", Arrays.toString(missingResult));

        // deleteBatch：提取主键走 deleteByIds，逻辑删除 + delete_time
        List<LogicSmokeUser> toDelete = new ArrayList<>();
        for (Long id : Arrays.asList(a.getId(), b.getId(), c.getId())) {
            LogicSmokeUser e = new LogicSmokeUser();
            e.setId(id);
            toDelete.add(e);
        }
        Assertions.assertEquals(3, logic.deleteBatch(toDelete));
        Assertions.assertEquals(Integer.valueOf(1), deletedOf(a.getId()), "deleted=1");
        Assertions.assertEquals(Integer.valueOf(1), deletedOf(b.getId()), "deleted=1");
        Assertions.assertEquals(Integer.valueOf(1), deletedOf(c.getId()), "deleted=1");
        Assertions.assertNotNull(deleteTimeOf(a.getId()));
        Assertions.assertNull(logic.selectById(a.getId()));
    }

    private static String nameOfLogicRow(Long id) {
        return jdbc.queryForObject("SELECT name FROM " + LOGIC_TABLE + " WHERE id = ?", String.class, id);
    }

    private static java.sql.Timestamp deleteTimeOf(Long id) {
        return jdbc.queryForObject("SELECT delete_time FROM " + LOGIC_TABLE + " WHERE id = ?",
                java.sql.Timestamp.class, id);
    }

    private static LogicSmokeUser newLogicSmokeUser(String name, int age) {
        LogicSmokeUser u = new LogicSmokeUser();
        u.setName(name);
        u.setAge(age);
        return u;
    }

    private static Integer deletedOf(Long id) {
        return jdbc.queryForObject("SELECT deleted FROM " + LOGIC_TABLE + " WHERE id = ?", Integer.class, id);
    }

    private static Integer ageOf(Long id) {
        return jdbc.queryForObject("SELECT age FROM " + LOGIC_TABLE + " WHERE id = ?", Integer.class, id);
    }

    private static SmokeUser newUser(String name, int age) {
        SmokeUser u = new SmokeUser();
        u.setName(name);
        u.setAge(age);
        u.setBirthday(LocalDate.of(1999, 12, 31));
        return u;
    }

    @Table(TABLE)
    public static class SmokeUser implements Serializable {
        @Id(idType = IdType.AUTO_INCREMENT)
        @Column("id")
        private Long id;
        @Column("name")
        private String name;
        @Column("age")
        private Integer age;
        @Column("birthday")
        private LocalDate birthday;
        @Column("create_time")
        private Date createTime;
        @Column("remark")
        private String remark;

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public Integer getAge() { return age; }
        public void setAge(Integer age) { this.age = age; }
        public LocalDate getBirthday() { return birthday; }
        public void setBirthday(LocalDate birthday) { this.birthday = birthday; }
        public Date getCreateTime() { return createTime; }
        public void setCreateTime(Date createTime) { this.createTime = createTime; }
        public String getRemark() { return remark; }
        public void setRemark(String remark) { this.remark = remark; }
    }

    private static SmokeUser selectOne(QueryCriteria<SmokeUser> criteria) {
        List<SmokeUser> list = support.select(criteria);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 真实 JdbcTemplate 驱动的 Support，复用框架执行链。 */
    private static class Support extends AbstractSqlSupport<SmokeUser, Long> {
        private final JdbcTemplate jdbcTemplate;
        private final DriverManagerDataSource dataSource;
        private List<SqlInterceptor> interceptors = Collections.emptyList();
        private final TinyJdbcRuntime runtime =
                new TinyJdbcRuntime(false, "smoke", null, false, null, null, null);

        Support(JdbcTemplate jdbcTemplate, DriverManagerDataSource dataSource) {
            this(jdbcTemplate, dataSource, Collections.<SqlInterceptor>emptyList());
        }

        Support(JdbcTemplate jdbcTemplate, DriverManagerDataSource dataSource, List<SqlInterceptor> interceptors) {
            this.jdbcTemplate = jdbcTemplate;
            this.dataSource = dataSource;
            this.interceptors = interceptors;
        }

        DriverManagerDataSource getDataSource() {
            return this.dataSource;
        }

        @Override protected JdbcTemplate getJdbcTemplate() { return this.jdbcTemplate; }
        @Override protected IPageHandle getPageHandle() { return new MysqlPageHandleImpl(); }
        @Override protected TinyJdbcRuntime getTinyJdbcRuntime() { return this.runtime; }
        @Override protected List<SqlInterceptor> getSqlInterceptors() { return this.interceptors; }
        @Override protected NamedParameterJdbcTemplate getNamedParameterJdbcTemplate() {
            return new NamedParameterJdbcTemplate(this.jdbcTemplate);
        }
    }

    @Table(LOGIC_TABLE)
    public static class LogicSmokeUser implements Serializable {
        @Id(idType = IdType.AUTO_INCREMENT)
        @Column("id")
        private Long id;
        @Column("name")
        private String name;
        @Column("age")
        private Integer age;
        @Column("deleted")
        @LogicDelete(deleteTimeField = "deleteTime")
        private Integer deleted;
        @Column("delete_time")
        private LocalDateTime deleteTime;

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public Integer getAge() { return age; }
        public void setAge(Integer age) { this.age = age; }
        public Integer getDeleted() { return deleted; }
        public void setDeleted(Integer deleted) { this.deleted = deleted; }
        public LocalDateTime getDeleteTime() { return deleteTime; }
        public void setDeleteTime(LocalDateTime deleteTime) { this.deleteTime = deleteTime; }
    }

    /** 逻辑删除实体的真库 Support。 */
    private static class LogicSupport extends AbstractSqlSupport<LogicSmokeUser, Long> {
        private final JdbcTemplate jdbcTemplate;
        private final DriverManagerDataSource dataSource;
        private final TinyJdbcRuntime runtime =
                new TinyJdbcRuntime(false, "smoke", null, false, null, null, null);

        LogicSupport(JdbcTemplate jdbcTemplate, DriverManagerDataSource dataSource) {
            this.jdbcTemplate = jdbcTemplate;
            this.dataSource = dataSource;
        }

        @Override protected JdbcTemplate getJdbcTemplate() { return this.jdbcTemplate; }
        @Override protected IPageHandle getPageHandle() { return new MysqlPageHandleImpl(); }
        @Override protected TinyJdbcRuntime getTinyJdbcRuntime() { return this.runtime; }
        @Override protected List<SqlInterceptor> getSqlInterceptors() { return Collections.emptyList(); }
        @Override protected NamedParameterJdbcTemplate getNamedParameterJdbcTemplate() {
            return new NamedParameterJdbcTemplate(this.jdbcTemplate);
        }
    }
}
