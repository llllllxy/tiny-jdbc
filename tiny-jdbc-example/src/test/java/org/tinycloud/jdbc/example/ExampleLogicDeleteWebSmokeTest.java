package org.tinycloud.jdbc.example;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.tinycloud.jdbc.JdbcTemplateHelper;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web 层端到端冒烟：POST 创建 → GET 可见 → DELETE 软删 → GET 不可见 / 更新无效，
 * 并用原生 SQL 确认数据库行仍在且 deleted=1。
 */
@SpringBootTest
@AutoConfigureMockMvc
class ExampleLogicDeleteWebSmokeTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplateHelper jdbcHelper;

    @Test
    void createReadSoftDeleteAndVerifyRowRemains() throws Exception {
        String name = "ld-web-" + System.nanoTime();
        String createBody = this.mockMvc.perform(post("/logic-users").param("name", name))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode created = this.objectMapper.readTree(createBody);
        long id = created.get("id").asLong();
        assertTrue(id > 0);

        try {
            String getBody = this.mockMvc.perform(get("/logic-users/{id}", id))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertEquals(name, this.objectMapper.readTree(getBody).get("userName").asText());

            String listBody = this.mockMvc.perform(get("/logic-users"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertTrue(listBody.contains(name));

            String deleteBody = this.mockMvc.perform(delete("/logic-users/{id}", id))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertEquals("1", deleteBody);

            String afterDelete = this.mockMvc.perform(get("/logic-users/{id}", id))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertTrue(afterDelete.isEmpty(), "软删除后按 id 查询应为空");

            String updateBody = this.mockMvc.perform(put("/logic-users/{id}", id).param("status", "9"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertEquals("0", updateBody, "已删除记录不应被更新");

            String afterList = this.mockMvc.perform(get("/logic-users"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertTrue(!afterList.contains(name));

            List<Map<String, Object>> rows = this.jdbcHelper.selectMap(
                    "SELECT deleted, status FROM sys_logic_user WHERE id = ?", id);
            assertEquals(1, rows.size(), "软删除后数据库行应保留");
            assertEquals(1, ((Number) rows.get(0).get("deleted")).intValue());
            assertEquals(1, ((Number) rows.get(0).get("status")).intValue(), "更新请求不应改动已删除行");
        } finally {
            this.jdbcHelper.delete("DELETE FROM sys_logic_user WHERE id = ?", id);
        }
    }
}
