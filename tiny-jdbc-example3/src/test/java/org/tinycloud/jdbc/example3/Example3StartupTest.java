package org.tinycloud.jdbc.example3;

import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.SpringApplication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.tinycloud.jdbc.JdbcTemplateHelper;
import org.tinycloud.jdbc.config.TinyJdbcRuntime;
import org.tinycloud.jdbc.example3.dao.Example3UserDao;
import org.tinycloud.jdbc.example3.entity.Example3User;
import org.tinycloud.jdbc.page.IPageHandle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Boot 3 启动冒烟：以真实 SpringApplication 启动方式验证 tiny-jdbc-boot3-starter
 * 在 Spring Boot 3.5 / Spring Framework 6 环境下能够正常装配并完成 CRUD（含自增主键回写）。
 */
public class Example3StartupTest {

    @Test
    public void testStartupAndCrud() {
        SpringApplication app = new SpringApplication(Example3Application.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        ConfigurableApplicationContext ctx = app.run("--tiny-jdbc.banner=false");
        try {
            // 自动装配的三个核心 Bean
            assertNotNull(ctx.getBean(TinyJdbcRuntime.class));
            assertNotNull(ctx.getBean(IPageHandle.class));
            assertNotNull(ctx.getBean(JdbcTemplateHelper.class));

            // 真实 CRUD：H2 真执行，覆盖自增主键回写（core 内存单测无法覆盖的行为）
            Example3UserDao dao = ctx.getBean(Example3UserDao.class);
            Example3User user = new Example3User();
            user.setUserName("boot3-smoke");
            user.setStatus(1);
            assertTrue(dao.insert(user) == 1, "insert should affect 1 row");
            assertNotNull(user.getId(), "auto-increment id should be written back");

            Example3User loaded = dao.selectById(user.getId());
            assertNotNull(loaded);
            assertEquals("boot3-smoke", loaded.getUserName());

            loaded.setStatus(2);
            assertTrue(dao.updateById(loaded) == 1, "updateById should affect 1 row");
            assertEquals(Integer.valueOf(2), dao.selectById(loaded.getId()).getStatus());

            assertTrue(dao.deleteById(loaded.getId()) == 1, "deleteById should affect 1 row");
            assertEquals(Long.valueOf(0L),
                    ctx.getBean(JdbcTemplate.class)
                            .queryForObject("SELECT COUNT(*) FROM sys_example3_user", Long.class));
        } finally {
            ctx.close();
        }
    }
}
