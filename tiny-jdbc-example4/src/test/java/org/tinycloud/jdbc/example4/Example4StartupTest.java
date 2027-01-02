package org.tinycloud.jdbc.example4;

import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.SpringApplication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.tinycloud.jdbc.JdbcTemplateHelper;
import org.tinycloud.jdbc.config.TinyJdbcRuntime;
import org.tinycloud.jdbc.example4.dao.Example4UserDao;
import org.tinycloud.jdbc.example4.entity.Example4User;
import org.tinycloud.jdbc.page.IPageHandle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Boot 4 启动冒烟：以真实 SpringApplication 启动方式验证 tiny-jdbc-boot4-starter
 * 在 Spring Boot 4.1 / Spring Framework 7 环境下能够正常装配并完成 CRUD（含自增主键回写）。
 */
public class Example4StartupTest {

    @Test
    public void testStartupAndCrud() {
        SpringApplication app = new SpringApplication(Example4Application.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        ConfigurableApplicationContext ctx = app.run("--tiny-jdbc.banner=false");
        try {
            // 自动装配的三个核心 Bean
            assertNotNull(ctx.getBean(TinyJdbcRuntime.class));
            assertNotNull(ctx.getBean(IPageHandle.class));
            assertNotNull(ctx.getBean(JdbcTemplateHelper.class));

            // 真实 CRUD：H2 真执行，覆盖自增主键回写（core 内存单测无法覆盖的行为）
            Example4UserDao dao = ctx.getBean(Example4UserDao.class);
            Example4User user = new Example4User();
            user.setUserName("boot4-smoke");
            user.setStatus(1);
            assertTrue(dao.insert(user) == 1, "insert should affect 1 row");
            assertNotNull(user.getId(), "auto-increment id should be written back");

            Example4User loaded = dao.selectById(user.getId());
            assertNotNull(loaded);
            assertEquals("boot4-smoke", loaded.getUserName());

            loaded.setStatus(2);
            assertTrue(dao.updateById(loaded) == 1, "updateById should affect 1 row");
            assertEquals(Integer.valueOf(2), dao.selectById(loaded.getId()).getStatus());

            assertTrue(dao.deleteById(loaded.getId()) == 1, "deleteById should affect 1 row");
            assertEquals(Long.valueOf(0L),
                    ctx.getBean(JdbcTemplate.class)
                            .queryForObject("SELECT COUNT(*) FROM sys_example4_user", Long.class));
        } finally {
            ctx.close();
        }
    }
}
