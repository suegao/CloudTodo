package com.cloudtodo;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MCP 端点集成测试：Streamable HTTP + JSON-RPC 握手、工具调用、会话与鉴权、错误路径。
 */
class McpFlowTest extends ApiTestBase {

    private static final String INIT_BODY = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{
            "protocolVersion":"2025-06-18","capabilities":{},
            "clientInfo":{"name":"mcp-flow-test","version":"1.0"}}}""";

    // ==================== 握手与协议 ====================

    @Test
    void initialize_returnsProtocolInfoAndSession() throws Exception {
        String token = registerProAndLogin();
        MvcResult result = mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INIT_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jsonrpc").value("2.0"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.result.protocolVersion").value("2025-06-18"))
                .andExpect(jsonPath("$.result.serverInfo.name").value("cloudtodo-mcp"))
                .andExpect(jsonPath("$.result.capabilities.tools").exists())
                .andExpect(jsonPath("$.result.instructions").isString())
                .andReturn();
        String session = result.getResponse().getHeader("Mcp-Session-Id");
        Assertions.assertNotNull(session, "initialize 必须返回 Mcp-Session-Id");

        // 带已有会话重新握手：沿用同一 sessionId，不轮换
        MvcResult again = mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + token)
                        .header("Mcp-Session-Id", session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INIT_BODY))
                .andExpect(status().isOk())
                .andReturn();
        Assertions.assertEquals(session, again.getResponse().getHeader("Mcp-Session-Id"));
    }

    @Test
    void toolsList_returnsAllFourteenTools() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        JsonNode tools = rpcResponse(token, session,
                "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}").path("result").path("tools");
        Assertions.assertEquals(14, tools.size());
        List<String> names = new ArrayList<>();
        tools.forEach(t -> names.add(t.path("name").asText()));
        Assertions.assertTrue(names.containsAll(List.of(
                "list_folders", "create_folder", "list_lists", "create_list",
                "list_tasks", "get_task", "create_task",
                "list_habits", "list_habit_checkins", "list_focus_sessions",
                "create_habit", "checkin_habit", "update_habit", "focus_summary")));
        // 每个工具都应有 description 与 inputSchema
        tools.forEach(t -> {
            Assertions.assertFalse(t.path("description").asText().isEmpty());
            Assertions.assertEquals("object", t.path("inputSchema").path("type").asText());
        });
    }

    @Test
    void notification_returns202WithoutBody() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + token)
                        .header("Mcp-Session-Id", session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}"))
                .andExpect(status().isAccepted())
                .andExpect(MockMvcResultMatchers.content().string(""));
    }

    @Test
    void ping_returnsEmptyResult() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        JsonNode resp = rpcResponse(token, session,
                "{\"jsonrpc\":\"2.0\",\"id\":\"abc\",\"method\":\"ping\"}");
        Assertions.assertEquals("abc", resp.path("id").asText());
        Assertions.assertTrue(resp.path("result").isEmpty());
    }

    @Test
    void getMethod_returns405() throws Exception {
        String token = registerProAndLogin();
        mockMvc.perform(get("/mcp").header("Authorization", "Bearer " + token))
                .andExpect(status().isMethodNotAllowed());
    }

    // ==================== 工具全流程 ====================

    @Test
    void createAndRead_fullFlow() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);

        // 创建分组
        JsonNode folder = toolResult(token, session, """
                {"jsonrpc":"2.0","id":10,"method":"tools/call","params":{
                "name":"create_folder","arguments":{"name":"MCP测试分组","sortOrder":5}}}""");
        String folderId = folder.path("id").asText();
        Assertions.assertEquals("MCP测试分组", folder.path("name").asText());

        // 创建清单（挂到分组）
        JsonNode list = toolResult(token, session, """
                {"jsonrpc":"2.0","id":11,"method":"tools/call","params":{
                "name":"create_list","arguments":{"name":"MCP清单","folderId":"%s","color":"#FF8C00","icon":"📋"}}}"""
                .formatted(folderId));
        String listId = list.path("id").asText();
        Assertions.assertEquals("MCP清单", list.path("name").asText());
        Assertions.assertEquals(folderId, list.path("folderId").asText());
        Assertions.assertEquals("#FF8C00", list.path("color").asText());

        // 创建任务（带步骤 + 截止日期 + 任务时间 + 星标）
        JsonNode task = toolResult(token, session, """
                {"jsonrpc":"2.0","id":12,"method":"tools/call","params":{
                "name":"create_task","arguments":{
                "title":"MCP创建的任务","listId":"%s","notes":"备注","dueDate":"2026-12-01",
                "dueTime":"09:30","dueEndTime":"11:00",
                "important":true,"steps":[{"title":"步骤一"},{"title":"步骤二","completed":true}]}}}"""
                .formatted(listId));
        String taskId = task.path("id").asText();
        Assertions.assertEquals("MCP创建的任务", task.path("title").asText());
        Assertions.assertEquals("09:30", task.path("dueTime").asText());
        Assertions.assertEquals("11:00", task.path("dueEndTime").asText());
        Assertions.assertEquals(2, task.path("steps").size());
        Assertions.assertTrue(task.path("important").asBoolean());

        // 详情：与创建结果一致
        JsonNode detail = toolResult(token, session, """
                {"jsonrpc":"2.0","id":13,"method":"tools/call","params":{
                "name":"get_task","arguments":{"id":"%s"}}}""".formatted(taskId));
        Assertions.assertEquals("MCP创建的任务", detail.path("title").asText());
        Assertions.assertEquals(2, detail.path("steps").size());

        // 列表视图：view=all 与 listId 过滤都能看到
        Assertions.assertEquals(1, toolResult(token, session, """
                {"jsonrpc":"2.0","id":14,"method":"tools/call","params":{
                "name":"list_tasks","arguments":{"view":"all"}}}""").size());
        Assertions.assertEquals(1, toolResult(token, session, """
                {"jsonrpc":"2.0","id":15,"method":"tools/call","params":{
                "name":"list_tasks","arguments":{"listId":"%s"}}}""".formatted(listId)).size());

        // 经 REST 接口完成后，MCP list_tasks view=completed 能查到（共享视图映射生效）
        mockMvc.perform(post("/api/tasks/" + taskId + "/complete")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        Assertions.assertEquals(1, toolResult(token, session, """
                {"jsonrpc":"2.0","id":16,"method":"tools/call","params":{
                "name":"list_tasks","arguments":{"view":"completed"}}}""").size());
    }

    @Test
    void createFolderAndList_basic() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        JsonNode folder = toolResult(token, session, """
                {"jsonrpc":"2.0","id":20,"method":"tools/call","params":{
                "name":"create_folder","arguments":{"name":"分组A"}}}""");
        Assertions.assertFalse(folder.path("id").asText().isEmpty());
        JsonNode list = toolResult(token, session, """
                {"jsonrpc":"2.0","id":21,"method":"tools/call","params":{
                "name":"create_list","arguments":{"name":"清单A"}}}""");
        Assertions.assertEquals("清单A", list.path("name").asText());
        Assertions.assertTrue(list.path("folderId").isNull());
    }

    // ==================== 错误路径 ====================

    @Test
    void createTask_withoutTitle_returnsIsError() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        JsonNode resp = rpcResponse(token, session, """
                {"jsonrpc":"2.0","id":30,"method":"tools/call","params":{
                "name":"create_task","arguments":{"notes":"没有标题"}}}""");
        Assertions.assertTrue(resp.path("result").path("isError").asBoolean());
        Assertions.assertTrue(textOf(resp).contains("title"), "错误信息应提示 title: " + textOf(resp));
    }

    @Test
    void createTask_withInvalidRepeatType_returnsIsError() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        JsonNode resp = rpcResponse(token, session, """
                {"jsonrpc":"2.0","id":31,"method":"tools/call","params":{
                "name":"create_task","arguments":{"title":"坏重复规则","repeatType":"HOURLY"}}}""");
        Assertions.assertTrue(resp.path("result").path("isError").asBoolean());
    }

    @Test
    void getTask_notFound_returnsIsError() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        JsonNode resp = rpcResponse(token, session, """
                {"jsonrpc":"2.0","id":32,"method":"tools/call","params":{
                "name":"get_task","arguments":{"id":"00000000-0000-0000-0000-000000000000"}}}""");
        Assertions.assertTrue(resp.path("result").path("isError").asBoolean());
    }

    @Test
    void unknownTool_returnsInvalidParams() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        JsonNode resp = rpcResponse(token, session,
                "{\"jsonrpc\":\"2.0\",\"id\":33,\"method\":\"tools/call\",\"params\":{\"name\":\"no_such_tool\"}}");
        Assertions.assertEquals(-32602, resp.path("error").path("code").asInt());
    }

    @Test
    void unknownMethod_returnsMethodNotFound() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        JsonNode resp = rpcResponse(token, session,
                "{\"jsonrpc\":\"2.0\",\"id\":34,\"method\":\"resources/list\"}");
        Assertions.assertEquals(-32601, resp.path("error").path("code").asInt());
    }

    @Test
    void malformedJson_returnsParseError() throws Exception {
        String token = registerProAndLogin();
        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\", oops"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error.code").value(-32700));
    }

    // ==================== 会话与安全 ====================

    @Test
    void withoutToken_returns401() throws Exception {
        mockMvc.perform(post("/mcp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INIT_BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void missingSession_returns404() throws Exception {
        String token = registerProAndLogin();
        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":40,\"method\":\"tools/list\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void wrongProtocolVersionHeader_returns400() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + token)
                        .header("Mcp-Session-Id", session)
                        .header("MCP-Protocol-Version", "2025-03-26")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":41,\"method\":\"tools/list\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sessionBoundToUser_otherUserSessionRejected() throws Exception {
        String tokenA = registerProAndLogin();
        String sessionA = initialize(tokenA);
        String tokenB = registerProAndLogin();
        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + tokenB)
                        .header("Mcp-Session-Id", sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":42,\"method\":\"tools/list\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteSession_thenRequestsRejected() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        mockMvc.perform(delete("/mcp")
                        .header("Authorization", "Bearer " + token)
                        .header("Mcp-Session-Id", session))
                .andExpect(status().isOk());
        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + token)
                        .header("Mcp-Session-Id", session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":43,\"method\":\"tools/list\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void dataIsolation_otherUserSeesNothing() throws Exception {
        String tokenA = registerProAndLogin();
        String sessionA = initialize(tokenA);
        JsonNode created = rpcResponse(tokenA, sessionA, """
                {"jsonrpc":"2.0","id":50,"method":"tools/call","params":{
                "name":"create_task","arguments":{"title":"用户A的私有任务"}}}""");
        Assertions.assertFalse(created.path("result").path("isError").asBoolean());

        String tokenB = registerProAndLogin();
        String sessionB = initialize(tokenB);
        JsonNode resp = rpcResponse(tokenB, sessionB, """
                {"jsonrpc":"2.0","id":51,"method":"tools/call","params":{
                "name":"list_tasks","arguments":{"view":"all"}}}""");
        Assertions.assertEquals(0, readTree(textOf(resp)).size());
    }

    // ==================== 习惯 / 专注 ====================

    @Test
    void habitsAndCheckins_fullFlow() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);

        // 创建习惯（不传 id，由服务端生成）
        JsonNode habit = toolResult(token, session, """
                {"jsonrpc":"2.0","id":60,"method":"tools/call","params":{
                "name":"create_habit","arguments":{"name":"MCP 阅读","icon":"📚","color":"#3b6fd4"}}}""");
        String habitId = habit.path("id").asText();
        Assertions.assertFalse(habitId.isEmpty());
        Assertions.assertEquals("MCP 阅读", habit.path("name").asText());
        Assertions.assertFalse(habit.path("archived").asBoolean());

        Assertions.assertEquals(1, toolResult(token, session, """
                {"jsonrpc":"2.0","id":61,"method":"tools/call","params":{"name":"list_habits","arguments":{}}}""").size());

        // 打卡（显式传日期，避免依赖服务器时区）
        JsonNode checkin = toolResult(token, session, """
                {"jsonrpc":"2.0","id":62,"method":"tools/call","params":{
                "name":"checkin_habit","arguments":{"habitId":"%s","date":"2026-12-02"}}}"""
                .formatted(habitId));
        Assertions.assertTrue(checkin.path("completed").asBoolean());
        Assertions.assertEquals("2026-12-02", checkin.path("checkinDate").asText());

        // 同一天重复打卡幂等：仍只有一条
        toolResult(token, session, """
                {"jsonrpc":"2.0","id":63,"method":"tools/call","params":{
                "name":"checkin_habit","arguments":{"habitId":"%s","date":"2026-12-02"}}}"""
                .formatted(habitId));
        JsonNode checkins = toolResult(token, session, """
                {"jsonrpc":"2.0","id":64,"method":"tools/call","params":{
                "name":"list_habit_checkins","arguments":{"habitId":"%s","completedOnly":true}}}"""
                .formatted(habitId));
        Assertions.assertEquals(1, checkins.size());
        Assertions.assertEquals("2026-12-02", checkins.path(0).path("checkinDate").asText());

        // 归档：默认列表隐藏，includeArchived 可见；未传的 icon 保持原值
        JsonNode archived = toolResult(token, session, """
                {"jsonrpc":"2.0","id":65,"method":"tools/call","params":{
                "name":"update_habit","arguments":{"habitId":"%s","name":"MCP 阅读","archived":true}}}"""
                .formatted(habitId));
        Assertions.assertTrue(archived.path("archived").asBoolean());
        Assertions.assertEquals("📚", archived.path("icon").asText());
        Assertions.assertEquals("#3b6fd4", archived.path("color").asText());
        Assertions.assertEquals(0, toolResult(token, session, """
                {"jsonrpc":"2.0","id":66,"method":"tools/call","params":{"name":"list_habits","arguments":{}}}""").size());
        Assertions.assertEquals(1, toolResult(token, session, """
                {"jsonrpc":"2.0","id":67,"method":"tools/call","params":{
                "name":"list_habits","arguments":{"includeArchived":true}}}""").size());

        // 已归档习惯不能新增打卡
        JsonNode resp = rpcResponse(token, session, """
                {"jsonrpc":"2.0","id":68,"method":"tools/call","params":{
                "name":"checkin_habit","arguments":{"habitId":"%s","date":"2026-12-03"}}}"""
                .formatted(habitId));
        Assertions.assertTrue(resp.path("result").path("isError").asBoolean());
        Assertions.assertTrue(textOf(resp).contains("归档"), textOf(resp));
    }

    @Test
    void focusSessionsAndSummary_fullFlow() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        LocalDate day = LocalDate.of(2026, 12, 2);
        Instant now = Instant.now();

        // 经 REST 写入两条记录：自然完成 25 分钟 + 提前结束 10 分钟
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("focusDate", day.toString());
        body.put("startedAt", now.minusSeconds(1500).toString());
        body.put("endedAt", now.toString());
        body.put("plannedDurationSeconds", 1500);
        body.put("actualDurationSeconds", 1500);
        body.put("status", "COMPLETED");
        body.put("id", UUID.randomUUID().toString());
        mockMvc.perform(post("/api/focus/sessions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());
        body.put("id", UUID.randomUUID().toString());
        body.put("actualDurationSeconds", 600);
        body.put("status", "STOPPED");
        mockMvc.perform(post("/api/focus/sessions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());

        JsonNode sessions = toolResult(token, session, """
                {"jsonrpc":"2.0","id":70,"method":"tools/call","params":{
                "name":"list_focus_sessions","arguments":{"from":"2026-12-02","to":"2026-12-02"}}}""");
        Assertions.assertEquals(2, sessions.size());
        Assertions.assertEquals("自由专注", sessions.path(0).path("taskTitle").asText());

        JsonNode summary = toolResult(token, session, """
                {"jsonrpc":"2.0","id":71,"method":"tools/call","params":{
                "name":"focus_summary","arguments":{"days":7,"endDate":"2026-12-02"}}}""");
        Assertions.assertEquals(7, summary.path("daily").size());
        Assertions.assertEquals(35, summary.path("rangeMinutes").asInt());
        Assertions.assertEquals(1, summary.path("rangeCompleted").asInt());
        JsonNode last = summary.path("daily").path(6);
        Assertions.assertEquals("2026-12-02", last.path("date").asText());
        Assertions.assertEquals(35, last.path("minutes").asInt());
        Assertions.assertEquals(1, last.path("completedCount").asInt());
    }

    @Test
    void habitsAreIsolatedBetweenUsers() throws Exception {
        String tokenA = registerProAndLogin();
        String sessionA = initialize(tokenA);
        String habitId = toolResult(tokenA, sessionA, """
                {"jsonrpc":"2.0","id":80,"method":"tools/call","params":{
                "name":"create_habit","arguments":{"name":"用户A的习惯"}}}""").path("id").asText();

        String tokenB = registerProAndLogin();
        String sessionB = initialize(tokenB);
        Assertions.assertEquals(0, toolResult(tokenB, sessionB, """
                {"jsonrpc":"2.0","id":81,"method":"tools/call","params":{"name":"list_habits","arguments":{}}}""").size());
        JsonNode resp = rpcResponse(tokenB, sessionB, """
                {"jsonrpc":"2.0","id":82,"method":"tools/call","params":{
                "name":"checkin_habit","arguments":{"habitId":"%s"}}}""".formatted(habitId));
        Assertions.assertTrue(resp.path("result").path("isError").asBoolean());
    }

    @Test
    void dateArguments_areValidated() throws Exception {
        String token = registerProAndLogin();
        String session = initialize(token);
        // list_focus_sessions 缺 from/to
        JsonNode missing = rpcResponse(token, session, """
                {"jsonrpc":"2.0","id":90,"method":"tools/call","params":{
                "name":"list_focus_sessions","arguments":{}}}""");
        Assertions.assertTrue(missing.path("result").path("isError").asBoolean());
        Assertions.assertTrue(textOf(missing).contains("from"), textOf(missing));

        // 日期格式非法：应为可读错误而不是 500
        JsonNode badFormat = rpcResponse(token, session, """
                {"jsonrpc":"2.0","id":91,"method":"tools/call","params":{
                "name":"list_habit_checkins","arguments":{"from":"2026/12/02"}}}""");
        Assertions.assertTrue(badFormat.path("result").path("isError").asBoolean());
        Assertions.assertTrue(textOf(badFormat).contains("YYYY-MM-DD"), textOf(badFormat));
    }

    // ==================== 辅助 ====================

    /** 握手，返回 session id */
    private String initialize(String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INIT_BODY))
                .andExpect(status().isOk())
                .andReturn();
        String session = result.getResponse().getHeader("Mcp-Session-Id");
        Assertions.assertNotNull(session);
        return session;
    }

    /** 发起一次带 session 的 JSON-RPC 请求 */
    private ResultActions rpc(String token, String session, String body) throws Exception {
        MockHttpServletRequestBuilder req = post("/mcp")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (session != null) {
            req.header("Mcp-Session-Id", session);
        }
        return mockMvc.perform(req);
    }

    /** 执行一次请求，返回完整 RPC 响应（预期 200；响应体按 UTF-8 解码） */
    private JsonNode rpcResponse(String token, String session, String body) throws Exception {
        String response = rpc(token, session, body)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return readTree(response);
    }

    /** 执行一次 tools/call，返回结果里第一段 text 内容（工具返回的 JSON） */
    private JsonNode toolResult(String token, String session, String body) throws Exception {
        return readTree(textOf(rpcResponse(token, session, body)));
    }

    /** 取 tools/call 响应中的 text 内容 */
    private String textOf(JsonNode rpcResponse) {
        return rpcResponse.path("result").path("content").path(0).path("text").asText();
    }

    private JsonNode readTree(String json) throws Exception {
        return objectMapper.readTree(json);
    }
}
