package com.cloudtodo.commercial.dto;

/** 下单结果 DTO（含支付跳转链接或二维码载荷） */
public record OrderCreatedDto(
        OrderDto order,
        String payUrl,
        String qrContent,
        String channelTradeHint
) {
}
