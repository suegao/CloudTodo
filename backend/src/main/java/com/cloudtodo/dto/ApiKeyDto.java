package com.cloudtodo.dto;

import java.time.Instant;

/** API Key 列表项（不含完整 key，仅展示前缀） */
public record ApiKeyDto(String id, String name, String keyPrefix, Instant createdAt, Instant lastUsedAt) {
}
