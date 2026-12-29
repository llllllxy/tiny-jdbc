package org.tinycloud.jdbc.example;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.tinycloud.jdbc.example.dao.NanoIdUserDao;
import org.tinycloud.jdbc.example.dao.ObjectIdUserDao;
import org.tinycloud.jdbc.example.dao.SnowflakeIdUserDao;
import org.tinycloud.jdbc.example.dao.UlidUserDao;
import org.tinycloud.jdbc.example.dao.UserDao;
import org.tinycloud.jdbc.example.dao.UuidIdUserDao;
import org.tinycloud.jdbc.example.entity.User;
import org.tinycloud.jdbc.example.service.UserService;
import org.tinycloud.jdbc.page.Page;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 示例工程进阶能力测试：主键策略、高级 Criteria、SQL 构造器高级用法、原生 SQL 辅助。
 * <p>
 * 默认使用 H2 profile；所有写操作使用唯一名称并在用例内清理。
 * </p>
 */
@SpringBootTest
class ExampleAdvancedTest {

    @Autowired private UserService userService;
    @Autowired private UserDao userDao;
    @Autowired private SnowflakeIdUserDao snowflakeIdUserDao;
    @Autowired private UuidIdUserDao uuidIdUserDao;
    @Autowired private ObjectIdUserDao objectIdUserDao;
    @Autowired private NanoIdUserDao nanoIdUserDao;
    @Autowired private UlidUserDao ulidUserDao;

    @Test
    void allBuiltinIdStrategiesGenerateAndWriteBack() {
        String suffix = String.valueOf(System.nanoTime());

        Long snowflakeId = this.userService.insertSnowflakeUser("sf-" + suffix);
        assertNotNull(snowflakeId);
        assertTrue(snowflakeId > 0L);
        assertNotNull(this.snowflakeIdUserDao.selectById(snowflakeId));
        this.snowflakeIdUserDao.deleteById(snowflakeId);

        String uuid = this.userService.insertUuidUser("uuid-" + suffix);
        assertTrue(uuid.matches("^[0-9a-f]{32}$"));
        assertNotNull(this.uuidIdUserDao.selectById(uuid));
        this.uuidIdUserDao.deleteById(uuid);

        String objectId = this.userService.insertObjectIdUser("oid-" + suffix);
        assertTrue(objectId.matches("^[0-9a-f]{24}$"));
        assertNotNull(this.objectIdUserDao.selectById(objectId));
        this.objectIdUserDao.deleteById(objectId);

        String nanoId = this.userService.insertNanoIdUser("nano-" + suffix);
        assertEquals(21, nanoId.length());
        assertNotNull(this.nanoIdUserDao.selectById(nanoId));
        this.nanoIdUserDao.deleteById(nanoId);

        String ulid = this.userService.insertUlidUser("ulid-" + suffix);
        assertTrue(ulid.matches("^[0-7][0-9A-HJKMNP-TV-Z]{25}$"));
        assertNotNull(this.ulidUserDao.selectById(ulid));
        this.ulidUserDao.deleteById(ulid);
    }

    @Test
    void advancedCriteriaAndProjection() {
        assertFalse(this.userService.criteriaAdvanced().isEmpty());
        assertFalse(this.userService.lambdaAdvanced().isEmpty());

        List<User> projected = this.userService.criteriaProjection();
        assertFalse(projected.isEmpty());
        assertNotNull(projected.get(0).getId());
        assertNotNull(projected.get(0).getUserName());
    }

    @Test
    void advancedSqlBuilder() {
        assertFalse(this.userService.sqlBuilderJoin().isEmpty());
        assertFalse(this.userService.sqlBuilderUnion().isEmpty());
        assertFalse(this.userService.sqlBuilderExists().isEmpty());
        assertTrue(this.userService.sqlBuilderCount() > 0L);
    }

    @Test
    void rawSqlHelpers() {
        assertFalse(this.userService.selectBySqlWithClass().isEmpty());

        List<Map<String, Object>> groups = this.userService.selectMapRaw();
        assertFalse(groups.isEmpty());
        assertTrue(groups.get(0).containsKey("cnt"));

        List<String> names = this.userService.selectSingleColumnRaw();
        assertFalse(names.isEmpty());
        assertTrue(names.get(0) != null && !names.get(0).isEmpty());

        assertTrue(this.userService.selectOneObjectRaw() > 0L);

        Page<Map<String, Object>> page = this.userService.paginateMapRaw(1, 2);
        assertEquals(2, page.getRecords().size());
        assertTrue(page.getTotal() > 0L);
    }

    @Test
    void rawSqlUpdate() {
        String name = "raw-update-" + System.nanoTime();
        User user = new User();
        user.setUserName(name);
        user.setAge(30);
        this.userDao.insert(user);
        Long id = user.getId();

        assertEquals(1, this.userService.updateRaw(id, 0));
        assertEquals(0, this.userDao.selectById(id).getStatus().intValue());

        this.userDao.deleteById(id);
    }
}
