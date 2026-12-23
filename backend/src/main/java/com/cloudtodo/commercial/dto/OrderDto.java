package com.cloudtodo.commercial.dto;

import com.cloudtodo.commercial.entity.OrderChannel;
import com.cloudtodo.commercial.entity.PayStatus;

import java.time.Instant;

/** 订单 DTO */
public record OrderDto(
        String id,
        String orderNo,
        String userId,
        String productId,
        String productCodeSnapshot,
        String productName,
        Long amountCents,
        OrderChannel channel,
        String channelTradeNo,
        PayStatus payStatus,
        Instant createdAt,
        Instant paidAt,
        Instant refundedAt,
        String remark
) {
}
