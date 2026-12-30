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
import org.tinycloud.jdbc.example.dao.LogicDeleteUserDao;
import org.tinycloud.jdbc.example.entity.LogicDeleteUser;

import java.util.List;

/** 逻辑删除示例接口：删除后数据库行仍在（deleted=1），查询自动过滤。 */
@RestController
@RequestMapping("/logic-users")
public class LogicDeleteController {
    private final LogicDeleteUserDao dao;

    public LogicDeleteController(LogicDeleteUserDao dao) {
        this.dao = dao;
    }

    @GetMapping
    public List<LogicDeleteUser> list() {
        return this.dao.selectAll();
    }

    @GetMapping("/{id}")
    public LogicDeleteUser get(@PathVariable Long id) {
        return this.dao.selectById(id);
    }

    @PostMapping
    public LogicDeleteUser create(@RequestParam String name) {
        LogicDeleteUser user = new LogicDeleteUser();
        user.setUserName(name);
        user.setStatus(1);
        this.dao.insert(user);
        return user;
    }

    @PutMapping("/{id}")
    public int updateStatus(@PathVariable Long id, @RequestParam Integer status) {
        LogicDeleteUser user = new LogicDeleteUser();
        user.setId(id);
        user.setStatus(status);
        return this.dao.updateById(user);
    }

    @DeleteMapping("/{id}")
    public int delete(@PathVariable Long id) {
        return this.dao.deleteById(id);
    }
}
