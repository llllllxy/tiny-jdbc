package org.tinycloud.jdbc.example3;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * tiny-jdbc Spring Boot 3.x 启动示例应用。
 * 引入 tiny-jdbc-boot3-starter，使用 H2 内存库开箱即用。
 */
@SpringBootApplication
public class Example3Application {
    public static void main(String[] args) {
        SpringApplication.run(Example3Application.class, args);
    }
}
