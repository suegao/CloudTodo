package com.cloudtodo;

import com.cloudtodo.repository.ApiKeyRepository;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * API Key 集成测试：生成（完整 key 仅一次）/ 列表 / 吊销（软删除）/ MCP 认证全流程 /
 * REST 端点拒绝（仅限 MCP 边界）/ 用户隔离 / 数量上限。
 */
class ApiKeyFlowTest extends ApiTestBase {

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    private static final String INIT_BODY = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{
            "protocolVersion":"2025-06-18","capabilities":{},
            "clientInfo":{"name":"apikey-flow-test","version":"1.0"}}}""";

    // ==================== 生成 / 列表 ====================

    @Test
    void create_returnsFullKeyOnlyOnce() throws Exception {
        String token = registerProAndLogin();
        CreatedKey created = createKeyFull(token, "Claude Code");
        Assertions.assertTrue(created.key().startsWith("ctk_"), "key 应以 ctk_ 开头");
        Assertions.assertTrue(created.key().length() > 40, "key 应为高熵随机串");

        // 列表只含前缀，绝不含完整 key / 哈希
        mockMvc.perform(get("/api/keys").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(created.id()))
                .andExpect(jsonPath("$[0].name").value("Claude Code"))
                .andExpect(jsonPath("$[0].keyPrefix").isString())
                .andExpect(jsonPath("$[0].key").doesNotExist())
                .andExpect(jsonPath("$[0].keyHash").doesNotExist());
    }

    @Test
    void create_blankName_badRequest() throws Exception {
        String token = registerProAndLogin();
        mockMvc.perform(post("/api/keys")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void list_isolatedByUser() throws Exception {
        String tokenA = registerProAndLogin();
        String tokenB = registerProAndLogin();
        createKey(tokenA, "A 的 Key");
        createKey(tokenB, "B 的 Key 1");
        createKey(tokenB, "B 的 Key 2");
        mockMvc.perform(get("/api/keys").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("A 的 Key"));
        mockMvc.perform(get("/api/keys").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void create_eleventhKey_conflict() throws Exception {
        String token = registerProAndLogin();
        for (int i = 1; i <= 10; i++) {
            createKey(token, "Key " + i);
        }
        mockMvc.perform(post("/api/keys")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "第 11 个"))))
                .andExpect(status().isConflict());
    }

    // ==================== MCP 认证全流程 ====================

    @Test
    void mcp_fullFlow_withBearerApiKey() throws Exception {
        String token = registerProAndLogin();
        String key = createKey(token, "MCP测试");
        String session = initialize(key);

        // 用 Key 经 MCP 创建任务
        JsonNode task = toolResult(key, session, """
                {"jsonrpc":"2.0","id":10,"method":"tools/call","params":{
                "name":"create_task","arguments":{"title":"用 Key 创建的任务"}}}""");
        Assertions.assertEquals("用 Key 创建的任务", task.path("title").asText());

        // 回归：JWT 访问 REST 不受影响
        mockMvc.perform(get("/api/tasks").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // 认证命中后记录 lastUsedAt
        mockMvc.perform(get("/api/keys").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lastUsedAt").isNotEmpty());
    }

    @Test
    void mcp_withXApiKeyHeader() throws Exception {
        String token = registerProAndLogin();
        String key = createKey(token, "X-Api-Key 客户端");
        MvcResult result = mockMvc.perform(post("/mcp")
                        .header("X-Api-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INIT_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.serverInfo.name").value("cloudtodo-mcp"))
                .andReturn();
        Assertions.assertNotNull(result.getResponse().getHeader("Mcp-Session-Id"));
    }

    @Test
    void forgedKey_returns401() throws Exception {
        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer ctk_forged-key-not-exist")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INIT_BODY))
                .andExpect(status().isUnauthorized());
    }

    // ==================== 权限边界：仅限 MCP ====================

    @Test
    void apiKey_rejectedOnRestEndpoints() throws Exception {
        String token = registerProAndLogin();
        String key = createKey(token, "越权测试");
        mockMvc.perform(get("/api/tasks").header("Authorization", "Bearer " + key))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("API Key 仅限 MCP 端点使用，请使用登录凭据访问"));
        // 管理接口本身也不可用 Key 访问
        mockMvc.perform(get("/api/keys").header("Authorization", "Bearer " + key))
                .andExpect(status().isForbidden());
    }

    // ==================== 吊销 ====================

    @Test
    void revokedKey_mcpRejectedImmediately() throws Exception {
        String token = registerProAndLogin();
        CreatedKey created = createKeyFull(token, "待吊销");
        String session = initialize(created.key());
        mockMvc.perform(delete("/api/keys/" + created.id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        // 吊销后即使会话仍在，认证直接被拒 → 401
        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + created.key())
                        .header("Mcp-Session-Id", session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":11,\"method\":\"tools/list\"}"))
                .andExpect(status().isUnauthorized());

        // 软删除约定：吊销记录保留（deleted=true），列表不再返回
        com.cloudtodo.entity.ApiKey key = apiKeyRepository.findByExternalId(created.id()).orElseThrow();
        Assertions.assertTrue(key.getDeleted(), "吊销后记录应保留且标记软删除");
        mockMvc.perform(get("/api/keys").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void revoke_otherUsersKey_notFound() throws Exception {
        String tokenA = registerProAndLogin();
        CreatedKey keyA = createKeyFull(tokenA, "A 的 Key");
        String tokenB = registerAndLogin();
        mockMvc.perform(delete("/api/keys/" + keyA.id())
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
    }

    // ==================== 辅助 ====================

    private record CreatedKey(String id, String key) {
    }

    private CreatedKey createKeyFull(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/keys")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(name))
                .andReturn();
        JsonNode node = readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return new CreatedKey(node.path("id").asText(), node.path("key").asText());
    }

    private String createKey(String token, String name) throws Exception {
        return createKeyFull(token, name).key();
    }

    /** 用任意凭据（JWT 或 API Key）握手，返回 session id */
    private String initialize(String authValue) throws Exception {
        MvcResult result = mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + authValue)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INIT_BODY))
                .andExpect(status().isOk())
                .andReturn();
        String session = result.getResponse().getHeader("Mcp-Session-Id");
        Assertions.assertNotNull(session);
        return session;
    }

    private JsonNode rpcResponse(String authValue, String session, String body) throws Exception {
        MockHttpServletRequestBuilder req = post("/mcp")
                .header("Authorization", "Bearer " + authValue)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (session != null) {
            req.header("Mcp-Session-Id", session);
        }
        String response = mockMvc.perform(req)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return readTree(response);
    }

    /** 执行一次 tools/call，返回结果里第一段 text 的 JSON */
    private JsonNode toolResult(String authValue, String session, String body) throws Exception {
        JsonNode rpc = rpcResponse(authValue, session, body);
        return readTree(rpc.path("result").path("content").path(0).path("text").asText());
    }

    private JsonNode readTree(String json) throws Exception {
        return objectMapper.readTree(json);
    }
}
