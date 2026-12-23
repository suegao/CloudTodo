package com.cloudtodo.admin.dto;

import com.cloudtodo.commercial.dto.OrderDto;

import java.util.List;

/** 概览看板响应 */
public record DashboardOverviewDto(
        String deployMode,
        long totalUsers,
        long disabledUsers,
        long proUsers,
        long activeCloudUsers,
        long paidOrdersTotal,
        long paidOrdersToday,
        long revenueCentsTotal,
        long revenueCentsMonth,
        long revenueCentsToday,
        long activeLicenses,
        long unusedRedeemCodes,
        long totalStorageUsedBytes,
        List<OrderDto> recentOrders
) {
}
