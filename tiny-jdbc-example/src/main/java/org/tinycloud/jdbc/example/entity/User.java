package org.tinycloud.jdbc.example.entity;

import org.tinycloud.jdbc.annotation.Column;
import org.tinycloud.jdbc.annotation.Id;
import org.tinycloud.jdbc.annotation.IdType;
import org.tinycloud.jdbc.annotation.Table;

import java.io.Serializable;
import java.time.LocalDateTime;

/** 用户实体：自增主键 + 审计字段（由自定义填充处理器赋值）。 */
@Table("sys_user")
public class User implements Serializable {
    private static final long serialVersionUID = 1L;

    @Id(idType = IdType.AUTO_INCREMENT)
    @Column("id")
    private Long id;

    @Column("user_name")
    private String userName;

    @Column("age")
    private Integer age;

    @Column("status")
    private Integer status;

    @Column("dept_id")
    private Long deptId;

    @Column("create_time")
    private LocalDateTime createTime;

    @Column("update_time")
    private LocalDateTime updateTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }
    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Long getDeptId() { return deptId; }
    public void setDeptId(Long deptId) { this.deptId = deptId; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
}
