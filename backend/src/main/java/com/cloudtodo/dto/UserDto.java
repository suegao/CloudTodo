package com.cloudtodo.dto;

import java.time.Instant;

/** 用户信息 */
public record UserDto(String id, String email, String displayName, Instant createdAt) {

    /* 字段说明：displayName=显示昵称；不含密码哈希等敏感字段 */
}
