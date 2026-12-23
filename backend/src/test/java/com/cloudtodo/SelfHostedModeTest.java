package com.cloudtodo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 自部署模式验证：capabilities 精简菜单，存储不限配额。 */
@SpringBootTest(properties = "cloudtodo.deploy-mode=self-hosted")
class SelfHostedModeTest extends ApiTestBase {

    @Test
    void selfHostedDisablesStorageQuotaAndReturnsMinimalAdminMenus() throws Exception {
        String userToken = registerAndLogin();
        mockMvc.perform(get("/api/billing/entitlement").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deployMode").value("self-hosted"))
                .andExpect(jsonPath("$.storageQuotaEnforced").value(false));

        String loginBody = mockMvc.perform(post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "admin", "password", "AdminTest123!"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String adminToken = objectMapper.readTree(loginBody).get("token").asText();

        mockMvc.perform(get("/api/admin/capabilities").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deployMode").value("self-hosted"))
                .andExpect(jsonPath("$.menus.length()").value(3));
    }
}
