package com.cloudtodo.admin.controller;

import com.cloudtodo.admin.dto.AdminCommercialDtos.GenerateRedeemRequest;
import com.cloudtodo.admin.dto.AdminCommercialDtos.RedeemCodeRow;
import com.cloudtodo.admin.dto.PageResponse;
import com.cloudtodo.admin.security.AdminPermissions;
import com.cloudtodo.commercial.entity.Product;
import com.cloudtodo.commercial.entity.RedeemCode;
import com.cloudtodo.commercial.entity.RedeemStatus;
import com.cloudtodo.commercial.repository.ProductRepository;
import com.cloudtodo.commercial.service.RedeemCodeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 管理后台兑换码批量生成、列表与作废接口。 */
@RestController
@RequestMapping("/api/admin/redeem-codes")
@RequiredArgsConstructor
public class AdminRedeemCodeController {

    private final ProductRepository productRepository;
    private final RedeemCodeService redeemCodeService;

    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<RedeemCodeRow> list(
            @RequestParam(required = false) String batchNo,
            @RequestParam(required = false) RedeemStatus status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<RedeemCode> result = redeemCodeService.search(batchNo, status, keyword, page, size);
        return new PageResponse<>(toRows(result.getContent()), result.getTotalElements(),
                result.getNumber(), result.getSize());
    }

    @PostMapping("/batch")
    @PreAuthorize(AdminPermissions.SUPER_ADMIN_ONLY)
    public List<RedeemCodeRow> generateBatch(@Valid @RequestBody GenerateRedeemRequest req) {
        List<RedeemCode> created = redeemCodeService.generateBatch(
                req.productId(), req.count(), req.batchNo(), req.remark());
        return toRows(created);
    }

    @PostMapping("/{id}/void")
    public RedeemCodeRow voidCode(@PathVariable String id) {
        RedeemCode code = redeemCodeService.voidCode(id);
        return toRows(List.of(code)).get(0);
    }

    private List<RedeemCodeRow> toRows(List<RedeemCode> codes) {
        if (codes.isEmpty()) {
            return List.of();
        }
        List<String> productIds = codes.stream().map(RedeemCode::getProductId).distinct().toList();
        Map<String, Product> productMap = productRepository.findByExternalIdInAndDeletedFalse(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity(), (a, b) -> a));
        return codes.stream().map(c -> {
            Product p = productMap.get(c.getProductId());
            return new RedeemCodeRow(
                    c.getId(),
                    c.getCode(),
                    c.getProductId(),
                    p == null ? "" : p.getCode(),
                    p == null ? "" : p.getName(),
                    c.getBatchNo(),
                    c.getRedeemStatus(),
                    c.getUsedByUserId(),
                    toInstant(c.getUsedAt()),
                    c.getRemark(),
                    toInstant(c.getCreateTime())
            );
        }).toList();
    }

    private static Instant toInstant(LocalDateTime v) {
        return v == null ? null : v.toInstant(ZoneOffset.UTC);
    }
}
