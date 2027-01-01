package org.tinycloud.jdbc.verify;

import org.junit.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.tinycloud.jdbc.annotation.*;
import org.tinycloud.jdbc.config.TinyJdbcRuntime;
import org.tinycloud.jdbc.criteria.query.LambdaQueryCriteria;
import org.tinycloud.jdbc.criteria.query.QueryCriteria;
import org.tinycloud.jdbc.criteria.update.LambdaUpdateCriteria;
import org.tinycloud.jdbc.criteria.update.UpdateCriteria;
import org.tinycloud.jdbc.support.*;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * 50 场景 CRUD SQL 矩阵：逐条精确断言 SQL 文本、参数顺序与保护行为，并打印实际输出供人工复核。
 * <p>
 * A 组（01-20）为无逻辑删除实体基线；B 组（21-40）为逻辑删除全路径；
 * C 组（41-50）为全表保护、Criteria 复用幂等与自定义删除值。纯内存断言，不连数据库。
 * </p>
 */
public class CrudSqlMatrixVerifyMain {

    @Table("t_plain")
    public static class PlainUser {
        @Id(idType = IdType.INPUT) @Column("id") Long id;
        @Column("user_name") String userName;
        @Column("age") Integer age;
        @Column("status") Integer status;
        public Long getId(){return id;} public void setId(Long x){id=x;}
        public String getUserName(){return userName;} public void setUserName(String x){userName=x;}
        public Integer getAge(){return age;} public void setAge(Integer x){age=x;}
        public Integer getStatus(){return status;} public void setStatus(Integer x){status=x;}
    }

    @Table("t_logic")
    public static class LogicUser {
        @Id(idType = IdType.INPUT) @Column("id") Long id;
        @Column("user_name") String userName;
        @Column("age") Integer age;
        @Column("status") Integer status;
        @Column("deleted") @LogicDelete(value = "1", notDeleteValue = "0", deleteTimeField = "deleteTime") Integer deleted;
        @Column("delete_time") LocalDateTime deleteTime;
        public Long getId(){return id;} public void setId(Long x){id=x;}
        public String getUserName(){return userName;} public void setUserName(String x){userName=x;}
        public Integer getAge(){return age;} public void setAge(Integer x){age=x;}
        public Integer getStatus(){return status;} public void setStatus(Integer x){status=x;}
        public Integer getDeleted(){return deleted;} public void setDeleted(Integer x){deleted=x;}
        public LocalDateTime getDeleteTime(){return deleteTime;} public void setDeleteTime(LocalDateTime x){deleteTime=x;}
    }

    @Table("t_str_logic")
    public static class StringLogicUser {
        @Id(idType = IdType.INPUT) @Column("id") Long id;
        @Column("user_name") String userName;
        @Column("deleted_flag") @LogicDelete(value = "Y", notDeleteValue = "N") String deletedFlag;
        public Long getId(){return id;} public void setId(Long x){id=x;}
        public String getUserName(){return userName;} public void setUserName(String x){userName=x;}
        public String getDeletedFlag(){return deletedFlag;} public void setDeletedFlag(String x){deletedFlag=x;}
    }

    @Table("t_bool_logic")
    public static class BoolLogicUser {
        @Id(idType = IdType.INPUT) @Column("id") Long id;
        @Column("is_deleted") @LogicDelete(value = "1", notDeleteValue = "0") Boolean isDeleted;
        public Long getId(){return id;} public void setId(Long x){id=x;}
        public Boolean getIsDeleted(){return isDeleted;} public void setIsDeleted(Boolean x){isDeleted=x;}
    }

    static final TinyJdbcRuntime RUNTIME = new TinyJdbcRuntime(false, "matrix", null, false, null, null, null);
    static final JdbcTemplate JDBC = new JdbcTemplate();


    static PlainUser plain(Long id, String name, Integer age, Integer status) {
        PlainUser u = new PlainUser(); u.setId(id); u.setUserName(name); u.setAge(age); u.setStatus(status); return u;
    }

    static LogicUser logic(Long id, String name, Integer age, Integer status, Integer deleted) {
        LogicUser u = new LogicUser(); u.setId(id); u.setUserName(name); u.setAge(age);
        u.setStatus(status); u.setDeleted(deleted); return u;
    }

