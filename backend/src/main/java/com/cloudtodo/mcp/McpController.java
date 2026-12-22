package com.cloudtodo.mcp;

import com.cloudtodo.entity.User;
import com.cloudtodo.exception.ApiException;
import com.cloudtodo.util.CurrentUserService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP（Model Context Protocol）服务端，Streamable HTTP 传输：
 * 客户端 POST /mcp 收发 JSON-RPC 2.0（initialize / ping / tools/list / tools/call / notifications），
 * DELETE /mcp 结束会话；不提供 SSE 流（GET 返回 405）。
 *
 * 鉴权完全复用 Web 端的 JWT 体系：SecurityConfig 要求 /mcp/** 必须登录，
 * JwtAuthFilter 从 Authorization: Bearer &lt;token&gt; 注入 User，工具经 Service 层按用户隔离数据。
 * 协议规范：https://modelcontextprotocol.io/specification/2025-06-18
 */
@Slf4j
@RestController
@RequestMapping("/mcp")
@RequiredArgsConstructor
public class McpController {

    /** 支持的协议版本；客户端更新版本时协商降级到此版本 */
    public static final String PROTOCOL_VERSION = "2025-06-18";
    private static final String SESSION_HEADER = "Mcp-Session-Id";
    private static final String PROTOCOL_VERSION_HEADER = "MCP-Protocol-Version";
    /** 响应统一 UTF-8，避免中文内容在客户端侧乱码 */
    private static final MediaType JSON_UTF8 = new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8);

    private final McpSessionService sessionService;
    private final McpToolHandlers toolHandlers;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;

    /**
     * JSON-RPC 入口。
     * 响应统一为 application/json（规范允许服务器返回单个 JSON 对象而非 SSE 流）；
     * 通知类请求（无 id）不回复报文，按规范返回 202。
     */
    @PostMapping
    public ResponseEntity<String> handlePost(
            @RequestBody(required = false) String rawBody,
            @RequestHeader(value = SESSION_HEADER, required = false) String sessionId,
            @RequestHeader(value = PROTOCOL_VERSION_HEADER, required = false) String protocolVersion)
            throws JsonProcessingException {
        // 1. 解析：请求体非法按协议返回 JSON-RPC -32700，而不是 HTTP 400
        JsonNode body;
        try {
            body = objectMapper.readTree(rawBody == null || rawBody.isBlank() ? "" : rawBody);
        } catch (Exception e) {
            log.warn("MCP 请求体解析失败: {}", e.getMessage());
            return jsonRpcError(null, -32700, "Parse error: 请求体不是合法 JSON");
        }
        if (body == null || !body.isObject() || !"2.0".equals(body.path("jsonrpc").asText())) {
            return jsonRpcError(null, -32600, "Invalid Request: 请求必须是含 jsonrpc=2.0 的 JSON 对象");
        }
        String method = body.path("method").asText(null);
        if (!StringUtils.hasText(method)) {
            return jsonRpcError(null, -32600, "Invalid Request: 缺少 method 字段");
        }

        // 2. 通知（无 id）：不回报文，202 Accepted
        JsonNode idNode = body.get("id");
        if (idNode == null || idNode.isNull()) {
            log.debug("MCP 通知 method={}", method);
            return ResponseEntity.status(HttpStatus.ACCEPTED).build();
        }
        Object id = idNode.isNumber() ? (Object) idNode.asLong()
                : (idNode.isTextual() ? (Object) idNode.asText() : null);
        if (id == null) {
            return jsonRpcError(null, -32600, "Invalid Request: id 必须是字符串或数字");
        }

        // 3. 协议版本与会话校验（initialize 时客户端尚未协商版本/会话，跳过）
        User user = currentUserService.get();
        if (!"initialize".equals(method)) {
            if (StringUtils.hasText(protocolVersion) && !PROTOCOL_VERSION.equals(protocolVersion)) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .contentType(JSON_UTF8)
                        .body(write(Map.of(
                                "error", "Unsupported protocol version: " + protocolVersion,
                                "supported", PROTOCOL_VERSION)));
            }
            if (!sessionService.validate(sessionId, user.getId())) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .contentType(JSON_UTF8)
                        .body(write(Map.of("error", "Invalid or expired session, 请重新 initialize")));
            }
        }

        // 4. 方法分发
        switch (method) {
            case "initialize":
                return initialize(id, sessionId, user);
            case "ping":
                return jsonRpcResult(id, Map.of());
            case "tools/list":
                return jsonRpcResult(id, Map.of("tools", toolHandlers.definitions()));
            case "tools/call":
                return callTool(id, body.path("params"), user);
            default:
                return jsonRpcError(id, -32601, "Method not found: " + method);
        }
    }

    /** DELETE /mcp：结束会话（规范允许；无效 session 也返回 200，幂等） */
    @DeleteMapping
    public ResponseEntity<Void> terminateSession(
            @RequestHeader(value = SESSION_HEADER, required = false) String sessionId) {
        User user = currentUserService.get();
        sessionService.remove(sessionId, user.getId());
        return ResponseEntity.ok().build();
    }

    /** GET /mcp：不提供 SSE 流，405 */
    @GetMapping
    public ResponseEntity<Void> sseNotOffered() {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .allow(HttpMethod.POST, HttpMethod.DELETE)
                .build();
    }

    // ==================== 方法实现 ====================

    /** 握手：返回协议版本/能力/服务信息；已有会话则沿用 sessionId，否则新建 */
    private ResponseEntity<String> initialize(Object id, String sessionId, User user)
            throws JsonProcessingException {
        String session = StringUtils.hasText(sessionId) && sessionService.validate(sessionId, user.getId())
                ? sessionId
                : sessionService.create(user.getId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("protocolVersion", PROTOCOL_VERSION);
        result.put("capabilities", Map.of("tools", Map.of("listChanged", false)));
        result.put("serverInfo", Map.of("name", "cloudtodo-mcp", "version", "1.0.0"));
        result.put("instructions", "CloudTodo 待办应用：可读取/创建任务、清单、分组，查看任务详情；"
                + "可读取/创建/更新每日习惯、打卡与取消打卡；可查询专注记录与专注统计。数据按当前登录用户隔离。");
        log.info("MCP 握手完成 userId={} sessionId={}", user.getId(), session);
        return ResponseEntity.ok()
                .header(SESSION_HEADER, session)
                .contentType(JSON_UTF8)
                .body(write(jsonRpc(id, "result", result)));
    }

    /** 工具调用分发：校验工具名后委托 McpToolHandlers，业务错误以 isError 结果返回 */
    private ResponseEntity<String> callTool(Object id, JsonNode params, User user)
            throws JsonProcessingException {
        String toolName = params.path("name").asText(null);
        if (!StringUtils.hasText(toolName)) {
            return jsonRpcError(id, -32602, "Invalid params: 缺少 params.name");
        }
        if (!toolHandlers.toolNames().contains(toolName)) {
            return jsonRpcError(id, -32602, "Unknown tool: " + toolName);
        }
        try {
            Object toolResult = toolHandlers.execute(toolName, params.path("arguments"));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("content", List.of(Map.of("type", "text", "text", write(toolResult))));
            result.put("isError", false);
            log.info("MCP 工具调用成功 tool={} userId={}", toolName, user.getId());
            return jsonRpcResult(id, result);
        } catch (ApiException | McpToolHandlers.McpToolException e) {
            // 可预见的业务/参数错误（任务不存在、标题为空等）：以 isError 结果返回，不断开会话
            log.warn("MCP 工具业务错误 tool={} userId={} msg={}", toolName, user.getId(), e.getMessage());
            return jsonRpcResult(id, toolErrorResult(e.getMessage()));
        } catch (Exception e) {
            log.error("MCP 工具执行异常 tool={} userId={}", toolName, user.getId(), e);
            return jsonRpcResult(id, toolErrorResult("工具执行失败: " + e.getMessage()));
        }
    }

    // ==================== JSON-RPC 报文构造 ====================

    /** 构造 JSON-RPC 成功响应（HTTP 200 + result） */
    private ResponseEntity<String> jsonRpcResult(Object id, Object result) throws JsonProcessingException {
        return json(200, jsonRpc(id, "result", result));
    }

    /** 构造 JSON-RPC 错误响应（协议层错误仍走 HTTP 200 + error 对象） */
    private ResponseEntity<String> jsonRpcError(Object id, int code, String message)
            throws JsonProcessingException {
        return json(200, jsonRpc(id, "error", Map.of("code", code, "message", message)));
    }

    /** 组装 JSON-RPC 2.0 信封（jsonrpc + id + result/error 之一） */
    private Map<String, Object> jsonRpc(Object id, String key, Object value) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("jsonrpc", "2.0");
        envelope.put("id", id);
        envelope.put(key, value);
        return envelope;
    }

    /** 工具执行失败结果（MCP 约定：错误以 isError=true 的普通结果返回） */
    private Map<String, Object> toolErrorResult(String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", List.of(Map.of("type", "text", "text", message)));
        result.put("isError", true);
        return result;
    }

    /** 按状态码输出 JSON 响应（统一 UTF-8） */
    private ResponseEntity<String> json(int status, Object body) throws JsonProcessingException {
        return ResponseEntity.status(status)
                .contentType(JSON_UTF8)
                .body(write(body));
    }

    /** 序列化为 JSON 文本 */
    private String write(Object value) throws JsonProcessingException {
        return objectMapper.writeValueAsString(value);
    }
}
