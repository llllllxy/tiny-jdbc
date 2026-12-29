package org.tinycloud.jdbc.example.dao;

import org.springframework.stereotype.Repository;
import org.tinycloud.jdbc.BaseDao;
import org.tinycloud.jdbc.example.entity.SnowflakeIdUser;

/** ASSIGN_ID 示例 DAO。 */
@Repository
public class SnowflakeIdUserDao extends BaseDao<SnowflakeIdUser, Long> {
}
