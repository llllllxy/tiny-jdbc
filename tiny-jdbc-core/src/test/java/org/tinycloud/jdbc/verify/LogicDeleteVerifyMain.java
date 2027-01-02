package org.tinycloud.jdbc.verify;

import org.junit.jupiter.api.Test;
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
import org.tinycloud.jdbc.sql.SQL;
import org.tinycloud.jdbc.support.BatchInsertSql;
import org.tinycloud.jdbc.support.SqlAssembler;
import org.tinycloud.jdbc.support.SqlProvider;
import org.tinycloud.jdbc.util.TableInfo;
import org.tinycloud.jdbc.util.TableParserUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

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

    @Table("t_logic_excluded")
    public static class ExcludedLogicDeleteUser {
        @Id(idType = IdType.INPUT)
        private Long id;
        @Column(exist = false)
        @LogicDelete
        private Integer deleted;
    }

    @Table("t_logic_time")
    public static class LogicTimeUser {
        @Id(idType = IdType.INPUT)
        @Column("id")
        private Long id;
        @Column("status")
        private Integer status;
        @Column("deleted")
        @LogicDelete(deleteTimeField = "deleteTime")
        private Integer deleted;
        @Column("delete_time")
        private LocalDateTime deleteTime;

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public Integer getStatus() { return status; }
        public void setStatus(Integer status) { this.status = status; }
        public Integer getDeleted() { return deleted; }
        public void setDeleted(Integer deleted) { this.deleted = deleted; }
        public LocalDateTime getDeleteTime() { return deleteTime; }
        public void setDeleteTime(LocalDateTime deleteTime) { this.deleteTime = deleteTime; }
    }

    @Table("t_logic_time_date")
    public static class LogicDateUser {
        @Id(idType = IdType.INPUT)
        @Column("id")
        private Long id;
        @Column("deleted")
        @LogicDelete(deleteTimeField = "deleteTime")
        private Integer deleted;
        @Column("delete_time")
        private java.util.Date deleteTime;
    }

    @Table("t_logic_time_long")
    public static class LogicLongTimeUser {
        @Id(idType = IdType.INPUT)
        @Column("id")
        private Long id;
        @Column("deleted")
        @LogicDelete(deleteTimeField = "deleteTime")
        private Integer deleted;
        @Column("delete_time")
        private Long deleteTime;
    }

    @Table("t_logic_time_int")
    public static class LogicIntTimeUser {
        @Id(idType = IdType.INPUT)
        @Column("id")
        private Long id;
        @Column("deleted")
        @LogicDelete(deleteTimeField = "deleteTime")
        private Integer deleted;
        @Column("delete_time")
        private Integer deleteTime;
    }

    @Table("t_logic_time_missing")
    public static class MissingTimeFieldUser {
        @Column("deleted")
        @LogicDelete(deleteTimeField = "notExist")
        private Integer deleted;
    }

    @Table("t_logic_time_same")
    public static class SameFieldTimeUser {
        @Column("deleted")
        @LogicDelete(deleteTimeField = "deleted")
        private Integer deleted;
    }

    @Table("t_logic_time_excluded")
    public static class ExcludedTimeFieldUser {
        @Column("deleted")
        @LogicDelete(deleteTimeField = "deleteTime")
        private Integer deleted;
        @Column(exist = false)
        private LocalDateTime deleteTime;
    }

    @Table("t_logic_time_bad_type")
    public static class BadTimeTypeUser {
        @Column("deleted")
        @LogicDelete(deleteTimeField = "deleteTime")
        private Integer deleted;
        @Column("delete_time")
        private String deleteTime;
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
        LogicUser inserted = user(1L, "alice", 1, null);
        SqlProvider single = SqlAssembler.buildInsertSql(inserted, true,
                new JdbcTemplate(), runtime());
        assertTrue(single.getSql().startsWith("INSERT INTO t_logic_user "));
        assertTrue(single.getSql().contains("deleted"));
        assertEquals(Arrays.asList(1L, "alice", 1, 0), single.getParameters());
        assertEquals(Integer.valueOf(0), inserted.getDeleted(), "插入应回写未删除值到实体");

        // 即使实体显式设了已删除值，插入也强制为未删除并回写
        LogicUser forcedUser = user(1L, "alice", 1, 1);
        SqlProvider forced = SqlAssembler.buildInsertSql(forcedUser, false,
                new JdbcTemplate(), runtime());
        assertEquals(Arrays.asList(1L, "alice", 1, 0), forced.getParameters());
        assertEquals(Integer.valueOf(0), forcedUser.getDeleted(), "显式设置的已删除值应被覆盖回写");

        LogicUser batchA = user(1L, "a", 1, null);
        LogicUser batchB = user(2L, "b", 1, 1);
        BatchInsertSql batch = SqlAssembler.buildBatchInsert(
                Arrays.asList(batchA, batchB), true,
                new JdbcTemplate(), runtime());
        assertTrue(batch.getColumns().contains("deleted"));
        assertEquals(0, batch.getRows().get(0)[batch.getColumns().indexOf("deleted")]);
        assertEquals(0, batch.getRows().get(1)[batch.getColumns().indexOf("deleted")]);
        assertEquals(Integer.valueOf(0), batchA.getDeleted(), "批量插入每行都应回写未删除值");
        assertEquals(Integer.valueOf(0), batchB.getDeleted(), "批量插入每行都应回写未删除值");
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
        assertEquals(4, withWhere.getParameters().size(), "实体上的 deleted 值不应重复产生条件");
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
        assertTrue(provider.getSql().contains("WHERE (status = ?) AND deleted=? GROUP BY dept_id HAVING COUNT(*) >= ?"));
        assertEquals(Arrays.asList(1, 0, 2), provider.getParameters());

        LambdaQueryCriteria<LogicUser> lambda = new LambdaQueryCriteria<LogicUser>()
                .having("COUNT(*) >= ?", 3)
                .eq(LogicUser::getStatus, 1)
                .groupBy(LogicUser::getStatus);
        SqlProvider lambdaProvider = SqlAssembler.buildSelectLambdaCriteriaSql(lambda, LogicUser.class);
        assertTrue(lambdaProvider.getSql().contains("WHERE (status = ?) AND deleted=?"));
        assertEquals(Arrays.asList(1, 0, 3), lambdaProvider.getParameters());
    }

    @Test
    public void testCountCriteriaAndPaginateReuseIsIdempotent() {
        QueryCriteria<LogicUser> criteria = new QueryCriteria<LogicUser>()
                .eq("status", 1).having("COUNT(*) >= ?", 2).groupBy("dept_id");
        SqlProvider count = SqlAssembler.buildSelectCountCriteriaSql(criteria, LogicUser.class);
        assertTrue(count.getSql().contains("WHERE (status = ?) AND deleted=? GROUP BY dept_id HAVING COUNT(*) >= ?"));
        assertEquals(Arrays.asList(1, 0, 2), count.getParameters());

        // 同一 criteria 被 count + data 复用时，逻辑删除条件只追加一次
        SqlProvider data = SqlAssembler.buildSelectCriteriaSql(criteria, LogicUser.class);
        int removedChars = data.getSql().length() - data.getSql().replace("deleted=?", "").length();
        assertEquals(9, removedChars, "同一 criteria 复用时逻辑删除条件只应出现一次");
        assertEquals(Arrays.asList(1, 0, 2), data.getParameters());

        LambdaQueryCriteria<LogicUser> lambdaCount = new LambdaQueryCriteria<LogicUser>()
                .eq(LogicUser::getStatus, 1);
        SqlProvider lambdaProvider = SqlAssembler.buildSelectCountLambdaCriteriaSql(lambdaCount, LogicUser.class);
        assertEquals("SELECT COUNT(*) FROM t_logic_user WHERE (status = ?) AND deleted=?", lambdaProvider.getSql());
        assertEquals(Arrays.asList(1, 0), lambdaProvider.getParameters());
    }

    @Test
    public void testGroupByHavingOrderByLimitKeepsLogicDeleteBeforeHaving() {
        // 逻辑删除条件必须落在 WHERE 段末尾（GROUP BY / HAVING 之前）
        QueryCriteria<LogicUser> criteria = new QueryCriteria<LogicUser>()
                .select("status")
                .eq("status", 1)
                .groupBy("status")
                .having("COUNT(*) >= ?", 2)
                .orderByDesc("status")
                .last("LIMIT 10");
        SqlProvider data = SqlAssembler.buildSelectCriteriaSql(criteria, LogicUser.class);
        assertTrue(data.getSql().contains("WHERE (status = ?) AND deleted=? GROUP BY status HAVING COUNT(*) >= ? ORDER BY status DESC LIMIT 10"), data.getSql());
        assertEquals(Arrays.asList(1, 0, 2), data.getParameters());

        // 同一 criteria 再算 COUNT：走分组子查询，deleted 只追加一次，参数顺序 WHERE → deleted → HAVING
        SqlProvider count = SqlAssembler.buildSelectCountCriteriaSql(criteria, LogicUser.class);
        assertTrue(count.getSql().contains("SELECT COUNT(*) FROM (SELECT 1 FROM t_logic_user WHERE (status = ?) AND deleted=? GROUP BY status HAVING COUNT(*) >= ?) tiny_jdbc_count"), count.getSql());
        assertEquals(Arrays.asList(1, 0, 2), count.getParameters());
    }

    @Test
    public void testUpdateByIdAndByCriteria() {
        SqlProvider byId = SqlAssembler.buildUpdateByIdSql(user(1L, "bob", 2, 1), true);
        assertEquals("UPDATE t_logic_user SET user_name=?,status=? WHERE id=? AND deleted=?", byId.getSql());
        assertEquals(Arrays.asList("bob", 2, 1L, 0), byId.getParameters());

        UpdateCriteria<LogicUser> criteria = new UpdateCriteria<LogicUser>()
                .set("status", 0).eq("user_name", "alice");
        SqlProvider byCriteria = SqlAssembler.buildUpdateByCriteriaSql(criteria, LogicUser.class);
        assertEquals("UPDATE t_logic_user SET status = ? WHERE (user_name = ?) AND deleted=?", byCriteria.getSql());
        assertEquals(Arrays.asList(0, "alice", 0), byCriteria.getParameters());

        LambdaUpdateCriteria<LogicUser> lambda = new LambdaUpdateCriteria<LogicUser>()
                .set(LogicUser::getStatus, 1).eq(LogicUser::getUserName, "bob");
        SqlProvider byLambda = SqlAssembler.buildUpdateByLambdaCriteriaSql(lambda, LogicUser.class);
        assertTrue(byLambda.getSql().contains("WHERE (user_name = ?) AND deleted=?"));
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
        assertEquals("UPDATE t_logic_user SET deleted=? WHERE (status = ?) AND deleted=?", byCriteria.getSql());
        assertEquals(Arrays.asList(1, 0, 0), byCriteria.getParameters());

        LambdaUpdateCriteria<LogicUser> lambda = new LambdaUpdateCriteria<LogicUser>().eq(LogicUser::getStatus, 0);
        SqlProvider byLambda = SqlAssembler.buildDeleteLambdaCriteriaSql(lambda, LogicUser.class);
        assertEquals("UPDATE t_logic_user SET deleted=? WHERE (status = ?) AND deleted=?", byLambda.getSql());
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

    @Test
    public void testOrConditionIsParenthesizedBeforeLogicDelete() {
        // 顶层 OR：用户条件必须整体加括号，否则 `a OR b AND deleted=?` 按优先级会变成 `a OR (b AND deleted=?)`，
        // 已删除数据仍会被查出来 / 更新到（对应 2.1.0 审查发现的 P0-1）
        QueryCriteria<LogicUser> criteria = new QueryCriteria<LogicUser>()
                .eq("status", 1).or().eq("status", 2);
        SqlProvider select = SqlAssembler.buildSelectCriteriaSql(criteria, LogicUser.class);
        assertTrue(select.getSql().contains("WHERE (status = ? OR status = ?) AND deleted=?"), select.getSql());
        assertEquals(Arrays.asList(1, 2, 0), select.getParameters());

        SqlProvider count = SqlAssembler.buildSelectCountCriteriaSql(criteria, LogicUser.class);
        assertTrue(count.getSql().contains("WHERE (status = ? OR status = ?) AND deleted=?"), count.getSql());
        assertEquals(Arrays.asList(1, 2, 0), count.getParameters());

        UpdateCriteria<LogicUser> update = new UpdateCriteria<LogicUser>()
                .set("user_name", "z").eq("status", 1).or().eq("status", 2);
        SqlProvider updateSql = SqlAssembler.buildUpdateByCriteriaSql(update, LogicUser.class);
        assertTrue(updateSql.getSql().contains("WHERE (status = ? OR status = ?) AND deleted=?"), updateSql.getSql());
        assertEquals(Arrays.asList("z", 1, 2, 0), updateSql.getParameters());

        UpdateCriteria<LogicUser> delete = new UpdateCriteria<LogicUser>()
                .eq("status", 1).or().eq("status", 2);
        SqlProvider deleteSql = SqlAssembler.buildDeleteCriteriaSql(delete, LogicUser.class);
        assertTrue(deleteSql.getSql().contains("WHERE (status = ? OR status = ?) AND deleted=?"), deleteSql.getSql());
        assertEquals(Arrays.asList(1, 1, 2, 0), deleteSql.getParameters());
    }

    @Test
    public void testNestedGroupWithLogicDelete() {
        QueryCriteria<LogicUser> criteria = new QueryCriteria<LogicUser>()
                .eq("status", 1)
                .and(c -> c.eq("user_name", "a").or().eq("user_name", "b"));
        SqlProvider provider = SqlAssembler.buildSelectCriteriaSql(criteria, LogicUser.class);
        assertTrue(provider.getSql().contains("AND deleted=?"), provider.getSql());
        // 逻辑删除条件必须在嵌套块之外，且整个用户条件被包在括号内
        assertTrue(provider.getSql().contains("WHERE (status = ? AND ("), provider.getSql());
        assertEquals(Arrays.asList(1, "a", "b", 0), provider.getParameters());
    }

    @Test
    public void testEmptyCriteriaUpdateAndDeleteRejected() {
        // 逻辑删除条件不能替代用户条件：空条件构造器必须仍然被「禁止全表操作」拦下（对应 2.1.0 审查发现的 P0-2）
        try {
            SqlAssembler.buildDeleteCriteriaSql(new UpdateCriteria<LogicUser>(), LogicUser.class);
            fail("delete with empty criteria should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("can not null or empty"));
        }
        try {
            SqlAssembler.buildDeleteLambdaCriteriaSql(new LambdaUpdateCriteria<LogicUser>(), LogicUser.class);
            fail("lambda delete with empty criteria should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("can not null or empty"));
        }
        try {
            SqlAssembler.buildUpdateByCriteriaSql(new UpdateCriteria<LogicUser>().set("status", 1), LogicUser.class);
            fail("update without where condition should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("can not null or empty"));
        }
        try {
            SqlAssembler.buildUpdateByLambdaCriteriaSql(
                    new LambdaUpdateCriteria<LogicUser>().set(LogicUser::getStatus, 1), LogicUser.class);
            fail("lambda update without where condition should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("can not null or empty"));
        }
    }

    @Test
    public void testLogicDeleteOnNonPersistentFieldRejected() {
        try {
            TableParserUtils.getTableInfo(ExcludedLogicDeleteUser.class);
            fail("@LogicDelete on @Column(exist = false) field should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("exist = false"));
        }
    }

    @Test
    public void testSqlBuilderLogicDeleteOptInSingleTable() {
        // select：用户条件（含 OR）整体加括号，再追加 AND deleted = ?
        SqlProvider select = SQL.table(LogicUser.class).select()
                .where(c -> c.eq("status", 1).or().eq("status", 2))
                .logicDelete().toSqlProvider();
        assertEquals("SELECT * FROM t_logic_user WHERE (status = ? OR status = ?) AND deleted = ?", select.getSql());
        assertEquals(Arrays.asList(1, 2, 0), select.getParameters());

        // select 无 where：只补逻辑删除条件
        SqlProvider noWhere = SQL.table(LogicUser.class).select().logicDelete().toSqlProvider();
        assertEquals("SELECT * FROM t_logic_user WHERE deleted = ?", noWhere.getSql());
        assertEquals(Collections.singletonList(0), noWhere.getParameters());

        // 带表别名：逻辑删除条件用别名限定
        SqlProvider aliased = SQL.table(LogicUser.class, "u").select()
                .where(c -> c.eq("status", 1)).logicDelete().toSqlProvider();
        assertEquals("SELECT * FROM t_logic_user u WHERE (status = ?) AND u.deleted = ?", aliased.getSql());
        assertEquals(Arrays.asList(1, 0), aliased.getParameters());

        // update
        SqlProvider update = SQL.table(LogicUser.class).update().set("status", 2)
                .where(c -> c.eq("id", 1L)).logicDelete().toSqlProvider();
        assertEquals("UPDATE t_logic_user SET status = ? WHERE (id = ?) AND deleted = ?", update.getSql());
        assertEquals(Arrays.asList(2, 1L, 0), update.getParameters());

        // delete
        SqlProvider delete = SQL.table(LogicUser.class).delete()
                .where(c -> c.eq("status", 1)).logicDelete().toSqlProvider();
        assertEquals("DELETE FROM t_logic_user WHERE (status = ?) AND deleted = ?", delete.getSql());
        assertEquals(Arrays.asList(1, 0), delete.getParameters());

        // 未调用 logicDelete() 时行为不变（不自动追加条件）
        SqlProvider plain = SQL.table(LogicUser.class).select()
                .where(c -> c.eq("status", 1)).toSqlProvider();
        assertEquals("SELECT * FROM t_logic_user WHERE status = ?", plain.getSql());
        assertEquals(Collections.singletonList(1), plain.getParameters());
    }

    @Test
    public void testSqlBuilderLogicDeleteRejectsUnsupportedScenes() {
        // JOIN
        try {
            SQL.table(LogicUser.class).select()
                    .leftJoin("t_dept", "d").on("dept_id", "id")
                    .where(c -> c.eq("status", 1)).logicDelete();
            fail("logicDelete() + JOIN should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("single-table SELECT / UPDATE / DELETE"), e.getMessage());
        }

        // UNION：先 logicDelete() 再 union，渲染时拒绝
        try {
            SQL<LogicUser> a = SQL.table(LogicUser.class).select()
                    .where(c -> c.eq("status", 1)).logicDelete();
            a.union(SQL.table(LogicUser.class).select().where(c -> c.eq("status", 2)));
            a.toSql();
            fail("logicDelete() + UNION should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("UNION are not supported"), e.getMessage());
        }

        // FROM 子查询
        try {
            SQL.table(LogicUser.class).select("t.id")
                    .from(SQL.table(LogicUser.class).select("id"), "t")
                    .logicDelete();
            fail("logicDelete() + from(subQuery) should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("FROM(sub-query)"), e.getMessage());
        }

        // INSERT
        try {
            SQL.table(LogicUser.class).insert("status").values(1).logicDelete();
            fail("logicDelete() + INSERT should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("does not support INSERT"), e.getMessage());
        }

        // 字符串表名：没有实体元数据
        try {
            SQL.table("t_logic_user").select().logicDelete();
            fail("logicDelete() with string table should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("SQL.table(EntityClass)"), e.getMessage());
        }

        // 无 @LogicDelete 的实体
        try {
            SQL.table(VerifyDemoEntity.class).select().logicDelete();
            fail("logicDelete() on entity without @LogicDelete should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("not annotated with @LogicDelete"), e.getMessage());
        }

        // update / delete 仍要求用户给出 WHERE（不因 logicDelete() 放行全表）
        try {
            SQL.table(LogicUser.class).update().set("status", 1).logicDelete().toSql();
            fail("update without WHERE should still be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("requires a WHERE clause"), e.getMessage());
        }
        try {
            SQL.table(LogicUser.class).delete().logicDelete().toSql();
            fail("delete without WHERE should still be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("requires a WHERE clause"), e.getMessage());
        }
    }

    @Test
    public void testLogicDeleteTimeSetOnAllDeletePaths() {
        TableInfo info = TableParserUtils.getTableInfo(LogicTimeUser.class);
        assertTrue(info.hasLogicDeleteTime());
        assertEquals("delete_time", info.getLogicDeleteTimeColumn());
        assertEquals(LocalDateTime.class, info.getLogicDeleteTimeType());

        // deleteById
        SqlProvider byId = SqlAssembler.buildDeleteByIdSql(1L, LogicTimeUser.class);
        assertEquals("UPDATE t_logic_time SET deleted=?, delete_time=? WHERE id=? AND deleted=?", byId.getSql());
        assertEquals(4, byId.getParameters().size());
        assertEquals(1, byId.getParameters().get(0));
        assertTrue(byId.getParameters().get(1) instanceof LocalDateTime);
        assertEquals(1L, byId.getParameters().get(2));
        assertEquals(0, byId.getParameters().get(3));

        // deleteByIds
        SqlProvider byIds = SqlAssembler.buildDeleteByIdsSql(LogicTimeUser.class,
                new ArrayList<Object>(Arrays.asList(1L, 2L)));
        assertEquals("UPDATE t_logic_time SET deleted=?, delete_time=? WHERE id IN (?,?) AND deleted=?",
                byIds.getSql());
        assertEquals(1, byIds.getParameters().get(0));
        assertTrue(byIds.getParameters().get(1) instanceof LocalDateTime);
        assertEquals(1L, byIds.getParameters().get(2));
        assertEquals(2L, byIds.getParameters().get(3));
        assertEquals(0, byIds.getParameters().get(4));

        // delete(entity)
        LogicTimeUser entity = new LogicTimeUser();
        entity.setId(1L);
        entity.setStatus(3);
        SqlProvider byEntity = SqlAssembler.buildDeleteSql(entity);
        assertEquals("UPDATE t_logic_time SET deleted=?, delete_time=? WHERE id=? AND status=? AND deleted=?",
                byEntity.getSql());
        assertEquals(1, byEntity.getParameters().get(0));
        assertTrue(byEntity.getParameters().get(1) instanceof LocalDateTime);
        assertEquals(1L, byEntity.getParameters().get(2));
        assertEquals(3, byEntity.getParameters().get(3));
        assertEquals(0, byEntity.getParameters().get(4));

        // delete(criteria)
        UpdateCriteria<LogicTimeUser> criteria = new UpdateCriteria<LogicTimeUser>().eq("status", 1);
        SqlProvider byCriteria = SqlAssembler.buildDeleteCriteriaSql(criteria, LogicTimeUser.class);
        assertEquals("UPDATE t_logic_time SET deleted=?, delete_time=? WHERE (status = ?) AND deleted=?",
                byCriteria.getSql());
        assertEquals(1, byCriteria.getParameters().get(0));
        assertTrue(byCriteria.getParameters().get(1) instanceof LocalDateTime);
        assertEquals(1, byCriteria.getParameters().get(2));
        assertEquals(0, byCriteria.getParameters().get(3));

        // delete(lambda criteria)
        LambdaUpdateCriteria<LogicTimeUser> lambda = new LambdaUpdateCriteria<LogicTimeUser>()
                .eq(LogicTimeUser::getStatus, 1);
        SqlProvider byLambda = SqlAssembler.buildDeleteLambdaCriteriaSql(lambda, LogicTimeUser.class);
        assertEquals("UPDATE t_logic_time SET deleted=?, delete_time=? WHERE (status = ?) AND deleted=?",
                byLambda.getSql());
        assertTrue(byLambda.getParameters().get(1) instanceof LocalDateTime);
    }

    @Test
    public void testLogicDeleteTimeSupportedFieldTypes() {
        assertTrue(TableParserUtils.getTableInfo(LogicTimeUser.class).nowLogicDeleteTimeValue() instanceof LocalDateTime);
        assertTrue(TableParserUtils.getTableInfo(LogicDateUser.class).nowLogicDeleteTimeValue() instanceof java.util.Date);
        assertTrue(TableParserUtils.getTableInfo(LogicLongTimeUser.class).nowLogicDeleteTimeValue() instanceof Long);
        assertTrue(TableParserUtils.getTableInfo(LogicIntTimeUser.class).nowLogicDeleteTimeValue() instanceof Integer);

        // 各类型删除时把对应类型的值放在 SET 的第二个参数
        assertTrue(SqlAssembler.buildDeleteByIdSql(1L, LogicDateUser.class)
                .getParameters().get(1) instanceof java.util.Date);
        assertTrue(SqlAssembler.buildDeleteByIdSql(1L, LogicLongTimeUser.class)
                .getParameters().get(1) instanceof Long);
        assertTrue(SqlAssembler.buildDeleteByIdSql(1L, LogicIntTimeUser.class)
                .getParameters().get(1) instanceof Integer);
        assertEquals("UPDATE t_logic_time_int SET deleted=?, delete_time=? WHERE id=? AND deleted=?",
                SqlAssembler.buildDeleteByIdSql(1L, LogicIntTimeUser.class).getSql());
    }

    @Test
    public void testLogicDeleteTimeFieldSkippedInUpdateById() {
        LogicTimeUser entity = new LogicTimeUser();
        entity.setId(1L);
        entity.setStatus(2);
        entity.setDeleteTime(LocalDateTime.of(2020, 1, 1, 0, 0));
        SqlProvider provider = SqlAssembler.buildUpdateByIdSql(entity, false);
        assertEquals("UPDATE t_logic_time SET status=? WHERE id=? AND deleted=?", provider.getSql());
        assertEquals(Arrays.asList(2, 1L, 0), provider.getParameters());
    }

    @Test
    public void testLogicDeleteTimeMetadataValidation() {
        try {
            TableParserUtils.getTableInfo(MissingTimeFieldUser.class);
            fail("deleteTimeField not found should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("not found"));
        }
        try {
            TableParserUtils.getTableInfo(SameFieldTimeUser.class);
            fail("deleteTimeField same as logic delete field should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("cannot be the same field"));
        }
        try {
            TableParserUtils.getTableInfo(ExcludedTimeFieldUser.class);
            fail("deleteTimeField on @Column(exist = false) field should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("exist = false"));
        }
        try {
            TableParserUtils.getTableInfo(BadTimeTypeUser.class);
            fail("unsupported logic delete time field type should be rejected");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("Unsupported logic delete time field type"));
        }
    }

    @Test
    public void testSqlBuilderLogicDeleteWithConditionSubqueries() {
        // 条件子查询允许：主表追加逻辑删除条件，参数顺序为主表条件 → 逻辑删除值 → 子查询参数
        SqlProvider in = SQL.table(LogicUser.class).logicDelete().select()
                .where(c -> c.in("id", SQL.table("t_other").select("user_id").where(c2 -> c2.eq("x", 9))))
                .toSqlProvider();
        assertEquals("SELECT * FROM t_logic_user WHERE (id IN (SELECT user_id FROM t_other WHERE x = ?)) AND deleted = ?",
                in.getSql());
        assertEquals(Arrays.asList(9, 0), in.getParameters());

        SqlProvider exists = SQL.table(LogicUser.class).logicDelete().select()
                .where(c -> c.eq("status", 1).exists(SQL.table("t_other").select("id").where(c2 -> c2.eq("y", 8))))
                .toSqlProvider();
        assertTrue(exists.getSql().contains("AND deleted = ?"));
        assertEquals(Arrays.asList(1, 8, 0), exists.getParameters());

        SqlProvider aliased = SQL.table(LogicUser.class, "u").logicDelete().select()
                .where(c -> c.eq("status", 1))
                .toSqlProvider();
        assertEquals("SELECT * FROM t_logic_user u WHERE (status = ?) AND u.deleted = ?", aliased.getSql());
        assertEquals(Arrays.asList(1, 0), aliased.getParameters());
    }

    @Test
    public void testSqlBuilderLogicDeleteWithTailClausesAndPhysicalDelete() {
        SqlProvider full = SQL.table(LogicUser.class).logicDelete().select()
                .where(c -> c.eq("status", 1).or().eq("status", 2))
                .groupBy("status")
                .having(c -> c.ge("status", 1))
                .orderBy("id")
                .limit(5)
                .toSqlProvider();
        assertTrue(full.getSql().contains("WHERE (status = ? OR status = ?) AND deleted = ?"));
        assertTrue(full.getSql().indexOf("deleted = ?") < full.getSql().indexOf("HAVING"));
        assertEquals(Arrays.asList(1, 2, 0, 1), full.getParameters());

        // 明确记录当前设计：logicDelete() 只过滤，delete() 仍是物理 DELETE
        SqlProvider delete = SQL.table(LogicUser.class).logicDelete().delete()
                .where(c -> c.eq("status", 1))
                .toSqlProvider();
        assertEquals("DELETE FROM t_logic_user WHERE (status = ?) AND deleted = ?", delete.getSql());
        assertEquals(Arrays.asList(1, 0), delete.getParameters());
    }

    @Test
    public void testCriteriaReuseWithLogicDeleteAndAppendConditions() {
        QueryCriteria<LogicUser> criteria = new QueryCriteria<LogicUser>().eq("status", 1);
        SqlProvider first = SqlAssembler.buildSelectCriteriaSql(criteria, LogicUser.class);
        assertTrue(first.getSql().contains("WHERE (status = ?) AND deleted=?"));
        assertEquals(Arrays.asList(1, 0), first.getParameters());

        criteria.eq("id", 7L);
        SqlProvider second = SqlAssembler.buildSelectCriteriaSql(criteria, LogicUser.class);
        assertTrue(second.getSql().contains("WHERE (status = ? AND id = ?) AND deleted=?"));
        assertEquals(Arrays.asList(1, 7L, 0), second.getParameters());
        assertEquals(9, second.getSql().length() - second.getSql().replace("deleted=?", "").length(), "逻辑删除条件只应出现一次");
    }
}