    static void emit(int no, String group, String name, SqlProvider p, String expectedSql, List<?> expectedParams) {
        if (expectedSql != null) {
            assertEquals("场景 " + no + " SQL 不匹配", expectedSql, p.getSql());
        }
        if (expectedParams != null) {
            assertTrue("场景 " + no + " 参数不匹配，实际=" + p.getParameters(),
                    paramsMatch(p.getParameters(), expectedParams));
        }
        System.out.println(String.format("%02d | %-10s | %-42s | OK\n   SQL    : %s\n   PARAMS : %s",
                no, group, name, p.getSql(), p.getParameters()));
    }

    static boolean paramsMatch(List<?> actual, List<?> expected) {
        if (actual == null) return expected.isEmpty();
        if (actual.size() != expected.size()) return false;
        for (int i = 0; i < actual.size(); i++) {
            Object e = expected.get(i);
            if ("<TIME>".equals(e)) {
                if (!(actual.get(i) instanceof LocalDateTime)) return false;
            } else if (!Objects.equals(actual.get(i), e)) {
                return false;
            }
        }
        return true;
    }

    static void emitBatch(int no, String name, BatchInsertSql b, List<String> expectedCols, List<Object[]> expectedRows) {
        assertEquals("场景 " + no + " 列集不匹配", expectedCols, b.getColumns());
        assertEquals("场景 " + no + " 行数不匹配", expectedRows.size(), b.getRows().size());
        for (int i = 0; i < expectedRows.size(); i++) {
            assertTrue("场景 " + no + " 第 " + i + " 行不匹配",
                    Arrays.equals(expectedRows.get(i), b.getRows().get(i)));
        }
        System.out.println(String.format("%02d | %-10s | %-42s | OK\n   COLS   : %s\n   ROWS   : %s",
                no, "batch", name, b.getColumns(), Arrays.deepToString(b.getRows().toArray())));
    }

    static void emitThrow(int no, String group, String name, Runnable r, String expectMessage) {
        try {
            r.run();
            fail("场景 " + no + " 应抛出异常");
        } catch (Exception e) {
            assertTrue("场景 " + no + " 异常信息不匹配: " + e.getMessage(),
                    e.getMessage() != null && e.getMessage().contains(expectMessage));
            System.out.println(String.format("%02d | %-10s | %-42s | OK (%s)",
                    no, group, name, e.getMessage()));
        }
    }

