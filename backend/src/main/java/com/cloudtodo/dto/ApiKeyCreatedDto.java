package com.cloudtodo.dto;

import java.time.Instant;

/** 创建成功响应：完整 key 仅此一次返回，之后无法再次查看 */
public record ApiKeyCreatedDto(String id, String name, String key, String keyPrefix, Instant createdAt) {
}
