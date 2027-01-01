package org.tinycloud.jdbc.example;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.tinycloud.jdbc.JdbcTemplateHelper;
import org.tinycloud.jdbc.criteria.query.LambdaQueryCriteria;
import org.tinycloud.jdbc.criteria.query.QueryCriteria;
import org.tinycloud.jdbc.criteria.update.LambdaUpdateCriteria;
import org.tinycloud.jdbc.criteria.update.UpdateCriteria;
import org.tinycloud.jdbc.example.dao.LogicDeleteUserDao;
import org.tinycloud.jdbc.example.entity.LogicDeleteUser;
import org.tinycloud.jdbc.page.Page;
import org.tinycloud.jdbc.sql.SQL;
import org.tinycloud.jdbc.support.BatchMode;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * H2 真实执行测试：验证逻辑删除在全部 DAO 入口下的行为一致性。
 * <p>
 * 删除后数据库行仍在（deleted=1），所有查询/更新入口自动过滤；每个用例自行清理测试数据。
 * </p>
 */
@SpringBootTest
class ExampleLogicDeleteTest {

    @Autowired private LogicDeleteUserDao dao;
    @Autowired private JdbcTemplateHelper jdbcHelper;

    private LogicDeleteUser insert(String name, Integer status) {
        LogicDeleteUser user = new LogicDeleteUser();
        user.setUserName(name);
        user.setStatus(status);
        assertEquals(1, this.dao.insert(user));
        assertNotNull(user.getId());
        assertEquals(0, this.rawDeleted(user.getId()), "插入时数据库应写入未删除值");
        assertEquals(Integer.valueOf(0), user.getDeleted(), "插入后实体应回写未删除值");
        return user;
    }

    private Integer rawDeleted(Long id) {
        List<Map<String, Object>> rows = this.jdbcHelper.selectMap(
                "SELECT deleted FROM sys_logic_user WHERE id = ?", id);
        return rows.isEmpty() ? null : ((Number) rows.get(0).get("deleted")).intValue();
    }

    private void cleanup(Long... ids) {
        for (Long id : ids) {
            this.jdbcHelper.delete("DELETE FROM sys_logic_user WHERE id = ?", id);
        }
    }

    private Integer rawStatus(Long id) {
        List<Map<String, Object>> rows = this.jdbcHelper.selectMap(
                "SELECT status FROM sys_logic_user WHERE id = ?", id);
        return rows.isEmpty() ? null : ((Number) rows.get(0).get("status")).intValue();
    }

    private Object rawDeleteTime(Long id) {
        List<Map<String, Object>> rows = this.jdbcHelper.selectMap(
                "SELECT delete_time FROM sys_logic_user WHERE id = ?", id);
        return rows.isEmpty() ? null : rows.get(0).get("delete_time");
    }

    @Test
    void insertSetsNotDeleteValueAndAllReadPathsSeeRow() {
        LogicDeleteUser u = this.insert("ld-read-" + System.nanoTime(), 1);
        try {
            assertNotNull(this.dao.selectById(u.getId()));
            Set<Long> idSet = new LinkedHashSet<Long>(Collections.singletonList(u.getId()));
            assertEquals(1, this.dao.selectByIds(idSet).size());
            assertEquals(1, this.dao.select(u).size());

            QueryCriteria<LogicDeleteUser> query = new QueryCriteria<LogicDeleteUser>().eq("id", u.getId());
            assertEquals(1, this.dao.select(query).size());
            assertEquals(1L, this.dao.selectCount(query).longValue());
            assertTrue(this.dao.exists(query));

            LambdaQueryCriteria<LogicDeleteUser> lambda = new LambdaQueryCriteria<LogicDeleteUser>()
                    .eq(LogicDeleteUser::getId, u.getId());
            assertEquals(1, this.dao.select(lambda).size());
            assertEquals(1L, this.dao.selectCount(lambda).longValue());
            assertTrue(this.dao.exists(lambda));

            Page<LogicDeleteUser> page = this.dao.paginate(lambda, new Page<LogicDeleteUser>(1L, 10L));
            assertEquals(1L, page.getTotal().longValue());
        } finally {
            this.cleanup(u.getId());
        }
    }

