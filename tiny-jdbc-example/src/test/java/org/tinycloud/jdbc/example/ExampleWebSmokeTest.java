package org.tinycloud.jdbc.example;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web 层冒烟测试：逐个访问所有只读示例接口，确认 Controller 映射与 JSON 序列化可用。
 * <p>
 * 这里只调用 GET 接口，不修改数据；写接口已在 {@link ExampleApplicationTest} 中通过 Service 层验证。
 * </p>
 */
@SpringBootTest
@AutoConfigureMockMvc
class ExampleWebSmokeTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void allReadOnlyEndpointsReturnOk() throws Exception {
        String[] paths = {
                "/users/1",
                "/users/ids",
                "/users/ids/set",
                "/users/ids/varargs",
                "/users/all",
                "/users/entity?status=1",
                "/users/one?id=1",
                "/users/exists?id=1",
                "/users/count-all",
                "/users/criteria",
                "/users/lambda",
                "/users/criteria/optional",
                "/users/criteria/group",
                "/users/criteria/group/lambda",
                "/users/criteria/advanced",
                "/users/lambda/advanced",
                "/users/criteria/projection",
                "/users/count",
                "/users/page?pageNo=1&pageSize=2",
                "/users/page/entity?pageNo=1&pageSize=2",
                "/users/page/sql?pageNo=1&pageSize=2",
                "/users/sql",
                "/users/sql/distinct",
                "/users/sql/page?pageNo=1&pageSize=2",
                "/users/sql/join",
                "/users/sql/union",
                "/users/sql/exists",
                "/users/sql/count",
                "/users/raw/by-class",
                "/users/raw/map",
                "/users/raw/single-column",
                "/users/raw/one-object",
                "/users/raw/page-map?pageNo=1&pageSize=2",
                "/logic-users",
                "/users/group",
                "/users/raw/count",
                "/users/custom-id",
                "/users/id/snowflake",
                "/users/id/others"
        };
        for (String path : paths) {
            mockMvc.perform(get(path)).andExpect(status().isOk());
        }
    }

    @Test
    void endpointPayloadsAreUsable() throws Exception {
        this.mockMvc.perform(get("/users/id/others"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objectId").isNotEmpty())
                .andExpect(jsonPath("$.uuid32").isNotEmpty())
                .andExpect(jsonPath("$.nanoId").isNotEmpty())
                .andExpect(jsonPath("$.ulid").isNotEmpty());

        this.mockMvc.perform(get("/users/page?pageNo=1&pageSize=2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.records.length()").value(2))
                .andExpect(jsonPath("$.total").isNumber());
    }
}
