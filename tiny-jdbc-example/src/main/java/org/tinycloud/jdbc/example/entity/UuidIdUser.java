package org.tinycloud.jdbc.example.entity;

import org.tinycloud.jdbc.annotation.Column;
import org.tinycloud.jdbc.annotation.Id;
import org.tinycloud.jdbc.annotation.IdType;
import org.tinycloud.jdbc.annotation.Table;

/** 演示 UUID：生成 32 位无连字符字符串主键。 */
@Table("sys_generated_id")
public class UuidIdUser {

    @Id(idType = IdType.UUID)
    @Column("id")
    private String id;

    @Column("user_name")
    private String userName;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }
}
