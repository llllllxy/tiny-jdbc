package org.tinycloud.jdbc.verify;

import org.junit.Test;
import org.springframework.jdbc.core.JdbcTemplate;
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
import org.tinycloud.jdbc.support.BatchInsertSql;
import org.tinycloud.jdbc.support.SqlAssembler;
import org.tinycloud.jdbc.support.SqlProvider;
import org.tinycloud.jdbc.util.TableParserUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * 逻辑删除 SQL 组装测试：覆盖 SqlAssembler 全部 build* 方法、参数顺序与元数据校验。
 * <p>
 * 约定：SET 值 → WHERE 条件 → 逻辑删除条件 → HAVING 参数。
 * </p>
 */
public class LogicDeleteVerifyMain {

    private static TinyJdbcRuntime runtime() {
        return new TinyJdbcRuntime(false, "verify", null, false, null, null, null);
    }

    @Table("t_logic_user")
    public static class LogicUser {
        @Id(idType = IdType.INPUT)
        @Column("id")
        private Long id;
        @Column("user_name")
        private String userName;
        @Column("status")
        private Integer status;
        @Column("deleted")
        @LogicDelete
        private Integer deleted;

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public String getUserName() { return userName; }
        public void setUserName(String userName) { this.userName = userName; }
        public Integer getStatus() { return status; }
        public void setStatus(Integer status) { this.status = status; }
        public Integer getDeleted() { return deleted; }
        public void setDeleted(Integer deleted) { this.deleted = deleted; }
    }

    @Table("t_logic_str_user")
    public static class LogicStringUser {
        @Id(idType = IdType.INPUT)
        private Long id;
        @LogicDelete(value = "Y", notDeleteValue = "N")
        private String deletedFlag;

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public String getDeletedFlag() { return deletedFlag; }
        public void setDeletedFlag(String deletedFlag) { this.deletedFlag = deletedFlag; }
    }

    @Table("t_logic_bool_user")
    public static class LogicBoolUser {
        @Id(idType = IdType.INPUT)
        private Long id;
        @LogicDelete(value = "1", notDeleteValue = "0")
        private Boolean isDeleted;

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public Boolean getIsDeleted() { return isDeleted; }
        public void setIsDeleted(Boolean isDeleted) { this.isDeleted = isDeleted; }
    }

    @Table("t_logic_multi")
    public static class MultiLogicUser {
        @LogicDelete
        private Integer deleted;
        @LogicDelete
        private Integer removed;
    }

    @Table("t_logic_bad")
    public static class BadValueUser {
        @LogicDelete(value = "not-a-number")
        private Integer deleted;
    }

    private LogicUser user(Long id, String name, Integer status, Integer deleted) {
        LogicUser u = new LogicUser();
        u.setId(id);
        u.setUserName(name);
        u.setStatus(status);
        u.setDeleted(deleted);
        return u;
    }

    @Test
    public void testInsertAndBatchInsertSetNotDeleteValue() {
        SqlProvider single = SqlAssembler.buildInsertSql(user(1L, "alice", 1, null), true,
                new JdbcTemplate(), runtime());
        assertTrue(single.getSql().startsWith("INSERT INTO t_logic_user "));
        assertTrue(single.getSql().contains("deleted"));
        assertEquals(Arrays.asList(1L, "alice", 1, 0), single.getParameters());

        // 即使实体显式设了已删除值，插入也强制为未删除
        SqlProvider forced = SqlAssembler.buildInsertSql(user(1L, "alice", 1, 1), false,
                new JdbcTemplate(), runtime());
        assertEquals(Arrays.asList(1L, "alice", 1, 0), forced.getParameters());

        BatchInsertSql batch = SqlAssembler.buildBatchInsert(
                Arrays.asList(user(1L, "a", 1, null), user(2L, "b", 1, null)), true,
                new JdbcTemplate(), runtime());
        assertTrue(batch.getColumns().contains("deleted"));
        assertEquals(0, batch.getRows().get(0)[batch.getColumns().indexOf("deleted")]);
        assertEquals(0, batch.getRows().get(1)[batch.getColumns().indexOf("deleted")]);
    }

    @Test
    public void testSelectByIdAndByIds() {
        SqlProvider byId = SqlAssembler.buildSelectByIdSql(1L, LogicUser.class);
        assertEquals("SELECT id,user_name,status,deleted FROM t_logic_user WHERE id=? AND deleted=?", byId.getSql());
        assertEquals(Arrays.asList(1L, 0), byId.getParameters());

        SqlProvider byIds = SqlAssembler.buildSelectByIdsSql(LogicUser.class, new java.util.ArrayList<Object>(Arrays.asList(1L, 2L)));
        assertEquals("SELECT id,user_name,status,deleted FROM t_logic_user WHERE id IN (?,?) AND deleted=?", byIds.getSql());
        assertEquals(Arrays.asList(1L, 2L, 0), byIds.getParameters());
    }

