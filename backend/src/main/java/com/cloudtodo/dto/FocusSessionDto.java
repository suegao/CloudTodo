package com.cloudtodo.dto;

import com.cloudtodo.entity.FocusStatus;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.LocalDate;

/** 已结束的专注记录 DTO。 */
public record FocusSessionDto(
        String id,
        String taskId,
        String taskTitle,
        LocalDate focusDate,
        Instant startedAt,
        Instant endedAt,
        int plannedDurationSeconds,
        int actualDurationSeconds,
        FocusStatus status,
        boolean deleted,
        Instant createdAt,
        Instant updatedAt
) {
    /** 保存专注记录；taskTitle 由服务端根据关联任务生成快照。 */
    public record FocusSessionRequest(
            String id,
            String taskId,
            @NotNull(message = "focusDate 不能为空") LocalDate focusDate,
            @NotNull(message = "startedAt 不能为空") Instant startedAt,
            @NotNull(message = "endedAt 不能为空") Instant endedAt,
            int plannedDurationSeconds,
            int actualDurationSeconds,
            @NotNull(message = "status 不能为空") FocusStatus status
    ) {
    }
}
