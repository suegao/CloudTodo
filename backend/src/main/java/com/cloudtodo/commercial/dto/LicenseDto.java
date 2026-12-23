package com.cloudtodo.commercial.dto;

import com.cloudtodo.commercial.entity.LicenseStatus;

import java.time.Instant;

/** License 授权码 DTO */
public record LicenseDto(
        String id,
        String licenseKey,
        String userId,
        String orderId,
        LicenseStatus licenseStatus,
        String boundInstanceId,
        Instant lastRebindAt,
        Instant createdAt
) {
}
