package org.tinycloud.jdbc.example;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.tinycloud.jdbc.JdbcTemplateHelper;
import org.tinycloud.jdbc.criteria.query.QueryCriteria;
import org.tinycloud.jdbc.criteria.update.UpdateCriteria;
import org.tinycloud.jdbc.example.dao.LogicDeleteUserDao;
import org.tinycloud.jdbc.example.entity.LogicDeleteUser;
import org.tinycloud.jdbc.exception.TinyJdbcException;
import org.tinycloud.jdbc.sql.SQL;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * H2 MySQL 兼容模式下的逻辑删除真库冒烟。
 * <p>
 * 使用独立内存库 {@code jdbc:h2:mem:logic_mysql_mode;MODE=MySQL}，验证在 MySQL 方言语义下
 * OR 包裹、全表保护、删除时间、SQL 构造器逻辑删除与物理删除对照均正确。
 * </p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:logic_mysql_mode;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
class ExampleMysqlModeLogicDeleteSmokeTest {

    @Autowired private LogicDeleteUserDao dao;
    @Autowired private JdbcTemplateHelper jdbcHelper;

    private LogicDeleteUser insert(String name, Integer status) {
        LogicDeleteUser u = new LogicDeleteUser();
        u.setUserName(name);
        u.setStatus(status);
        assertEquals(1, this.dao.insert(u));
        assertEquals(Integer.valueOf(0), u.getDeleted(), "插入后实体应回写未删除值");
        return u;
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
    void orConditionAndEmptyCriteriaProtectionInMysqlMode() {
        String prefix = "mysql-or-" + System.nanoTime();
        LogicDeleteUser alive = this.insert(prefix + "-alive", 1);
        LogicDeleteUser dead = this.insert(prefix + "-dead", 1);
        try {
            assertEquals(1, this.dao.deleteById(dead.getId()));
            assertEquals(1, this.rawDeleted(dead.getId()));
            assertNotNull(this.jdbcHelper.selectForObject(
                    "SELECT delete_time FROM sys_logic_user WHERE id = ?", java.sql.Timestamp.class, dead.getId()));

            QueryCriteria<LogicDeleteUser> orQuery = new QueryCriteria<LogicDeleteUser>()
                    .eq("id", alive.getId()).or().eq("id", dead.getId());
            List<LogicDeleteUser> rows = this.dao.select(orQuery);
            assertEquals(1, rows.size(), "OR 条件不应查出已删除行");
            assertEquals(alive.getId(), rows.get(0).getId());
            assertEquals(1L, this.dao.selectCount(orQuery).longValue());

            assertEquals(1, this.dao.update(new UpdateCriteria<LogicDeleteUser>()
                    .set("status", 9).eq("id", alive.getId()).or().eq("id", dead.getId())));
            assertEquals(Integer.valueOf(1), this.jdbcHelper.selectForObject(
                    "SELECT status FROM sys_logic_user WHERE id = ?", Integer.class, dead.getId()),
                    "OR 更新不应改到已删除行");

            try {
                this.dao.delete(new UpdateCriteria<LogicDeleteUser>());
                fail("empty criteria delete must be rejected");
            } catch (TinyJdbcException expected) {
                assertTrue(expected.getMessage().contains("can not null or empty"));
            }
            assertEquals(0, this.rawDeleted(alive.getId()));
        } finally {
            this.cleanup(alive.getId(), dead.getId());
        }
    }

    @Test
    void sqlBuilderLogicDeleteAndPhysicalDeleteContrastInMysqlMode() {
        String prefix = "mysql-sql-" + System.nanoTime();
        LogicDeleteUser alive = this.insert(prefix + "-alive", 1);
        LogicDeleteUser dead = this.insert(prefix + "-dead", 1);
        LogicDeleteUser physical = this.insert(prefix + "-physical", 1);
        try {
            assertEquals(1, this.dao.deleteById(dead.getId()));

            List<LogicDeleteUser> filtered = this.dao.select(SQL.table(LogicDeleteUser.class)
                    .logicDelete().select()
                    .where(c -> c.in("id", SQL.table("sys_logic_user")
                            .select("id").where(c2 -> c2.like("user_name", prefix)))));
            assertEquals(2, filtered.size());
            assertTrue(filtered.stream().noneMatch(x -> x.getId().equals(dead.getId())));

            assertEquals(1, this.dao.delete(SQL.table(LogicDeleteUser.class)
                    .logicDelete().delete().where(c -> c.eq("id", physical.getId()))));
            assertNull(this.rawDeleted(physical.getId()), "SQL 构造器 delete() 仍为物理删除");
            assertEquals(1, this.rawDeleted(dead.getId()), "DAO deleteById 为软删除");
        } finally {
            this.cleanup(alive.getId(), dead.getId(), physical.getId());
        }
    }
}
