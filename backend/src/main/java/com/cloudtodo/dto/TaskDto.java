package com.cloudtodo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 任务 DTO。steps 内联返回，减少移动端同步往返。
 */
public record TaskDto(
        String id,
        String listId,
        String listName,
        String title,
        String notes,
        LocalDate dueDate,
        LocalDateTime reminderAt,
        boolean important,
        LocalDate myDayDate,
        boolean completed,
        Instant completedAt,
        boolean deleted,
        String repeatType,
        int repeatInterval,
        Double sortOrder,
        java.util.List<StepDto> steps,
        int attachmentCount,
        Instant createdAt,
        Instant updatedAt
) {

    /**
     * 任务创建/更新请求。
     * id 为空时由服务端生成；非空且不存在则按该 id 创建（支持客户端离线生成 id 后同步）。
     * 日期字段为宽松字符串（"2026-11-19" / "2026-11-19T09:00"），null 表示清除。
     * steps 为 null 表示不修改步骤；非空时按全量替换语义处理。
     */
    public record TaskRequest(
            String id,
            String listId,
            @NotBlank(message = "任务标题不能为空") @Size(max = 512, message = "任务标题最长 512 字符") String title,
            String notes,
            String dueDate,
            String reminderAt,
            boolean important,
            String myDayDate,
            boolean completed,
            String repeatType,
            Integer repeatInterval,
            Double sortOrder,
            java.util.List<StepDto.StepRequest> steps
    ) {
    }
}
