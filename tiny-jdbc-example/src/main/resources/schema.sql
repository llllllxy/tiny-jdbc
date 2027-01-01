-- H2 内存库初始化：与 db/init.sql 保持一致（H2 MySQL 模式）
DROP TABLE IF EXISTS sys_user;
CREATE TABLE sys_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_name VARCHAR(64),
    age INT,
    status TINYINT,
    dept_id BIGINT,
    create_time TIMESTAMP,
    update_time TIMESTAMP
);
INSERT INTO sys_user (user_name, age, status, dept_id, create_time, update_time) VALUES
('alice', 30, 1, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('bob', 17, 0, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('carol', 25, 1, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('dave', 41, 1, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('eve', 22, 1, 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

DROP TABLE IF EXISTS sys_custom_id;
CREATE TABLE sys_custom_id (
    user_code VARCHAR(32) PRIMARY KEY,
    user_name VARCHAR(64),
    create_time TIMESTAMP
);

-- 部门表：用于演示 SQL 构造器 JOIN
DROP TABLE IF EXISTS sys_dept;
CREATE TABLE sys_dept (
    id BIGINT PRIMARY KEY,
    dept_name VARCHAR(64)
);
INSERT INTO sys_dept (id, dept_name) VALUES
(1, 'RD'), (2, 'QA'), (3, 'PM');

-- 各类内置主键策略共用的示例表
DROP TABLE IF EXISTS sys_generated_id;
CREATE TABLE sys_generated_id (
    id VARCHAR(64) PRIMARY KEY,
    user_name VARCHAR(64)
);

-- 逻辑删除示例表
DROP TABLE IF EXISTS sys_logic_user;
CREATE TABLE sys_logic_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_name VARCHAR(64),
    status INT,
    deleted INT DEFAULT 0,
    delete_time DATETIME
);

-- 批量更新/删除 + 逻辑删除示例表
DROP TABLE IF EXISTS sys_batch_user;
CREATE TABLE sys_batch_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_name VARCHAR(64),
    status INT,
    deleted INT DEFAULT 0,
    delete_time DATETIME
);
