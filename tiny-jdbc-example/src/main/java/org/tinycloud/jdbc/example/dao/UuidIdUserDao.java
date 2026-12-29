package org.tinycloud.jdbc.example.dao;

import org.springframework.stereotype.Repository;
import org.tinycloud.jdbc.BaseDao;
import org.tinycloud.jdbc.example.entity.UuidIdUser;

/** UUID 示例 DAO。 */
@Repository
public class UuidIdUserDao extends BaseDao<UuidIdUser, String> {
}
