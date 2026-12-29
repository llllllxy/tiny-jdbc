package org.tinycloud.jdbc.example.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.tinycloud.jdbc.example.entity.CustomIdUser;
import org.tinycloud.jdbc.example.entity.User;
import org.tinycloud.jdbc.example.service.UserService;
import org.tinycloud.jdbc.page.Page;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 演示接口：覆盖示例工程全部能力，仅示例，生产请自行加参数校验与鉴权。
 */
@RestController
@RequestMapping("/users")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    // ---------------- 基础 CRUD ----------------

    @GetMapping("/{id}")
    public User get(@PathVariable Long id) {
        return this.userService.getById(id);
    }

    @GetMapping("/ids")
    public List<User> byIds() {
        return this.userService.getByIds();
    }

    @GetMapping("/ids/set")
    public List<User> byIdsAsSet() {
        return this.userService.getByIdsAsSet();
    }

    @GetMapping("/ids/varargs")
    public List<User> byIdsVarargs() {
        return this.userService.getByIdsVarargs();
    }

    @DeleteMapping("/ids")
    public int deleteByIds(@RequestParam List<Long> ids) {
        Set<Long> set = new LinkedHashSet<Long>(ids);
        return this.userService.deleteByIdsAsSet(set);
    }

    @GetMapping("/all")
    public List<User> all() {
        return this.userService.selectAll();
    }

    @GetMapping("/entity")
    public List<User> byEntity(@RequestParam(required = false) Integer status) {
        User query = new User();
        query.setStatus(status);
        return this.userService.selectByEntity(query);
    }

    @GetMapping("/one")
    public User one(@RequestParam Long id) {
        User query = new User();
        query.setId(id);
        return this.userService.selectOneByEntity(query);
    }

    @GetMapping("/exists")
    public boolean exists(@RequestParam Long id) {
        return this.userService.existsById(id);
    }

    @GetMapping("/count-all")
    public Long countAll() {
        return this.userService.countAll();
    }

    @PostMapping
    public int create(@RequestBody User user) {
        return this.userService.insert(user);
    }

    /** ignoreNulls=false：把实体里的 null 字段也写入 SQL。 */
    @PostMapping("/ignore-nulls")
    public int createWithNulls(@RequestBody User user,
                               @RequestParam(defaultValue = "false") boolean ignoreNulls) {
        return this.userService.insertWithIgnoreNulls(user, ignoreNulls);
    }

    @PutMapping
    public int update(@RequestBody User user) {
        return this.userService.updateById(user);
    }

    @DeleteMapping("/{id}")
    public int delete(@PathVariable Long id) {
        return this.userService.deleteById(id);
    }

    // ---------------- Criteria ----------------

    @GetMapping("/criteria")
    public List<User> criteria() {
        return this.userService.criteriaComplex();
    }

    @GetMapping("/lambda")
    public List<User> lambda() {
        return this.userService.lambdaCriteriaNested();
    }

    @GetMapping("/criteria/optional")
    public List<User> criteriaOptional(@RequestParam(defaultValue = "true") boolean applyAgeFilter) {
        return this.userService.criteriaWithOptionalConditions(applyAgeFilter);
    }

    @GetMapping("/criteria/group")
    public List<User> criteriaGroup() {
        return this.userService.groupByDeptWithHaving();
    }

    @GetMapping("/criteria/group/lambda")
    public List<User> criteriaGroupLambda() {
        return this.userService.groupByDeptWithHavingLambda();
    }

    @GetMapping("/criteria/advanced")
    public List<User> criteriaAdvanced() {
        return this.userService.criteriaAdvanced();
    }

    @GetMapping("/lambda/advanced")
    public List<User> lambdaAdvanced() {
        return this.userService.lambdaAdvanced();
    }

    @GetMapping("/criteria/projection")
    public List<User> criteriaProjection() {
        return this.userService.criteriaProjection();
    }

    @PutMapping("/criteria")
    public int updateByCriteria() {
        return this.userService.updateByCriteria();
    }

    @PutMapping("/lambda-criteria")
    public int updateByLambdaCriteria() {
        return this.userService.updateByLambdaCriteria();
    }

    @PutMapping("/criteria/increment")
    public int incrementAgeByCriteria() {
        return this.userService.incrementAgeByCriteria();
    }

    @DeleteMapping("/criteria")
    public int deleteByCriteria() {
        return this.userService.deleteByCriteria();
    }

    @DeleteMapping("/lambda-criteria")
    public int deleteByLambdaCriteria() {
        return this.userService.deleteByLambdaCriteria();
    }

    @GetMapping("/count")
    public Long count() {
        return this.userService.countEnabled();
    }

    // ---------------- 分页 ----------------

    @GetMapping("/page")
    public Page<User> page(@RequestParam(defaultValue = "1") int pageNo,
                           @RequestParam(defaultValue = "10") int pageSize) {
        return this.userService.page(pageNo, pageSize);
    }

    @GetMapping("/page/entity")
    public Page<User> pageByEntity(@RequestParam(defaultValue = "1") int pageNo,
                                   @RequestParam(defaultValue = "10") int pageSize) {
        return this.userService.pageByEntity(pageNo, pageSize);
    }

    @GetMapping("/page/sql")
    public Page<User> pageBySql(@RequestParam(defaultValue = "1") int pageNo,
                                @RequestParam(defaultValue = "10") int pageSize) {
        return this.userService.pageBySql(pageNo, pageSize);
    }

    // ---------------- SQL 构造器 / 原生 SQL ----------------

    @GetMapping("/sql")
    public List<User> sqlBuilder() {
        return this.userService.sqlBuilderSelect();
    }

    @GetMapping("/sql/distinct")
    public List<User> sqlBuilderDistinct() {
        return this.userService.sqlBuilderSelectDistinct();
    }

    @PostMapping("/sql")
    public int sqlBuilderInsert(@RequestParam(defaultValue = "sql-user") String name) {
        return this.userService.sqlBuilderInsert(name);
    }

    @PutMapping("/sql")
    public int sqlBuilderUpdate() {
        return this.userService.sqlBuilderUpdate();
    }

    @DeleteMapping("/sql")
    public int sqlBuilderDelete(@RequestParam(defaultValue = "__not_exist__") String name) {
        return this.userService.sqlBuilderDelete(name);
    }

    @GetMapping("/sql/page")
    public Page<User> sqlBuilderPage(@RequestParam(defaultValue = "1") int pageNo,
                                     @RequestParam(defaultValue = "10") int pageSize) {
        return this.userService.sqlBuilderPage(pageNo, pageSize);
    }

    @GetMapping("/sql/join")
    public List<User> sqlBuilderJoin() {
        return this.userService.sqlBuilderJoin();
    }

    @GetMapping("/sql/union")
    public List<User> sqlBuilderUnion() {
        return this.userService.sqlBuilderUnion();
    }

    @GetMapping("/sql/exists")
    public List<User> sqlBuilderExists() {
        return this.userService.sqlBuilderExists();
    }

    @GetMapping("/sql/count")
    public Long sqlBuilderCount() {
        return this.userService.sqlBuilderCount();
    }

    @GetMapping("/raw/by-class")
    public List<User> rawSelectByClass() {
        return this.userService.selectBySqlWithClass();
    }

    @GetMapping("/raw/map")
    public List<Map<String, Object>> rawSelectMap() {
        return this.userService.selectMapRaw();
    }

    @GetMapping("/raw/single-column")
    public List<String> rawSingleColumn() {
        return this.userService.selectSingleColumnRaw();
    }

    @GetMapping("/raw/one-object")
    public Long rawOneObject() {
        return this.userService.selectOneObjectRaw();
    }

    @GetMapping("/raw/page-map")
    public Page<Map<String, Object>> rawPageMap(@RequestParam(defaultValue = "1") int pageNo,
                                                @RequestParam(defaultValue = "10") int pageSize) {
        return this.userService.paginateMapRaw(pageNo, pageSize);
    }

    @PutMapping("/raw")
    public int rawUpdate(@RequestParam Long id, @RequestParam Integer status) {
        return this.userService.updateRaw(id, status);
    }

    @GetMapping("/group")
    public List<Map<String, Object>> group() {
        return this.userService.joinGroupCount();
    }

    @GetMapping("/raw/count")
    public Long rawCount() {
        return this.userService.rawCount();
    }

    // ---------------- 批量 ----------------

    @PostMapping("/batch/jdbc")
    public int[] batchJdbc(@RequestParam(defaultValue = "5") int count) {
        return this.userService.batchInsertJdbcBatch(this.userService.buildSampleUsers(count));
    }

    @PostMapping("/batch/multi")
    public int[] batchMulti(@RequestParam(defaultValue = "5") int count) {
        return this.userService.batchInsertMultiValue(this.userService.buildSampleUsers(count));
    }

    @PostMapping("/batch/default")
    public int[] batchDefault(@RequestParam(defaultValue = "5") int count) {
        return this.userService.batchInsertDefaultMode(this.userService.buildSampleUsers(count));
    }

    // ---------------- 自定义 ID / 手工获取 ID ----------------

    @PostMapping("/custom-id")
    public int customId(@RequestParam(defaultValue = "custom-user") String name) {
        return this.userService.insertWithCustomId(name);
    }

    @GetMapping("/custom-id")
    public List<CustomIdUser> customIdList() {
        return this.userService.listCustomIdUsers();
    }

    @GetMapping("/id/snowflake")
    public long snowflakeId() {
        return this.userService.nextSnowflakeId();
    }

    @GetMapping("/id/others")
    public Map<String, String> otherIds() {
        return this.userService.nextOtherIds();
    }

    @PostMapping("/id/assign")
    public Long insertSnowflakeUser(@RequestParam(defaultValue = "snowflake-user") String name) {
        return this.userService.insertSnowflakeUser(name);
    }

    @PostMapping("/id/uuid")
    public String insertUuidUser(@RequestParam(defaultValue = "uuid-user") String name) {
        return this.userService.insertUuidUser(name);
    }

    @PostMapping("/id/object")
    public String insertObjectIdUser(@RequestParam(defaultValue = "object-user") String name) {
        return this.userService.insertObjectIdUser(name);
    }

    @PostMapping("/id/nano")
    public String insertNanoIdUser(@RequestParam(defaultValue = "nano-user") String name) {
        return this.userService.insertNanoIdUser(name);
    }

    @PostMapping("/id/ulid")
    public String insertUlidUser(@RequestParam(defaultValue = "ulid-user") String name) {
        return this.userService.insertUlidUser(name);
    }

    // ---------------- 事务 ----------------

    @PostMapping("/tx")
    public int transaction(@RequestBody User user) {
        this.userService.createWithAudit(user);
        return 1;
    }

    @PostMapping("/tx/rollback")
    public int transactionRollback(@RequestBody User user) {
        try {
            this.userService.createWithAuditRollback(user);
        } catch (IllegalStateException ignored) {
            // 示例接口：捕获异常后返回 0，调用方可用 GET /users/one?id= 验证数据已回滚
        }
        return 0;
    }
}
