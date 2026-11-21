package com.cloudtodo.service;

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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * API Key 管理：生成 / 列表 / 吊销 / 认证。
 * Key 仅供 MCP 端点使用（授权边界见 SecurityConfig），明文只在创建时返回一次。
 */
@Service
@RequiredArgsConstructor
public class ApiKeyService {

    private static final String KEY_PREFIX = "ctk_";
    /** 明文 key = ctk_ + 32 字节 SecureRandom base64url（约 47 字符） */
    private static final int KEY_RANDOM_BYTES = 32;
    private static final int PREFIX_DISPLAY_LEN = 12;
    private static final int MAX_KEYS_PER_USER = 10;
    /** lastUsedAt 节流间隔，避免每请求写库 */
    private static final Duration LAST_USED_THROTTLE = Duration.ofMinutes(10);

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ApiKeyRepository apiKeyRepository;
    private final CurrentUserService currentUserService;

    @Transactional
    public ApiKeyCreatedDto create(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new BadRequestException("名称不能为空");
        }
        User user = currentUserService.get();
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
        return new ApiKeyCreatedDto(key.getId(), key.getName(), rawKey, key.getKeyPrefix(), key.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<ApiKeyDto> list() {
        User user = currentUserService.get();
        return apiKeyRepository.findByUserAndDeletedFalseOrderByCreatedAtDesc(user).stream()
                .map(k -> new ApiKeyDto(k.getId(), k.getName(), k.getKeyPrefix(), k.getCreatedAt(), k.getLastUsedAt()))
                .toList();
    }

    /** 吊销（软删除）：Key 立即失效，记录保留 */
    @Transactional
    public void revoke(String id) {
        User user = currentUserService.get();
        ApiKey key = apiKeyRepository.findByIdAndUser(id, user)
                .orElseThrow(() -> new NotFoundException("API Key 不存在"));
        key.setDeleted(true);
        apiKeyRepository.save(key);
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
        if (key.getLastUsedAt() == null || key.getLastUsedAt().isBefore(now.minus(LAST_USED_THROTTLE))) {
            key.setLastUsedAt(now);
            apiKeyRepository.save(key);
        }
        return found;
    }

    private static String generateRaw() {
        byte[] bytes = new byte[KEY_RANDOM_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", e);
        }
    }
}