    @Test
    public void testSelectByEntity() {
        SqlProvider withWhere = SqlAssembler.buildSelectSql(user(1L, "alice", 1, 1));
        assertTrue(withWhere.getSql().contains("WHERE id=? AND user_name=? AND status=? AND deleted=?"));
        assertEquals("实体上的 deleted 值不应重复产生条件", 4, withWhere.getParameters().size());
        assertEquals(Arrays.asList(1L, "alice", 1, 0), withWhere.getParameters());

        SqlProvider noWhere = SqlAssembler.buildSelectSql(new LogicUser());
        assertEquals("SELECT id,user_name,status,deleted FROM t_logic_user WHERE deleted=?", noWhere.getSql());
        assertEquals(Collections.singletonList(0), noWhere.getParameters());
    }

    @Test
    public void testCriteriaSelectAndHavingParameterOrder() {
        // 故意先 having 再 eq，验证参数顺序仍为 WHERE → 逻辑删除 → HAVING
        QueryCriteria<LogicUser> criteria = new QueryCriteria<LogicUser>()
                .having("COUNT(*) >= ?", 2)
                .eq("status", 1)
                .groupBy("dept_id");
        SqlProvider provider = SqlAssembler.buildSelectCriteriaSql(criteria, LogicUser.class);
        assertTrue(provider.getSql().contains("WHERE status = ? AND deleted=? GROUP BY dept_id HAVING COUNT(*) >= ?"));
        assertEquals(Arrays.asList(1, 0, 2), provider.getParameters());

        LambdaQueryCriteria<LogicUser> lambda = new LambdaQueryCriteria<LogicUser>()
                .having("COUNT(*) >= ?", 3)
                .eq(LogicUser::getStatus, 1)
                .groupBy(LogicUser::getStatus);
        SqlProvider lambdaProvider = SqlAssembler.buildSelectLambdaCriteriaSql(lambda, LogicUser.class);
        assertTrue(lambdaProvider.getSql().contains("WHERE status = ? AND deleted=?"));
        assertEquals(Arrays.asList(1, 0, 3), lambdaProvider.getParameters());
    }

    @Test
    public void testCountCriteriaAndPaginateReuseIsIdempotent() {
        QueryCriteria<LogicUser> criteria = new QueryCriteria<LogicUser>()
                .eq("status", 1).having("COUNT(*) >= ?", 2).groupBy("dept_id");
        SqlProvider count = SqlAssembler.buildSelectCountCriteriaSql(criteria, LogicUser.class);
        assertTrue(count.getSql().contains("WHERE status = ? AND deleted=? GROUP BY dept_id HAVING COUNT(*) >= ?"));
        assertEquals(Arrays.asList(1, 0, 2), count.getParameters());

        // 同一 criteria 被 count + data 复用时，逻辑删除条件只追加一次
        SqlProvider data = SqlAssembler.buildSelectCriteriaSql(criteria, LogicUser.class);
        int removedChars = data.getSql().length() - data.getSql().replace("deleted=?", "").length();
        assertEquals("同一 criteria 复用时逻辑删除条件只应出现一次", 9, removedChars);
        assertEquals(Arrays.asList(1, 0, 2), data.getParameters());

        LambdaQueryCriteria<LogicUser> lambdaCount = new LambdaQueryCriteria<LogicUser>()
                .eq(LogicUser::getStatus, 1);
        SqlProvider lambdaProvider = SqlAssembler.buildSelectCountLambdaCriteriaSql(lambdaCount, LogicUser.class);
        assertEquals("SELECT COUNT(*) FROM t_logic_user WHERE status = ? AND deleted=?", lambdaProvider.getSql());
        assertEquals(Arrays.asList(1, 0), lambdaProvider.getParameters());
    }

    @Test
    public void testUpdateByIdAndByCriteria() {
        SqlProvider byId = SqlAssembler.buildUpdateByIdSql(user(1L, "bob", 2, 1), true);
        assertEquals("UPDATE t_logic_user SET user_name=?,status=? WHERE id=? AND deleted=?", byId.getSql());
        assertEquals(Arrays.asList("bob", 2, 1L, 0), byId.getParameters());

        UpdateCriteria<LogicUser> criteria = new UpdateCriteria<LogicUser>()
                .set("status", 0).eq("user_name", "alice");
        SqlProvider byCriteria = SqlAssembler.buildUpdateByCriteriaSql(criteria, LogicUser.class);
        assertEquals("UPDATE t_logic_user SET status = ? WHERE user_name = ? AND deleted=?", byCriteria.getSql());
        assertEquals(Arrays.asList(0, "alice", 0), byCriteria.getParameters());

        LambdaUpdateCriteria<LogicUser> lambda = new LambdaUpdateCriteria<LogicUser>()
                .set(LogicUser::getStatus, 1).eq(LogicUser::getUserName, "bob");
        SqlProvider byLambda = SqlAssembler.buildUpdateByLambdaCriteriaSql(lambda, LogicUser.class);
        assertTrue(byLambda.getSql().contains("WHERE user_name = ? AND deleted=?"));
        assertEquals(Arrays.asList(1, "bob", 0), byLambda.getParameters());
    }