    @Test
    public void testPlainCrudBaseline() {
        // ===== A. 无逻辑删除实体：基础 CRUD（20 场景） =====
        emit(1, "plain-crud", "insert(ignoreNulls=true)",
            SqlAssembler.buildInsertSql(plain(1L, "alice", 20, 1), true, JDBC, RUNTIME),
            "INSERT INTO t_plain (id,user_name,age,status) VALUES (?,?,?,?)", Arrays.asList(1L, "alice", 20, 1));
        emit(2, "plain-crud", "insert(ignoreNulls=false)",
            SqlAssembler.buildInsertSql(plain(1L, "alice", null, 1), false, JDBC, RUNTIME),
            "INSERT INTO t_plain (id,user_name,age,status) VALUES (?,?,?,?)", Arrays.asList(1L, "alice", null, 1));
        emitBatch(3, "batchInsert(JDBC_BATCH/MULTI_VALUE 共用载体)",
            SqlAssembler.buildBatchInsert(Arrays.asList(plain(1L, "a", 20, 1), plain(2L, "b", 21, 1)), true, JDBC, RUNTIME),
            Arrays.asList("id","user_name","age","status"),
            Arrays.asList(new Object[]{1L,"a",20,1}, new Object[]{2L,"b",21,1}));
        emit(4, "plain-crud", "selectById",
            SqlAssembler.buildSelectByIdSql(1L, PlainUser.class),
            "SELECT id,user_name,age,status FROM t_plain WHERE id=?", Collections.singletonList(1L));
        emit(5, "plain-crud", "selectByIds(List)",
            SqlAssembler.buildSelectByIdsSql(PlainUser.class, new ArrayList<Object>(Arrays.asList(1L,2L))),
            "SELECT id,user_name,age,status FROM t_plain WHERE id IN (?,?)", Arrays.asList(1L,2L));
        emit(6, "plain-crud", "select(entity)",
            SqlAssembler.buildSelectSql(plain(1L, null, 20, null)),
            "SELECT id,user_name,age,status FROM t_plain WHERE  id=? AND age=? ", Arrays.asList(1L,20));
        emit(7, "plain-crud", "select(QueryCriteria)",
            SqlAssembler.buildSelectCriteriaSql(new QueryCriteria<PlainUser>().eq("status",1).gte("age",18).orderByDesc("id"), PlainUser.class),
            "SELECT id,user_name,age,status FROM t_plain WHERE status = ? AND age >= ? ORDER BY id DESC", Arrays.asList(1,18));
        emit(8, "plain-crud", "select(LambdaQueryCriteria)",
            SqlAssembler.buildSelectLambdaCriteriaSql(new LambdaQueryCriteria<PlainUser>()
                .and(g -> g.eq(PlainUser::getStatus,1).or().gte(PlainUser::getAge,40)), PlainUser.class),
            "SELECT id,user_name,age,status FROM t_plain WHERE (status = ? OR age >= ?)", Arrays.asList(1,40));
        emit(9, "plain-crud", "selectCount(QueryCriteria)",
            SqlAssembler.buildSelectCountCriteriaSql(new QueryCriteria<PlainUser>().eq("status",1), PlainUser.class),
            "SELECT COUNT(*) FROM t_plain WHERE status = ?", Collections.singletonList(1));
        emit(10, "plain-crud", "selectCount(LambdaQueryCriteria)",
            SqlAssembler.buildSelectCountLambdaCriteriaSql(new LambdaQueryCriteria<PlainUser>().eq(PlainUser::getAge,20), PlainUser.class),
            "SELECT COUNT(*) FROM t_plain WHERE age = ?", Collections.singletonList(20));
        emit(11, "plain-crud", "updateById(ignoreNulls=true)",
            SqlAssembler.buildUpdateByIdSql(plain(1L, "bob", null, 1), true),
            "UPDATE t_plain SET user_name=?,status=? WHERE id=?", Arrays.asList("bob",1,1L));
        emit(12, "plain-crud", "updateById(ignoreNulls=false)",
            SqlAssembler.buildUpdateByIdSql(plain(1L, "bob", null, 1), false),
            "UPDATE t_plain SET user_name=?,age=?,status=? WHERE id=?", Arrays.asList("bob",null,1,1L));
        emit(13, "plain-crud", "update(UpdateCriteria)",
            SqlAssembler.buildUpdateByCriteriaSql(new UpdateCriteria<PlainUser>().set("status",0).eq("dept_id",1L), PlainUser.class),
            "UPDATE t_plain SET status = ? WHERE dept_id = ?", Arrays.asList(0,1L));
        emit(14, "plain-crud", "update(LambdaUpdateCriteria)",
            SqlAssembler.buildUpdateByLambdaCriteriaSql(new LambdaUpdateCriteria<PlainUser>().set(PlainUser::getStatus,0).eq(PlainUser::getId,1L), PlainUser.class),
            "UPDATE t_plain SET status = ? WHERE id = ?", Arrays.asList(0,1L));
        emit(15, "plain-crud", "delete(entity)",
            SqlAssembler.buildDeleteSql(plain(1L, null, 20, null)),
            "DELETE FROM t_plain WHERE  id=? AND age=? ", Arrays.asList(1L,20));
        emit(16, "plain-crud", "delete(UpdateCriteria)",
            SqlAssembler.buildDeleteCriteriaSql(new UpdateCriteria<PlainUser>().eq("status",0), PlainUser.class),
            "DELETE FROM t_plain WHERE status = ?", Collections.singletonList(0));
        emit(17, "plain-crud", "delete(LambdaUpdateCriteria)",
            SqlAssembler.buildDeleteLambdaCriteriaSql(new LambdaUpdateCriteria<PlainUser>().eq(PlainUser::getStatus,0), PlainUser.class),
            "DELETE FROM t_plain WHERE status = ?", Collections.singletonList(0));
        emit(18, "plain-crud", "deleteById",
            SqlAssembler.buildDeleteByIdSql(1L, PlainUser.class),
            "DELETE FROM t_plain WHERE id=?", Collections.singletonList(1L));
        emit(19, "plain-crud", "deleteByIds(List)",
            SqlAssembler.buildDeleteByIdsSql(PlainUser.class, new ArrayList<Object>(Arrays.asList(1L,2L))),
            "DELETE FROM t_plain WHERE id IN (?,?)", Arrays.asList(1L,2L));
        emit(20, "plain-crud", "truncate",
            SqlAssembler.buildTruncateSql(PlainUser.class),
            "TRUNCATE TABLE t_plain", Collections.emptyList());

    }

