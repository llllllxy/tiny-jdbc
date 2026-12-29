package org.tinycloud.jdbc.example.config;

import org.springframework.stereotype.Component;
import org.tinycloud.jdbc.criteria.update.LambdaUpdateCriteria;
import org.tinycloud.jdbc.criteria.update.UpdateCriteria;
import org.tinycloud.jdbc.example.entity.User;
import org.tinycloud.jdbc.fill.FillMetaObject;
import org.tinycloud.jdbc.fill.MetaObjectHandler;

import java.time.LocalDateTime;

/**
 * 自定义填充示例：
 * <ul>
 *     <li>insert 填 createTime / updateTime / status；</li>
 *     <li>updateById 覆盖 updateTime；</li>
 *     <li>条件构造器更新（字符串版 / Lambda 版）同样覆盖 updateTime。</li>
 * </ul>
 */
@Component
public class ExampleMetaObjectHandler implements MetaObjectHandler {

    @Override
    public void insertFill(FillMetaObject metaObject) {
        // 多实体场景按字段存在性填充，避免对没有该字段的实体 setValue 失败
        LocalDateTime now = LocalDateTime.now();
        if (this.hasField(metaObject, "createTime")) {
            metaObject.fillIfNull("createTime", now);
        }
        if (this.hasField(metaObject, "updateTime")) {
            metaObject.fillIfNull("updateTime", now);
        }
        if (this.hasField(metaObject, "status")) {
            metaObject.fillIfNull("status", 1);
        }
    }

    @Override
    public void updateFill(FillMetaObject metaObject) {
        if (this.hasField(metaObject, "updateTime")) {
            metaObject.fillOverride("updateTime", LocalDateTime.now());
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> void updateCriteriaFill(UpdateCriteria<T> criteria, Class<T> entityClass) {
        // 条件构造器更新不会经过实体，如需自动填充必须在此按实体类型判断
        if (criteria != null && entityClass == User.class) {
            ((UpdateCriteria<User>) criteria).set("update_time", LocalDateTime.now());
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> void updateLambdaCriteriaFill(LambdaUpdateCriteria<T> criteria, Class<T> entityClass) {
        if (criteria != null && entityClass == User.class) {
            ((LambdaUpdateCriteria<User>) criteria).set(User::getUpdateTime, LocalDateTime.now());
        }
    }

    private static boolean hasField(FillMetaObject metaObject, String fieldName) {
        try {
            metaObject.getValue(fieldName);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
