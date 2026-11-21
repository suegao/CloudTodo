package com.cloudtodo.mcp;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MCP 会话管理：进程内保存 sessionId → userId 绑定。
 *
 * 会话在 initialize 时创建，绑定发起握手的登录用户；后续请求必须携带同一
 * sessionId 且 JWT 用户与会话绑定用户一致，防止会话被其他用户冒用。
 * 会话仅存内存，进程重启即失效（客户端会重新 initialize），无需持久化。
 */
@Slf4j
@Service
public class McpSessionService {

    /** 会话有效期：超过即失效（惰性清理，无需定时任务） */
    private static final Duration TTL = Duration.ofHours(24);

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    /** 创建新会话，返回 sessionId */
    public String create(String userId) {
        evictExpired();
        String sessionId = UUID.randomUUID().toString();
        sessions.put(sessionId, new Session(userId, Instant.now()));
        log.debug("MCP 会话创建: sessionId={} userId={}", sessionId, userId);
        return sessionId;
    }

    /** 校验会话：存在、未过期、且属于该用户 */
    public boolean validate(String sessionId, String userId) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        Session session = sessions.get(sessionId);
        if (session == null) {
            return false;
        }
        if (isExpired(session)) {
            sessions.remove(sessionId);
            log.debug("MCP 会话过期已清理: sessionId={}", sessionId);
            return false;
        }
        return session.userId().equals(userId);
    }

    /** 结束会话（仅允许删除自己的会话） */
    public void remove(String sessionId, String userId) {
        if (validate(sessionId, userId)) {
            sessions.remove(sessionId);
            log.debug("MCP 会话结束: sessionId={} userId={}", sessionId, userId);
        }
    }

    /** 会话是否已超过 TTL */
    private boolean isExpired(Session session) {
        return session.createdAt().isBefore(Instant.now().minus(TTL));
    }

    /** 惰性清理过期会话（创建时触发，量极小，无需 @Scheduled） */
    private void evictExpired() {
        Instant deadline = Instant.now().minus(TTL);
        sessions.values().removeIf(s -> s.createdAt().isBefore(deadline));
    }

    /** 会话记录：绑定用户与创建时间 */
    private record Session(String userId, Instant createdAt) {
    }
}
