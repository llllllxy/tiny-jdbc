package org.tinycloud.jdbc.example3;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.tinycloud.jdbc.criteria.query.QueryCriteria;
import org.tinycloud.jdbc.example3.dao.Example3RecordDao;
import org.tinycloud.jdbc.example3.entity.Example3Record;
import org.tinycloud.jdbc.page.Page;
import org.tinycloud.jdbc.sql.SQL;
import org.tinycloud.jdbc.support.BatchMode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Boot 3 功能矩阵测试：在 Spring Boot 3.5 / Spring Framework 6 真环境下执行 core 的各条主要路径，
 * 补足 {@link Example3StartupTest} 仅覆盖基础 CRUD 的空白。
 *
 * <p>重点覆盖 Spring 5→6 最易出现差异的类型转换链路（{@code TableRowMapper} 依赖
 * {@code BeanWrapperImpl} + {@code DefaultConversionService}）：BigDecimal / LocalDateTime 往返；
 * 以及分页方言真实执行、条件构造器、两种 BatchMode 批量插入、批量更新/删除、逻辑删除与删除时间、SQL 构造器边界。</p>
 *
 * <p>各用例以唯一 record_name 前缀隔离数据（H2 内存库在同一 JVM 内跨上下文保留），并在结束时物理清理。</p>
 */
public class Example3FeatureMatrixTest {

    private static ConfigurableApplicationContext ctx;
    private static Example3RecordDao dao;
    private static JdbcTemplate jdbc;