    @Test
    void deleteByIdIsSoftDeleteAndHidesRow() {
        LogicDeleteUser u = this.insert("ld-by-id-" + System.nanoTime(), 1);
        try {
            assertEquals(1, this.dao.deleteById(u.getId()));
            assertEquals(1, this.rawDeleted(u.getId()), "数据库行应保留且 deleted=1");
            assertNull(this.dao.selectById(u.getId()));
            assertTrue(this.dao.selectByIds(Collections.singletonList(u.getId())).isEmpty());
            assertTrue(this.dao.select(new QueryCriteria<LogicDeleteUser>().eq("id", u.getId())).isEmpty());

            // count / exists / paginate 在软删除后必须一致为 0 / false / 空
            QueryCriteria<LogicDeleteUser> query = new QueryCriteria<LogicDeleteUser>().eq("id", u.getId());
            assertEquals(0L, this.dao.selectCount(query).longValue());
            assertTrue(!this.dao.exists(query));
            Page<LogicDeleteUser> page = this.dao.paginate(query, new Page<LogicDeleteUser>(1L, 10L));
            assertEquals(0L, page.getTotal().longValue());
            assertTrue(page.getRecords().isEmpty());
            assertTrue(this.dao.selectAll().stream().noneMatch(x -> x.getId().equals(u.getId())));
        } finally {
            this.cleanup(u.getId());
        }
    }

    @Test
    void deleteByIdsEntityCriteriaAndLambdaAreSoftDelete() {
        LogicDeleteUser a = this.insert("ld-ids-a-" + System.nanoTime(), 1);
        LogicDeleteUser b = this.insert("ld-ids-b-" + System.nanoTime(), 1);
        LogicDeleteUser c = this.insert("ld-ids-c-" + System.nanoTime(), 1);
        LogicDeleteUser d = this.insert("ld-ids-d-" + System.nanoTime(), 1);
        try {
            assertEquals(2, this.dao.deleteByIds(Arrays.asList(a.getId(), b.getId())));
            assertEquals(1, this.rawDeleted(a.getId()));
            assertEquals(1, this.rawDeleted(b.getId()));

            assertEquals(1, this.dao.delete(c));
            assertEquals(1, this.rawDeleted(c.getId()));

            assertEquals(1, this.dao.delete(new UpdateCriteria<LogicDeleteUser>().eq("id", d.getId())));
            assertEquals(1, this.rawDeleted(d.getId()));

            assertTrue(this.dao.selectAll().stream().noneMatch(x ->
                    Arrays.asList(a.getId(), b.getId(), c.getId(), d.getId()).contains(x.getId())));
        } finally {
            this.cleanup(a.getId(), b.getId(), c.getId(), d.getId());
        }
    }

    @Test
    void deleteByLambdaCriteriaIsSoftDelete() {
        String prefix = "ld-lambda-" + System.nanoTime();
        LogicDeleteUser a = this.insert(prefix + "-a", 0);
        LogicDeleteUser b = this.insert(prefix + "-b", 0);
        try {
            int affected = this.dao.delete(new LambdaUpdateCriteria<LogicDeleteUser>()
                    .eq(LogicDeleteUser::getUserName, a.getUserName()));
            assertEquals(1, affected);
            assertEquals(1, this.rawDeleted(a.getId()));
            assertNotNull(this.dao.selectById(b.getId()), "未命中条件的记录应保持可见");
        } finally {
            this.cleanup(a.getId(), b.getId());
        }
    }

    @Test
    void updatePathsOnlyAffectNotDeletedRows() {
        LogicDeleteUser u = this.insert("ld-update-" + System.nanoTime(), 1);
        try {
            assertEquals(1, this.dao.deleteById(u.getId()));
            assertEquals(0, this.dao.updateById(u));
            assertEquals(0, this.dao.update(new UpdateCriteria<LogicDeleteUser>()
                    .set("status", 9).eq("id", u.getId())));
            assertEquals(0, this.dao.update(new LambdaUpdateCriteria<LogicDeleteUser>()
                    .set(LogicDeleteUser::getStatus, 9).eq(LogicDeleteUser::getId, u.getId())));
            assertEquals(1, this.rawDeleted(u.getId()));
        } finally {
            this.cleanup(u.getId());
        }
    }

