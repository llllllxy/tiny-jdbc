package org.tinycloud.jdbc.boot4;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.tinycloud.jdbc.JdbcTemplateHelper;
import org.tinycloud.jdbc.config.TinyJdbcRuntime;
import org.tinycloud.jdbc.interceptor.SqlInterceptor;
import org.tinycloud.jdbc.interceptor.StatInterceptor;
import org.tinycloud.jdbc.page.IPageHandle;
import org.tinycloud.jdbc.support.BatchMode;
import org.tinycloud.jdbc.util.DbType;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Boot 4 线自动配置测试：默认 Bean 装配、条件覆盖、属性绑定与缺数据源跳过。
 *
 * <p>运行于 Spring Boot 4.x / Spring Framework 7.x 真依赖下（需 JDK 17+），
 * 用于在构建期持续验证 tiny-jdbc 对 Boot 4 的兼容性。</p>
 */
public class TinyJdbcBoot4AutoConfigurationTest {

    private ApplicationContextRunner contextRunner() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        DataSourceAutoConfiguration.class,
                        JdbcTemplateAutoConfiguration.class,
                        TinyJdbcAutoConfiguration.class))
                .withPropertyValues(
                        "spring.datasource.url=jdbc:h2:mem:boot4_starter_test;DB_CLOSE_DELAY=-1",
                        "spring.datasource.driver-class-name=org.h2.Driver",
                        "spring.datasource.username=sa",
                        "spring.datasource.password=",
                        "tiny-jdbc.banner=false");
    }

    @Test
    public void testDefaultBeans() {
        this.contextRunner().run(context -> {
            assertNotNull(context.getBean(TinyJdbcProperties.class));
            assertNotNull(context.getBean(JdbcTemplate.class));
            assertNotNull(context.getBean(TinyJdbcRuntime.class));
            assertNotNull(context.getBean(IPageHandle.class));
            assertNotNull(context.getBean(JdbcTemplateHelper.class));
            assertFalse(context.containsBean("statInterceptor"));

            TinyJdbcRuntime runtime = context.getBean(TinyJdbcRuntime.class);
            assertFalse(runtime.isBanner());
            assertEquals(BatchMode.JDBC_BATCH, runtime.getBatchMode());
            assertEquals(1000, runtime.getBatchInsertSize());
            assertNotNull(runtime.getSnowflakeId());
        });
    }

    @Test
    public void testCustomBeansOverrideDefaults() {
        this.contextRunner().withUserConfiguration(CustomBeans.class).run(context -> {
            assertSame(context.getBean(CustomBeans.class).runtime, context.getBean(TinyJdbcRuntime.class));
            assertSame(context.getBean(CustomBeans.class).pageHandle, context.getBean(IPageHandle.class));
        });
    }

    @Test
    public void testPropertiesBinding() {
        this.contextRunner().withPropertyValues(
                "tiny-jdbc.db-type=mysql",
                "tiny-jdbc.open-runtime-db-type=true",
                "tiny-jdbc.sql-stat-enabled=true",
                "tiny-jdbc.sql-stat-result-enabled=true",
                "tiny-jdbc.batch-insert-mode=MULTI_VALUE",
                "tiny-jdbc.batch-insert-size=256").run(context -> {
            TinyJdbcProperties properties = context.getBean(TinyJdbcProperties.class);
            assertEquals(DbType.MYSQL, properties.getDbType());
            assertTrue(properties.getOpenRuntimeDbType());
            assertTrue(properties.getSqlStatEnabled());
            assertEquals(BatchMode.MULTI_VALUE, properties.getBatchInsertMode());
            assertEquals(256, properties.getBatchInsertSize());

            TinyJdbcRuntime runtime = context.getBean(TinyJdbcRuntime.class);
            assertEquals(DbType.MYSQL, runtime.getDbType());
            assertEquals(BatchMode.MULTI_VALUE, runtime.getBatchMode());
            assertEquals(256, runtime.getBatchInsertSize());
            assertTrue(context.getBean(SqlInterceptor.class) instanceof StatInterceptor);
        });
    }

    @Test
    public void testStatInterceptorDisabledByDefault() {
        this.contextRunner().run(context ->
                assertNull(context.getBeansOfType(SqlInterceptor.class).isEmpty()
                        ? null : context.getBean(SqlInterceptor.class)));
    }

    @Test
    public void testAutoConfigurationRegisteredInImports() throws Exception {
        List<String> imports = this.readLines("META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports");
        assertTrue(imports.contains("org.tinycloud.jdbc.boot4.TinyJdbcAutoConfiguration"));
    }

    @Test
    public void testMissingDataSourceSkipsAutoConfiguration() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(TinyJdbcAutoConfiguration.class))
                .withPropertyValues("tiny-jdbc.banner=false")
                .run(context -> {
                    assertFalse(context.containsBean("tinyJdbcRuntime"));
                    assertFalse(context.containsBean("pageHandle"));
                    assertFalse(context.containsBean("jdbcTemplateHelper"));
                    assertFalse(context.containsBean("statInterceptor"));
                });
    }

    private List<String> readLines(String resource) throws Exception {
        List<String> lines = new ArrayList<String>();
        try (InputStream in = TinyJdbcAutoConfiguration.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, "missing resource: " + resource);
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line.trim());
            }
        }
        return lines;
    }

    @Configuration
    static class CustomBeans {

        final TinyJdbcRuntime runtime = new TinyJdbcRuntime(false, "custom", DbType.MYSQL, false,
                null, null, null, BatchMode.MULTI_VALUE, 2);

        final IPageHandle pageHandle = new IPageHandle() {
            @Override
            public org.tinycloud.jdbc.page.PagingSQLProvider handlerPagingSQL(String sql, long pageNo, long pageSize) {
                return null;
            }

            @Override
            public String handlerCountSQL(String sql) {
                return null;
            }
        };

        @Bean
        TinyJdbcRuntime tinyJdbcRuntime() {
            return this.runtime;
        }

        @Bean
        IPageHandle pageHandle() {
            return this.pageHandle;
        }
    }
}
