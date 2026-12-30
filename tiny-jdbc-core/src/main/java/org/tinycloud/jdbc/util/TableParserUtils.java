package org.tinycloud.jdbc.util;

import org.tinycloud.jdbc.annotation.Column;
import org.tinycloud.jdbc.annotation.LogicDelete;
import org.tinycloud.jdbc.annotation.Id;
import org.tinycloud.jdbc.annotation.Table;
import org.tinycloud.jdbc.exception.TinyJdbcException;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * <p>
 * 表信息解析工具类。
 * </p>
 * <p>
 * 所有「列名解析 / 属性↔列↔结果映射」统一收敛到 {@link #getTableInfo} 生成的 {@link TableInfo}，
 * 遵循唯一规则：{@code @Column.value()} 优先，否则驼峰转下划线；{@code @Column(exist=false)} 字段不参与结果映射。
 * </p>
 *
 * @author liuxingyu01
 * @since 2024-04-12 14:53
 */
public class TableParserUtils {

    private static final Map<Class<?>, TableInfo> tableInfoCache = new ConcurrentHashMap<>(128);

    /**
     * 获取属性列表-Field
     *
     * @param entity 实体类对象
     * @param <T>    泛型
     */
    public static <T> Field[] resolveFields(T entity) {
        if (entity == null) {
            throw new TinyJdbcException("resolveFields entity cannot be null");
        }
        Class<?> clazz = entity.getClass();
        return resolveFields(clazz);
    }

    /**
     * 获取属性列表-Field
     *
     * @param clazz 对象类型
     * @param <T>   泛型
     */
    public static <T> Field[] resolveFields(Class<T> clazz) {
        Field[] fields = ReflectUtils.getFields(clazz);
        if (fields == null || fields.length == 0) {
            throw new TinyJdbcException("resolveFields " + clazz.getName() + " no field defined!");
        }
        return fields;
    }

    /**
     * 获取表名
     *
     * @param entity 实体类对象
     * @param <T>    泛型
     * @return 表名字符串
     */
    public static <T> String getTableName(T entity) {
        if (entity == null) {
            throw new TinyJdbcException("getTableName entity cannot be null!");
        }
        Class<?> clazz = entity.getClass();
        return getTableName(clazz);
    }

    /**
     * 获取表名
     *
     * @param clazz 实体类类型
     * @param <T>   泛型
     * @return 表名字符串
     */
    public static <T> String getTableName(Class<T> clazz) {
        String tableName = getTableInfo(clazz).getTableName();
        if (StrUtils.isEmpty(tableName)) {
            throw new TinyJdbcException("getTableName " + clazz.getName() + " no @Table defined");
        }
        return tableName;
    }

    /**
     * 解析实体字段对应的数据库列名。
     * <p>
     * 列名规则与 {@link #getTableInfo} 保持一致：{@code @Column.value()} 优先，否则驼峰转下划线。
     * </p>
     *
     * @param clazz     实体类类型
     * @param fieldName Java 字段名（驼峰）
     * @return 数据库列名
     */
    public static String resolveColumnName(Class<?> clazz, String fieldName) {
        if (clazz == null || StrUtils.isEmpty(fieldName)) {
            throw new TinyJdbcException("resolveColumnName clazz/fieldName cannot be null or empty");
        }
        TableInfo tableInfo = getTableInfo(clazz);
        String column = tableInfo.getColumn(fieldName);
        if (column == null) {
            throw new TinyJdbcException("resolveColumnName " + clazz.getName() + " no field named " + fieldName);
        }
        return column;
    }

    /**
     * 构建实体「数据库列名(小写) → 属性名」映射，用于结果集映射。
     * <p>
     * 跳过 {@code @Column(exist=false)} 字段；结果来自 {@link #getTableInfo} 的类级缓存。
     * </p>
     *
     * @param clazz 实体类类型
     * @return 列名(小写) → 属性名 映射
     */
    public static Map<String, String> resolveColumnToPropertyMap(Class<?> clazz) {
        return getTableInfo(clazz).getColumnToPropertyMap();
    }

    /**
     * 构建实体「数据库列名(小写) → 字段」映射，供结果集按目标类型精确取值。
     * <p>跳过 {@code @Column(exist=false)} 字段；结果来自 {@link #getTableInfo} 的类级缓存。</p>
     *
     * @param clazz 实体类类型
     * @return 列名(小写) → 字段 映射
     */
    public static Map<String, Field> resolveColumnToFieldMap(Class<?> clazz) {
        return getTableInfo(clazz).getColumnToFieldMap();
    }

    /**
     * 判断实体字段是否为有效（持久化）字段：字段存在且未标记 {@code @Column(exist=false)}。
     * <p>
     * 字段不存在或 {@code @Column(exist=false)} 均返回 {@code false}；与 {@link TableInfo#isPersistentField(String)}
     * 语义一致，供自动填充等场景用“是否持久化”替代单纯的“字段是否存在”，避免向非持久化字段生成更新列。
     * </p>
     *
     * @param clazz     实体类类型
     * @param fieldName Java 字段名（驼峰）
     * @return true 表示该字段可持久化；字段不存在或 {@code @Column(exist=false)} 时返回 false。
     */
    public static boolean isPersistentField(Class<?> clazz, String fieldName) {
        if (clazz == null || StrUtils.isEmpty(fieldName)) {
            return false;
        }
        return getTableInfo(clazz).isPersistentField(fieldName);
    }

    /**
     * 获取（并按类缓存的）实体表结构元信息。
     *
     * @param clazz 实体类类型
     * @return {@link TableInfo} 元信息
     */
    public static TableInfo getTableInfo(Class<?> clazz) {
        if (clazz == null) {
            throw new TinyJdbcException("getTableInfo clazz cannot be null");
        }
        return ConcurrentHashMapUtils.computeIfAbsent(tableInfoCache, clazz, TableParserUtils::buildTableInfo);
    }

    /**
     * 构建实体表结构元信息（唯一列名规则在此实现一次）。
     */
    private static TableInfo buildTableInfo(Class<?> clazz) {
        Field[] fields = ReflectUtils.getFields(clazz);
        if (fields == null || fields.length == 0) {
            throw new TinyJdbcException("resolveFields " + clazz.getName() + " no field defined!");
        }
        // 表名可选：@Table 缺失或为空时允许解析列名（列名解析不依赖表名），表名存在性由 getTableName 单独校验
        Table tableAnnotation = clazz.getAnnotation(Table.class);
        String tableName = null;
        if (tableAnnotation != null && StrUtils.isNotEmpty(tableAnnotation.value())) {
            tableName = tableAnnotation.value();
        }

        List<Field> allFields = new ArrayList<>(fields.length);
        Map<String, String> fieldToColumn = new HashMap<>(fields.length);
        Map<String, Field> columnToField = new HashMap<>(fields.length);
        Map<String, Field> fieldToField = new HashMap<>(fields.length);
        Set<String> persistentFieldNames = new HashSet<>(fields.length);
        List<String> columns = new ArrayList<>(fields.length);
        String primaryKeyColumn = null;
        Field logicDeleteField = null;
        String logicDeleteColumn = null;
        Object typedLogicDeleteValue = null;
        Object typedLogicNotDeleteValue = null;
        String logicDeleteTimeColumn = null;
        Class<?> logicDeleteTimeType = null;
        String logicDeleteTimeFieldName = null;
        String logicDeleteFieldName = null;

        for (Field field : fields) {
            allFields.add(field);
            fieldToField.put(field.getName(), field);
            Column columnAnnotation = field.getAnnotation(Column.class);
            Id idAnnotation = field.getAnnotation(Id.class);
            boolean exist = columnAnnotation == null || columnAnnotation.exist();

            // 唯一列名规则：@Column.value() 优先，否则驼峰转下划线
            String column;
            if (columnAnnotation != null && StrUtils.isNotEmpty(columnAnnotation.value())) {
                column = columnAnnotation.value();
            } else {
                column = StrUtils.camelToUnderline(field.getName());
            }
            fieldToColumn.put(field.getName(), column);

            if (exist) {
                String lowerColumn = column.toLowerCase(Locale.ROOT);
                Field existingField = columnToField.get(lowerColumn);
                if (existingField != null) {
                    throw new TinyJdbcException("Duplicate column '" + column + "' in class " + clazz.getName()
                            + ": both '" + existingField.getName() + "' and '" + field.getName() + "' map to the same column.");
                }
                columnToField.put(lowerColumn, field);
                persistentFieldNames.add(field.getName());
                columns.add(column);
                if (idAnnotation != null) {
                    if (StrUtils.isNotEmpty(primaryKeyColumn)) {
                        throw new TinyJdbcException("Only one @Id is supported, multiple primary key columns found in class "
                                + clazz.getName() + ": " + primaryKeyColumn + ", " + column);
                    }
                    primaryKeyColumn = column;
                }
                LogicDelete logicDeleteAnnotation = field.getAnnotation(LogicDelete.class);
                if (logicDeleteAnnotation != null) {
                    if (logicDeleteField != null) {
                        throw new TinyJdbcException("Only one @LogicDelete is supported, multiple logic delete columns found in class "
                                + clazz.getName() + ": " + logicDeleteColumn + ", " + column);
                    }
                    logicDeleteField = field;
                    logicDeleteColumn = column;
                    logicDeleteFieldName = field.getName();
                    typedLogicDeleteValue = convertLogicDeleteValue(logicDeleteAnnotation.value(), field.getType(), clazz);
                    typedLogicNotDeleteValue = convertLogicDeleteValue(logicDeleteAnnotation.notDeleteValue(), field.getType(), clazz);
                    if (StrUtils.isNotEmpty(logicDeleteAnnotation.deleteTimeField())) {
                        logicDeleteTimeFieldName = logicDeleteAnnotation.deleteTimeField().trim();
                    }
                }
            } else if (field.getAnnotation(LogicDelete.class) != null) {
                // exist=false 的字段不参与映射，逻辑删除若标在其上会静默失效，此处显式拒绝
                throw new TinyJdbcException("Field '" + field.getName() + "' is annotated with @LogicDelete but declared as @Column(exist = false) in class "
                        + clazz.getName() + "; logic delete column must be a persistent column.");
            }
        }
        // 解析 @LogicDelete(deleteTimeField = "...") 指向的删除时间字段（需等全部字段映射建好后才能解析）
        if (logicDeleteTimeFieldName != null) {
            if (logicDeleteTimeFieldName.equals(logicDeleteFieldName)) {
                throw new TinyJdbcException("deleteTimeField '" + logicDeleteTimeFieldName
                        + "' cannot be the same field as @LogicDelete in class " + clazz.getName() + ".");
            }
            Field timeField = fieldToField.get(logicDeleteTimeFieldName);
            if (timeField == null) {
                throw new TinyJdbcException("deleteTimeField '" + logicDeleteTimeFieldName
                        + "' not found in class " + clazz.getName() + ".");
            }
            if (!persistentFieldNames.contains(logicDeleteTimeFieldName)) {
                throw new TinyJdbcException("deleteTimeField '" + logicDeleteTimeFieldName
                        + "' is declared as @Column(exist = false) in class " + clazz.getName()
                        + "; logic delete time column must be a persistent column.");
            }
            if (timeField.getAnnotation(LogicDelete.class) != null) {
                throw new TinyJdbcException("deleteTimeField '" + logicDeleteTimeFieldName
                        + "' cannot be annotated with @LogicDelete in class " + clazz.getName() + ".");
            }
            Class<?> timeType = timeField.getType();
            if (!isSupportedLogicDeleteTimeType(timeType)) {
                throw new TinyJdbcException("Unsupported logic delete time field type " + timeType.getName()
                        + " in class " + clazz.getName() + " for field '" + logicDeleteTimeFieldName
                        + "': only LocalDateTime, Date, Long, Integer are supported.");
            }
            logicDeleteTimeColumn = fieldToColumn.get(logicDeleteTimeFieldName);
            logicDeleteTimeType = timeType;
        }
        return new TableInfo(clazz, tableName, primaryKeyColumn, allFields, fieldToColumn, columnToField,
                fieldToField, persistentFieldNames, columns,
                logicDeleteField, logicDeleteColumn, typedLogicDeleteValue, typedLogicNotDeleteValue,
                logicDeleteTimeColumn, logicDeleteTimeType);
    }

    /**
     * 逻辑删除时间字段支持的类型：{@code LocalDateTime} / {@code Date} / {@code Long} / {@code Integer}。
     */
    private static boolean isSupportedLogicDeleteTimeType(Class<?> type) {
        return type == LocalDateTime.class
                || type == Date.class
                || type == Long.class || type == long.class
                || type == Integer.class || type == int.class;
    }

    /**
     * 将 {@code @LogicDelete} 的字符串值按字段类型转换，保证参数化绑定时与列类型匹配。
     */
    private static Object convertLogicDeleteValue(String raw, Class<?> fieldType, Class<?> clazz) {
        try {
            return ConvertUtils.convert(raw, fieldType);
        } catch (IllegalArgumentException e) {
            throw new TinyJdbcException("Invalid @LogicDelete value '" + raw + "' for field type "
                    + fieldType.getName() + " in class " + clazz.getName(), e);
        }
    }

    /**
     * 清除 TableInfo 缓存。
     *
     * <p>当实体类被重新部署或类加载器被回收时，调用本方法避免强键导致的 Metaspace 泄漏。</p>
     */
    public static void clearCache() {
        tableInfoCache.clear();
    }
}
