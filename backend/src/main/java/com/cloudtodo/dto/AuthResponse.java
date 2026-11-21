package com.cloudtodo.dto;

import java.time.Instant;

/** 登录/注册成功响应 */
public record AuthResponse(String token, Instant expiresAt, UserDto user) {

    /* 字段说明：token=无状态 JWT（HS256），后续请求放 Authorization: Bearer 头；
       expiresAt=token 过期时间；user=当前用户信息 */
}
