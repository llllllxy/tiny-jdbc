-- tiny-jdbc 示例库脚本（MySQL 8.x / H2 MySQL 兼容模式均可执行）
-- MySQL 用法：mysql -h127.0.0.1 -uroot -p < tiny-jdbc-example/src/main/resources/db/init.sql

DROP TABLE IF EXISTS sys_user;
CREATE TABLE sys_user (
    id           BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    user_name    VARCHAR(64)  COMMENT '用户名',
    age          INT          COMMENT '年龄',
    status       TINYINT      COMMENT '状态：1启用 0禁用',
    dept_id      BIGINT       COMMENT '部门ID',
    create_time  DATETIME     COMMENT '创建时间',
    update_time  DATETIME     COMMENT '更新时间'
) COMMENT = '示例用户表';

INSERT INTO sys_user (user_name, age, status, dept_id, create_time, update_time) VALUES
('alice', 30, 1, 1, NOW(), NOW()),
('bob', 17, 0, 1, NOW(), NOW()),
('carol', 25, 1, 2, NOW(), NOW()),
('dave', 41, 1, 2, NOW(), NOW()),
('eve', 22, 1, 3, NOW(), NOW());

-- 自定义 ID 生成器示例表（user_code 由应用侧生成，非自增）
DROP TABLE IF EXISTS sys_custom_id;
CREATE TABLE sys_custom_id (
    user_code    VARCHAR(32)  NOT NULL PRIMARY KEY COMMENT '业务主键（自定义生成器）',
    user_name    VARCHAR(64)  COMMENT '用户名',
    create_time  DATETIME     COMMENT '创建时间'
) COMMENT = '自定义主键示例表';

-- 部门表：演示 SQL 构造器 JOIN
DROP TABLE IF EXISTS sys_dept;
CREATE TABLE sys_dept (
    id           BIGINT       NOT NULL PRIMARY KEY COMMENT '部门ID',
    dept_name    VARCHAR(64)  COMMENT '部门名称'
) COMMENT = '示例部门表';

INSERT INTO sys_dept (id, dept_name) VALUES
(1, 'RD'), (2, 'QA'), (3, 'PM');

-- 各类内置主键策略共用表：id 用 VARCHAR 兼容 Long / String 两种主键类型
DROP TABLE IF EXISTS sys_generated_id;
CREATE TABLE sys_generated_id (
    id           VARCHAR(64)  NOT NULL PRIMARY KEY COMMENT '生成的主键',
    user_name    VARCHAR(64)  COMMENT '用户名'
) COMMENT = '内置主键策略示例表';

-- 逻辑删除示例表
DROP TABLE IF EXISTS sys_logic_user;
CREATE TABLE sys_logic_user (
    id           BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    user_name    VARCHAR(64)  COMMENT '用户名',
    status       INT          COMMENT '状态',
    deleted      INT          DEFAULT 0 COMMENT '逻辑删除标记：0未删除 1已删除',
    delete_time  DATETIME     COMMENT '逻辑删除时间'
) COMMENT = '逻辑删除示例表';

-- 批量更新/删除 + 逻辑删除示例表
DROP TABLE IF EXISTS sys_batch_user;
CREATE TABLE sys_batch_user (
    id           BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    user_name    VARCHAR(64)  COMMENT '用户名',
    status       INT          COMMENT '状态',
    deleted      INT          DEFAULT 0 COMMENT '逻辑删除标记：0未删除 1已删除',
    delete_time  DATETIME     COMMENT '逻辑删除时间'
) COMMENT = '批量更新/删除示例表';