    @Test
    public void testLogicDeleteCrud() {
        // ===== B/C1. 逻辑删除：写、读、删除（21-40 场景） =====
        LogicUser lw = logic(1L, "alice", 20, 1, null);
        SqlProvider p21 = SqlAssembler.buildInsertSql(lw, true, JDBC, RUNTIME);
        emit(21, "logic-write", "insert 写 notDeleteValue 并回写实体", p21,
            "INSERT INTO t_logic (id,user_name,age,status,deleted) VALUES (?,?,?,?,?)", Arrays.asList(1L,"alice",20,1,0));
        assertEquals("场景 21 实体应回写未删除值", Integer.valueOf(0), lw.getDeleted());

        LogicUser lb1 = logic(1L, "a", 20, 1, null), lb2 = logic(2L, "b", 21, 1, 1);
        BatchInsertSql p22 = SqlAssembler.buildBatchInsert(Arrays.asList(lb1, lb2), true, JDBC, RUNTIME);
        emitBatch(22, "batchInsert 写 notDeleteValue 并回写实体",
            p22, Arrays.asList("id","user_name","age","status","deleted"),
            Arrays.asList(new Object[]{1L,"a",20,1,0}, new Object[]{2L,"b",21,1,0}));
        assertEquals("场景 22 首实体应回写未删除值", Integer.valueOf(0), lb1.getDeleted());
        assertEquals("场景 22 次实体应回写未删除值", Integer.valueOf(0), lb2.getDeleted());

        emit(23, "logic-read", "selectById 自动过滤",
            SqlAssembler.buildSelectByIdSql(1L, LogicUser.class),
            "SELECT id,user_name,age,status,deleted,delete_time FROM t_logic WHERE id=? AND deleted=?", Arrays.asList(1L,0));
        emit(24, "logic-read", "selectByIds 自动过滤",
            SqlAssembler.buildSelectByIdsSql(LogicUser.class, new ArrayList<Object>(Arrays.asList(1L,2L))),
            "SELECT id,user_name,age,status,deleted,delete_time FROM t_logic WHERE id IN (?,?) AND deleted=?", Arrays.asList(1L,2L,0));
        emit(25, "logic-read", "select(entity) 跳过实体 deleted 强制过滤",
            SqlAssembler.buildSelectSql(logic(1L, "alice", 20, 1, 1)),
            "SELECT id,user_name,age,status,deleted,delete_time FROM t_logic WHERE id=? AND user_name=? AND age=? AND status=? AND deleted=?",
            Arrays.asList(1L,"alice",20,1,0));
        emit(26, "logic-read", "select(QueryCriteria) 普通 WHERE",
            SqlAssembler.buildSelectCriteriaSql(new QueryCriteria<LogicUser>().eq("status",1), LogicUser.class),
            "SELECT id,user_name,age,status,deleted,delete_time FROM t_logic WHERE (status = ?) AND deleted=?", Arrays.asList(1,0));
        emit(27, "logic-read", "select(QueryCriteria) OR 条件包裹",
            SqlAssembler.buildSelectCriteriaSql(new QueryCriteria<LogicUser>().eq("status",1).or().eq("age",40), LogicUser.class),
            "SELECT id,user_name,age,status,deleted,delete_time FROM t_logic WHERE (status = ? OR age = ?) AND deleted=?", Arrays.asList(1,40,0));
        emit(28, "logic-read", "select(QueryCriteria) 嵌套 group",
            SqlAssembler.buildSelectCriteriaSql(new QueryCriteria<LogicUser>()
                .and(g -> g.eq("status",1).or().gte("age",40)).isNotNull("user_name"), LogicUser.class),
            "SELECT id,user_name,age,status,deleted,delete_time FROM t_logic WHERE ((status = ? OR age >= ?) AND user_name IS NOT NULL) AND deleted=?",
            Arrays.asList(1,40,0));
        emit(29, "logic-read", "select(QueryCriteria) HAVING 交错",
            SqlAssembler.buildSelectCriteriaSql(new QueryCriteria<LogicUser>()
                .having("COUNT(*) >= ?",2).eq("status",1).groupBy("dept_id"), LogicUser.class),
            "SELECT id,user_name,age,status,deleted,delete_time FROM t_logic WHERE (status = ?) AND deleted=? GROUP BY dept_id HAVING COUNT(*) >= ?",
            Arrays.asList(1,0,2));
        emit(30, "logic-read", "selectCount(GROUP BY + HAVING)",
            SqlAssembler.buildSelectCountCriteriaSql(new QueryCriteria<LogicUser>()
                .eq("status",1).groupBy("dept_id").having("COUNT(*) > ?",1), LogicUser.class),
            "SELECT COUNT(*) FROM (SELECT 1 FROM t_logic WHERE (status = ?) AND deleted=? GROUP BY dept_id HAVING COUNT(*) > ?) tiny_jdbc_count",
            Arrays.asList(1,0,1));

        emit(31, "logic-read", "select(LambdaQueryCriteria) OR",
            SqlAssembler.buildSelectLambdaCriteriaSql(new LambdaQueryCriteria<LogicUser>()
                .eq(LogicUser::getStatus,1).or().gte(LogicUser::getAge,40), LogicUser.class),
            "SELECT id,user_name,age,status,deleted,delete_time FROM t_logic WHERE (status = ? OR age >= ?) AND deleted=?", Arrays.asList(1,40,0));
        emit(32, "logic-read", "selectCount(LambdaQueryCriteria)",
            SqlAssembler.buildSelectCountLambdaCriteriaSql(new LambdaQueryCriteria<LogicUser>().eq(LogicUser::getStatus,1), LogicUser.class),
            "SELECT COUNT(*) FROM t_logic WHERE (status = ?) AND deleted=?", Arrays.asList(1,0));
        emit(33, "logic-write", "updateById 跳过 deleted 与 deleteTime",
            SqlAssembler.buildUpdateByIdSql(logic(1L, "bob", 21, 2, 1), true),
            "UPDATE t_logic SET user_name=?,age=?,status=? WHERE id=? AND deleted=?", Arrays.asList("bob",21,2,1L,0));
        emit(34, "logic-write", "update(UpdateCriteria) WHERE 包裹",
            SqlAssembler.buildUpdateByCriteriaSql(new UpdateCriteria<LogicUser>().set("status",0).eq("user_name","alice"), LogicUser.class),
            "UPDATE t_logic SET status = ? WHERE (user_name = ?) AND deleted=?", Arrays.asList(0,"alice",0));
        emit(35, "logic-write", "update(LambdaUpdateCriteria) OR",
            SqlAssembler.buildUpdateByLambdaCriteriaSql(new LambdaUpdateCriteria<LogicUser>()
                .set(LogicUser::getStatus,0).eq(LogicUser::getId,1L).or().eq(LogicUser::getId,2L), LogicUser.class),
            "UPDATE t_logic SET status = ? WHERE (id = ? OR id = ?) AND deleted=?", Arrays.asList(0,1L,2L,0));
        emit(36, "logic-delete", "delete(entity) 转 UPDATE + deleteTime",
            SqlAssembler.buildDeleteSql(logic(1L, "alice", 20, 1, 0)),
            "UPDATE t_logic SET deleted=?, delete_time=? WHERE id=? AND user_name=? AND age=? AND status=? AND deleted=?",
            Arrays.asList(1,"<TIME>",1L,"alice",20,1,0));
        emit(37, "logic-delete", "deleteById 转 UPDATE + deleteTime",
            SqlAssembler.buildDeleteByIdSql(1L, LogicUser.class),
            "UPDATE t_logic SET deleted=?, delete_time=? WHERE id=? AND deleted=?",
            Arrays.asList(1,"<TIME>",1L,0));
        emit(38, "logic-delete", "deleteByIds 转 UPDATE + deleteTime",
            SqlAssembler.buildDeleteByIdsSql(LogicUser.class, new ArrayList<Object>(Arrays.asList(1L,2L))),
            "UPDATE t_logic SET deleted=?, delete_time=? WHERE id IN (?,?) AND deleted=?",
            Arrays.asList(1,"<TIME>",1L,2L,0));
        emit(39, "logic-delete", "delete(UpdateCriteria) OR + deleteTime",
            SqlAssembler.buildDeleteCriteriaSql(new UpdateCriteria<LogicUser>().eq("status",1).or().eq("age",40), LogicUser.class),
            "UPDATE t_logic SET deleted=?, delete_time=? WHERE (status = ? OR age = ?) AND deleted=?",
            Arrays.asList(1,"<TIME>",1,40,0));
        emit(40, "logic-delete", "delete(LambdaUpdateCriteria) + deleteTime",
            SqlAssembler.buildDeleteLambdaCriteriaSql(new LambdaUpdateCriteria<LogicUser>().eq(LogicUser::getStatus,0), LogicUser.class),
            "UPDATE t_logic SET deleted=?, delete_time=? WHERE (status = ?) AND deleted=?",
            Arrays.asList(1,"<TIME>",0,0));

    }