    @BeforeAll
    public static void startContext() {
        SpringApplication app = new SpringApplication(Example3Application.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        ctx = app.run("--tiny-jdbc.banner=false");
        dao = ctx.getBean(Example3RecordDao.class);
        jdbc = ctx.getBean(JdbcTemplate.class);
    }

    @AfterAll
    public static void closeContext() {
        if (ctx != null) {
            ctx.close();
        }
    }

    private static String tag() {
        return "m3-" + System.nanoTime();
    }

    private Example3Record newRecord(String name, BigDecimal amount, LocalDateTime createTime) {
        Example3Record r = new Example3Record();
        r.setRecordName(name);
        r.setAmount(amount);
        r.setCreateTime(createTime);
        return r;
    }

    private void cleanup(String tag) {
        jdbc.update("DELETE FROM sys_example3_record WHERE record_name LIKE ?", "%" + tag + "%");
    }

    private Map<String, Object> rawRow(Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_example3_record WHERE id = ?", id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 类型转换往返：BigDecimal / LocalDateTime 经 Spring 6 的 DefaultConversionService 正确读回。 */
    @Test
    public void testTypeConversionRoundTrip() {
        String tag = tag();
        try {
            LocalDateTime time = LocalDateTime.of(2027, 1, 2, 10, 15, 30);
            Example3Record r = this.newRecord(tag, new BigDecimal("123.45"), time);
            assertEquals(1, dao.insert(r));
            assertNotNull(r.getId(), "auto-increment id should be written back");
            assertEquals(Integer.valueOf(0), r.getDeleted(), "insert should fill notDeleteValue");

            Example3Record loaded = dao.selectById(r.getId());
            assertNotNull(loaded);
            assertEquals(0, new BigDecimal("123.45").compareTo(loaded.getAmount()), "BigDecimal must round-trip");
            assertEquals(time, loaded.getCreateTime(), "LocalDateTime must round-trip");
            assertNull(loaded.getDeleteTime(), "delete_time should stay null before deletion");
        } finally {
            this.cleanup(tag);
        }
    }

    /** 条件构造器查询与 count（含逻辑删除自动过滤）。 */
    @Test
    public void testCriteriaAndCount() {
        String tag = tag();
        try {
            dao.insert(this.newRecord(tag + "-a", new BigDecimal("1.00"), LocalDateTime.now()));
            dao.insert(this.newRecord(tag + "-b", new BigDecimal("2.00"), LocalDateTime.now()));
            QueryCriteria<Example3Record> criteria = new QueryCriteria<Example3Record>().like("record_name", tag);
            assertEquals(2, dao.select(criteria).size());
            assertEquals(Long.valueOf(2L), dao.selectCount(criteria));
        } finally {
            this.cleanup(tag);
        }
    }

    /** 分页：分页方言真实执行 + count 语句正确统计。 */
    @Test
    public void testPaginate() {
        String tag = tag();
        try {
            for (int i = 0; i < 3; i++) {
                dao.insert(this.newRecord(tag + "-" + i, new BigDecimal("1.00"), LocalDateTime.now()));
            }
            QueryCriteria<Example3Record> criteria = new QueryCriteria<Example3Record>()
                    .like("record_name", tag).orderBy("id");
            Page<Example3Record> page = dao.paginate(criteria, new Page<Example3Record>(1L, 2L));
            assertEquals(2, page.getRecords().size(), "page size should be honoured");
            assertEquals(Long.valueOf(3L), page.getTotal(), "total should count all matching rows");
        } finally {
            this.cleanup(tag);
        }
    }

    /** 批量插入两种模式：JDBC_BATCH 与 MULTI_VALUE 均真实落库。 */
    @Test
    public void testBatchInsertBothModes() {
        String tag = tag();
        try {
            List<Example3Record> jdbcBatch = Arrays.asList(
                    this.newRecord(tag + "-j1", new BigDecimal("1.00"), LocalDateTime.now()),
                    this.newRecord(tag + "-j2", new BigDecimal("2.00"), LocalDateTime.now()));
            int[] jdbcResult = dao.batchInsert(jdbcBatch, true, BatchMode.JDBC_BATCH);
            assertEquals(2, jdbcResult.length);

            List<Example3Record> multiValue = Arrays.asList(
                    this.newRecord(tag + "-m1", new BigDecimal("3.00"), LocalDateTime.now()),
                    this.newRecord(tag + "-m2", new BigDecimal("4.00"), LocalDateTime.now()));
            int[] multiResult = dao.batchInsert(multiValue, true, BatchMode.MULTI_VALUE);
            assertEquals(2, multiResult.length);

            assertEquals(Long.valueOf(4L), dao.selectCount(new QueryCriteria<Example3Record>().like("record_name", tag)), "all 4 rows must be persisted");
        } finally {
            this.cleanup(tag);
        }
    }

    /** 批量更新：updateByIds 单条 SQL 与 updateBatch 逐实体两种模式。 */
    @Test
    public void testUpdateByIdsAndUpdateBatch() {
        String tag = tag();
        try {
            Example3Record a = this.newRecord(tag + "-a", new BigDecimal("1.00"), LocalDateTime.now());
            Example3Record b = this.newRecord(tag + "-b", new BigDecimal("2.00"), LocalDateTime.now());
            dao.insert(a);
            dao.insert(b);

            Example3Record patch = new Example3Record();
            patch.setAmount(new BigDecimal("9.99"));
            assertEquals(2, dao.updateByIds(Arrays.asList(a.getId(), b.getId()), patch), "updateByIds should affect both rows");
            assertEquals(0, new BigDecimal("9.99").compareTo(dao.selectById(a.getId()).getAmount()));

            Example3Record ua = new Example3Record();
            ua.setId(a.getId());
            ua.setAmount(new BigDecimal("5.55"));
            Example3Record ub = new Example3Record();
            ub.setId(b.getId());
            ub.setAmount(new BigDecimal("5.55"));
            int[] affected = dao.updateBatch(Arrays.asList(ua, ub), true, BatchMode.JDBC_BATCH);
            assertEquals(2, affected.length);
            assertEquals(1, affected[0], "each element must be the real affected rows");
            assertEquals(1, affected[1]);
            assertEquals(0, new BigDecimal("5.55").compareTo(dao.selectById(b.getId()).getAmount()));
        } finally {
            this.cleanup(tag);
        }
    }

    /** 逻辑删除：deleteById 转 UPDATE，写入 deleted 与 delete_time，查询自动过滤。 */
    @Test
    public void testLogicDeleteWritesDeleteTime() {
        String tag = tag();
        try {
            Example3Record r = this.newRecord(tag, new BigDecimal("1.00"), LocalDateTime.now());
            dao.insert(r);
            assertEquals(1, dao.deleteById(r.getId()));

            assertNull(dao.selectById(r.getId()), "logically deleted row must not be selected");
            Map<String, Object> row = this.rawRow(r.getId());
            assertNotNull(row, "row must still exist physically");
            assertEquals(1, ((Number) row.get("DELETED")).intValue(), "deleted flag must be 1");
            assertNotNull(row.get("DELETE_TIME"), "delete_time must be written");
        } finally {
            this.cleanup(tag);
        }
    }

    /** 批量删除：deleteBatch 对逻辑删除实体逐行转 UPDATE 并写 delete_time。 */
    @Test
    public void testDeleteBatchLogicDelete() {
        String tag = tag();
        try {
            Example3Record a = this.newRecord(tag + "-a", new BigDecimal("1.00"), LocalDateTime.now());
            Example3Record b = this.newRecord(tag + "-b", new BigDecimal("2.00"), LocalDateTime.now());
            dao.insert(a);
            dao.insert(b);

            List<Example3Record> toDelete = new ArrayList<Example3Record>();
            Example3Record ka = new Example3Record();
            ka.setId(a.getId());
            Example3Record kb = new Example3Record();
            kb.setId(b.getId());
            toDelete.add(ka);
            toDelete.add(kb);
            assertEquals(2, dao.deleteBatch(toDelete));

            assertEquals(Long.valueOf(0L),
                    dao.selectCount(new QueryCriteria<Example3Record>().like("record_name", tag)));
            for (Long id : Arrays.asList(a.getId(), b.getId())) {
                Map<String, Object> row = this.rawRow(id);
                assertNotNull(row);
                assertEquals(1, ((Number) row.get("DELETED")).intValue());
                assertNotNull(row.get("DELETE_TIME"), "delete_time must be written for each row");
            }
        } finally {
            this.cleanup(tag);
        }
    }

    /** SQL 构造器边界：默认不自动追加逻辑删除条件，显式声明后与 DAO 行为一致。 */
    @Test
    public void testSqlDslLogicDeleteBoundary() {
        String tag = tag();
        try {
            Example3Record r = this.newRecord(tag, new BigDecimal("1.00"), LocalDateTime.now());
            dao.insert(r);
            dao.deleteById(r.getId());

            assertEquals(1, dao.select(SQL.table(Example3Record.class).select()
                            .where(c -> c.eq(Example3Record::getId, r.getId()))).size(), "SQL DSL must not auto-append logic delete condition");
            assertTrue(dao.select(SQL.table(Example3Record.class).select()
                            .where(c -> c.eq(Example3Record::getId, r.getId()).eq("deleted", 0))).isEmpty(), "explicit deleted = 0 must match DAO behaviour");
            assertEquals(0, dao.select(SQL.table(Example3Record.class).logicDelete().select()
                            .where(c -> c.eq(Example3Record::getId, r.getId()))).size(), "explicit logicDelete() switch must filter deleted rows");
        } finally {
            this.cleanup(tag);
        }
    }
}
