package org.tinycloud.jdbc.example4.entity;

import org.tinycloud.jdbc.annotation.Column;
import org.tinycloud.jdbc.annotation.Id;
import org.tinycloud.jdbc.annotation.IdType;
import org.tinycloud.jdbc.annotation.LogicDelete;
import org.tinycloud.jdbc.annotation.Table;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 功能矩阵实体：覆盖 BigDecimal / LocalDateTime 类型转换（TableRowMapper + DefaultConversionService）
 * 与逻辑删除 + 删除时间字段。
 */
@Table("sys_example4_record")
public class Example4Record implements Serializable {
    private static final long serialVersionUID = 1L;

    @Id(idType = IdType.AUTO_INCREMENT)
    @Column("id")
    private Long id;

    @Column("record_name")
    private String recordName;

    @Column("amount")
    private BigDecimal amount;

    @Column("create_time")
    private LocalDateTime createTime;

    @Column("deleted")
    @LogicDelete(value = "1", notDeleteValue = "0", deleteTimeField = "deleteTime")
    private Integer deleted;

    @Column("delete_time")
    private LocalDateTime deleteTime;

    public Long getId() {
        return this.id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getRecordName() {
        return this.recordName;
    }

    public void setRecordName(String recordName) {
        this.recordName = recordName;
    }

    public BigDecimal getAmount() {
        return this.amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDateTime getCreateTime() {
        return this.createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public Integer getDeleted() {
        return this.deleted;
    }

    public void setDeleted(Integer deleted) {
        this.deleted = deleted;
    }

    public LocalDateTime getDeleteTime() {
        return this.deleteTime;
    }

    public void setDeleteTime(LocalDateTime deleteTime) {
        this.deleteTime = deleteTime;
    }
}
