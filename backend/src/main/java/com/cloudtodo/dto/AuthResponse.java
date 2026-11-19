package com.cloudtodo.dto;

import java.time.Instant;

/** 登录/注册成功响应 */
public record AuthResponse(String token, Instant expiresAt, UserDto user) {
}
