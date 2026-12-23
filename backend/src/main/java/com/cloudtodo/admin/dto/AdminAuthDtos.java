package com.cloudtodo.admin.dto;

import com.cloudtodo.admin.entity.AdminRole;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;
import java.util.List;

/** 后台认证、信息与能力 DTO */
public final class AdminAuthDtos {
    private AdminAuthDtos() {
    }

    public record LoginRequest(
            @NotBlank(message = "用户名不能为空") String username,
            @NotBlank(message = "密码不能为空") String password
    ) {
    }

    public record AdminProfile(
            String id,
            String username,
            String displayName,
            AdminRole role,
            Instant lastLoginAt
    ) {
    }

    public record LoginResponse(
            String token,
            Instant expiresAt,
            AdminProfile admin
    ) {
    }

    public record MenuItem(
            String key,
            String label,
            String path
    ) {
    }

    public record CapabilitiesResponse(
            String deployMode,
            List<MenuItem> menus,
            List<String> features
    ) {
    }
}
