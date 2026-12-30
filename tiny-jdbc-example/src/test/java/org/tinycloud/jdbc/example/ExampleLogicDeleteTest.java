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
}
