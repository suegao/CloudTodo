package com.cloudtodo.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 专注统计汇总。
 * <p>口径与 Web / Android 端一致：分钟为「实际专注秒数 / 60」向下取整；
 * 完成番茄数只统计 status=COMPLETED 的记录（提前结束的 STOPPED 只贡献分钟数）。</p>
 */
public record FocusSummaryDto(
        LocalDate endDate,
        int days,
        int todayMinutes,
        int todayCompleted,
        int rangeMinutes,
        int rangeCompleted,
        List<DailyStat> daily
) {

    /** 单日专注统计。 */
    public record DailyStat(LocalDate date, int minutes, int completedCount) {
    }
}
