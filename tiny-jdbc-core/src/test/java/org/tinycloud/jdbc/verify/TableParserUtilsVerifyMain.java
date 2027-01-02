package org.tinycloud.jdbc.verify;

import org.junit.jupiter.api.Test;
import org.tinycloud.jdbc.annotation.Column;
import org.tinycloud.jdbc.exception.TinyJdbcException;
import org.tinycloud.jdbc.util.TableParserUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * TableParserUtils.resolveColumnName 与 resolveColumnToPropertyMap 的测试。
 */
public class TableParserUtilsVerifyMain {

    public static class Demo {
        @Column(value = "CUSTOM_COL")
        private String customField;

        private String plainField;

        @Column(value = "IGNORED", exist = false)
        private String ignoredField;
    }

    // 验证：@Column.value() 优先
    @Test
    public void testResolveColumnNameFromAnnotation() {
        assertEquals("CUSTOM_COL", TableParserUtils.resolveColumnName(Demo.class, "customField"));
    }

    // 验证：无 @Column 时驼峰转下划线
    @Test
    public void testResolveColumnNameDefaultUnderline() {
        assertEquals("plain_field", TableParserUtils.resolveColumnName(Demo.class, "plainField"));
    }

    // 验证：字段不存在时报错
    @Test
    public void testResolveColumnNameMissingFieldThrows() {
        try {
            TableParserUtils.resolveColumnName(Demo.class, "notExist");
            fail("expected TinyJdbcException for missing field");
        } catch (TinyJdbcException e) {
            assertTrue(e.getMessage().contains("no field named"));
        }
    }

    // 验证：列名→属性名映射（@Column 优先、默认下划线、exist=false 跳过）
    @Test
    public void testResolveColumnToPropertyMap() {
        Map<String, String> map = TableParserUtils.resolveColumnToPropertyMap(Demo.class);
        assertEquals("customField", map.get("custom_col"));
        assertEquals("plainField", map.get("plain_field"));
        assertFalse(map.containsKey("ignored"));
        assertFalse(map.containsKey("ignored_field"));
    }

    // 验证：isPersistentField —— 仅有效字段为 true；exist=false / 不存在 / null / 空 均为 false
    @Test
    public void testIsPersistentField() {
        assertTrue(TableParserUtils.isPersistentField(Demo.class, "customField"));
        assertTrue(TableParserUtils.isPersistentField(Demo.class, "plainField"));
        assertFalse(TableParserUtils.isPersistentField(Demo.class, "ignoredField"));
        assertFalse(TableParserUtils.isPersistentField(Demo.class, "notExist"));
        assertFalse(TableParserUtils.isPersistentField(null, "customField"));
        assertFalse(TableParserUtils.isPersistentField(Demo.class, null));
        assertFalse(TableParserUtils.isPersistentField(Demo.class, ""));
    }
}