    @Test
    void batchInsertSetsNotDeleteValue() {
        String prefix = "ld-batch-" + System.nanoTime();
        LogicDeleteUser a = new LogicDeleteUser();
        a.setUserName(prefix + "-a");
        a.setStatus(1);
        LogicDeleteUser b = new LogicDeleteUser();
        b.setUserName(prefix + "-b");
        b.setStatus(1);
        int[] affected = this.dao.batchInsert(Arrays.asList(a, b), true, BatchMode.MULTI_VALUE);
        assertEquals(2, affected.length);
        try {
            List<LogicDeleteUser> found = this.dao.select(new QueryCriteria<LogicDeleteUser>()
                    .like("user_name", prefix));
            assertEquals(2, found.size());
            assertEquals(0, this.rawDeleted(found.get(0).getId()));
        } finally {
            for (LogicDeleteUser u : Arrays.asList(a, b)) {
                if (u.getId() != null) {
                    this.cleanup(u.getId());
                }
            }
        }
    }

    @Test
    void havingAndWhereParameterOrderExecutesOnH2() {
        String prefix = "ld-having-" + System.nanoTime();
        LogicDeleteUser a = this.insert(prefix + "-a", 1);
        LogicDeleteUser b = this.insert(prefix + "-b", 1);
        try {
            // 先 having 再 eq，验证 SQL 与参数顺序（WHERE → 逻辑删除 → HAVING）在真库上正确
            QueryCriteria<LogicDeleteUser> criteria = new QueryCriteria<LogicDeleteUser>()
                    .having("COUNT(*) >= ?", 2)
                    .eq("status", 1)
                    .like("user_name", prefix)
                    .groupBy("status");
            assertEquals(1L, this.dao.selectCount(criteria).longValue());

            this.dao.deleteById(a.getId());
            assertEquals(0L, this.dao.selectCount(criteria).longValue(),
                    "软删除一行后分组统计应只剩 1 行，不再满足 HAVING COUNT(*)>=2");
        } finally {
            this.cleanup(a.getId(), b.getId());
        }
    }

    @Test
    void sqlBuilderRequiresManualLogicDeleteCondition() {
        LogicDeleteUser u = this.insert("ld-sql-" + System.nanoTime(), 1);
        try {
            this.dao.deleteById(u.getId());
            // SQL 构造器不会自动追加逻辑删除条件
            assertEquals(1, this.dao.select(SQL.table(LogicDeleteUser.class)
                    .select().where(c -> c.eq(LogicDeleteUser::getId, u.getId()))).size());
            // 手写 deleted = 0 后与 DAO 行为一致
            assertTrue(this.dao.select(SQL.table(LogicDeleteUser.class)
                    .select().where(c -> c.eq(LogicDeleteUser::getId, u.getId()).eq("deleted", 0))).isEmpty());
        } finally {
            this.cleanup(u.getId());
        }
    }

    @Test
    void orConditionDoesNotBypassLogicDeleteFilter() {
        LogicDeleteUser alive = this.insert("ld-or-alive-" + System.nanoTime(), 1);
        LogicDeleteUser dead = this.insert("ld-or-dead-" + System.nanoTime(), 1);
        try {
            assertEquals(1, this.dao.deleteById(dead.getId()));
            assertEquals(1, this.rawDeleted(dead.getId()));

            // 顶层 OR：用户条件里的 OR 不能越过逻辑删除过滤（2.1.0 审查 P0-1 的真库回归）
            QueryCriteria<LogicDeleteUser> query = new QueryCriteria<LogicDeleteUser>()
                    .eq("id", alive.getId()).or().eq("id", dead.getId());
            List<LogicDeleteUser> rows = this.dao.select(query);
            assertEquals(1, rows.size(), "OR 条件不应查出已删除行");
            assertEquals(alive.getId(), rows.get(0).getId());
            assertEquals(1L, this.dao.selectCount(query).longValue());

            // update(criteria) 同样不能改到已删除行
            assertEquals(1, this.dao.update(new UpdateCriteria<LogicDeleteUser>()
                    .set("status", 9).eq("id", alive.getId()).or().eq("id", dead.getId())));
            assertEquals(9, this.dao.selectById(alive.getId()).getStatus().intValue());
            assertEquals(1, this.rawStatus(dead.getId()), "已删除行的 status 不应被更新");
        } finally {
            this.cleanup(alive.getId(), dead.getId());
        }
    }

