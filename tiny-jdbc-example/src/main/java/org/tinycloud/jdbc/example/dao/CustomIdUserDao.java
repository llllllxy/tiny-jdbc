package org.tinycloud.jdbc.example.dao;

import org.springframework.stereotype.Repository;
import org.tinycloud.jdbc.BaseDao;
import org.tinycloud.jdbc.example.entity.CustomIdUser;

/** 自定义主键实体 DAO。 */
@Repository
public class CustomIdUserDao extends BaseDao<CustomIdUser, String> {
}
