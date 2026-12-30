package org.tinycloud.jdbc.example.dao;

import org.springframework.stereotype.Repository;
import org.tinycloud.jdbc.BaseDao;
import org.tinycloud.jdbc.example.entity.LogicDeleteUser;

/** 逻辑删除示例 DAO。 */
@Repository
public class LogicDeleteUserDao extends BaseDao<LogicDeleteUser, Long> {
}
