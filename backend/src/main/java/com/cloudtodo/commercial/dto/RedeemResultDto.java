package com.cloudtodo.commercial.dto;

/** 兑换码核销结果 */
public record RedeemResultDto(
        OrderDto order,
        EntitlementDto entitlement
) {
}
