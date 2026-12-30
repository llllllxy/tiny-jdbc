package org.tinycloud.jdbc.annotation;

import java.lang.annotation.*;

/**
 * 逻辑删除标记：标注在实体字段上后，框架自动改写该实体的 SELECT / UPDATE / DELETE SQL。
 *
 * <p>
 * 典型用法：{@code @LogicDelete(value = "1", notDeleteValue = "0") private Integer deleted;}
 * 查询/更新会自动追加 {@code AND deleted = 0}，删除会转为 {@code UPDATE ... SET deleted = 1}。
 * 注解值按字段类型自动转换（Integer / Long / Short / Byte / Boolean / BigDecimal / String），
 * 未指定时默认已删除为 {@code 1}、未删除为 {@code 0}。
 * </p>
 * <p>
 * 仅作用于 DAO 方法（{@code BaseDao} / {@code SqlAssembler}）与条件构造器入口；
 * 原生 SQL 与 {@code SQL} 构造器不自动改写，由调用方自行控制。
 * </p>
 *
 * @author liuxingyu01
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface LogicDelete {

    /**
     * 表示「已删除」的值，默认 {@code "1"}。
     */
    String value() default "1";

    /**
     * 表示「未删除」的值，默认 {@code "0"}。
     */
    String notDeleteValue() default "0";

    /**
     * 逻辑删除时间字段名（Java 字段名，可留空），用于记录删除时刻。
     *
     * <p>
     * 声明后，逻辑删除（delete 转为 UPDATE）时会在 SET 中同步把该列更新为当前时间。
     * 支持字段类型：{@code LocalDateTime}、{@code java.util.Date}、{@code Long}（毫秒时间戳）、
     * {@code Integer}（秒时间戳）。该字段由框架维护，{@code updateById} 会跳过它。
     * </p>
     *
     * <p>
     * 典型用法：{@code @LogicDelete(deleteTimeField = "deleteTime")}；
     * 字段不存在、不是持久化字段（{@code @Column(exist = false)}）、与逻辑删除字段相同、
     * 或类型不在支持范围内，解析元数据时抛出 {@code TinyJdbcException}。
     * </p>
     */
    String deleteTimeField() default "";
}
