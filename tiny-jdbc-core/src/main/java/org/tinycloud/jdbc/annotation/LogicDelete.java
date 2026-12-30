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
}
