package org.tinycloud.jdbc.example4;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * tiny-jdbc Spring Boot 4.x 启动示例应用。
 * 引入 tiny-jdbc-boot4-starter，使用 H2 内存库开箱即用。
 */
@SpringBootApplication
public class Example4Application {
    public static void main(String[] args) {
        SpringApplication.run(Example4Application.class, args);
    }
}
