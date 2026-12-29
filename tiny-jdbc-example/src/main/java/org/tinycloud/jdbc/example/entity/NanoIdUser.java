package org.tinycloud.jdbc.example.entity;

import org.tinycloud.jdbc.annotation.Column;
import org.tinycloud.jdbc.annotation.Id;
import org.tinycloud.jdbc.annotation.IdType;
import org.tinycloud.jdbc.annotation.Table;

/** 演示 NANO_ID：21 位 url-safe 字符串主键。 */
@Table("sys_generated_id")
public class NanoIdUser {

    @Id(idType = IdType.NANO_ID)
    @Column("id")
    private String id;

    @Column("user_name")
    private String userName;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }
}
