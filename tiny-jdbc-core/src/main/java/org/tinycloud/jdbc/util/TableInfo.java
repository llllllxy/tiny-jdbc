package org.tinycloud.jdbc.util;

import org.tinycloud.jdbc.exception.TinyJdbcException;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * <p>
 * 实体类对应的表结构元信息，按类缓存一次。
 * </p>
 * <p>
 * 统一承载：表名、主键列、属性(fieldName→column)、列(column→field) 双向映射、按字段名的字段元信息、
 * 有效字段(fieldName)集合、有效列名列表。由 {@link TableParserUtils#getTableInfo} 统一构建与缓存，
 * 供 SQL 生成、结果映射、填充、Lambda 解析复用，保证「属性 ↔ 列 ↔ 结果」映射只有一套规则、一处实现。
 * </p>
 * <p>
 * 本类字段均不可变（只读），不对外暴露可变缓存；外部统一经 {@link TableParserUtils} 的方法访问。
 * </p>
 *
 * @author liuxingyu01
 * @since 2026-04-18
 */
public final class TableInfo {

    /**
     * 实体类。
     */
    private final Class<?> entityClass;

    /**
     * 表名（{@code @Table.value()}）；实体未声明 {@code @Table} 时为 null。
     */
    private final String tableName;

    /**
     * 主键列名；实体未声明 {@code @Id} 时为 null。
     */
    private final String primaryKeyColumn;

    /**
     * 实体全部字段（含 {@code @Column(exist=false)}），按声明顺序（含父类字段）。
     */
    private final List<Field> allFields;

    /**
     * 字段名(Java 驼峰) → 列名；含 {@code @Column(exist=false)} 字段。字段名不存在返回 null。
     */
    private final Map<String, String> fieldToColumn;

    /**
     * 列名(小写, 数据库列名) → 字段；仅有效字段（排除 {@code @Column(exist=false)}）。
     * <p>用于「结果集列 → 实体字段」的映射（如 {@link #getFieldByColumn}、{@link #getColumnToFieldMap()}）。</p>
     */
    private final Map<String, Field> columnToField;

    /**
     * 字段名(Java 驼峰) → 字段；含 {@code @Column(exist=false)} 字段。
     * <p>用于「按 Java 字段名 → Field 对象」的查找（如 Lambda 解析、{@link #getField}）。
     * 与 {@link #columnToField} 的区别：后者的 key 是<b>数据库列名</b>且仅含有效字段，本者的 key 是<b>Java 字段名</b>且含全部字段。</p>
     */
    private final Map<String, Field> fieldToField;

    /**
     * 有效（持久化）字段名集合（排除 {@code @Column(exist=false)}），用于 {@link #isPersistentField}。
     */
    private final Set<String> persistentFieldNames;

    /**
     * 有效字段（排除 {@code @Column(exist=false)}）的列名列表，按字段声明顺序。
     */
    private final List<String> columns;

    /**
     * 逻辑删除字段；实体未声明 {@code @LogicDelete} 时为 null。
     */
    private final Field logicDeleteField;

    /**
     * 逻辑删除列名；实体未声明 {@code @LogicDelete} 时为 null。
     */
    private final String logicDeleteColumn;

    /**
     * 按字段类型转换后的「已删除」值，供参数化绑定使用。
     */
    private final Object typedLogicDeleteValue;

    /**
     * 按字段类型转换后的「未删除」值，供参数化绑定使用。
     */
    private final Object typedLogicNotDeleteValue;

    /**
     * 逻辑删除时间列名；未声明 {@code @LogicDelete(deleteTimeField = ...)} 时为 null。
     */
    private final String logicDeleteTimeColumn;

    /**
     * 逻辑删除时间字段类型（{@code LocalDateTime} / {@code Date} / {@code Long} / {@code Integer}）。
     */
    private final Class<?> logicDeleteTimeType;

    TableInfo(Class<?> entityClass, String tableName, String primaryKeyColumn,
              List<Field> allFields, Map<String, String> fieldToColumn,
              Map<String, Field> columnToField, Map<String, Field> fieldToField,
              Set<String> persistentFieldNames, List<String> columns,
              Field logicDeleteField, String logicDeleteColumn,
              Object typedLogicDeleteValue, Object typedLogicNotDeleteValue,
              String logicDeleteTimeColumn, Class<?> logicDeleteTimeType) {
        this.entityClass = entityClass;
        this.tableName = tableName;
        this.primaryKeyColumn = primaryKeyColumn;
        this.allFields = Collections.unmodifiableList(allFields);
        this.fieldToColumn = Collections.unmodifiableMap(fieldToColumn);
        this.columnToField = Collections.unmodifiableMap(columnToField);
        this.fieldToField = Collections.unmodifiableMap(fieldToField);
        this.persistentFieldNames = Collections.unmodifiableSet(persistentFieldNames);
        this.columns = Collections.unmodifiableList(columns);
        this.logicDeleteField = logicDeleteField;
        this.logicDeleteColumn = logicDeleteColumn;
        this.typedLogicDeleteValue = typedLogicDeleteValue;
        this.typedLogicNotDeleteValue = typedLogicNotDeleteValue;
        this.logicDeleteTimeColumn = logicDeleteTimeColumn;
        this.logicDeleteTimeType = logicDeleteTimeType;
    }

    public Class<?> getEntityClass() {
        return entityClass;
    }

    public String getTableName() {
        return tableName;
    }

    /**
     * 主键列；若实体未声明 {@code @Id} 则为 null。
     */
    public String getPrimaryKeyColumn() {
        return primaryKeyColumn;
    }

    /**
     * 实体全部字段（含 {@code @Column(exist=false)} 字段）。
     */
    public List<Field> getFields() {
        return allFields;
    }

    /**
     * 有效字段（排除 {@code @Column(exist=false)}）的列名列表，按字段声明顺序。
     */
    public List<String> getColumns() {
        return columns;
    }

    /**
     * 字段名 → 列名（含 {@code @Column(exist=false)} 字段）；字段不存在返回 null。
     */
    public String getColumn(String fieldName) {
        return fieldToColumn.get(fieldName);
    }

    /**
     * 字段名 → 字段（含 {@code @Column(exist=false)} 字段）；字段不存在返回 null。
     * <p>用于按字段名查找字段元信息（如 Lambda 解析时校验 {@code @Column(exist=false)}），
     * 是「按字段名」统一、唯一的字段访问入口。</p>
     */
    public Field getField(String fieldName) {
        return fieldName == null ? null : fieldToField.get(fieldName);
    }

    /**
     * 字段是否为有效（持久化）字段：字段存在且未标记 {@code @Column(exist=false)}。
     * 字段不存在或 {@code @Column(exist=false)} 均返回 false。
     */
    public boolean isPersistentField(String fieldName) {
        return fieldName != null && persistentFieldNames.contains(fieldName);
    }

    /**
     * 列名(忽略大小写) → 字段；仅有效字段，不存在返回 null。
     */
    public Field getFieldByColumn(String columnName) {
        return columnName == null ? null : columnToField.get(columnName.toLowerCase(Locale.ROOT));
    }

    /**
     * 用于结果集映射的「列名(小写) → 属性名」只读映射。
     */
    public Map<String, String> getColumnToPropertyMap() {
        Map<String, String> map = new HashMap<>(columnToField.size());
        for (Map.Entry<String, Field> entry : columnToField.entrySet()) {
            map.put(entry.getKey(), entry.getValue().getName());
        }
        return map;
    }

    /**
     * 用于结果集映射的「列名(小写) → 字段」只读映射（仅有效字段）。
     */
    public Map<String, Field> getColumnToFieldMap() {
        return columnToField;
    }

    /**
     * 实体是否启用逻辑删除。
     */
    public boolean isLogicDelete() {
        return this.logicDeleteColumn != null;
    }

    public Field getLogicDeleteField() {
        return this.logicDeleteField;
    }

    /**
     * 逻辑删除列名；未声明 {@code @LogicDelete} 时返回 null。
     */
    public String getLogicDeleteColumn() {
        return this.logicDeleteColumn;
    }

    /**
     * 「已删除」绑定值（已按字段类型转换）。
     */
    public Object getLogicDeleteValue() {
        return this.typedLogicDeleteValue;
    }

    /**
     * 「未删除」绑定值（已按字段类型转换）。
     */
    public Object getLogicNotDeleteValue() {
        return this.typedLogicNotDeleteValue;
    }

    /**
     * 是否声明了逻辑删除时间字段（{@code @LogicDelete(deleteTimeField = ...)}，逻辑删除时同步写入删除时间）。
     */
    public boolean hasLogicDeleteTime() {
        return this.logicDeleteTimeColumn != null;
    }

    /**
     * 逻辑删除时间列名；未声明 {@code deleteTimeField} 时返回 null。
     */
    public String getLogicDeleteTimeColumn() {
        return this.logicDeleteTimeColumn;
    }

    /**
     * 逻辑删除时间字段的 Java 类型；未声明 {@code deleteTimeField} 时返回 null。
     */
    public Class<?> getLogicDeleteTimeType() {
        return this.logicDeleteTimeType;
    }

    /**
     * 按字段类型生成「当前删除时间」值：{@code LocalDateTime} → {@code now()}；
     * {@code Date} → {@code new Date()}；{@code Long} → 毫秒时间戳；{@code Integer} → 秒时间戳。
     * <p>每次调用都取当前时刻，不在解析期缓存。</p>
     */
    public Object nowLogicDeleteTimeValue() {
        Class<?> type = this.logicDeleteTimeType;
        if (type == LocalDateTime.class) {
            return LocalDateTime.now();
        }
        if (type == Date.class) {
            return new Date();
        }
        if (type == Long.class || type == long.class) {
            return System.currentTimeMillis();
        }
        if (type == Integer.class || type == int.class) {
            return (int) (System.currentTimeMillis() / 1000L);
        }
        throw new TinyJdbcException("Unsupported logic delete time field type: "
                + (type == null ? "null" : type.getName()));
    }
}
