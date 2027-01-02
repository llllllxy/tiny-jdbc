package org.tinycloud.jdbc.codegen;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.tinycloud.jdbc.annotation.IdType;
import org.tinycloud.jdbc.codegen.config.CodegenConfig;
import org.tinycloud.jdbc.codegen.config.DataSourceConfig;
import org.tinycloud.jdbc.codegen.config.PackageConfig;
import org.tinycloud.jdbc.codegen.config.StrategyConfig;
import org.tinycloud.jdbc.codegen.meta.ColumnMeta;
import org.tinycloud.jdbc.codegen.meta.TableMeta;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 *  基于内存构造的 {@link TableMeta}/{@link ColumnMeta}，在临时输出目录中生成实体与 DAO，
 * 校验默认/显式 {@link IdType} 输出及类型映射（无需连接数据库）。
 * </p>
 */
public class CodeGeneratorTest {

    private Path tempDir;

    @BeforeEach
    public void setUp() throws Exception {
        tempDir = Files.createTempDirectory("codegen-test");
    }

    @AfterEach
    public void tearDown() {
        deleteRecursively(tempDir.toFile());
    }

    private void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        file.delete();
    }

    private CodeGenerator createGenerator(IdType idType) throws Exception {
        return createGenerator(idType, true);
    }

    private CodeGenerator createGenerator(IdType idType, boolean enableLombok) throws Exception {
        StrategyConfig.Builder strategyBuilder = StrategyConfig.builder().includeTables("test_table")
                .enableLombok(enableLombok);
        if (idType != null) {
            strategyBuilder.idType(idType);
        }

        CodegenConfig config = CodegenConfig.builder()
                .dataSourceConfig(DataSourceConfig.builder()
                        .url("jdbc:mysql://127.0.0.1:3306/test")
                        .username("root")
                        .password("root")
                        .build())
                .packageConfig(PackageConfig.builder().parent("com.example").entity("entity").dao("dao").build())
                .strategyConfig(strategyBuilder.build())
                .outputDir(tempDir.toString())
                .author("tester")
                .build();
        return new CodeGenerator(config);
    }

    private TableMeta buildTable(boolean idAutoIncrement) {
        TableMeta table = new TableMeta();
        table.setTableName("test_table");
        table.setRemarks("测试表");

        List<ColumnMeta> columns = new ArrayList<>();

        ColumnMeta id = new ColumnMeta();
        id.setColumnName("id");
        id.setDataType(Types.BIGINT);
        id.setColumnSize(20);
        id.setDecimalDigits(0);
        id.setPrimaryKey(true);
        id.setAutoIncrement(idAutoIncrement);
        id.setNullable(false);
        id.setRemarks("主键");
        columns.add(id);

        ColumnMeta name = new ColumnMeta();
        name.setColumnName("name");
        name.setDataType(Types.VARCHAR);
        name.setColumnSize(64);
        name.setDecimalDigits(0);
        name.setNullable(true);
        name.setRemarks("名称");
        columns.add(name);

        ColumnMeta createTime = new ColumnMeta();
        createTime.setColumnName("create_time");
        createTime.setDataType(Types.DATE);
        createTime.setColumnSize(10);
        createTime.setDecimalDigits(0);
        createTime.setNullable(false);
        createTime.setRemarks("创建时间");
        columns.add(createTime);

        table.setColumns(columns);
        return table;
    }

    private void invokeGenerate(CodeGenerator generator, TableMeta table, boolean entity, boolean dao) throws Exception {
        if (entity) {
            Method entityMethod = CodeGenerator.class.getDeclaredMethod("generateEntity", TableMeta.class);
            entityMethod.setAccessible(true);
            entityMethod.invoke(generator, table);
        }
        if (dao) {
            Method daoMethod = CodeGenerator.class.getDeclaredMethod("generateDao", TableMeta.class);
            daoMethod.setAccessible(true);
            daoMethod.invoke(generator, table);
        }
    }

    private String readFile(String relativePath) throws Exception {
        File file = new File(tempDir.toFile(), relativePath);
        assertTrue(file.exists(), "生成文件缺失: " + relativePath);
        return new String(Files.readAllBytes(file.toPath()), "UTF-8");
    }

    // ===== UTF-8 输出：中文表/列注释按 UTF-8 原始字节写入 =====
    @Test
    public void testGeneratedSourceUsesUtf8() throws Exception {
        CodeGenerator generator = createGenerator(null);
        invokeGenerate(generator, buildTable(true), true, false);

        Path entityPath = tempDir.resolve("com/example/entity/TestTable.java");
        byte[] bytes = Files.readAllBytes(entityPath);
        String source = new String(bytes, StandardCharsets.UTF_8);
        assertTrue(source.contains("测试表"), "UTF-8 解码后应保留中文表注释");
        assertTrue(source.contains("主键"), "UTF-8 解码后应保留中文列注释");
        assertTrue(contains(bytes, "测试表".getBytes(StandardCharsets.UTF_8)), "生成内容必须是 UTF-8 编码");
    }

    private boolean contains(byte[] source, byte[] target) {
        for (int i = 0; i <= source.length - target.length; i++) {
            int j = 0;
            while (j < target.length && source[i + j] == target[j]) {
                j++;
            }
            if (j == target.length) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void testEntityDefaultIdTypeAutoIncrement() throws Exception {
        CodeGenerator generator = createGenerator(null);
        invokeGenerate(generator, buildTable(true), true, true);

        String entity = readFile("com/example/entity/TestTable.java");
        assertTrue(entity.contains("@Id(idType = IdType.AUTO_INCREMENT)"), "应包含自增主键注解");

        // 类型映射：BIGINT -> Long，DATE -> LocalDate（带 import）
        assertTrue(entity.contains("private Long id;"), "BIGINT 应映射为 Long");
        assertTrue(entity.contains("import java.time.LocalDate;"), "date 列应导入 java.time.LocalDate");
        assertTrue(entity.contains("private LocalDate createTime;"), "DATE 应映射为 LocalDate");

        // DAO 主键泛型应使用简单类型 Long
        String dao = readFile("com/example/dao/TestTableDao.java");
        assertTrue(dao.contains("extends BaseDao<TestTable, Long>"), "DAO 主键泛型应为 Long");
    }

    @Test
    public void testDaoImportsPrimaryKeyType() throws Exception {
        TableMeta table = buildTable(true);
        table.getColumns().get(0).setDataType(Types.DATE);
        CodeGenerator generator = createGenerator(null);
        invokeGenerate(generator, table, false, true);

        String dao = readFile("com/example/dao/TestTableDao.java");
        assertTrue(dao.contains("import java.time.LocalDate;"), "DAO 应导入主键类型 LocalDate");
        assertTrue(dao.contains("extends BaseDao<TestTable, LocalDate>"), "DAO 主键泛型应为 LocalDate");
    }

    @Test
    public void testEntityWithoutLombokGeneratesAccessors() throws Exception {
        CodeGenerator generator = createGenerator(null, false);
        invokeGenerate(generator, buildTable(true), true, false);

        String entity = readFile("com/example/entity/TestTable.java");
        assertFalse(entity.contains("@Data"), "关闭 Lombok 时不应输出 @Data");
        assertTrue(entity.contains("public Long getId()"), "应生成 getter");
        assertTrue(entity.contains("public void setId(Long id)"), "应生成 setter");
        assertTrue(entity.contains("public LocalDate getCreateTime()"), "应生成日期字段 getter");
    }

    // ===== 默认 IdType（未设置）：非自增主键 -> INPUT =====
    @Test
    public void testEntityDefaultIdTypeInput() throws Exception {
        CodeGenerator generator = createGenerator(null);
        invokeGenerate(generator, buildTable(false), true, false);

        String entity = readFile("com/example/entity/TestTable.java");
        assertTrue(entity.contains("@Id(idType = IdType.INPUT)"), "非自增主键应生成 INPUT");
    }

    // ===== 显式 IdType：固定使用用户配置 =====
    @Test
    public void testEntityExplicitIdType() throws Exception {
        CodeGenerator generator = createGenerator(IdType.ASSIGN_ID);
        invokeGenerate(generator, buildTable(true), true, false);

        String entity = readFile("com/example/entity/TestTable.java");
        assertTrue(entity.contains("@Id(idType = IdType.ASSIGN_ID)"), "应使用显式配置的 ASSIGN_ID");
        assertFalse(entity.contains("AUTO_INCREMENT"), "显式配置后不应再自动推断为 AUTO_INCREMENT");
    }

    // ===== 类注释：空表注释时 @author/@date 仍必须输出 =====
    @Test
    public void testEntityCommentEmpty_authorDateAlways() throws Exception {
        CodeGenerator generator = createGenerator(null);

        TableMeta table = buildTable(false);
        table.setRemarks(null);
        invokeGenerate(generator, table, true, false);

        String entity = readFile("com/example/entity/TestTable.java");
        assertTrue(entity.contains("@author tester"), "空表注释时也应输出 @author");
        assertTrue(entity.contains("@date"), "空表注释时也应输出 @date");
        assertTrue(entity.contains("/**") && entity.contains("*/"), "空表注释时应保留类注释块");
        assertFalse(entity.contains("测试表"), "空表注释时不应出现表注释文本");
    }

    // ===== 表过滤：excludeTables 优先于 includeTables =====
    @Test
    public void testExcludeTablesTakesPrecedence() throws Exception {
        StrategyConfig strategy = StrategyConfig.builder()
                .includeTables("test_table", "excluded_table")
                .excludeTables("excluded_table")
                .build();
        CodegenConfig config = CodegenConfig.builder()
                .dataSourceConfig(DataSourceConfig.builder().url("jdbc:mysql://x").username("u").password("p").build())
                .packageConfig(PackageConfig.builder().parent("com.example").entity("entity").dao("dao").build())
                .strategyConfig(strategy).outputDir(tempDir.toString()).build();
        CodeGenerator generator = new CodeGenerator(config);

        java.lang.reflect.Method filter = CodeGenerator.class.getDeclaredMethod("filterTables", List.class);
        filter.setAccessible(true);
        TableMeta keep = new TableMeta();
        keep.setTableName("test_table");
        TableMeta drop = new TableMeta();
        drop.setTableName("excluded_table");
        TableMeta other = new TableMeta();
        other.setTableName("other_table");

        @SuppressWarnings("unchecked")
        List<TableMeta> result = (List<TableMeta>) filter.invoke(generator,
                java.util.Arrays.asList(keep, drop, other));
        org.junit.jupiter.api.Assertions.assertEquals(1, result.size(), "只应保留 test_table");
        org.junit.jupiter.api.Assertions.assertEquals("test_table", result.get(0).getTableName(), "保留 test_table");
    }

    // ===== 表名前缀/后缀剥离 =====
    @Test
    public void testTablePrefixAndSuffixStripped() throws Exception {
        StrategyConfig strategy = StrategyConfig.builder()
                .includeTables("t_xxl_job_info_log")
                .tablePrefix("t_").tableSuffix("_log")
                .build();
        CodegenConfig config = CodegenConfig.builder()
                .dataSourceConfig(DataSourceConfig.builder().url("jdbc:mysql://x").username("u").password("p").build())
                .packageConfig(PackageConfig.builder().parent("com.example").entity("entity").dao("dao").build())
                .strategyConfig(strategy).outputDir(tempDir.toString()).build();
        CodeGenerator generator = new CodeGenerator(config);

        java.lang.reflect.Method resolve = CodeGenerator.class.getDeclaredMethod("resolveClassName", String.class);
        resolve.setAccessible(true);
        Object className = resolve.invoke(generator, "t_xxl_job_info_log");
        org.junit.jupiter.api.Assertions.assertEquals("XxlJobInfo", className, "前后缀剥离后类名应为 XxlJobInfo");
    }

    // ===== 列忽略：精确列名 + 前缀 =====
    @Test
    public void testIgnoreColumnsAndPrefixes() throws Exception {
        StrategyConfig strategy = StrategyConfig.builder()
                .includeTables("test_table")
                .ignoreColumn("name").ignoreColumnPrefix("create_")
                .build();
        CodegenConfig config = CodegenConfig.builder()
                .dataSourceConfig(DataSourceConfig.builder().url("jdbc:mysql://x").username("u").password("p").build())
                .packageConfig(PackageConfig.builder().parent("com.example").entity("entity").dao("dao").build())
                .strategyConfig(strategy).outputDir(tempDir.toString()).build();
        CodeGenerator generator = new CodeGenerator(config);
        invokeGenerate(generator, buildTable(true), true, false);

        String entity = readFile("com/example/entity/TestTable.java");
        assertFalse(entity.contains("private String name;"), "name 列应被忽略");
        assertFalse(entity.contains("private LocalDate createTime;"), "create_time 列应被前缀忽略");
        assertTrue(entity.contains("private Long id;"), "主键应保留");
    }

    // ===== fileOverride=false：已存在文件跳过且不覆盖 =====
    @Test
    public void testFileOverrideFalseSkipsExistingFile() throws Exception {
        CodeGenerator generator = createGenerator(null);
        invokeGenerate(generator, buildTable(true), true, false);
        File entityFile = tempDir.resolve("com/example/entity/TestTable.java").toFile();
        Files.write(entityFile.toPath(), "// user edited\n".getBytes(StandardCharsets.UTF_8));

        invokeGenerate(generator, buildTable(true), true, false);
        String content = new String(Files.readAllBytes(entityFile.toPath()), "UTF-8");
        assertTrue(content.startsWith("// user edited"), "默认不覆盖用户手改文件");
        assertFalse(new File(entityFile.getAbsolutePath() + ".bak").exists(), "不应产生 .bak 文件");
    }

    // ===== fileOverride=true：备份原文件为 .java.bak 后覆盖 =====
    @Test
    public void testFileOverrideTrueBacksUpThenOverwrites() throws Exception {
        StrategyConfig strategy = StrategyConfig.builder().includeTables("test_table").build();
        CodegenConfig config = CodegenConfig.builder()
                .dataSourceConfig(DataSourceConfig.builder().url("jdbc:mysql://x").username("u").password("p").build())
                .packageConfig(PackageConfig.builder().parent("com.example").entity("entity").dao("dao").build())
                .strategyConfig(strategy).outputDir(tempDir.toString()).author("tester")
                .fileOverride(true).build();
        CodeGenerator generator = new CodeGenerator(config);

        invokeGenerate(generator, buildTable(true), true, false);
        File entityFile = tempDir.resolve("com/example/entity/TestTable.java").toFile();
        Files.write(entityFile.toPath(), "// user edited\n".getBytes(StandardCharsets.UTF_8));

        invokeGenerate(generator, buildTable(true), true, false);
        String content = new String(Files.readAllBytes(entityFile.toPath()), "UTF-8");
        assertTrue(content.contains("@Table(\"test_table\")"), "应覆盖为生成内容");
        assertTrue(new File(entityFile.getAbsolutePath() + ".bak").exists(), "应保留 .bak 备份");
        String backup = new String(Files.readAllBytes(
                new File(entityFile.getAbsolutePath() + ".bak").toPath()), "UTF-8");
        assertTrue(backup.startsWith("// user edited"), "备份应是用户手改内容");
    }

    // ===== 自动填充字段识别：按 AuditMetaObjectHandler 的属性名标注注释 =====
    @Test
    public void testAutoFillFieldsAnnotatedInEntity() throws Exception {
        TableMeta table = buildTable(true);
        ColumnMeta createBy = new ColumnMeta();
        createBy.setColumnName("create_user_id");
        createBy.setDataType(Types.BIGINT);
        createBy.setColumnSize(20);
        createBy.setNullable(true);
        table.getColumns().add(createBy);
        ColumnMeta updateTime = new ColumnMeta();
        updateTime.setColumnName("update_time");
        updateTime.setDataType(Types.TIMESTAMP);
        updateTime.setColumnSize(19);
        updateTime.setNullable(true);
        table.getColumns().add(updateTime);

        CodeGenerator generator = createGenerator(null);
        invokeGenerate(generator, table, true, false);
        String entity = readFile("com/example/entity/TestTable.java");
        assertTrue(entity.contains("自动填充（INSERT）：由 AuditMetaObjectHandler 赋值"), "create_user_id 应标注 INSERT 填充");
        assertTrue(entity.contains("自动填充（INSERT / UPDATE）：由 AuditMetaObjectHandler 赋值"), "update_time 应标注 INSERT / UPDATE 填充");
    }

    // ===== 自动填充识别不受 useActualColumnNames 影响 =====
    @Test
    public void testAutoFillRecognizedWithActualColumnNames() throws Exception {
        StrategyConfig strategy = StrategyConfig.builder()
                .includeTables("test_table").useActualColumnNames(true).build();
        CodegenConfig config = CodegenConfig.builder()
                .dataSourceConfig(DataSourceConfig.builder().url("jdbc:mysql://x").username("u").password("p").build())
                .packageConfig(PackageConfig.builder().parent("com.example").entity("entity").dao("dao").build())
                .strategyConfig(strategy).outputDir(tempDir.toString()).build();
        TableMeta table = buildTable(true);
        ColumnMeta updateBy = new ColumnMeta();
        updateBy.setColumnName("update_user_id");
        updateBy.setDataType(Types.BIGINT);
        updateBy.setColumnSize(20);
        updateBy.setNullable(true);
        table.getColumns().add(updateBy);
        invokeGenerate(new CodeGenerator(config), table, true, false);

        String entity = readFile("com/example/entity/TestTable.java");
        assertTrue(entity.contains("自动填充（INSERT / UPDATE）"), "实际列名模式下仍应识别填充字段");
    }

    // ===== 文件名格式化：实体/DAO 按 %s 格式生成且互相引用一致 =====
    @Test
    public void testFormatEntityAndDaoNames() throws Exception {
        StrategyConfig strategy = StrategyConfig.builder()
                .includeTables("test_table")
                .formatEntityName("%sEntity")
                .formatDaoName("%sMapper")
                .build();
        CodegenConfig config = CodegenConfig.builder()
                .dataSourceConfig(DataSourceConfig.builder().url("jdbc:mysql://x").username("u").password("p").build())
                .packageConfig(PackageConfig.builder().parent("com.example").entity("entity").dao("dao").build())
                .strategyConfig(strategy).outputDir(tempDir.toString()).build();
        invokeGenerate(new CodeGenerator(config), buildTable(true), true, true);

        String entity = readFile("com/example/entity/TestTableEntity.java");
        assertTrue(entity.contains("public class TestTableEntity"), "实体类名应为 TestTableEntity");
        String dao = readFile("com/example/dao/TestTableEntityMapper.java");
        assertTrue(dao.contains("extends BaseDao<TestTableEntity,"), "DAO 应引用格式化后的实体类名");
        assertTrue(dao.contains("public class TestTableEntityMapper"), "DAO 类名应为 TestTableEntityMapper");
    }

    // ===== 类名格式必须包含 %s =====
    @Test
    public void testInvalidFormatRejected() {
        try {
            StrategyConfig.builder().includeTables("t").formatEntityName("NoPlaceHolder");
            org.junit.jupiter.api.Assertions.fail("format without %s should be rejected");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("%s"), "错误信息应提示 %s");
        }
    }

    // ===== 类注释：有表注释时 @author/@date 仍必须输出，且包含表注释 =====
    @Test
    public void testEntityCommentPresent_authorDateAlways() throws Exception {
        CodeGenerator generator = createGenerator(null);

        TableMeta table = buildTable(true);
        table.setRemarks("业务表");
        invokeGenerate(generator, table, true, false);

        String entity = readFile("com/example/entity/TestTable.java");
        assertTrue(entity.contains("@author tester"), "有表注释时也应输出 @author");
        assertTrue(entity.contains("@date"), "有表注释时也应输出 @date");
        assertTrue(entity.contains("业务表"), "有表注释时应包含表注释文本");
    }
}
