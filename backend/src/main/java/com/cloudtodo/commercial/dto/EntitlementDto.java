package com.cloudtodo.commercial.dto;

import java.time.Instant;
import java.util.List;

/** 用户当前权益、存储用量与 License 汇总 DTO */
public record EntitlementDto(
        String deployMode,
        boolean proLifetime,
        Instant proActivatedAt,
        boolean cloudActive,
        Instant cloudExpireAt,
        boolean storageQuotaEnforced,
        long storageUsedBytes,
        long storageQuotaBytes,
        long freeStorageQuotaBytes,
        boolean storageExceeded,
        boolean vibepayEnabled,
        List<String> enabledFeatures,
        List<LicenseDto> licenses
) {
}
