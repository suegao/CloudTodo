package com.cloudtodo.commercial.service;

import com.cloudtodo.audit.AuditService;
import com.cloudtodo.commercial.dto.EntitlementDto;
import com.cloudtodo.commercial.dto.OrderDto;
import com.cloudtodo.commercial.dto.RedeemResultDto;
import com.cloudtodo.commercial.entity.Product;
import com.cloudtodo.commercial.entity.RedeemCode;
import com.cloudtodo.commercial.entity.RedeemStatus;
import com.cloudtodo.commercial.repository.ProductRepository;
import com.cloudtodo.commercial.repository.RedeemCodeRepository;
import com.cloudtodo.exception.BadRequestException;
import com.cloudtodo.exception.ConflictException;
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 兑换码批量生成、核销（悲观锁防重）与作废服务。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedeemCodeService {

    private static final String CHARSET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int MAX_BATCH_SIZE = 500;
    private static final DateTimeFormatter BATCH_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RedeemCodeRepository redeemCodeRepository;
    private final ProductRepository productRepository;
    private final OrderService orderService;
    private final EntitlementService entitlementService;
    private final AuditService auditService;

    /** 管理后台兑换码分页检索（下沉自 Controller，避免 Controller 直接依赖 Repository） */
    @Transactional(readOnly = true)
    public Page<RedeemCode> search(String batchNo, RedeemStatus status, String keyword, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 500);
        String bn = StringUtils.hasText(batchNo) ? batchNo.trim() : null;
        String kw = StringUtils.hasText(keyword) ? "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%" : null;
        return redeemCodeRepository.search(bn, status, kw, PageRequest.of(safePage, safeSize));
    }

    /** 核销兑换码：严格 UNUSED -> USED 状态机迁移，同一事务内创建兑换订单并发权。 */
    @Transactional
    public RedeemResultDto redeem(String userId, String rawCode) {
        String normalized = rawCode == null ? "" : rawCode.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            throw new BadRequestException("兑换码不能为空");
        }
        RedeemCode code = redeemCodeRepository.findByCodeForUpdate(normalized)
                .orElseThrow(() -> new NotFoundException("兑换码不存在"));
        if (code.getRedeemStatus() == RedeemStatus.USED) {
            throw new ConflictException("该兑换码已被使用");
        }
        if (code.getRedeemStatus() == RedeemStatus.VOID) {
            throw new BadRequestException("该兑换码已作废");
        }
        Product product = productRepository.findByExternalIdAndDeletedFalse(code.getProductId())
                .orElseThrow(() -> new NotFoundException("兑换码关联商品不存在"));

        code.setRedeemStatus(RedeemStatus.USED);
        code.setUsedByUserId(userId);
        code.setUsedAt(LocalDateTime.now(ZoneOffset.UTC));
        redeemCodeRepository.save(code);

        OrderDto order = orderService.createRedeemOrderAndGrant(userId, product, normalized);
        EntitlementDto entitlement = entitlementService.getMyEntitlement(userId);
        auditService.record("REDEEM_CODE_USE", "REDEEM_CODE", code.getId(),
                "code=" + normalized + ", userId=" + userId + ", productCode=" + product.getCode());
        log.info("兑换码核销成功 code={} userId={} productCode={}", normalized, userId, product.getCode());
        return new RedeemResultDto(order, entitlement);
    }

    /** 管理后台批量生成兑换码。 */
    @Transactional
    public List<RedeemCode> generateBatch(String productId, int count, String batchNo, String remark) {
        if (count < 1 || count > MAX_BATCH_SIZE) {
            throw new BadRequestException("单批生成数量须在 1 ~ " + MAX_BATCH_SIZE + " 之间");
        }
        Product product = productRepository.findByExternalIdAndDeletedFalse(productId)
                .orElseThrow(() -> new NotFoundException("商品不存在: " + productId));
        String effectiveBatch = StringUtils.hasText(batchNo)
                ? batchNo.trim()
                : "B" + BATCH_FMT.format(LocalDateTime.now(ZoneOffset.UTC));

        List<RedeemCode> created = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String value = generateUniqueCode();
            created.add(redeemCodeRepository.save(RedeemCode.builder()
                    .code(value)
                    .productId(product.getId())
                    .batchNo(effectiveBatch)
                    .redeemStatus(RedeemStatus.UNUSED)
                    .remark(StringUtils.hasText(remark) ? remark.trim() : null)
                    .build()));
        }
        log.info("批量生成兑换码 batchNo={} productCode={} count={}", effectiveBatch, product.getCode(), count);
        auditService.record("REDEEM_CODE_GENERATE", "PRODUCT", product.getId(),
                "batchNo=" + effectiveBatch + ", productCode=" + product.getCode() + ", count=" + count);
        return created;
    }

    /** 作废未使用兑换码。 */
    @Transactional
    public RedeemCode voidCode(String id) {
        RedeemCode code = redeemCodeRepository.findByExternalIdAndDeletedFalse(id)
                .orElseThrow(() -> new NotFoundException("兑换码不存在: " + id));
        if (code.getRedeemStatus() == RedeemStatus.USED) {
            throw new ConflictException("已使用的兑换码不能作废");
        }
        if (code.getRedeemStatus() == RedeemStatus.VOID) {
            return code;
        }
        code.setRedeemStatus(RedeemStatus.VOID);
        auditService.record("REDEEM_CODE_VOID", "REDEEM_CODE", code.getId(), "code=" + code.getCode());
        log.info("作废兑换码 code={}", code.getCode());
        return redeemCodeRepository.save(code);
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            String value = "CTD-R-" + randomGroup(4) + "-" + randomGroup(4);
            if (!redeemCodeRepository.existsByCode(value)) {
                return value;
            }
        }
        throw new IllegalStateException("生成唯一兑换码失败，请重试");
    }

    private static String randomGroup(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(CHARSET.charAt(SECURE_RANDOM.nextInt(CHARSET.length())));
        }
        return sb.toString();
    }
}
