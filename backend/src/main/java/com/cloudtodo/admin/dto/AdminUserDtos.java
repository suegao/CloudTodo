package com.cloudtodo.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/** 管理后台用户与调权 DTO */
public final class AdminUserDtos {
    private AdminUserDtos() {
    }

    public record AdminUserRow(
            String id,
            String email,
            String displayName,
            boolean enabled,
            boolean proLifetime,
            Instant proActivatedAt,
            boolean cloudActive,
            Instant cloudExpireAt,
            long storageUsedBytes,
            long storageQuotaBytes,
            boolean storageExceeded,
            Instant createdAt
    ) {
    }

    public record UpdateUserStatusRequest(
            @NotNull(message = "enabled 不能为空") Boolean enabled
    ) {
    }

    public record AdjustEntitlementRequest(
            Boolean proLifetime,
            Boolean issueLicenseIfPro,
            @Min(value = 1, message = "延长天数必须大于 0")
            @Max(value = 3650, message = "延长天数不能超过 3650 天") Integer extendCloudDays,
            @Min(value = 0, message = "存储配额不能为负数") Long storageQuotaBytes,
            Boolean clearCloud
    ) {
    }
}
