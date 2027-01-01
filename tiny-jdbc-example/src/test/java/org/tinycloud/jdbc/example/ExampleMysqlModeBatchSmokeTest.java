package org.tinycloud.jdbc.example;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.tinycloud.jdbc.JdbcTemplateHelper;
import org.tinycloud.jdbc.example.dao.BatchUserDao;
import org.tinycloud.jdbc.example.entity.BatchUser;
import org.tinycloud.jdbc.example.service.BatchUserService;
import org.tinycloud.jdbc.support.BatchMode;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * H2 MySQL 兼容模式下的批量更新 / 批量删除冒烟。
 * <p>
 * 使用独立内存库 {@code jdbc:h2:mem:batch_mysql_mode;MODE=MySQL}，验证 MySQL 方言语义下
 * updateByIds / updateBatch 两种模式 / deleteBatch 与逻辑删除组合均正确。
 * </p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:batch_mysql_mode;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
class ExampleMysqlModeBatchSmokeTest {

    @Autowired private BatchUserDao dao;
    @Autowired private BatchUserService service;
    @Autowired private JdbcTemplateHelper jdbcHelper;

    private Integer rawStatus(Long id) {
        List<Map<String, Object>> rows = this.jdbcHelper.selectMap(
                "SELECT status FROM sys_batch_user WHERE id = ?", id);
        return rows.isEmpty() ? null : ((Number) rows.get(0).get("status")).intValue();
    }

    private Integer rawDeleted(Long id) {
        List<Map<String, Object>> rows = this.jdbcHelper.selectMap(
                "SELECT deleted FROM sys_batch_user WHERE id = ?", id);
        return rows.isEmpty() ? null : ((Number) rows.get(0).get("deleted")).intValue();
    }

    private void cleanup(Long... ids) {
        for (Long id : ids) {
            this.jdbcHelper.delete("DELETE FROM sys_batch_user WHERE id = ?", id);
        }
    }

    @Test
    void updateByIdsAndBothBatchModesInMysqlMode() {
        BatchUser a = this.service.create("mysql-ba-" + System.nanoTime(), 1);
        BatchUser b = this.service.create("mysql-bb-" + System.nanoTime(), 1);
        BatchUser c = this.service.create("mysql-bc-" + System.nanoTime(), 1);
        try {
            assertEquals(2, this.service.updateStatusByIds(Arrays.asList(a.getId(), b.getId()), 2));
            assertEquals(2, this.rawStatus(a.getId()));
            assertEquals(2, this.rawStatus(b.getId()));
            assertEquals(1, this.rawStatus(c.getId()));

            BatchUser la = this.dao.selectById(a.getId());
            BatchUser lb = this.dao.selectById(b.getId());
            la.setStatus(3);
            lb.setStatus(3);
            int[] jdbcResult = this.service.updateBatchJdbc(Arrays.asList(la, lb));
            assertEquals("[1, 1]", Arrays.toString(jdbcResult));
            assertEquals(Integer.valueOf(3), this.rawStatus(a.getId()));
            assertEquals(Integer.valueOf(3), this.rawStatus(b.getId()));

            // MULTI_VALUE：允许不同非空列集（逐条执行）
            BatchUser ma = new BatchUser();
            ma.setId(a.getId());
            ma.setUserName("mysql-ba-updated");
            ma.setStatus(4);
            BatchUser mb = new BatchUser();
            mb.setId(b.getId());
            mb.setStatus(4);
            int[] multiResult = this.service.updateBatchMultiValue(Arrays.asList(ma, mb));
            assertEquals("[1, 1]", Arrays.toString(multiResult));
            assertEquals("mysql-ba-updated", this.jdbcHelper.selectForObject(
                    "SELECT user_name FROM sys_batch_user WHERE id = ?", String.class, a.getId()));
            assertEquals(Integer.valueOf(4), this.rawStatus(b.getId()));
        } finally {
            this.cleanup(a.getId(), b.getId(), c.getId());
        }
    }

    @Test
    void deleteBatchLogicDeleteInMysqlMode() {
        BatchUser a = this.service.create("mysql-da-" + System.nanoTime(), 1);
        BatchUser b = this.service.create("mysql-db-" + System.nanoTime(), 1);
        try {
            assertEquals(2, this.service.deleteBatchByIds(Arrays.asList(a.getId(), b.getId())));
            assertEquals(Integer.valueOf(1), this.rawDeleted(a.getId()));
            assertEquals(Integer.valueOf(1), this.rawDeleted(b.getId()));
            assertNotNull(this.jdbcHelper.selectForObject(
                    "SELECT delete_time FROM sys_batch_user WHERE id = ?", java.sql.Timestamp.class, a.getId()));
            assertNull(this.dao.selectById(a.getId()));
            assertNull(this.dao.selectById(b.getId()));
        } finally {
            this.cleanup(a.getId(), b.getId());
        }
    }
}
