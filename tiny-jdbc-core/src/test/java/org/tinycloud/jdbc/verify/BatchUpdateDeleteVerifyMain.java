package org.tinycloud.jdbc.verify;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.tinycloud.jdbc.annotation.Column;
import org.tinycloud.jdbc.annotation.Id;
import org.tinycloud.jdbc.annotation.IdType;
import org.tinycloud.jdbc.annotation.LogicDelete;
import org.tinycloud.jdbc.annotation.Table;
import org.tinycloud.jdbc.config.TinyJdbcRuntime;
import org.tinycloud.jdbc.exception.TinyJdbcException;
import org.tinycloud.jdbc.interceptor.SqlInterceptor;
import org.tinycloud.jdbc.page.IPageHandle;
import org.tinycloud.jdbc.support.AbstractSqlSupport;
import org.tinycloud.jdbc.support.BatchMode;
import org.tinycloud.jdbc.support.SqlAssembler;
import org.tinycloud.jdbc.support.SqlProvider;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 批量更新 / 批量删除增强（updateByIds / updateBatch / deleteBatch）的 SQL 组装、参数顺序、
 * 空集合与 null 主键校验、两种 BatchMode 以及与逻辑删除组合验证。
 */
public class BatchUpdateDeleteVerifyMain {

    @Table("t_batch_logic_user")
    public static class BatchLogicUser {
        @Id(idType = IdType.INPUT)
        @Column("id")
        private Long id;
        @Column("user_name")
        private String userName;
        @Column("age")
        private Integer age;
        @Column("status")
        private Integer status;
        @Column("deleted")
        @LogicDelete(deleteTimeField = "deleteTime")
        private Integer deleted;
        @Column("delete_time")
        private LocalDateTime deleteTime;

        public BatchLogicUser() {
        }

        public BatchLogicUser(Long id, String userName, Integer age, Integer status) {
            this.id = id;
            this.userName = userName;
            this.age = age;
            this.status = status;
        }

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public String getUserName() { return userName; }
        public void setUserName(String userName) { this.userName = userName; }
        public Integer getAge() { return age; }
        public void setAge(Integer age) { this.age = age; }
        public Integer getStatus() { return status; }
        public void setStatus(Integer status) { this.status = status; }
        public Integer getDeleted() { return deleted; }
        public void setDeleted(Integer deleted) { this.deleted = deleted; }
        public LocalDateTime getDeleteTime() { return deleteTime; }
        public void setDeleteTime(LocalDateTime deleteTime) { this.deleteTime = deleteTime; }
    }

    @Table("t_batch_plain_user")
    public static class BatchPlainUser {
        @Id(idType = IdType.INPUT)
        @Column("id")
        private Long id;
        @Column("name")
        private String name;
        @Column("age")
        private Integer age;

        public BatchPlainUser() {
        }

        public BatchPlainUser(Long id, String name, Integer age) {
            this.id = id;
            this.name = name;
            this.age = age;
        }
    }

