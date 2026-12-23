package com.cloudtodo.commercial.service;

import com.cloudtodo.audit.AuditService;
import com.cloudtodo.commercial.dto.LicenseDto;
import com.cloudtodo.commercial.entity.License;
import com.cloudtodo.commercial.entity.LicenseStatus;
import com.cloudtodo.commercial.repository.LicenseRepository;
import com.cloudtodo.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

/** License 授权码签发、解绑与吊销服务。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LicenseService {

    private static final String CHARSET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int GROUP_COUNT = 3;
    private static final int GROUP_LEN = 4;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final LicenseRepository licenseRepository;
    private final AuditService auditService;

    /** 管理后台 License 分页检索（下沉自 Controller，避免 Controller 直接依赖 Repository） */
    @Transactional(readOnly = true)
    public Page<License> search(String keyword, LicenseStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        String kw = StringUtils.hasText(keyword) ? "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%" : null;
        return licenseRepository.search(kw, status, PageRequest.of(safePage, safeSize));
    }

    /** 幂等按订单签发 License：同一订单已存在记录时直接返回，不重复签发。 */
    @Transactional
    public License issueForOrder(String userId, String orderId) {
        return licenseRepository.findFirstByOrderIdAndDeletedFalse(orderId)
                .orElseGet(() -> createLicense(userId, orderId));
    }

    /** 管理后台手动签发 License（无关联订单）。 */
    @Transactional
    public License issueManual(String userId) {
        License license = createLicense(userId, null);
        auditService.record("LICENSE_ISSUE_MANUAL", "LICENSE", license.getId(), "userId=" + userId);
        return license;
    }

    /** 退款联动：吊销该订单关联的所有 License。 */
    @Transactional
    public int revokeByOrderId(String orderId) {
        List<License> list = licenseRepository.findByOrderIdAndDeletedFalse(orderId);
        int count = 0;
        for (License license : list) {
            if (license.getLicenseStatus() != LicenseStatus.REVOKED) {
                license.setLicenseStatus(LicenseStatus.REVOKED);
                licenseRepository.save(license);
                count++;
            }
        }
        if (count > 0) {
            log.info("退款联动吊销 License orderId={} count={}", orderId, count);
        }
        return count;
    }

    @Transactional
    public LicenseDto unbindInstance(String licenseExternalId) {
        License license = licenseRepository.findByExternalIdAndDeletedFalse(licenseExternalId)
                .orElseThrow(() -> new NotFoundException("License 不存在: " + licenseExternalId));
        String previous = license.getBoundInstanceId();
        license.setBoundInstanceId(null);
        license.setLastRebindAt(LocalDateTime.now(ZoneOffset.UTC));
        license = licenseRepository.save(license);
        auditService.record("LICENSE_UNBIND", "LICENSE", licenseExternalId,
                "previousInstanceId=" + previous);
        log.info("强制解绑 License 实例 licenseId={} keyPrefix={}", license.getId(), keyPrefix(license));
        return SaasEntitlementService.toLicenseDto(license);
    }

    @Transactional
    public LicenseDto revoke(String licenseExternalId) {
        License license = licenseRepository.findByExternalIdAndDeletedFalse(licenseExternalId)
                .orElseThrow(() -> new NotFoundException("License 不存在: " + licenseExternalId));
        license.setLicenseStatus(LicenseStatus.REVOKED);
        license = licenseRepository.save(license);
        auditService.record("LICENSE_REVOKE", "LICENSE", licenseExternalId, "userId=" + license.getUserId());
        log.info("吊销 License licenseId={} keyPrefix={}", license.getId(), keyPrefix(license));
        return SaasEntitlementService.toLicenseDto(license);
    }

    private License createLicense(String userId, String orderId) {
        String key = generateUniqueKey();
        License license = licenseRepository.save(License.builder()
                .licenseKey(key)
                .userId(userId)
                .orderId(orderId)
                .licenseStatus(LicenseStatus.ACTIVE)
                .build());
        log.info("签发 License userId={} orderId={} keyPrefix={}", userId, orderId, key.substring(0, 7));
        return license;
    }

    /** 日志脱敏：License Key 只打印前缀，避免完整授权码进入日志 */
    private static String keyPrefix(License license) {
        String key = license.getLicenseKey();
        return key == null || key.length() <= 7 ? "" : key.substring(0, 7);
    }

    private String generateUniqueKey() {
        for (int attempt = 0; attempt < 20; attempt++) {
            String key = formatKey();
            if (!licenseRepository.existsByLicenseKey(key)) {
                return key;
            }
        }
        throw new IllegalStateException("生成唯一 License Key 失败，请重试");
    }

    private static String formatKey() {
        StringBuilder sb = new StringBuilder("CTD");
        for (int g = 0; g < GROUP_COUNT; g++) {
            sb.append('-');
            for (int i = 0; i < GROUP_LEN; i++) {
                sb.append(CHARSET.charAt(SECURE_RANDOM.nextInt(CHARSET.length())));
            }
        }
        return sb.toString();
    }
}
