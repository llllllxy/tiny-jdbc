package org.tinycloud.jdbc.example.dao;

import org.springframework.stereotype.Repository;
import org.tinycloud.jdbc.BaseDao;
import org.tinycloud.jdbc.example.entity.UlidUser;

/** ULID 示例 DAO。 */
@Repository
public class UlidUserDao extends BaseDao<UlidUser, String> {
}
