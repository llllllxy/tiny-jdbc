package org.tinycloud.jdbc.example;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.tinycloud.jdbc.JdbcTemplateHelper;
import org.tinycloud.jdbc.criteria.update.LambdaUpdateCriteria;
import org.tinycloud.jdbc.criteria.update.UpdateCriteria;
import org.tinycloud.jdbc.example.config.CustomUserCodeGenerator;
import org.tinycloud.jdbc.example.dao.CustomIdUserDao;
import org.tinycloud.jdbc.example.dao.UserDao;
import org.tinycloud.jdbc.example.entity.CustomIdUser;
import org.tinycloud.jdbc.example.entity.User;
import org.tinycloud.jdbc.example.service.UserService;
import org.tinycloud.jdbc.page.Page;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 覆盖示例工程所有演示能力：CRUD / Criteria / SQL 构造器 / 批量 / 分页 / 自定义 SPI / 事务。
 * <p>
 * 各用例使用唯一名称或按 >= 断言，避免互相污染；写操作均在用例内自行清理。
 * </p>
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ExampleApplicationTest {

    @Autowired private UserDao userDao;
    @Autowired private CustomIdUserDao customIdUserDao;
    @Autowired private UserService userService;
    @Autowired private CustomUserCodeGenerator idGenerator;
    @Autowired private JdbcTemplateHelper jdbcHelper;

    @Test
    @Order(1)
    void crudAndAutoFill() {
        User u = new User();
        u.setUserName("smoke-crud");
        u.setAge(28);
        assertNull(u.getId());
        assertEquals(1, userDao.insert(u));
        assertNotNull(u.getId(), "自增主键应回写");

        User loaded = userDao.selectById(u.getId());
        assertEquals("smoke-crud", loaded.getUserName());
        assertNotNull(loaded.getCreateTime(), "自定义填充应写入 createTime");
        assertNotNull(loaded.getUpdateTime(), "自定义填充应写入 updateTime");
        assertEquals(1, loaded.getStatus().intValue(), "自定义填充应写入 status 默认值");

        loaded.setAge(29);
        assertEquals(1, userDao.updateById(loaded));
        assertEquals(29, userDao.selectById(u.getId()).getAge().intValue());

        assertEquals(1, userDao.deleteById(u.getId()));
        assertNull(userDao.selectById(u.getId()));
    }

    @Test
    @Order(2)
    void criteriaAndLambda() {
        assertFalse(userService.criteriaComplex().isEmpty());
        assertFalse(userService.lambdaCriteriaNested().isEmpty());
        assertTrue(userService.countEnabled() >= 4L);
        assertFalse(userService.getByIds().isEmpty());
    }

    @Test
    @Order(3)
    void sqlBuilderAndHelper() {
        assertFalse(userService.sqlBuilderSelect().isEmpty());
        List<Map<String, Object>> groups = userService.joinGroupCount();
        assertFalse(groups.isEmpty());
        assertTrue(groups.get(0).containsKey("cnt"));
    }

    @Test
    @Order(4)
    void pagination() {
        Page<User> page = userService.page(1, 2);
        assertEquals(2, page.getRecords().size());
        assertTrue(page.getTotal() >= 5L);
        assertTrue(page.getPages() > 0, "pages should be computed");
    }

    @Test
    @Order(5)
    void batchOperations() {
        int[] jdbc = userService.batchInsertJdbcBatch(userService.buildSampleUsers(4));
        assertEquals(4, jdbc.length);
        int[] multi = userService.batchInsertMultiValue(userService.buildSampleUsers(4));
        assertEquals(4, multi.length);
    }

    @Test
    @Order(6)
    void customIdGenerator() {
        Object generated = idGenerator.nextId((Object) null);
        assertNotNull(generated);
        assertTrue(String.valueOf(generated).startsWith("U"));

        assertEquals(1, userService.insertWithCustomId("custom-test"));
        List<CustomIdUser> users = userService.listCustomIdUsers();
        assertFalse(users.isEmpty());
        assertTrue(users.get(0).getUserCode().startsWith("U"));
        assertEquals(1, customIdUserDao.deleteById(users.get(0).getUserCode()));
    }

    @Test
    @Order(7)
    void transactionalCreate() {
        User u = new User();
        u.setUserName("tx-test");
        u.setAge(33);
        userService.createWithAudit(u);
        assertEquals("tx-test-confirmed", userDao.selectById(u.getId()).getUserName());
    }

    @Test
    @Order(8)
    void collectionByIdsAndDelete() {
        assertEquals(3, userService.getByIds().size());
        assertEquals(3, userService.getByIdsAsSet().size(), "Set 应可直接传给 selectByIds");
        assertEquals(3, userService.getByIdsVarargs().size());

        User u = new User();
        u.setUserName("delete-by-ids");
        userDao.insert(u);
        assertEquals(1, userService.deleteByIdsAsSet(Collections.singleton(u.getId())));
        assertNull(userDao.selectById(u.getId()));
    }

    @Test
    @Order(9)
    void entityQueryAndExists() {
        User query = new User();
        query.setStatus(1);
        assertFalse(userService.selectByEntity(query).isEmpty());
        assertTrue(userService.countAll() > 0L);
        assertTrue(userService.existsById(1L));

        User one = userService.selectOneByEntity(queryWithId(1L));
        assertNotNull(one);
        assertEquals(1L, one.getId().longValue());
    }

    @Test
    @Order(10)
    void criteriaOptionalGroupAndHaving() {
        assertFalse(userService.criteriaWithOptionalConditions(false).isEmpty());
        assertFalse(userService.criteriaWithOptionalConditions(true).isEmpty());
        assertFalse(userService.groupByDeptWithHaving().isEmpty());
        assertFalse(userService.groupByDeptWithHavingLambda().isEmpty());
    }

    @Test
    @Order(11)
    void criteriaUpdateAndDelete() {
        assertTrue(userService.updateByCriteria() >= 0);
        assertTrue(userService.updateByLambdaCriteria() >= 0);
        assertTrue(userService.incrementAgeByCriteria() >= 0);
        assertTrue(userService.deleteByCriteria() >= 0);
        assertTrue(userService.deleteByLambdaCriteria() >= 0);
    }

    @Test
    @Order(12)
    void insertIgnoreNullsAndAutoFillOnCriteriaUpdate() {
        String name = "fill-criteria-" + System.nanoTime();
        User u = new User();
        u.setUserName(name);
        u.setAge(21);
        assertEquals(1, userService.insertWithIgnoreNulls(u, true));

        // 把 updateTime 改到很久以前，再走条件构造器更新，验证 criteria 自动填充
        jdbcHelper.update("UPDATE sys_user SET update_time = ? WHERE id = ?",
                LocalDateTime.of(2000, 1, 1, 0, 0), u.getId());
        int rows = userDao.update(new UpdateCriteria<User>()
                .set("status", 0)
                .eq("id", u.getId()));
        assertEquals(1, rows);
        User loaded = userDao.selectById(u.getId());
        assertTrue(loaded.getUpdateTime().isAfter(LocalDateTime.of(2000, 1, 1, 0, 0)));

        // Lambda 版条件构造器更新的自动填充
        jdbcHelper.update("UPDATE sys_user SET update_time = ? WHERE id = ?",
                LocalDateTime.of(2000, 1, 1, 0, 0), u.getId());
        rows = userDao.update(new LambdaUpdateCriteria<User>()
                .set(User::getAge, 22)
                .eq(User::getId, u.getId()));
        assertEquals(1, rows);
        loaded = userDao.selectById(u.getId());
        assertEquals(22, loaded.getAge().intValue());
        assertTrue(loaded.getUpdateTime().isAfter(LocalDateTime.of(2000, 1, 1, 0, 0)));

        assertEquals(1, userDao.deleteById(u.getId()));
    }

    @Test
    @Order(13)
    void sqlBuilderWriteAndMoreReads() {
        String name = "sql-builder-" + System.nanoTime();
        assertEquals(1, userService.sqlBuilderInsert(name));
        User inserted = userService.selectOneByEntity(queryByName(name));
        assertNotNull(inserted);

        assertFalse(userService.sqlBuilderSelectDistinct().isEmpty());
        assertTrue(userService.sqlBuilderUpdate() >= 0);
        assertEquals(2, userService.sqlBuilderPage(1, 2).getRecords().size());
        assertTrue(userService.rawCount() > 0L);
        assertEquals(1, userService.sqlBuilderDelete(name));
        assertNull(userService.selectOneByEntity(queryByName(name)));
    }

    @Test
    @Order(14)
    void additionalPaginationAndBatchDefault() {
        assertEquals(2, userService.pageByEntity(1, 2).getRecords().size());
        assertEquals(2, userService.pageBySql(1, 2).getRecords().size());
        assertEquals(3, userService.batchInsertDefaultMode(userService.buildSampleUsers(3)).length);
    }

    @Test
    @Order(15)
    void manualIdGeneration() {
        long first = userService.nextSnowflakeId();
        long second = userService.nextSnowflakeId();
        assertTrue(second > first, "雪花 ID 应单调递增");

        Map<String, String> ids = userService.nextOtherIds();
        assertEquals(24, ids.get("objectId").length());
        assertEquals(32, ids.get("uuid32").length());
        assertEquals(36, ids.get("uuid36").length());
        assertEquals(21, ids.get("nanoId").length());
        assertEquals(26, ids.get("ulid").length());
    }

    @Test
    @Order(16)
    void transactionRollback() {
        String name = "tx-rollback-" + System.nanoTime();
        User u = new User();
        u.setUserName(name);
        u.setAge(44);

        assertThrows(IllegalStateException.class, () -> userService.createWithAuditRollback(u));
        assertNull(userService.selectOneByEntity(queryByName(name)), "事务回滚后不应存在该记录");
    }

    private User queryWithId(Long id) {
        User query = new User();
        query.setId(id);
        return query;
    }

    private User queryByName(String name) {
        User query = new User();
        query.setUserName(name);
        return query;
    }
}