    @Test
    void groupByHavingOrderByLimitAndPaginateStayConsistentWithLogicDelete() {
        String prefix = "ld-group-" + System.nanoTime();
        LogicDeleteUser s1a = this.insert(prefix + "-s1-a", 1);
        LogicDeleteUser s1b = this.insert(prefix + "-s1-b", 1);
        LogicDeleteUser s2a = this.insert(prefix + "-s2-a", 2);
        LogicDeleteUser s2b = this.insert(prefix + "-s2-b", 2);
        try {
            // 软删一条 status=2：该组从 2 条变 1 条，不应再满足 HAVING COUNT(*) >= 2
            assertEquals(1, this.dao.deleteById(s2b.getId()));
            assertEquals(1, this.rawDeleted(s2b.getId()));

            QueryCriteria<LogicDeleteUser> groupWithLimit = new QueryCriteria<LogicDeleteUser>()
                    .select("status")
                    .like("user_name", prefix)
                    .groupBy("status")
                    .having("COUNT(*) >= ?", 2)
                    .orderByDesc("status")
                    .last("LIMIT 10");
            List<LogicDeleteUser> groups = this.dao.select(groupWithLimit);
            assertEquals(1, groups.size(), "只剩 status=1 组满足 HAVING COUNT(*) >= 2");
            assertEquals(1, groups.get(0).getStatus().intValue());

            // 分页：COUNT 走分组子查询，逻辑删除条件只追加一次（分页场景不带 last，避免与方言 LIMIT 重复）
            QueryCriteria<LogicDeleteUser> groupForPage = new QueryCriteria<LogicDeleteUser>()
                    .select("status")
                    .like("user_name", prefix)
                    .groupBy("status")
                    .having("COUNT(*) >= ?", 2)
                    .orderByDesc("status");
            Page<LogicDeleteUser> page = this.dao.paginate(groupForPage, new Page<LogicDeleteUser>(1L, 10L));
            assertEquals(1L, page.getTotal().longValue(), "分组总数为 1（仅 status=1 组）");
            assertEquals(1, page.getRecords().size());
        } finally {
            this.cleanup(s1a.getId(), s1b.getId(), s2a.getId(), s2b.getId());
        }
    }

    @Test
    void sqlBuilderLogicDeleteOptInFiltersDeletedRows() {
        String prefix = "ld-sql-optin-" + System.nanoTime();
        LogicDeleteUser alive = this.insert(prefix + "-alive", 1);
        LogicDeleteUser dead = this.insert(prefix + "-dead", 1);
        try {
            assertEquals(1, this.dao.deleteById(dead.getId()));
            assertEquals(1, this.rawDeleted(dead.getId()));

            // 不调用 logicDelete()：SQL 构造器不过滤已删除行（保持原行为）
            List<LogicDeleteUser> without = this.dao.select(SQL.table(LogicDeleteUser.class)
                    .select().where(c -> c.like("user_name", prefix)));
            assertEquals(2, without.size());

            // 调用 logicDelete()：自动追加 (用户条件) AND deleted = ?
            List<LogicDeleteUser> with = this.dao.select(SQL.table(LogicDeleteUser.class)
                    .select().where(c -> c.like("user_name", prefix)).logicDelete());
            assertEquals(1, with.size());
            assertEquals(alive.getId(), with.get(0).getId());

            // update：已删除行不受影响，未删除行正常更新
            assertEquals(0, this.dao.update(SQL.table(LogicDeleteUser.class)
                    .update().set("status", 5).where(c -> c.eq("id", dead.getId())).logicDelete()));
            assertEquals(1, this.dao.update(SQL.table(LogicDeleteUser.class)
                    .update().set("status", 5).where(c -> c.eq("id", alive.getId())).logicDelete()));
            assertEquals(5, this.rawStatus(alive.getId()).intValue());

            // SQL 构造器的 delete() 仍是物理 DELETE：logicDelete() 只负责过滤，不会把它改成软删除
            assertEquals(1, this.jdbcHelper.delete(SQL.table(LogicDeleteUser.class)
                    .delete().where(c -> c.eq("id", alive.getId())).logicDelete()));
            assertNull(this.dao.selectById(alive.getId()));
        } finally {
            this.cleanup(alive.getId(), dead.getId());
        }
    }

