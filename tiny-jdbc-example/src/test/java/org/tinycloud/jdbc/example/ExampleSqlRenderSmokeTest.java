package org.tinycloud.jdbc.example;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.tinycloud.jdbc.example.dao.UserDao;
import org.tinycloud.jdbc.example.entity.User;
import org.tinycloud.jdbc.sql.SQL;
import org.tinycloud.jdbc.support.SqlProvider;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * H2 真实执行冒烟：验证 SQL 构造器单次渲染 toSqlProvider() 与真实查询结果一致。
 */
@SpringBootTest
class ExampleSqlRenderSmokeTest {

    @Autowired private UserDao userDao;

    @Test
    void sqlBuilderSingleRenderMatchesRealQuery() {
        SQL<User> sql = SQL.table(User.class)
                .select(User::getId, User::getUserName)
                .where(c -> c.eq(User::getStatus, 1))
                .orderBy(User::getId);

        SqlProvider provider = sql.toSqlProvider();
        assertEquals(sql.toSql(), provider.getSql());
        assertEquals(sql.getParameters(), provider.getParameters());
        assertEquals(1, provider.getParameters().size());

        List<User> rows = this.userDao.select(sql);
        assertFalse(rows.isEmpty());
        assertTrue(rows.size() >= 4);

        // 无状态单次渲染：追加条件后重新 toSqlProvider() 立即反映新状态
        sql.limit(2);
        assertTrue(sql.toSqlProvider().getSql().endsWith(" LIMIT 2"));
        assertEquals(2, this.userDao.select(sql).size());
    }
}
