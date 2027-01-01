package org.tinycloud.jdbc.example;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.tinycloud.jdbc.JdbcTemplateHelper;
import org.tinycloud.jdbc.example.dao.BatchUserDao;
import org.tinycloud.jdbc.example.entity.BatchUser;
import org.tinycloud.jdbc.example.service.BatchUserService;
import org.tinycloud.jdbc.exception.TinyJdbcException;
import org.tinycloud.jdbc.support.BatchMode;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 批量更新 / 批量删除增强（updateByIds / updateBatch / deleteBatch）H2 真实执行测试：
 * 覆盖两种 BatchMode、空集合/null 校验、逻辑删除组合。
 */
@SpringBootTest
class ExampleBatchUpdateDeleteTest {

    @Autowired private BatchUserDao dao;
    @Autowired private BatchUserService service;
    @Autowired private JdbcTemplateHelper jdbcHelper;

    private Integer rawStatus(Long id) {
        List<Map<String, Object>> rows = this.jdbcHelper.selectMap(
                "SELECT status FROM sys_batch_user WHERE id = ?", id);
        return rows.isEmpty() ? null : ((Number) rows.get(0).get("status")).intValue();
    }

    private String rawUserName(Long id) {
        List<Map<String, Object>> rows = this.jdbcHelper.selectMap(
                "SELECT user_name FROM sys_batch_user WHERE id = ?", id);
        return rows.isEmpty() ? null : (String) rows.get(0).get("user_name");
    }

    private Integer rawDeleted(Long id) {
        List<Map<String, Object>> rows = this.jdbcHelper.selectMap(
                "SELECT deleted FROM sys_batch_user WHERE id = ?", id);
        return rows.isEmpty() ? null : ((Number) rows.get(0).get("deleted")).intValue();
    }

    private Object rawDeleteTime(Long id) {
        List<Map<String, Object>> rows = this.jdbcHelper.selectMap(
                "SELECT delete_time FROM sys_batch_user WHERE id = ?", id);
        return rows.isEmpty() ? null : rows.get(0).get("delete_time");
    }

    private void cleanup(Long... ids) {
        for (Long id : ids) {
            this.jdbcHelper.delete("DELETE FROM sys_batch_user WHERE id = ?", id);
        }
    }

    @Test
    void updateByIdsUpdatesNonNullFields() {
        BatchUser a = this.service.create("ids-a-" + System.nanoTime(), 1);
        BatchUser b = this.service.create("ids-b-" + System.nanoTime(), 1);
        BatchUser c = this.service.create("ids-c-" + System.nanoTime(), 1);
        try {
            String aName = this.rawUserName(a.getId());
            int affected = this.service.updateStatusByIds(Arrays.asList(a.getId(), b.getId()), 2);
            assertEquals(2, affected);
            assertEquals(2, this.rawStatus(a.getId()));
            assertEquals(2, this.rawStatus(b.getId()));
            assertEquals(1, this.rawStatus(c.getId()));
            assertEquals(aName, this.rawUserName(a.getId()), "未提供的非空字段不应被覆盖");
            assertNotNull(this.dao.selectById(a.getId()));

            assertThrows(TinyJdbcException.class,
                    () -> this.dao.updateByIds(Collections.<Long>emptyList(), new BatchUser()));
            assertThrows(TinyJdbcException.class,
                    () -> this.dao.updateByIds(Arrays.asList(a.getId(), null), new BatchUser()));
        } finally {
            this.cleanup(a.getId(), b.getId(), c.getId());
        }
    }

    @Test
    void updateBatchJdbcBatchExecutesAndRejectsColumnMismatch() {
        BatchUser a = this.service.create("jb-a-" + System.nanoTime(), 1);
        BatchUser b = this.service.create("jb-b-" + System.nanoTime(), 1);
        try {
            BatchUser la = this.dao.selectById(a.getId());
            BatchUser lb = this.dao.selectById(b.getId());
            la.setStatus(5);
            lb.setStatus(6);
            int[] affected = this.service.updateBatchJdbc(Arrays.asList(la, lb));
            assertEquals("[1, 1]", Arrays.toString(affected));
            assertEquals(5, this.rawStatus(a.getId()));
            assertEquals(6, this.rawStatus(b.getId()));

            // JDBC_BATCH：列集不一致直接拒绝
            BatchUser x1 = new BatchUser();
            x1.setId(a.getId());
            x1.setUserName("x");
            x1.setStatus(7);
            BatchUser x2 = new BatchUser();
            x2.setId(b.getId());
            x2.setStatus(8);
            TinyJdbcException mismatch = assertThrows(TinyJdbcException.class,
                    () -> this.dao.updateBatch(Arrays.asList(x1, x2), true, BatchMode.JDBC_BATCH));
            assertTrue(mismatch.getMessage().contains("updateBatch requires the same SQL"));

            // 未命中主键返回 0，原样返回不抛异常
            BatchUser missing = new BatchUser();
            missing.setId(-999999L);
            missing.setStatus(1);
            int[] missingResult = this.dao.updateBatch(Collections.singletonList(missing), true, BatchMode.JDBC_BATCH);
            assertEquals("[0]", Arrays.toString(missingResult));
        } finally {
            this.cleanup(a.getId(), b.getId());
        }
    }

    @Test
    void updateBatchMultiValueAllowsDifferentColumnSets() {
        BatchUser a = this.service.create("mv-a-" + System.nanoTime(), 1);
        BatchUser b = this.service.create("mv-b-" + System.nanoTime(), 1);
        try {
            String bName = this.rawUserName(b.getId());
            BatchUser ea = new BatchUser();
            ea.setId(a.getId());
            ea.setUserName("mv-a-updated");
            ea.setStatus(2);
            BatchUser eb = new BatchUser();
            eb.setId(b.getId());
            eb.setStatus(3);
            int[] affected = this.service.updateBatchMultiValue(Arrays.asList(ea, eb));
            assertEquals("[1, 1]", Arrays.toString(affected));
            assertEquals("mv-a-updated", this.rawUserName(a.getId()));
            assertEquals(2, this.rawStatus(a.getId()));
            assertEquals(bName, this.rawUserName(b.getId()), "未设置的非空字段保持不变");
            assertEquals(3, this.rawStatus(b.getId()));
        } finally {
            this.cleanup(a.getId(), b.getId());
        }
    }

    @Test
    void deleteBatchDelegatesToDeleteByIdsWithLogicDelete() {
        BatchUser a = this.service.create("db-a-" + System.nanoTime(), 1);
        BatchUser b = this.service.create("db-b-" + System.nanoTime(), 1);
        try {
            assertEquals(2, this.service.deleteBatchByIds(Arrays.asList(a.getId(), b.getId())));
            assertEquals(1, this.rawDeleted(a.getId()));
            assertEquals(1, this.rawDeleted(b.getId()));
            assertNotNull(this.rawDeleteTime(a.getId()));
            assertNull(this.dao.selectById(a.getId()));
            assertNull(this.dao.selectById(b.getId()));

            assertThrows(TinyJdbcException.class, () -> this.service.deleteBatchByIds(Collections.<Long>emptyList()));
        } finally {
            this.cleanup(a.getId(), b.getId());
        }
    }
}
