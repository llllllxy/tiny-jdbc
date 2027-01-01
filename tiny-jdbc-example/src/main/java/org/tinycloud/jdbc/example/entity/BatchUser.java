package org.tinycloud.jdbc.example.entity;

import org.tinycloud.jdbc.annotation.Column;
import org.tinycloud.jdbc.annotation.Id;
import org.tinycloud.jdbc.annotation.IdType;
import org.tinycloud.jdbc.annotation.LogicDelete;
import org.tinycloud.jdbc.annotation.Table;

import java.time.LocalDateTime;

/** 演示批量更新 / 批量删除 + 逻辑删除组合（updateByIds / updateBatch / deleteBatch）。 */
@Table("sys_batch_user")
public class BatchUser {

    @Id(idType = IdType.AUTO_INCREMENT)
    @Column("id")
    private Long id;

    @Column("user_name")
    private String userName;

    @Column("status")
    private Integer status;

    @Column("deleted")
    @LogicDelete(value = "1", notDeleteValue = "0", deleteTimeField = "deleteTime")
    private Integer deleted;

    @Column("delete_time")
    private LocalDateTime deleteTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Integer getDeleted() { return deleted; }
    public void setDeleted(Integer deleted) { this.deleted = deleted; }
    public LocalDateTime getDeleteTime() { return deleteTime; }
    public void setDeleteTime(LocalDateTime deleteTime) { this.deleteTime = deleteTime; }
}
