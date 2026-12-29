package org.tinycloud.jdbc.example.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.tinycloud.jdbc.interceptor.SqlInterceptor;
import org.tinycloud.jdbc.interceptor.SqlInterceptorChain;
import org.tinycloud.jdbc.interceptor.SqlRequest;

/** 自定义 SQL 拦截器示例：只打印耗时，不改写 SQL（改写用 request.setStatement）。 */
@Order(1)
@Component
public class ExampleSqlInterceptor implements SqlInterceptor {
    private static final Logger log = LoggerFactory.getLogger(ExampleSqlInterceptor.class);

    @Override
    public <R> R intercept(SqlRequest<R> request, SqlInterceptorChain<R> chain) {
        long start = System.nanoTime();
        try {
            return chain.proceed(request);
        } finally {
            if (log.isDebugEnabled()) {
                log.debug("SQL [{}] cost {} ms", request.getSql(),
                        (System.nanoTime() - start) / 1_000_000);
            }
        }
    }
}
