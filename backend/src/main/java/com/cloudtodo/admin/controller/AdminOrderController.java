package com.cloudtodo.admin.controller;

import com.cloudtodo.admin.dto.AdminCommercialDtos.ManualOrderRequest;
import com.cloudtodo.admin.dto.AdminCommercialDtos.MarkPaidRequest;
import com.cloudtodo.admin.dto.AdminCommercialDtos.RefundOrderRequest;
import com.cloudtodo.admin.dto.PageResponse;
import com.cloudtodo.admin.security.AdminPermissions;
import com.cloudtodo.commercial.dto.OrderDto;
import com.cloudtodo.commercial.entity.OrderChannel;
import com.cloudtodo.commercial.entity.PayStatus;
import com.cloudtodo.commercial.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 管理后台订单管理接口：查询、手动补单、标记已付、退款联动回收权益。 */
@RestController
@RequestMapping("/api/admin/orders")
@RequiredArgsConstructor
public class AdminOrderController {

    private final OrderService orderService;

    @GetMapping
    public PageResponse<OrderDto> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) PayStatus payStatus,
            @RequestParam(required = false) OrderChannel channel,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<OrderDto> result = orderService.searchOrders(keyword, payStatus, channel, page, size);
        List<OrderDto> items = result.getContent();
        return new PageResponse<>(items, result.getTotalElements(), result.getNumber(), result.getSize());
    }

    @PostMapping("/manual")
    @PreAuthorize(AdminPermissions.SUPER_ADMIN_ONLY)
    public OrderDto createManual(@Valid @RequestBody ManualOrderRequest req) {
        return orderService.createManualOrderAndGrant(req.userId(), req.productId(), req.amountCents(), req.remark());
    }

    @PostMapping("/{id}/mark-paid")
    @PreAuthorize(AdminPermissions.SUPER_ADMIN_ONLY)
    public OrderDto markPaid(@PathVariable String id,
                             @RequestBody(required = false) MarkPaidRequest req) {
        String tradeNo = req == null ? null : req.channelTradeNo();
        String remark = req == null || req.remark() == null ? "后台手动补单" : req.remark();
        return orderService.settlePendingOrderById(id, tradeNo, remark);
    }

    /**
     * 退款：默认尝试渠道原路退款；已线下退款（微信/转账）时必须显式传 offline=true，
     * 避免把「只改库、钱没退」误记为已完成退款。
     */
    @PostMapping("/{id}/refund")
    @PreAuthorize(AdminPermissions.SUPER_ADMIN_ONLY)
    public OrderDto refund(@PathVariable String id,
                           @RequestBody(required = false) RefundOrderRequest req) {
        String remark = req == null ? null : req.remark();
        boolean offline = req != null && Boolean.TRUE.equals(req.offline());
        return orderService.refundOrder(id, remark, offline);
    }
}