    @Test
    public void testGuardsIdempotencyAndCustomValues() {
        // ===== C. 保护 / 幂等 / 自定义值（41-50 场景） =====
        emitThrow(41, "logic-guard", "空 UpdateCriteria 调 delete 拒绝",
            () -> SqlAssembler.buildDeleteCriteriaSql(new UpdateCriteria<LogicUser>(), LogicUser.class), "can not null or empty");
        emitThrow(42, "logic-guard", "空 LambdaUpdateCriteria 调 delete 拒绝",
            () -> SqlAssembler.buildDeleteLambdaCriteriaSql(new LambdaUpdateCriteria<LogicUser>(), LogicUser.class), "can not null or empty");
        emitThrow(43, "logic-guard", "空 UpdateCriteria 调 update 拒绝",
            () -> SqlAssembler.buildUpdateByCriteriaSql(new UpdateCriteria<LogicUser>().set("status",0), LogicUser.class), "can not null or empty");
        emitThrow(44, "logic-guard", "空 LambdaUpdateCriteria 调 update 拒绝",
            () -> SqlAssembler.buildUpdateByLambdaCriteriaSql(new LambdaUpdateCriteria<LogicUser>().set(LogicUser::getStatus,0), LogicUser.class), "can not null or empty");
        LogicUser onlyIdAndDeleted = logic(1L, null, null, null, 1);
        emitThrow(45, "logic-guard", "updateById 仅主键+逻辑删除列时无列可改被拒",
            () -> SqlAssembler.buildUpdateByIdSql(onlyIdAndDeleted, true), "updateColumns can not null");
        QueryCriteria<LogicUser> reuse = new QueryCriteria<LogicUser>().eq("status",1);
        SqlProvider c1 = SqlAssembler.buildSelectCountCriteriaSql(reuse, LogicUser.class);
        emit(46, "logic-idempotent", "Criteria 复用：count",
            c1, "SELECT COUNT(*) FROM t_logic WHERE (status = ?) AND deleted=?", Arrays.asList(1,0));
        reuse.eq("age",30);
        emit(47, "logic-idempotent", "Criteria 复用后追加条件：data",
            SqlAssembler.buildSelectCriteriaSql(reuse, LogicUser.class),
            "SELECT id,user_name,age,status,deleted,delete_time FROM t_logic WHERE (status = ? AND age = ?) AND deleted=?",
            Arrays.asList(1,30,0));
        StringLogicUser su = new StringLogicUser(); su.setId(1L); su.setUserName("x"); su.setDeletedFlag("Y");
        emit(48, "logic-custom", "String Y/N 自定义删除值 + insert 回写",
            SqlAssembler.buildInsertSql(su, true, JDBC, RUNTIME),
            "INSERT INTO t_str_logic (id,user_name,deleted_flag) VALUES (?,?,?)", Arrays.asList(1L,"x","N"));
        emit(49, "logic-custom", "String Y/N deleteById",
            SqlAssembler.buildDeleteByIdSql(1L, StringLogicUser.class),
            "UPDATE t_str_logic SET deleted_flag=? WHERE id=? AND deleted_flag=?", Arrays.asList("Y",1L,"N"));
        BoolLogicUser bu = new BoolLogicUser(); bu.setId(1L); bu.setIsDeleted(true);
        emit(50, "logic-custom", "Boolean 1/0 deleteById",
            SqlAssembler.buildDeleteByIdSql(1L, BoolLogicUser.class),
            "UPDATE t_bool_logic SET is_deleted=? WHERE id=? AND is_deleted=?", Arrays.asList(Boolean.TRUE,1L,Boolean.FALSE));

    }
}
