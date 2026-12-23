package com.cloudtodo.admin.service;

import com.cloudtodo.admin.dto.AdminUserDtos.AdjustEntitlementRequest;
import com.cloudtodo.admin.dto.AdminUserDtos.AdminUserRow;
import com.cloudtodo.admin.dto.PageResponse;
import com.cloudtodo.audit.AuditService;
import com.cloudtodo.commercial.config.CommercialProperties;
import com.cloudtodo.commercial.entity.UserEntitlement;
import com.cloudtodo.commercial.repository.UserEntitlementRepository;
import com.cloudtodo.commercial.service.LicenseService;
import com.cloudtodo.commercial.service.SaasEntitlementService;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.AttachmentRepository;
import com.cloudtodo.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 管理后台用户查询、状态封禁与手工调权服务。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private static final long FIVE_GB_BYTES = 5L * 1024 * 1024 * 1024;

    private final EntityManager entityManager;
    private final UserRepository userRepository;
    private final UserEntitlementRepository entitlementRepository;
    private final AttachmentRepository attachmentRepository;
    private final LicenseService licenseService;
    private final CommercialProperties commercialProperties;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public PageResponse<AdminUserRow> listUsers(String keyword, Boolean enabled, Boolean proOnly, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        String kw = StringUtils.hasText(keyword) ? "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%" : null;

        StringBuilder where = new StringBuilder(" where u.deleted = false");
        Map<String, Object> params = new HashMap<>();
        if (kw != null) {
            where.append(" and (lower(u.email) like :kw or lower(u.externalId) like :kw"
                    + " or (u.displayName is not null and lower(u.displayName) like :kw))");
            params.put("kw", kw);
        }
        if (enabled != null) {
            where.append(" and u.status = :enabled");
            params.put("enabled", enabled);
        }
        if (Boolean.TRUE.equals(proOnly)) {
            where.append(" and exists (select 1 from UserEntitlement e"
                    + " where e.userId = u.externalId and e.deleted = false and e.proLifetime = true)");
        }

        TypedQuery<Long> countQuery = entityManager.createQuery(
                "select count(u) from User u" + where, Long.class);
        TypedQuery<User> dataQuery = entityManager.createQuery(
                "select u from User u" + where + " order by u.createTime desc", User.class);
        params.forEach((k, v) -> {
            countQuery.setParameter(k, v);
            dataQuery.setParameter(k, v);
        });
        dataQuery.setFirstResult(safePage * safeSize);
        dataQuery.setMaxResults(safeSize);

        long total = countQuery.getSingleResult();
        List<User> users = dataQuery.getResultList();
        if (users.isEmpty()) {
            return new PageResponse<>(List.of(), total, safePage, safeSize);
        }

        List<String> userIds = users.stream().map(User::getId).toList();
        Map<String, UserEntitlement> entMap = entitlementRepository.findByUserIdInAndDeletedFalse(userIds).stream()
                .collect(Collectors.toMap(UserEntitlement::getUserId, Function.identity(), (a, b) -> a));
        Map<String, Long> storageMap = new HashMap<>();
        for (Object[] row : attachmentRepository.sumSizeByUserExternalIdsAndDeletedFalse(userIds)) {
            storageMap.put((String) row[0], ((Number) row[1]).longValue());
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        long freeQuota = commercialProperties.getCommercial().getFreeStorageQuotaBytes();
        boolean enforceQuota = !commercialProperties.isSelfHosted();
        List<AdminUserRow> items = users.stream()
                .map(u -> toRow(u, entMap.get(u.getId()), storageMap.getOrDefault(u.getId(), 0L),
                        freeQuota, enforceQuota, now))
                .toList();
        return new PageResponse<>(items, total, safePage, safeSize);
    }

    @Transactional
    public AdminUserRow updateStatus(String userExternalId, boolean enabled) {
        User user = userRepository.findByExternalId(userExternalId)
                .orElseThrow(() -> new NotFoundException("用户不存在: " + userExternalId));
        user.setStatus(enabled);
        user = userRepository.save(user);
        auditService.record(enabled ? "USER_ENABLE" : "USER_DISABLE", "USER", userExternalId,
                "email=" + user.getEmail());
        log.info("管理员更新用户状态 userId={} enabled={}", user.getId(), enabled);
        return buildSingleRow(user);
    }

    @Transactional
    public AdminUserRow adjustEntitlement(String userExternalId, AdjustEntitlementRequest req) {
        User user = userRepository.findByExternalId(userExternalId)
                .orElseThrow(() -> new NotFoundException("用户不存在: " + userExternalId));
        // 兜底自愈：历史数据可能缺权益行，直接补齐而不是报 404（启动回填之外的二次保险）
        UserEntitlement ent = entitlementRepository.findByUserIdForUpdate(userExternalId)
                .orElseGet(() -> entitlementRepository.save(UserEntitlement.builder()
                        .userId(userExternalId)
                        .proLifetime(false)
                        .build()));
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String before = "proLifetime=" + ent.getProLifetime()
                + ", cloudExpireAt=" + ent.getCloudExpireAt()
                + ", quotaBytes=" + ent.getStorageQuotaBytes();

        if (req.proLifetime() != null) {
            boolean newPro = req.proLifetime();
            boolean oldPro = Boolean.TRUE.equals(ent.getProLifetime());
            ent.setProLifetime(newPro);
            if (newPro) {
                if (ent.getProActivatedAt() == null) {
                    ent.setProActivatedAt(now);
                }
                if (!oldPro && Boolean.TRUE.equals(req.issueLicenseIfPro())) {
                    licenseService.issueManual(userExternalId);
                }
            } else {
                ent.setProActivatedAt(null);
            }
        }
        if (Boolean.TRUE.equals(req.clearCloud())) {
            ent.setCloudExpireAt(null);
            ent.setStorageQuotaBytes(null);
        } else {
            if (req.extendCloudDays() != null && req.extendCloudDays() > 0) {
                LocalDateTime base = (ent.getCloudExpireAt() != null && ent.getCloudExpireAt().isAfter(now))
                        ? ent.getCloudExpireAt()
                        : now;
                ent.setCloudExpireAt(base.plusDays(req.extendCloudDays()));
                if (ent.getStorageQuotaBytes() == null && req.storageQuotaBytes() == null) {
                    ent.setStorageQuotaBytes(FIVE_GB_BYTES);
                }
            }
            if (req.storageQuotaBytes() != null && req.storageQuotaBytes() > 0) {
                ent.setStorageQuotaBytes(req.storageQuotaBytes());
            }
        }
        entitlementRepository.save(ent);
        auditService.record("USER_ENTITLEMENT_ADJUST", "USER", userExternalId,
                "before[" + before + "] after[proLifetime=" + ent.getProLifetime()
                        + ", cloudExpireAt=" + ent.getCloudExpireAt()
                        + ", quotaBytes=" + ent.getStorageQuotaBytes() + "]");
        log.info("管理员手动调整权益 userId={} proLifetime={} cloudExpireAt={} quotaBytes={}",
                userExternalId, ent.getProLifetime(), ent.getCloudExpireAt(), ent.getStorageQuotaBytes());
        return buildSingleRow(user);
    }

    private AdminUserRow buildSingleRow(User user) {
        UserEntitlement ent = entitlementRepository.findByUserIdAndDeletedFalse(user.getId()).orElse(null);
        long used = attachmentRepository.sumSizeByUserExternalIdAndDeletedFalse(user.getId());
        long freeQuota = commercialProperties.getCommercial().getFreeStorageQuotaBytes();
        boolean enforceQuota = !commercialProperties.isSelfHosted();
        return toRow(user, ent, used, freeQuota, enforceQuota, LocalDateTime.now(ZoneOffset.UTC));
    }

    private static AdminUserRow toRow(User u, UserEntitlement ent, long usedBytes,
                                      long freeQuota, boolean enforceQuota, LocalDateTime now) {
        boolean proLifetime = ent != null && Boolean.TRUE.equals(ent.getProLifetime());
        boolean cloudActive = ent != null && ent.getCloudExpireAt() != null && ent.getCloudExpireAt().isAfter(now);
        long quota = !enforceQuota
                ? Long.MAX_VALUE
                : (ent == null ? freeQuota : SaasEntitlementService.effectiveQuota(ent, freeQuota, now));
        return new AdminUserRow(
                u.getId(),
                u.getEmail(),
                u.getDisplayName(),
                Boolean.TRUE.equals(u.getStatus()),
                proLifetime,
                ent == null ? null : toInstant(ent.getProActivatedAt()),
                cloudActive,
                ent == null ? null : toInstant(ent.getCloudExpireAt()),
                usedBytes,
                quota,
                enforceQuota && usedBytes > quota,
                toInstant(u.getCreateTime())
        );
    }

    private static Instant toInstant(LocalDateTime v) {
        return v == null ? null : v.toInstant(ZoneOffset.UTC);
    }
}
