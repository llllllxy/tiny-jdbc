package org.tinycloud.jdbc.example.entity;

import org.tinycloud.jdbc.annotation.Column;
import org.tinycloud.jdbc.annotation.Id;
import org.tinycloud.jdbc.annotation.IdType;
import org.tinycloud.jdbc.annotation.Table;

import java.io.Serializable;
import java.time.LocalDateTime;

/** 演示自定义 ID 生成器：主键是业务字符串，由 CustomUserCodeGenerator 赋值。 */
@Table("sys_custom_id")
public class CustomIdUser implements Serializable {
    private static final long serialVersionUID = 1L;

    @Id(idType = IdType.CUSTOM)
    @Column("user_code")
    private String userCode;

    @Column("user_name")
    private String userName;

    @Column("create_time")
    private LocalDateTime createTime;

    public String getUserCode() { return userCode; }
    public void setUserCode(String userCode) { this.userCode = userCode; }
    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
}
