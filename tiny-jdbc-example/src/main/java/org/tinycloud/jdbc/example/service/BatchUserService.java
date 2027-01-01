package org.tinycloud.jdbc.example.service;

import org.springframework.stereotype.Service;
import org.tinycloud.jdbc.criteria.update.UpdateCriteria;
import org.tinycloud.jdbc.example.dao.BatchUserDao;
import org.tinycloud.jdbc.example.entity.BatchUser;
import org.tinycloud.jdbc.support.BatchMode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 批量更新 / 批量删除（{@code updateByIds} / {@code updateBatch} / {@code deleteBatch}）示例。
 */
@Service
public class BatchUserService {

    private final BatchUserDao batchUserDao;

    public BatchUserService(BatchUserDao batchUserDao) {
        this.batchUserDao = batchUserDao;
    }

    /** 新增一条示例数据。 */
    public BatchUser create(String userName, Integer status) {
        BatchUser user = new BatchUser();
        user.setUserName(userName);
        user.setStatus(status);
        this.batchUserDao.insert(user);
        return user;
    }

    /** 按主键集合批量更新非空字段（逻辑删除过滤自动生效）。 */
    public int updateStatusByIds(Collection<Long> ids, Integer newStatus) {
        BatchUser patch = new BatchUser();
        patch.setStatus(newStatus);
        return this.batchUserDao.updateByIds(ids, patch);
    }

    /** 批量按主键更新（JDBC_BATCH：要求各实体非空列一致）。 */
    public int[] updateBatchJdbc(List<BatchUser> users) {
        return this.batchUserDao.updateBatch(users, true, BatchMode.JDBC_BATCH);
    }

    /** 批量按主键更新（MULTI_VALUE：逐实体执行，允许各实体列集不同）。 */
    public int[] updateBatchMultiValue(List<BatchUser> users) {
        return this.batchUserDao.updateBatch(users, true, BatchMode.MULTI_VALUE);
    }

    /** 按实体主键批量逻辑删除（提取主键后等价于 deleteByIds）。 */
    public int deleteBatchByIds(Collection<Long> ids) {
        List<BatchUser> users = new ArrayList<>(ids.size());
        for (Long id : ids) {
            BatchUser user = new BatchUser();
            user.setId(id);
            users.add(user);
        }
        return this.batchUserDao.deleteBatch(users);
    }

    /** 条件构造器更新示例：SET 非空字段更新未删除数据。 */
    public int updateStatusByCriteria(Long id, Integer newStatus) {
        return this.batchUserDao.update(new UpdateCriteria<BatchUser>()
                .set("status", newStatus).eq("id", id));
    }
}
