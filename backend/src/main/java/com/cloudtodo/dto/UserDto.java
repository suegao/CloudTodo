package com.cloudtodo.dto;

import java.time.Instant;

/** 用户信息 */
public record UserDto(String id, String email, String displayName, Instant createdAt) {
}
