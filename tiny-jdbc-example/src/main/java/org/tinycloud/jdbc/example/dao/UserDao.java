package org.tinycloud.jdbc.example.dao;

import org.springframework.stereotype.Repository;
import org.tinycloud.jdbc.BaseDao;
import org.tinycloud.jdbc.example.entity.User;

/** 继承 BaseDao 即获得完整 CRUD / 分页 / 条件构造能力，无需写 Mapper XML。 */
@Repository
public class UserDao extends BaseDao<User, Long> {
}
