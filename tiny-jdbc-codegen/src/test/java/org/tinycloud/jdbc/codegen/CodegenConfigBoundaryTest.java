package org.tinycloud.jdbc.codegen;

import org.junit.jupiter.api.Test;
import org.tinycloud.jdbc.codegen.config.CodegenConfig;
import org.tinycloud.jdbc.codegen.config.DataSourceConfig;
import org.tinycloud.jdbc.codegen.config.PackageConfig;
import org.tinycloud.jdbc.codegen.config.StrategyConfig;
import org.tinycloud.jdbc.codegen.meta.ColumnMeta;
import org.tinycloud.jdbc.codegen.meta.DatabaseMeta;
import org.tinycloud.jdbc.codegen.meta.TableMeta;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 代码生成器配置与元数据边界测试：JDBC 通配符转义、表过滤、主键校验。
 */
public class CodegenConfigBoundaryTest {

    private CodeGenerator createGenerator(StrategyConfig strategy) throws Exception {
        CodegenConfig config = CodegenConfig.builder()
                .dataSourceConfig(DataSourceConfig.builder().url("jdbc:mysql://x").username("u").password("p").build())
                .packageConfig(PackageConfig.builder().parent("com.example").entity("entity").dao("dao").build())
                .strategyConfig(strategy)
                .outputDir(System.getProperty("java.io.tmpdir"))
                .build();
        return new CodeGenerator(config);
    }

    private TableMeta table(String name, int primaryKeyCount) {
        TableMeta table = new TableMeta();
        table.setTableName(name);
        for (int i = 0; i < primaryKeyCount; i++) {
            ColumnMeta column = new ColumnMeta();
            column.setColumnName("id_" + i);
            column.setPrimaryKey(true);
            table.getColumns().add(column);
        }
        return table;
    }

    @Test
    public void testEmptyIncludeTablesKeepsAllExceptExcluded() throws Exception {
        StrategyConfig strategy = StrategyConfig.builder()
                .includeTables("sys_user")
                .excludeTables("sys_log", "sys_temp")
                .build();
        CodeGenerator generator = this.createGenerator(strategy);
        Method filter = CodeGenerator.class.getDeclaredMethod("filterTables", List.class);
        filter.setAccessible(true);

        List<TableMeta> input = Arrays.asList(
                this.table("sys_user", 1), this.table("sys_log", 1), this.table("sys_temp", 1));
        @SuppressWarnings("unchecked")
        List<TableMeta> result = (List<TableMeta>) filter.invoke(generator, input);
        assertEquals(1, result.size(), "未配置 includeTables 时应保留全部非排除表");
        assertEquals("sys_user", result.get(0).getTableName());
    }

    @Test
    public void testValidateTableRejectsNoPrimaryKeyAndCompositePrimaryKey() throws Exception {
        CodeGenerator generator = this.createGenerator(
                StrategyConfig.builder().includeTables("no_pk", "composite_pk").build());
        Method validate = CodeGenerator.class.getDeclaredMethod("validateTable", TableMeta.class);
        validate.setAccessible(true);

        try {
            validate.invoke(generator, this.table("no_pk", 0));
            fail("无主键表应抛异常");
        } catch (java.lang.reflect.InvocationTargetException e) {
            assertTrue(e.getCause() instanceof IllegalStateException);
            assertTrue(e.getCause().getMessage().contains("无主键"));
        }

        try {
            validate.invoke(generator, this.table("composite_pk", 2));
            fail("联合主键表应抛异常");
        } catch (java.lang.reflect.InvocationTargetException e) {
            assertTrue(e.getCause() instanceof IllegalStateException);
            assertTrue(e.getCause().getMessage().contains("联合主键"));
        }
    }

    @Test
    public void testGetColumnsEscapesWildcardsInTableName() throws Exception {
        final String[] capturedPattern = new String[1];
        ResultSet emptyRs = (ResultSet) Proxy.newProxyInstance(
                ResultSet.class.getClassLoader(), new Class<?>[]{ResultSet.class},
                (proxy, method, args) -> {
                    if ("next".equals(method.getName())) {
                        return false;
                    }
                    return null;
                });
        DatabaseMetaData metaData = (DatabaseMetaData) Proxy.newProxyInstance(
                DatabaseMetaData.class.getClassLoader(), new Class<?>[]{DatabaseMetaData.class},
                (proxy, method, args) -> {
                    if ("getSearchStringEscape".equals(method.getName())) {
                        return "\\";
                    }
                    if ("getColumns".equals(method.getName())) {
                        capturedPattern[0] = (String) args[2];
                        return emptyRs;
                    }
                    if ("getPrimaryKeys".equals(method.getName())) {
                        return emptyRs;
                    }
                    return null;
                });

        Method getColumns = DatabaseMeta.class.getDeclaredMethod(
                "getColumns", DatabaseMetaData.class, String.class, String.class, String.class);
        getColumns.setAccessible(true);
        DatabaseMeta meta = new DatabaseMeta(DataSourceConfig.builder()
                .url("jdbc:mysql://x").username("u").password("p").build());
        @SuppressWarnings("unchecked")
        List<ColumnMeta> columns = (List<ColumnMeta>) getColumns.invoke(meta, metaData, null, null, "t_user_100%");

        assertTrue(columns.isEmpty());
        assertEquals("t\\_user\\_100\\%", capturedPattern[0], "表名中的 _ 与 % 必须按 JDBC escape 转义");
    }
}
