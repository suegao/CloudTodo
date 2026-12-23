package com.cloudtodo;

import com.cloudtodo.commercial.entity.UserEntitlement;
import com.cloudtodo.commercial.repository.UserEntitlementRepository;
import com.cloudtodo.entity.User;
import com.cloudtodo.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 集成测试基类：注册随机用户并返回 JWT。
 */
@SpringBootTest
@AutoConfigureMockMvc
abstract class ApiTestBase {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected UserEntitlementRepository userEntitlementRepository;

    protected String randomEmail() {
        return "u" + UUID.randomUUID().toString().substring(0, 8) + "@test.com";
    }

    /** 注册新用户并开通 Pro 永久买断权益（供 API Key / MCP 功能回归测试） */
    protected String registerProAndLogin() throws Exception {
        String email = randomEmail();
        String token = registerAndLogin(email);
        grantProByEmail(email);
        return token;
    }

    /** 为指定邮箱用户授予 Pro 永久买断权益 */
    protected User grantProByEmail(String email) {
        User user = userRepository.findByEmail(email).orElseThrow();
        UserEntitlement ent = userEntitlementRepository.findByUserIdAndDeletedFalse(user.getId()).orElseThrow();
        ent.setProLifetime(true);
        ent.setProActivatedAt(LocalDateTime.now(ZoneOffset.UTC));
        userEntitlementRepository.save(ent);
        return user;
    }

    /** 注册新用户并返回 token */
    protected String registerAndLogin() throws Exception {
        return registerAndLogin(randomEmail());
    }

    /** 注册指定邮箱的新用户并返回 token（需断言按邮箱查库时使用） */
    protected String registerAndLogin(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email, "password", "pass1234", "displayName", "测试用户"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    /** 创建一个清单，返回清单 id */
    protected String createList(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/lists")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    /** 创建一个任务，返回任务 id */
    protected String createTask(String token, Map<String, Object> body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void baseClassSelfTest() {
        // 占位，保证基类可被实例化上下文识别
    }
}
