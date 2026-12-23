package com.cloudtodo.admin.dto;

import com.cloudtodo.commercial.entity.ProductType;
import com.cloudtodo.commercial.entity.RedeemStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/** 后台订单 / 商品 / 兑换码 / License DTO */
public final class AdminCommercialDtos {
    private AdminCommercialDtos() {
    }

    public record ManualOrderRequest(
            @NotBlank(message = "userId 不能为空") String userId,
            @NotBlank(message = "productId 不能为空") String productId,
            @Min(value = 0, message = "订单金额不能为负数") Long amountCents,
            String remark
    ) {
    }

    public record MarkPaidRequest(
            String channelTradeNo,
            String remark
    ) {
    }

    public record RefundOrderRequest(
            String remark,
            /** true 表示已线下退款（微信/转账），跳过渠道原路退款 */
            Boolean offline
    ) {
    }

    public record SaveProductRequest(
            @NotBlank(message = "商品编码不能为空") String code,
            @NotBlank(message = "商品名称不能为空") String name,
            String description,
            @NotNull(message = "商品类型不能为空") ProductType productType,
            @NotNull(message = "价格（分）不能为空") @Min(0) Long priceCents,
            @Min(value = 1, message = "有效期天数必须大于 0") @Max(value = 3650, message = "有效期天数不能超过 3650 天")
            Integer durationDays,
            @Min(value = 0, message = "存储配额不能为负数") Long storageQuotaBytes,
            Boolean enabled
    ) {
    }

    public record GenerateRedeemRequest(
            @NotBlank(message = "productId 不能为空") String productId,
            @Min(1) @Max(500) int count,
            String batchNo,
            String remark
    ) {
    }

    public record RedeemCodeRow(
            String id,
            String code,
            String productId,
            String productCode,
            String productName,
            String batchNo,
            RedeemStatus redeemStatus,
            String usedByUserId,
            Instant usedAt,
            String remark,
            Instant createdAt
    ) {
    }
}
