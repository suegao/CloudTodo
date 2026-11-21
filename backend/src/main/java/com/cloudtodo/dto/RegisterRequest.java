package com.cloudtodo.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 注册请求 */
public record RegisterRequest(
        /** 登录邮箱（全局唯一，重复注册报 409） */
        @NotBlank(message = "邮箱不能为空") @Email(message = "邮箱格式不正确") String email,
        /** 登录密码（6-64 位，服务端存 BCrypt 哈希，不落日志） */
        @NotBlank(message = "密码不能为空") @Size(min = 6, max = 64, message = "密码长度 6-64 位") String password,
        /** 显示昵称 */
        @NotBlank(message = "昵称不能为空") @Size(max = 64, message = "昵称最长 64 字符") String displayName
) {
}