    @Test
    public void testUpdateByIdsSqlAndValidation() {
        BatchLogicUser entity = new BatchLogicUser(99L, "x", null, 1);
        entity.setDeleted(1);
        SqlProvider provider = SqlAssembler.buildUpdateByIdsSql(BatchLogicUser.class,
                Arrays.asList(1L, 2L), entity);
        assertEquals("UPDATE t_batch_logic_user SET user_name=?,status=? WHERE id IN (?,?) AND deleted=?",
                provider.getSql());
        assertEquals(Arrays.asList("x", 1, 1L, 2L, 0), provider.getParameters());

        // 无逻辑删除实体：只更新非空字段
        SqlProvider plain = SqlAssembler.buildUpdateByIdsSql(BatchPlainUser.class,
                Collections.<Object>singletonList(7L), new BatchPlainUser(9L, "p", null));
        assertEquals("UPDATE t_batch_plain_user SET name=? WHERE id IN (?)", plain.getSql());
        assertEquals(Arrays.asList("p", 7L), plain.getParameters());

        // 无任何非空可更新字段应拒绝
        try {
            SqlAssembler.buildUpdateByIdsSql(BatchPlainUser.class, Collections.<Object>singletonList(1L),
                    new BatchPlainUser());
            fail("empty SET should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("updateColumns can not null"), e.getMessage());
        }
        try {
            SqlAssembler.buildUpdateByIdsSql(BatchPlainUser.class, new ArrayList<Object>(), new BatchPlainUser());
            fail("empty ids should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("ids cannot be null or empty"), e.getMessage());
        }
        try {
            SqlAssembler.buildUpdateByIdsSql(BatchPlainUser.class, Arrays.<Object>asList(1L, null), new BatchPlainUser());
            fail("null id element should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("ids cannot contain null"), e.getMessage());
        }
        try {
            SqlAssembler.buildUpdateByIdsSql(BatchPlainUser.class, Collections.<Object>singletonList(1L), null);
            fail("null entity should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("entity cannot be null"), e.getMessage());
        }
    }

    @Test
    public void testUpdateByIdsExecution() {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate();
        jdbc.updateResults.add(2);
        LogicBatchSupport support = new LogicBatchSupport(jdbc, jdbcRuntime(BatchMode.JDBC_BATCH));

        BatchLogicUser entity = new BatchLogicUser(null, "bulk", null, 5);
        assertEquals(2, support.updateByIds(Arrays.asList(1L, 2L), entity));
        assertEquals(1, jdbc.updateSqls.size());
        assertEquals("UPDATE t_batch_logic_user SET user_name=?,status=? WHERE id IN (?,?) AND deleted=?",
                jdbc.updateSqls.get(0));
        assertEquals(Arrays.asList("bulk", 5, 1L, 2L, 0), Arrays.asList(jdbc.updateArgs.get(0)));

        try {
            support.updateByIds(Collections.<Long>emptyList(), entity);
            fail("empty ids should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("ids cannot be null or empty"), e.getMessage());
        }
        try {
            support.updateByIds(Arrays.asList(1L, null), entity);
            fail("null id should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("ids cannot contain null"), e.getMessage());
        }
        try {
            support.updateByIds(Collections.singletonList(1L), null);
            fail("null entity should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("entity cannot be null"), e.getMessage());
        }
    }

    @Test
    public void testUpdateBatchJdbcBatchExecution() {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate();
        jdbc.batchResults.add(new int[]{1, 1});
        LogicBatchSupport support = new LogicBatchSupport(jdbc, jdbcRuntime(BatchMode.JDBC_BATCH));

        BatchLogicUser a = new BatchLogicUser(1L, "a", null, 1);
        BatchLogicUser b = new BatchLogicUser(2L, "b", null, 1);
        int[] affected = support.updateBatch(Arrays.asList(a, b), true);

        assertEquals("[1, 1]", Arrays.toString(affected));
        assertEquals(1, jdbc.batchSqls.size());
        assertEquals("UPDATE t_batch_logic_user SET user_name=?,status=? WHERE id=? AND deleted=?",
                jdbc.batchSqls.get(0));
        assertEquals(2, jdbc.batchArgsList.get(0).size());
        assertEquals(Arrays.asList("a", 1, 1L, 0), Arrays.asList(jdbc.batchArgsList.get(0).get(0)));
        assertEquals(Arrays.asList("b", 1, 2L, 0), Arrays.asList(jdbc.batchArgsList.get(0).get(1)));

        // 默认 2 参方法走运行时默认模式（JDBC_BATCH）
        jdbc.batchResults.add(new int[]{1});
        BatchLogicUser single = new BatchLogicUser(3L, "c", null, 1);
        int[] singleResult = support.updateBatch(Collections.singletonList(single), false);
        assertEquals("[1]", Arrays.toString(singleResult));
        assertEquals(2, jdbc.batchSqls.size());

        // JDBC_BATCH 下实体非空列不一致 -> SQL 不一致，明确拒绝
        BatchLogicUser c1 = new BatchLogicUser(1L, "a", 20, 1);
        BatchLogicUser c2 = new BatchLogicUser(2L, "b", null, 1);
        try {
            support.updateBatch(Arrays.asList(c1, c2), true);
            fail("mismatched SQL in JDBC_BATCH should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("updateBatch requires the same SQL"), e.getMessage());
        }
        try {
            support.updateBatch(Collections.<BatchLogicUser>emptyList(), true);
            fail("empty collection should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("entities cannot be null or empty"), e.getMessage());
        }
        try {
            support.updateBatch(Arrays.asList(a, null), true);
            fail("null entity should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("entities cannot contain null"), e.getMessage());
        }
    }

    @Test
    public void testUpdateBatchZeroAffectedReturnedAsIs() {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate();
        // 主键未命中时 batchUpdate 返回 0：按原样返回，不抛异常
        jdbc.batchResults.add(new int[]{0, 1});
        LogicBatchSupport support = new LogicBatchSupport(jdbc, jdbcRuntime(BatchMode.JDBC_BATCH));

        BatchLogicUser a = new BatchLogicUser(1L, "a", null, 1);
        BatchLogicUser b = new BatchLogicUser(2L, "b", null, 1);
        int[] affected = support.updateBatch(Arrays.asList(a, b), true);
        assertEquals("[0, 1]", Arrays.toString(affected));
    }

    @Test
    public void testUpdateBatchMultiValueSequentialExecution() {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate();
        jdbc.updateResults.add(1);
        jdbc.updateResults.add(1);
        LogicBatchSupport support = new LogicBatchSupport(jdbc, jdbcRuntime(BatchMode.MULTI_VALUE));

        // MULTI_VALUE 模式逐实体执行，允许实体之间非空列不同（JDBC_BATCH 会拒绝）
        BatchLogicUser a = new BatchLogicUser(1L, "a", 20, 1);
        BatchLogicUser b = new BatchLogicUser(2L, "b", null, 1);
        int[] affected = support.updateBatch(Arrays.asList(a, b), true, BatchMode.MULTI_VALUE);

        assertEquals("[1, 1]", Arrays.toString(affected));
        assertEquals(0, jdbc.batchSqls.size());
        assertEquals(2, jdbc.updateSqls.size());
        assertEquals("UPDATE t_batch_logic_user SET user_name=?,age=?,status=? WHERE id=? AND deleted=?",
                jdbc.updateSqls.get(0));
        assertEquals("UPDATE t_batch_logic_user SET user_name=?,status=? WHERE id=? AND deleted=?",
                jdbc.updateSqls.get(1));

        // 2 参默认模式遵循运行时配置（这里为 MULTI_VALUE）：逐条执行
        jdbc.updateResults.add(1);
        BatchLogicUser c = new BatchLogicUser(3L, "c", null, 1);
        int[] defaultResult = support.updateBatch(Collections.singletonList(c), true);
        assertEquals("[1]", Arrays.toString(defaultResult));
        assertEquals(3, jdbc.updateSqls.size());

        // 未命中主键返回 0，原样返回不抛异常
        jdbc.updateResults.add(0);
        BatchLogicUser missing = new BatchLogicUser(9L, "z", null, 1);
        int[] missingResult = support.updateBatch(Collections.singletonList(missing), true);
        assertEquals("[0]", Arrays.toString(missingResult));
    }

    @Test
    public void testDeleteBatch() {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate();
        jdbc.updateResults.add(2);
        LogicBatchSupport support = new LogicBatchSupport(jdbc, jdbcRuntime(BatchMode.JDBC_BATCH));

        BatchLogicUser a = new BatchLogicUser(1L, "a", null, null);
        BatchLogicUser b = new BatchLogicUser(2L, "b", null, null);
        assertEquals(2, support.deleteBatch(Arrays.asList(a, b)));

        // 提取主键统一走 deleteByIds：逻辑删除转 UPDATE 并写 delete_time
        assertEquals(1, jdbc.updateSqls.size());
        assertEquals("UPDATE t_batch_logic_user SET deleted=?, delete_time=? WHERE id IN (?,?) AND deleted=?",
                jdbc.updateSqls.get(0));
        Object[] args = jdbc.updateArgs.get(0);
        assertEquals(1, args[0]);
        assertTrue(args[1] instanceof LocalDateTime);
        assertEquals(1L, args[2]);
        assertEquals(2L, args[3]);
        assertEquals(0, args[4]);

        // 非法入参
        try {
            support.deleteBatch(Collections.<BatchLogicUser>emptyList());
            fail("empty collection should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("entities cannot be null or empty"), e.getMessage());
        }
        try {
            support.deleteBatch(Arrays.asList(a, null));
            fail("null entity should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("entities cannot contain null"), e.getMessage());
        }
        try {
            support.deleteBatch(Collections.singletonList(new BatchLogicUser(null, "x", null, null)));
            fail("null primary key should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("primary key cannot be null"), e.getMessage());
        }
    }

    @Test
    public void testDeleteBatchPhysicalDelete() {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate();
        jdbc.updateResults.add(2);
        PlainBatchSupport support = new PlainBatchSupport(jdbc, jdbcRuntime(BatchMode.JDBC_BATCH));

        assertEquals(2, support.deleteBatch(Arrays.asList(new BatchPlainUser(1L, null, null),
                new BatchPlainUser(2L, null, null))));
        assertEquals(1, jdbc.updateSqls.size());
        assertEquals("DELETE FROM t_batch_plain_user WHERE id IN (?,?)", jdbc.updateSqls.get(0));
        assertEquals(Arrays.asList(1L, 2L), Arrays.asList(jdbc.updateArgs.get(0)));
    }

    private static TinyJdbcRuntime jdbcRuntime(BatchMode mode) {
        return new TinyJdbcRuntime(false, "verify", null, false, null, null, null, mode, 1000);
    }

    private static class RecordingJdbcTemplate extends JdbcTemplate {
        private final List<String> updateSqls = new ArrayList<>();
        private final List<Object[]> updateArgs = new ArrayList<>();
        private final List<Integer> updateResults = new ArrayList<>();
        private final List<String> batchSqls = new ArrayList<>();
        private final List<List<Object[]>> batchArgsList = new ArrayList<>();
        private final List<int[]> batchResults = new ArrayList<>();

        @Override
        public int update(String sql, Object... args) {
            this.updateSqls.add(sql);
            this.updateArgs.add(args);
            if (!this.updateResults.isEmpty()) {
                return this.updateResults.remove(0);
            }
            return 1;
        }

        @Override
        public int[] batchUpdate(String sql, List<Object[]> batchArgs) {
            this.batchSqls.add(sql);
            List<Object[]> copy = new ArrayList<>();
            for (Object[] args : batchArgs) {
                copy.add(args);
            }
            this.batchArgsList.add(copy);
            if (!this.batchResults.isEmpty()) {
                return this.batchResults.remove(0);
            }
            int[] ones = new int[batchArgs.size()];
            Arrays.fill(ones, 1);
            return ones;
        }
    }

    private static class LogicBatchSupport extends AbstractSqlSupport<BatchLogicUser, Long> {
        private final JdbcTemplate jdbcTemplate;
        private final TinyJdbcRuntime runtime;

        private LogicBatchSupport(JdbcTemplate jdbcTemplate, TinyJdbcRuntime runtime) {
            this.jdbcTemplate = jdbcTemplate;
            this.runtime = runtime;
        }

        @Override protected JdbcTemplate getJdbcTemplate() { return this.jdbcTemplate; }
        @Override protected IPageHandle getPageHandle() { return null; }
        @Override protected List<SqlInterceptor> getSqlInterceptors() { return Collections.emptyList(); }
        @Override protected TinyJdbcRuntime getTinyJdbcRuntime() { return this.runtime; }
        @Override protected NamedParameterJdbcTemplate getNamedParameterJdbcTemplate() {
            return new NamedParameterJdbcTemplate(this.jdbcTemplate);
        }
    }

    private static class PlainBatchSupport extends AbstractSqlSupport<BatchPlainUser, Long> {
        private final JdbcTemplate jdbcTemplate;
        private final TinyJdbcRuntime runtime;

        private PlainBatchSupport(JdbcTemplate jdbcTemplate, TinyJdbcRuntime runtime) {
            this.jdbcTemplate = jdbcTemplate;
            this.runtime = runtime;
        }

        @Override protected JdbcTemplate getJdbcTemplate() { return this.jdbcTemplate; }
        @Override protected IPageHandle getPageHandle() { return null; }
        @Override protected List<SqlInterceptor> getSqlInterceptors() { return Collections.emptyList(); }
        @Override protected TinyJdbcRuntime getTinyJdbcRuntime() { return this.runtime; }
        @Override protected NamedParameterJdbcTemplate getNamedParameterJdbcTemplate() {
            return new NamedParameterJdbcTemplate(this.jdbcTemplate);
        }
    }
}
