package org.tinycloud.jdbc.verify;

import org.junit.jupiter.api.Test;
import org.tinycloud.jdbc.page.IPageHandle;
import org.tinycloud.jdbc.page.Oracle12cPageHandleImpl;
import org.tinycloud.jdbc.page.PageHandleFactory;
import org.tinycloud.jdbc.page.PagingSQLProvider;
import org.tinycloud.jdbc.util.DbType;
import org.tinycloud.jdbc.util.DbTypeUtils;

/**
 * SQL Server 分页回归：真实 URL 统一识别为 SQLSERVER，使用 OFFSET/FETCH 方言。
 */
public class SqlServerPaginationVerifyMain {

    @Test
    public void testAll() {
        verifyUrlRecognition();
        verifyHandlerAndSql();
        System.out.println("SqlServerPaginationVerifyMain passed.");
    }

    private static void verifyUrlRecognition() {
        assertEquals(DbType.SQLSERVER,
                DbTypeUtils.parseDbType("jdbc:sqlserver://127.0.0.1:1433;databaseName=test"));
        assertEquals(DbType.SQLSERVER,
                DbTypeUtils.parseDbType("jdbc:microsoft:sqlserver://127.0.0.1:1433;databaseName=test"));
    }

    private static void verifyHandlerAndSql() {
        IPageHandle handle = PageHandleFactory.createPageHandleByDbType(DbType.SQLSERVER);
        assertTrue(handle instanceof Oracle12cPageHandleImpl, "should use OFFSET/FETCH");
        PagingSQLProvider p = handle.handlerPagingSQL("SELECT id FROM t ORDER BY id DESC", 2L, 10L);
        assertEquals("SELECT id FROM t ORDER BY id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", p.getSql());
        assertEquals(10L, p.getParameters()[0]);
        assertEquals(10L, p.getParameters()[1]);
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    private static void assertEquals(Object expected, Object actual) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new IllegalStateException("expected=" + expected + ", actual=" + actual);
        }
    }
}