    @Test
    void deleteWritesLogicDeleteTime() {
        LogicDeleteUser alive = this.insert("ld-time-alive-" + System.nanoTime(), 1);
        LogicDeleteUser dead = this.insert("ld-time-dead-" + System.nanoTime(), 1);
        LogicDeleteUser byEntity = this.insert("ld-time-entity-" + System.nanoTime(), 1);
        try {
            assertNull(this.rawDeleteTime(alive.getId()), "插入时 delete_time 应为空");

            // deleteById：写入删除时间
            assertEquals(1, this.dao.deleteById(dead.getId()));
            assertEquals(1, this.rawDeleted(dead.getId()));
            assertNotNull(this.rawDeleteTime(dead.getId()), "逻辑删除应写入删除时间");
            assertNull(this.rawDeleteTime(alive.getId()), "未删除行的 delete_time 不应被写");

            // delete(entity)：同样写入删除时间
            LogicDeleteUser entity = new LogicDeleteUser();
            entity.setId(byEntity.getId());
            assertEquals(1, this.dao.delete(entity));
            assertEquals(1, this.rawDeleted(byEntity.getId()));
            assertNotNull(this.rawDeleteTime(byEntity.getId()), "实体删除也应写入删除时间");

            // delete(criteria)：同样写入删除时间
            assertEquals(1, this.dao.delete(new UpdateCriteria<LogicDeleteUser>().eq("id", alive.getId())));
            assertEquals(1, this.rawDeleted(alive.getId()));
            assertNotNull(this.rawDeleteTime(alive.getId()), "条件删除也应写入删除时间");
        } finally {
            this.cleanup(alive.getId(), dead.getId(), byEntity.getId());
        }
    }

    @Test
    void insertWritesBackNotDeleteValueToEntity() {
        LogicDeleteUser u = new LogicDeleteUser();
        u.setUserName("ld-writeback-" + System.nanoTime());
        u.setStatus(1);
        assertEquals(1, this.dao.insert(u));
        try {
            assertEquals(Integer.valueOf(0), u.getDeleted(), "插入后实体应回写未删除值");
            assertEquals(0, this.rawDeleted(u.getId()));
        } finally {
            this.cleanup(u.getId());
        }
    }

    @Test
    void sqlBuilderLogicDeleteWithConditionSubqueryExecutesOnH2() {
        String prefix = "ld-subquery-" + System.nanoTime();
        LogicDeleteUser alive = this.insert(prefix + "-alive", 1);
        LogicDeleteUser dead = this.insert(prefix + "-dead", 1);
        try {
            assertEquals(1, this.dao.deleteById(dead.getId()));
            // 子查询按 status=1 查出两行（含已删除行），主表 logicDelete() 只过滤主表
            List<LogicDeleteUser> rows = this.dao.select(SQL.table(LogicDeleteUser.class)
                    .logicDelete().select()
                    .where(c -> c.in("id", SQL.table("sys_logic_user")
                            .select("id").where(c2 -> c2.eq("status", 1)))));
            assertEquals(1, rows.size());
            assertEquals(alive.getId(), rows.get(0).getId());
        } finally {
            this.cleanup(alive.getId(), dead.getId());
        }
    }

