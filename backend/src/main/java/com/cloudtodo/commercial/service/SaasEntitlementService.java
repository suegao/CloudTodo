package com.cloudtodo.commercial.service;

import com.cloudtodo.commercial.CommercialErrorCodes;
import com.cloudtodo.commercial.Feature;
import com.cloudtodo.commercial.config.CommercialProperties;
import com.cloudtodo.commercial.dto.EntitlementDto;
import com.cloudtodo.commercial.dto.LicenseDto;
import com.cloudtodo.commercial.entity.License;
import com.cloudtodo.commercial.entity.OrderChannel;
import com.cloudtodo.commercial.entity.UserEntitlement;
import com.cloudtodo.commercial.payment.PaymentProvider;
import com.cloudtodo.commercial.repository.LicenseRepository;
import com.cloudtodo.commercial.repository.UserEntitlementRepository;
import com.cloudtodo.exception.ApiException;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.AttachmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/** SaaS 模式权益服务：从 user_entitlements 读取买断与云存储配额状态。 */
@Service
@ConditionalOnProperty(prefix = "cloudtodo", name = "deploy-mode", havingValue = "saas")
@RequiredArgsConstructor
public class SaasEntitlementService implements EntitlementService {

    private final UserEntitlementRepository entitlementRepository;
    private final AttachmentRepository attachmentRepository;
    private final LicenseRepository licenseRepository;
    private final CommercialProperties properties;
    private final List<PaymentProvider> paymentProviders;

    @Override
    @Transactional(readOnly = true)
    public boolean hasFeature(String userId, Feature feature) {
        return switch (feature) {
            // 标量查询：/mcp 每次请求都会走这里，避免加载整行权益实体
            case API_KEY, MCP_ACCESS -> entitlementRepository.findProLifetimeByUserId(userId)
                    .map(Boolean.TRUE::equals)
                    .orElse(false);
            case AI_ASSISTANT, CUSTOM_STORAGE -> false;
        };
    }

    @Override
    @Transactional(readOnly = true)
    public void requireFeature(String userId, Feature feature) {
        if (!hasFeature(userId, feature)) {
            throw ApiException.forbidden(CommercialErrorCodes.PRO_REQUIRED,
                    "该功能需要 CloudTodo Pro 永久买断版，请前往设置-会员与存储开通");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public long getStorageQuotaBytes(String userId) {
        long freeQuota = properties.getCommercial().getFreeStorageQuotaBytes();
        return entitlementRepository.findByUserIdAndDeletedFalse(userId)
                .map(e -> effectiveQuota(e, freeQuota, LocalDateTime.now(ZoneOffset.UTC)))
                .orElse(freeQuota);
    }

    @Override
    public boolean isStorageQuotaEnforced() {
        return true;
    }

    @Override
    @Transactional
    public void checkStorageQuota(String userId, long additionalBytes) {
        long freeQuota = properties.getCommercial().getFreeStorageQuotaBytes();
        // 悲观锁住该用户的权益行，让「查用量 -> 判配额 -> 落库」串行化，避免并发上传突破配额
        long quota = entitlementRepository.findByUserIdForUpdate(userId)
                .map(e -> effectiveQuota(e, freeQuota, LocalDateTime.now(ZoneOffset.UTC)))
                .orElse(freeQuota);
        long used = attachmentRepository.sumSizeByUserExternalIdAndDeletedFalse(userId);
        if (additionalBytes > 0 && used + additionalBytes > quota) {
            throw ApiException.forbidden(CommercialErrorCodes.STORAGE_QUOTA_EXCEEDED,
                    String.format("附件存储空间不足（已用 %s / 总额度 %s），请删除旧附件或扩容云空间",
                            formatBytes(used), formatBytes(quota)));
        }
    }

    @Override
    @Transactional
    public UserEntitlement initDefaultEntitlement(String userId) {
        return entitlementRepository.findByUserIdAndDeletedFalse(userId)
                .orElseGet(() -> entitlementRepository.save(UserEntitlement.builder()
                        .userId(userId)
                        .proLifetime(false)
                        .build()));
    }

    @Override
    @Transactional(readOnly = true)
    public EntitlementDto getMyEntitlement(String userId) {
        UserEntitlement ent = entitlementRepository.findByUserIdAndDeletedFalse(userId)
                .orElseThrow(() -> new NotFoundException("用户权益记录不存在: " + userId));
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        long freeQuota = properties.getCommercial().getFreeStorageQuotaBytes();
        boolean proLifetime = Boolean.TRUE.equals(ent.getProLifetime());
        boolean cloudActive = ent.getCloudExpireAt() != null && ent.getCloudExpireAt().isAfter(now);
        long quotaBytes = effectiveQuota(ent, freeQuota, now);
        long usedBytes = attachmentRepository.sumSizeByUserExternalIdAndDeletedFalse(userId);

        List<String> features = new ArrayList<>();
        if (proLifetime) {
            features.add(Feature.API_KEY.name());
            features.add(Feature.MCP_ACCESS.name());
        }
        List<LicenseDto> licenses = licenseRepository.findByUserIdAndDeletedFalseOrderByCreateTimeDesc(userId)
                .stream()
                .map(SaasEntitlementService::toLicenseDto)
                .toList();
        boolean vibepayEnabled = paymentProviders.stream().anyMatch(p -> p.channel() == OrderChannel.VIBEPAY);

        return new EntitlementDto(
                properties.getDeployMode(),
                proLifetime,
                toInstant(ent.getProActivatedAt()),
                cloudActive,
                toInstant(ent.getCloudExpireAt()),
                true,
                usedBytes,
                quotaBytes,
                freeQuota,
                usedBytes > quotaBytes,
                vibepayEnabled,
                features,
                licenses
        );
    }

    public static long effectiveQuota(UserEntitlement ent, long freeQuota, LocalDateTime now) {
        if (ent.getCloudExpireAt() != null && ent.getCloudExpireAt().isAfter(now)
                && ent.getStorageQuotaBytes() != null) {
            return Math.max(freeQuota, ent.getStorageQuotaBytes());
        }
        return freeQuota;
    }

    static LicenseDto toLicenseDto(License l) {
        return new LicenseDto(
                l.getId(),
                l.getLicenseKey(),
                l.getUserId(),
                l.getOrderId(),
                l.getLicenseStatus(),
                l.getBoundInstanceId(),
                toInstant(l.getLastRebindAt()),
                toInstant(l.getCreateTime())
        );
    }

    private static Instant toInstant(LocalDateTime v) {
        return v == null ? null : v.toInstant(ZoneOffset.UTC);
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        if (bytes < 1024L * 1024L) {
            return String.format("%.1f KB", bytes / 1024.0);
        }
        if (bytes < 1024L * 1024L * 1024L) {
            return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
        }
        return String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }
}
