package org.tinycloud.jdbc.example.config;

import org.springframework.stereotype.Component;
import org.tinycloud.jdbc.id.IdGeneratorInterface;

import java.util.concurrent.atomic.AtomicLong;

/** 自定义主键生成器示例：注册为 Spring Bean 后由 starter 自动注入 TinyJdbcRuntime。 */
@Component
public class CustomUserCodeGenerator implements IdGeneratorInterface {
    private final AtomicLong sequence = new AtomicLong();

    @Override
    public Object nextId(Object entity) {
        return "U" + System.currentTimeMillis() + String.format("%04d", sequence.incrementAndGet() % 10000);
    }
}