    @Test
    void sqlBuilderLogicDeleteWithOrGroupHavingOrderLimitExecutesOnH2() {
        String prefix = "ld-sql-tail-" + System.nanoTime();
        LogicDeleteUser a = this.insert(prefix + "-a", 1);
        LogicDeleteUser b = this.insert(prefix + "-b", 1);
        LogicDeleteUser c = this.insert(prefix + "-c", 2);
        LogicDeleteUser d = this.insert(prefix + "-d", 2);
        LogicDeleteUser e = this.insert(prefix + "-e", 3);
        try {
            assertEquals(1, this.dao.deleteById(b.getId()));
            assertEquals(1, this.dao.deleteById(e.getId()));
            // 只选分组列并 ORDER BY 分组列，保证在 ONLY_FULL_GROUP_BY 下也是合法 SQL；
            // 已删除的 status=3 行若漏过滤会多出一组，HAVING status > 1 也会把它放出来
            List<LogicDeleteUser> rows = this.dao.select(SQL.table(LogicDeleteUser.class)
                    .logicDelete().select("status")
                    .where(w -> w.like("user_name", prefix).or().eq("status", 2))
                    .groupBy("status")
                    .having(h -> h.gt("status", 1))
                    .orderBy("status")
                    .limit(2));
            assertEquals(1, rows.size());
            assertEquals(Integer.valueOf(2), rows.get(0).getStatus());
        } finally {
            this.cleanup(a.getId(), b.getId(), c.getId(), d.getId(), e.getId());
        }
    }

    @Test
    void sqlBuilderLogicDeleteDeleteIsPhysicalOnH2() {
        LogicDeleteUser soft = this.insert("ld-soft-" + System.nanoTime(), 1);
        LogicDeleteUser physical = this.insert("ld-physical-" + System.nanoTime(), 1);
        try {
            assertEquals(1, this.dao.deleteById(soft.getId()));
            assertEquals(1, this.rawDeleted(soft.getId()), "DAO 删除应为软删除，行仍在");

            assertEquals(1, this.dao.delete(SQL.table(LogicDeleteUser.class)
                    .logicDelete().delete().where(c -> c.eq("id", physical.getId()))));
            assertNull(this.rawDeleted(physical.getId()), "SQL 构造器 delete() 即使开启 logicDelete() 仍是物理删除");
        } finally {
            this.cleanup(soft.getId(), physical.getId());
        }
    }

    @Test
    void updateByIdDoesNotOverwriteDeleteTimeOnH2() {
        LogicDeleteUser u = this.insert("ld-time-protect-" + System.nanoTime(), 1);
        try {
            u.setStatus(9);
            u.setDeleteTime(LocalDateTime.of(2000, 1, 1, 0, 0));
            assertEquals(1, this.dao.updateById(u));
            assertNull(this.rawDeleteTime(u.getId()), "updateById 不得覆盖框架维护的 delete_time");
        } finally {
            this.cleanup(u.getId());
        }
    }

    @Test
    void deleteByIdsAndLambdaWriteLogicDeleteTimeOnH2() {
        String prefix = "ld-times-" + System.nanoTime();
        LogicDeleteUser a = this.insert(prefix + "-a", 1);
        LogicDeleteUser b = this.insert(prefix + "-b", 1);
        LogicDeleteUser c = this.insert(prefix + "-c", 1);
        try {
            assertEquals(2, this.dao.deleteByIds(Arrays.asList(a.getId(), b.getId())));
            assertNotNull(this.rawDeleteTime(a.getId()));
            assertNotNull(this.rawDeleteTime(b.getId()));

            assertEquals(1, this.dao.delete(new LambdaUpdateCriteria<LogicDeleteUser>()
                    .eq(LogicDeleteUser::getId, c.getId())));
            assertNotNull(this.rawDeleteTime(c.getId()));
        } finally {
            this.cleanup(a.getId(), b.getId(), c.getId());
        }
    }
}