    @Test
    public void testDeleteByIdAndByIdsBecomeUpdate() {
        SqlProvider byId = SqlAssembler.buildDeleteByIdSql(1L, LogicUser.class);
        assertEquals("UPDATE t_logic_user SET deleted=? WHERE id=? AND deleted=?", byId.getSql());
        assertEquals(Arrays.asList(1, 1L, 0), byId.getParameters());

        SqlProvider byIds = SqlAssembler.buildDeleteByIdsSql(LogicUser.class, new java.util.ArrayList<Object>(Arrays.asList(1L, 2L)));
        assertEquals("UPDATE t_logic_user SET deleted=? WHERE id IN (?,?) AND deleted=?", byIds.getSql());
        assertEquals(Arrays.asList(1, 1L, 2L, 0), byIds.getParameters());
    }

    @Test
    public void testDeleteByEntityAndCriteriaBecomeUpdate() {
        SqlProvider byEntity = SqlAssembler.buildDeleteSql(user(1L, "alice", 1, 0));
        assertEquals("UPDATE t_logic_user SET deleted=? WHERE id=? AND user_name=? AND status=? AND deleted=?",
                byEntity.getSql());
        assertEquals(Arrays.asList(1, 1L, "alice", 1, 0), byEntity.getParameters());

        UpdateCriteria<LogicUser> criteria = new UpdateCriteria<LogicUser>().eq("status", 0);
        SqlProvider byCriteria = SqlAssembler.buildDeleteCriteriaSql(criteria, LogicUser.class);
        assertEquals("UPDATE t_logic_user SET deleted=? WHERE status = ? AND deleted=?", byCriteria.getSql());
        assertEquals(Arrays.asList(1, 0, 0), byCriteria.getParameters());

        LambdaUpdateCriteria<LogicUser> lambda = new LambdaUpdateCriteria<LogicUser>().eq(LogicUser::getStatus, 0);
        SqlProvider byLambda = SqlAssembler.buildDeleteLambdaCriteriaSql(lambda, LogicUser.class);
        assertEquals("UPDATE t_logic_user SET deleted=? WHERE status = ? AND deleted=?", byLambda.getSql());
        assertEquals(Arrays.asList(1, 0, 0), byLambda.getParameters());
    }

    @Test
    public void testCustomValuesAndFieldTypeConversion() {
        assertTrue(TableParserUtils.getTableInfo(LogicStringUser.class).isLogicDelete());
        assertEquals("deleted_flag", TableParserUtils.getTableInfo(LogicStringUser.class).getLogicDeleteColumn());
        assertEquals("Y", TableParserUtils.getTableInfo(LogicStringUser.class).getLogicDeleteValue());
        assertEquals("N", TableParserUtils.getTableInfo(LogicStringUser.class).getLogicNotDeleteValue());
        assertEquals(Arrays.asList("Y", 1L, "N"),
                SqlAssembler.buildDeleteByIdSql(1L, LogicStringUser.class).getParameters());

        assertTrue(Boolean.TRUE.equals(TableParserUtils.getTableInfo(LogicBoolUser.class).getLogicDeleteValue()));
        assertTrue(Boolean.FALSE.equals(TableParserUtils.getTableInfo(LogicBoolUser.class).getLogicNotDeleteValue()));
        assertEquals(Arrays.asList(Boolean.TRUE, 1L, Boolean.FALSE),
                SqlAssembler.buildDeleteByIdSql(1L, LogicBoolUser.class).getParameters());
    }

    @Test
    public void testInvalidLogicDeleteMetadataThrows() {
        try {
            TableParserUtils.getTableInfo(MultiLogicUser.class);
            fail("multiple @LogicDelete should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("Only one @LogicDelete"));
        }
        try {
            TableParserUtils.getTableInfo(BadValueUser.class);
            fail("invalid numeric @LogicDelete value should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("Invalid @LogicDelete value"));
        }
    }

    @Test
    public void testEntityWithoutLogicDeleteIsUnchanged() {
        SqlProvider byId = SqlAssembler.buildSelectByIdSql(1L, VerifyDemoEntity.class);
        assertFalse(byId.getSql().contains("deleted"));
        assertEquals(Collections.singletonList(1L), byId.getParameters());

        SqlProvider delete = SqlAssembler.buildDeleteByIdSql(1L, VerifyDemoEntity.class);
        assertTrue(delete.getSql().startsWith("DELETE FROM "));
        assertEquals(Collections.singletonList(1L), delete.getParameters());
    }
}
