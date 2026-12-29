package org.tinycloud.jdbc.example.entity;

import org.tinycloud.jdbc.annotation.Column;
import org.tinycloud.jdbc.annotation.Id;
import org.tinycloud.jdbc.annotation.IdType;
import org.tinycloud.jdbc.annotation.Table;

/** 演示 ASSIGN_ID：雪花算法生成 Long 主键。 */
@Table("sys_generated_id")
public class SnowflakeIdUser {

    @Id(idType = IdType.ASSIGN_ID)
    @Column("id")
    private Long id;

    @Column("user_name")
    private String userName;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }
}
