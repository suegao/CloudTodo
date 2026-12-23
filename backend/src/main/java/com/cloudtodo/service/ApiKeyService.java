package com.cloudtodo.service;

import com.cloudtodo.commercial.Feature;
import com.cloudtodo.commercial.service.EntitlementService;
import com.cloudtodo.dto.ApiKeyCreatedDto;
import com.cloudtodo.dto.ApiKeyDto;
import com.cloudtodo.entity.ApiKey;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.BadRequestException;
import com.cloudtodo.exception.ConflictException;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.ApiKeyRepository;
import com.cloudtodo.util.CurrentUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * API Key 管理：生成 / 列表 / 吊销 / 认证。
 * Key 仅供 MCP 端点使用（授权边界见 SecurityConfig），明文只在创建时返回一次。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApiKeyService {
    private static Instant toInstant(LocalDateTime v) { return v == null ? null : v.toInstant(ZoneOffset.UTC); }

    /** 明文 key 固定前缀（便于客户端与日志辨认） */
    private static final String KEY_PREFIX = "ctk_";
    /** 明文 key = ctk_ + 32 字节 SecureRandom base64url（约 47 字符） */
    private static final int KEY_RANDOM_BYTES = 32;
    /** 界面展示用前缀长度 */
    private static final int PREFIX_DISPLAY_LEN = 12;
    /** 每用户 Key 数量上限 */
    private static final int MAX_KEYS_PER_USER = 10;
    /** lastUsedAt 节流间隔，避免每请求写库 */
    private static final Duration LAST_USED_THROTTLE = Duration.ofMinutes(10);

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ApiKeyRepository apiKeyRepository;
    private final CurrentUserService currentUserService;
    private final EntitlementService entitlementService;

    /** 创建 API Key：明文仅本次返回（入库只存哈希），日志同样只打前缀 */
    @Transactional
    public ApiKeyCreatedDto create(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new BadRequestException("名称不能为空");
        }
        User user = currentUserService.get();
        entitlementService.requireFeature(user.getId(), Feature.API_KEY);
        if (apiKeyRepository.countByUserAndDeletedFalse(user) >= MAX_KEYS_PER_USER) {
            throw new ConflictException("API Key 数量已达上限（" + MAX_KEYS_PER_USER + " 个），请先吊销不再使用的 Key");
        }
        String rawKey = KEY_PREFIX + generateRaw();
        ApiKey key = apiKeyRepository.save(ApiKey.builder()
                .user(user)
                .name(trimmed)
                .keyHash(sha256Hex(rawKey))
                .keyPrefix(rawKey.substring(0, PREFIX_DISPLAY_LEN))
                .build());
        log.info("创建 API Key userId={} name={} keyPrefix={} id={}", user.getId(), trimmed, key.getKeyPrefix(), key.getId());
        return new ApiKeyCreatedDto(key.getId(), key.getName(), rawKey, key.getKeyPrefix(), toInstant(key.getCreateTime()));
    }

    /** 当前用户的 Key 列表（不含完整明文） */
    @Transactional(readOnly = true)
    public List<ApiKeyDto> list() {
        User user = currentUserService.get();
        List<ApiKeyDto> result = apiKeyRepository.findByUserAndDeletedFalseOrderByCreateTimeDesc(user).stream()
                .map(k -> new ApiKeyDto(k.getId(), k.getName(), k.getKeyPrefix(), toInstant(k.getCreateTime()), toInstant(k.getLastUsedAt())))
                .toList();
        log.info("查询 API Key 列表 userId={} 返回 {} 条", user.getId(), result.size());
        return result;
    }

    /** 吊销（软删除）：Key 立即失效，记录保留 */
    @Transactional
    public void revoke(String id) {
        User user = currentUserService.get();
        log.info("吊销 API Key userId={} keyId={}", user.getId(), id);
        ApiKey key = apiKeyRepository.findByExternalIdAndUser(id, user)
                .orElseThrow(() -> new NotFoundException("API Key 不存在"));
        key.setDeleted(true);
        apiKeyRepository.save(key);
        log.info("吊销 API Key 完成 keyId={} name={}", key.getId(), key.getName());
    }

    /**
     * 认证（供 JwtAuthFilter 调用）：哈希后按唯一索引查询。
     * 命中则节流更新 lastUsedAt，并返回带完整 User 的 key 实体。
     */
    @Transactional
    public Optional<ApiKey> authenticate(String rawKey) {
        Optional<ApiKey> found = apiKeyRepository.findByKeyHashAndDeletedFalse(sha256Hex(rawKey));
        if (found.isEmpty()) {
            return found;
        }
        ApiKey key = found.get();
        Instant now = Instant.now();
        if (toInstant(key.getLastUsedAt()) == null || toInstant(key.getLastUsedAt()).isBefore(now.minus(LAST_USED_THROTTLE))) {
            key.setLastUsedAt(now.atZone(java.time.ZoneOffset.UTC).toLocalDateTime());
            apiKeyRepository.save(key);
        }
        return found;
    }

    /** 生成 32 字节 SecureRandom 随机串的 base64url 编码（无填充）作为 key 主体 */
    private static String generateRaw() {
        byte[] bytes = new byte[KEY_RANDOM_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** 计算字符串的 SHA-256 哈希（小写 hex） */
    private static String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", e);
        }
    }
}
