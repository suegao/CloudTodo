package com.cloudtodo.commercial.dto;

import com.cloudtodo.commercial.entity.OrderChannel;
import jakarta.validation.constraints.NotBlank;

/** C 端创建支付订单请求 */
public record CreateOrderRequest(
        @NotBlank(message = "商品 ID 不能为空")
        String productId,
        OrderChannel channel
) {
}
