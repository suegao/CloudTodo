package com.cloudtodo.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.LocalDate;

/** 习惯每日打卡 DTO。 */
public record HabitCheckinDto(
        String id,
        String habitId,
        LocalDate checkinDate,
        boolean completed,
        Instant checkedAt,
        boolean deleted,
        Instant createdAt,
        Instant updatedAt
) {
    /** 幂等设置某一天的打卡状态；id 可由客户端按习惯+日期确定性生成。 */
    public record CheckinRequest(
            String id,
            @NotNull(message = "completed 不能为空") Boolean completed
    ) {
    }
}
