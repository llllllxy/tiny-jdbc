package org.tinycloud.jdbc;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.tinycloud.jdbc.config.TinyJdbcRuntime;
import org.tinycloud.jdbc.fill.MetaObjectHandler;
import org.tinycloud.jdbc.id.IdGeneratorInterface;
import org.tinycloud.jdbc.id.SnowflakeConfigInterface;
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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 自动配置测试：默认 Bean 装配、条件覆盖、属性绑定、双注册文件与多上下文隔离。
 */
public class TinyJdbcAutoConfigurationTest {

    private ApplicationContextRunner contextRunner() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        DataSourceAutoConfiguration.class,
                        JdbcTemplateAutoConfiguration.class,
                        TinyJdbcAutoConfiguration.class))
                .withPropertyValues(
                        "spring.datasource.url=jdbc:h2:mem:starter_test;DB_CLOSE_DELAY=-1",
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
            assertSame(context.getBean(CustomBeans.class).jdbcHelper, context.getBean(JdbcTemplateHelper.class));
            assertSame(context.getBean(CustomBeans.class).interceptor, context.getBean(SqlInterceptor.class));
            assertNotNull(context.getBean(TinyJdbcRuntime.class).getSnowflakeId());
        });
    }

    @Test
    public void testCustomSpiBeansInjectedIntoDefaultRuntime() {
        this.contextRunner().withUserConfiguration(CustomSpiBeans.class).run(context -> {
            TinyJdbcRuntime runtime = context.getBean(TinyJdbcRuntime.class);
            assertSame(context.getBean(CustomSpiBeans.class).metaObjectHandler, runtime.getMetaObjectHandler());
            assertSame(context.getBean(CustomSpiBeans.class).idGenerator, runtime.getIdGeneratorInterface());
            assertNotNull(runtime.getSnowflakeId());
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
            assertTrue(properties.getSqlStatResultEnabled());
            assertEquals(BatchMode.MULTI_VALUE, properties.getBatchInsertMode());
            assertEquals(256, properties.getBatchInsertSize());

            TinyJdbcRuntime runtime = context.getBean(TinyJdbcRuntime.class);
            assertEquals(DbType.MYSQL, runtime.getDbType());
            assertTrue(runtime.isOpenRuntimeDbType());
            assertEquals(BatchMode.MULTI_VALUE, runtime.getBatchMode());
            assertEquals(256, runtime.getBatchInsertSize());
            assertNotNull(context.getBean(SqlInterceptor.class));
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
    public void testAutoConfigurationRegistrationsConsistent() throws Exception {
        List<String> factories = this.readLines("META-INF/spring.factories");
        List<String> imports = this.readLines("META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports");
        assertTrue(factories.contains("org.tinycloud.jdbc.TinyJdbcAutoConfiguration"));
        assertTrue(imports.contains("org.tinycloud.jdbc.TinyJdbcAutoConfiguration"));
    }

    @Test
    public void testMultipleContextsAreIsolated() {
        this.contextRunner().run(first -> this.contextRunner().run(second ->
                assertNotSame(first.getBean(TinyJdbcRuntime.class), second.getBean(TinyJdbcRuntime.class))));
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

        final SqlInterceptor interceptor = new SqlInterceptor() {
            @Override
            public <R> R intercept(org.tinycloud.jdbc.interceptor.SqlRequest<R> request,
                                   org.tinycloud.jdbc.interceptor.SqlInterceptorChain<R> chain) {
                return chain.proceed(request);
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

        @Bean
        SqlInterceptor sqlInterceptor() {
            return this.interceptor;
        }

        @Bean
        JdbcTemplateHelper jdbcTemplateHelper(JdbcTemplate jdbcTemplate, IPageHandle pageHandle, TinyJdbcRuntime runtime) {
            this.jdbcHelper = new JdbcTemplateHelper(jdbcTemplate, pageHandle, runtime);
            return this.jdbcHelper;
        }

        JdbcTemplateHelper jdbcHelper;
    }

    @Configuration
    static class CustomSpiBeans {

        final MetaObjectHandler metaObjectHandler = new MetaObjectHandler() {
        };

        final IdGeneratorInterface idGenerator = entity -> "custom-id";

        final SnowflakeConfigInterface snowflakeConfig = () -> {
            org.tinycloud.jdbc.id.DatacenterAndWorkerProvider provider =
                    new org.tinycloud.jdbc.id.DatacenterAndWorkerProvider();
            provider.setDatacenterId(1L);
            provider.setWorkerId(1L);
            return provider;
        };

        @Bean
        MetaObjectHandler metaObjectHandler() {
            return this.metaObjectHandler;
        }

        @Bean
        IdGeneratorInterface idGeneratorInterface() {
            return this.idGenerator;
        }

        @Bean
        SnowflakeConfigInterface snowflakeConfigInterface() {
            return this.snowflakeConfig;
        }
    }
}
