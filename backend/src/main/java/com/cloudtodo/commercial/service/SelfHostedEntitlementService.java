package com.cloudtodo.commercial.service;

import com.cloudtodo.commercial.CommercialErrorCodes;
import com.cloudtodo.commercial.Feature;
import com.cloudtodo.commercial.config.CommercialProperties;
import com.cloudtodo.commercial.dto.EntitlementDto;
import com.cloudtodo.commercial.dto.LicenseDto;
import com.cloudtodo.commercial.entity.LicenseStatus;
import com.cloudtodo.commercial.entity.UserEntitlement;
import com.cloudtodo.commercial.repository.LicenseRepository;
import com.cloudtodo.commercial.repository.UserEntitlementRepository;
import com.cloudtodo.exception.ApiException;
import com.cloudtodo.repository.AttachmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/** 自部署模式权益服务：基于本地有效 License 判定功能权限，不限附件总配额。 */
@Service
@ConditionalOnProperty(prefix = "cloudtodo", name = "deploy-mode", havingValue = "self-hosted", matchIfMissing = true)
@RequiredArgsConstructor
public class SelfHostedEntitlementService implements EntitlementService {

    private final UserEntitlementRepository entitlementRepository;
    private final AttachmentRepository attachmentRepository;
    private final LicenseRepository licenseRepository;
    private final CommercialProperties properties;

    @Override
    @Transactional(readOnly = true)
    public boolean hasFeature(String userId, Feature feature) {
        if (feature == Feature.API_KEY || feature == Feature.MCP_ACCESS) {
            return licenseRepository.countByLicenseStatusAndDeletedFalse(LicenseStatus.ACTIVE) > 0;
        }
        return false;
    }

    @Override
    @Transactional(readOnly = true)
    public void requireFeature(String userId, Feature feature) {
        if (!hasFeature(userId, feature)) {
            throw ApiException.forbidden(CommercialErrorCodes.PRO_REQUIRED,
                    "当前自部署实例未激活有效 License，请先在管理后台激活");
        }
    }

    @Override
    public long getStorageQuotaBytes(String userId) {
        return Long.MAX_VALUE;
    }

    @Override
    public boolean isStorageQuotaEnforced() {
        return false;
    }

    @Override
    public void checkStorageQuota(String userId, long additionalBytes) {
        // 自部署模式使用用户自有磁盘/对象存储，不限制总配额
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
        boolean licensed = licenseRepository.countByLicenseStatusAndDeletedFalse(LicenseStatus.ACTIVE) > 0;
        long usedBytes = attachmentRepository.sumSizeByUserExternalIdAndDeletedFalse(userId);
        List<String> features = new ArrayList<>();
        if (licensed) {
            features.add(Feature.API_KEY.name());
            features.add(Feature.MCP_ACCESS.name());
        }
        List<LicenseDto> licenses = licenseRepository.findByUserIdAndDeletedFalseOrderByCreateTimeDesc(userId)
                .stream()
                .map(SaasEntitlementService::toLicenseDto)
                .toList();
        return new EntitlementDto(
                properties.getDeployMode(),
                licensed,
                null,
                false,
                null,
                false,
                usedBytes,
                Long.MAX_VALUE,
                properties.getCommercial().getFreeStorageQuotaBytes(),
                false,
                false,
                features,
                licenses
        );
    }
}
