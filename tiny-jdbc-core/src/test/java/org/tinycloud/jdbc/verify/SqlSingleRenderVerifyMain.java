package org.tinycloud.jdbc.verify;

import org.junit.jupiter.api.Test;
import org.tinycloud.jdbc.sql.SQL;
import org.tinycloud.jdbc.support.SqlProvider;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 无状态单次渲染测试：验证 {@link SQL#toSqlProvider()} 与 toSql() / getParameters() 结果一致，
 * 且后续链式追加条件总能反映最新状态（无缓存、无失效问题）。
 */
public class SqlSingleRenderVerifyMain {

    @Test
    public void testToSqlProviderMatchesToSqlAndGetParameters() {
        SQL<VerifyDemoEntity> sql = SQL.table(VerifyDemoEntity.class)
                .select(VerifyDemoEntity::getId, VerifyDemoEntity::getCreateUserId)
                .where(c -> c.in(VerifyDemoEntity::getId, Arrays.asList(1L, 2L)).ge(VerifyDemoEntity::getCreateUserId, 18))
                .orderBy(VerifyDemoEntity::getId)
                .limit(10);

        SqlProvider provider = sql.toSqlProvider();
        assertEquals(sql.toSql(), provider.getSql());
        assertEquals(sql.getParameters(), provider.getParameters());
        assertEquals(Arrays.asList(1L, 2L, 18), provider.getParameters());
    }

    @Test
    public void testChainingAfterToSqlProviderReflectsLatestState() {
        SQL<VerifyDemoEntity> sql = SQL.table(VerifyDemoEntity.class)
                .select().where(c -> c.eq("status", 1));
        String before = sql.toSqlProvider().getSql();

        sql.orderBy("id").limit(5);
        SqlProvider after = sql.toSqlProvider();
        assertEquals(before + " ORDER BY id ASC LIMIT 5", after.getSql());
        assertEquals(Arrays.asList(1), after.getParameters());
    }

    @Test
    public void testParameterListIsFreshEachCall() {
        SQL<VerifyDemoEntity> sql = SQL.table(VerifyDemoEntity.class)
                .select().where(c -> c.eq("status", 1));
        List<Object> params = sql.toSqlProvider().getParameters();
        params.clear();
        assertEquals(Arrays.asList(1), sql.toSqlProvider().getParameters(), "每次调用应返回独立的参数列表");
    }

    @Test
    public void testUnionPipelineRendersAllSegments() {
        SQL<VerifyDemoEntity> young = SQL.table(VerifyDemoEntity.class)
                .select("id").where(c -> c.lt("age", 20));
        SQL<VerifyDemoEntity> old = SQL.table(VerifyDemoEntity.class)
                .select("id").where(c -> c.gt("age", 40));

        SqlProvider provider = young.union(old).toSqlProvider();
        assertEquals(Arrays.asList(20, 40), provider.getParameters());
        assertEquals(young.toSql(), provider.getSql());
        assertEquals(young.getParameters(), provider.getParameters());
    }
}