package org.tinycloud.jdbc.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * tiny-jdbc Spring Boot 2.7 示例应用。
 * 默认使用 H2 内存库（MySQL 兼容模式），开箱即用；切换 MySQL 见 resources/application-mysql.yml。
 */
@SpringBootApplication
public class ExampleApplication {
    public static void main(String[] args) {
        SpringApplication.run(ExampleApplication.class, args);
    }
}
