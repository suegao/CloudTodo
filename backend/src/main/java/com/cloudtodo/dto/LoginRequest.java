package com.cloudtodo.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** 登录请求 */
public record LoginRequest(
        /** 注册时的登录邮箱 */
        @NotBlank(message = "邮箱不能为空") @Email(message = "邮箱格式不正确") String email,
        /** 登录密码（明文仅经 HTTPS 传输，服务端校验 BCrypt 哈希，不落日志） */
        @NotBlank(message = "密码不能为空") String password
) {
}
