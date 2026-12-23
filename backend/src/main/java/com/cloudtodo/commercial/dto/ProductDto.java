package com.cloudtodo.commercial.dto;

import com.cloudtodo.commercial.entity.ProductType;

/** 商品 DTO */
public record ProductDto(
        String id,
        String code,
        String name,
        String description,
        ProductType productType,
        Long priceCents,
        Integer durationDays,
        Long storageQuotaBytes,
        Boolean enabled
) {
}
