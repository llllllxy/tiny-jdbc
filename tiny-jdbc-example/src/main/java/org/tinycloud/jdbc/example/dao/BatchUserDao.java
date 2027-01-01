package org.tinycloud.jdbc.example.dao;

import org.springframework.stereotype.Repository;
import org.tinycloud.jdbc.BaseDao;
import org.tinycloud.jdbc.example.entity.BatchUser;

/** 批量更新 / 批量删除示例 DAO。 */
@Repository
public class BatchUserDao extends BaseDao<BatchUser, Long> {
}
