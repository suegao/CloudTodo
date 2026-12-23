package com.cloudtodo.admin.service;

import com.cloudtodo.admin.dto.DashboardOverviewDto;
import com.cloudtodo.commercial.config.CommercialProperties;
import com.cloudtodo.commercial.entity.LicenseStatus;
import com.cloudtodo.commercial.entity.PayStatus;
import com.cloudtodo.commercial.entity.RedeemStatus;
import com.cloudtodo.commercial.repository.LicenseRepository;
import com.cloudtodo.commercial.repository.OrderRepository;
import com.cloudtodo.commercial.repository.RedeemCodeRepository;
import com.cloudtodo.commercial.repository.UserEntitlementRepository;
import com.cloudtodo.commercial.service.OrderService;
import com.cloudtodo.repository.AttachmentRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** 管理后台概览看板统计服务（Controller 只做参数透传）。 */
@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    private final EntityManager entityManager;
    private final UserEntitlementRepository entitlementRepository;
    private final OrderRepository orderRepository;
    private final LicenseRepository licenseRepository;
    private final RedeemCodeRepository redeemCodeRepository;
    private final AttachmentRepository attachmentRepository;
    private final OrderService orderService;
    private final CommercialProperties commercialProperties;

    @Transactional(readOnly = true)
    public DashboardOverviewDto overview() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime startOfToday = LocalDate.now(ZoneOffset.UTC).atStartOfDay();
        LocalDateTime startOfMonth = LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1).atStartOfDay();

        long totalUsers = entityManager.createQuery(
                "select count(u) from User u where u.deleted = false", Long.class).getSingleResult();
        long disabledUsers = entityManager.createQuery(
                "select count(u) from User u where u.deleted = false and u.status = false",
                Long.class).getSingleResult();

        return new DashboardOverviewDto(
                commercialProperties.getDeployMode(),
                totalUsers,
                disabledUsers,
                entitlementRepository.countByProLifetimeTrueAndDeletedFalse(),
                entitlementRepository.countActiveCloudUsers(now),
                orderRepository.countByPayStatusAndDeletedFalse(PayStatus.PAID),
                orderRepository.countPaidSince(PayStatus.PAID, startOfToday),
                orderRepository.sumAmountByPayStatus(PayStatus.PAID),
                orderRepository.sumAmountByPayStatusSince(PayStatus.PAID, startOfMonth),
                orderRepository.sumAmountByPayStatusSince(PayStatus.PAID, startOfToday),
                licenseRepository.countByLicenseStatusAndDeletedFalse(LicenseStatus.ACTIVE),
                redeemCodeRepository.countByRedeemStatusAndDeletedFalse(RedeemStatus.UNUSED),
                attachmentRepository.sumTotalActiveStorageBytes(),
                orderService.toOrderDtos(orderRepository.findTop10ByDeletedFalseOrderByCreateTimeDesc())
        );
    }
}
