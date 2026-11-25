package com.cloudtodo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 任务 DTO。steps 内联返回，减少移动端同步往返。
 */
public record TaskDto(
        /** 任务 id（客户端可生成的 UUID） */
        String id,
        /** 所属清单 id，null 表示未归类 */
        String listId,
        /** 所属清单名称（冗余返回，便于列表展示） */
        String listName,
        /** 任务标题 */
        String title,
        /** 备注，可为空 */
        String notes,
        /** 截止日期，可空 */
        LocalDate dueDate,
        /** 任务开始时间（HH:mm），null = 全天任务 */
        @JsonFormat(pattern = "HH:mm") LocalTime dueTime,
        /** 任务结束时间（HH:mm），null = 无时长 */
        @JsonFormat(pattern = "HH:mm") LocalTime dueEndTime,
        /** 提醒时间 */
        LocalDateTime reminderAt,
        /** 重要（星标） */
        boolean important,
        /** 加入“我的一天”的日期，null = 不在我的一天 */
        LocalDate myDayDate,
        /** 是否已完成 */
        boolean completed,
        /** 完成时间；未完成为 null */
        Instant completedAt,
        /** 软删除标记 */
        boolean deleted,
        /** 重复规则类型（NONE/DAILY/WEEKLY/MONTHLY/YEARLY） */
        String repeatType,
        /** 重复间隔，如每 N 天/周/月/年 */
        int repeatInterval,
/** 手动排序权重 */
        Double sortOrder,
        /** 任务关联的标签 id 列表（跨清单的用户级标签，一个任务可挂多个） */
        java.util.List<String> tagIds,
        /** 内联返回的步骤子清单（含已删除） */
        java.util.List<StepDto> steps,
        /** 附件数量（不含附件内容） */
        int attachmentCount,
        /** 创建时间 */
        Instant createdAt,
        /** 最后更新时间（同步水位线） */
        Instant updatedAt
) {

    /**
     * 任务创建/更新请求。
     * id 为空时由服务端生成；非空且不存在则按该 id 创建（支持客户端离线生成 id 后同步）。
     * 日期字段为宽松字符串（"2026-11-19" / "2026-11-19T09:00"），null 表示清除。
     * 时间字段为宽松字符串（"HH:mm" / "HH:mm:ss"），null 表示清除（dueEndTime 需晚于 dueTime 才有意义，服务端不强制校验）。
     * steps 为 null 表示不修改步骤；非空时按全量替换语义处理。
     */
    public record TaskRequest(
            /** 任务 id；为空时服务端生成，非空且不存在则按该 id 创建（支持离线生成后同步） */
            String id,
            /** 所属清单 id，null 表示未归类 */
            String listId,
            /** 任务标题 */
            @NotBlank(message = "任务标题不能为空") @Size(max = 512, message = "任务标题最长 512 字符") String title,
            /** 备注，可空 */
            String notes,
            /** 截止日期（宽松字符串），null 表示清除 */
            String dueDate,
            /** 任务开始时间（宽松 HH:mm），null 表示清除 */
            String dueTime,
            /** 任务结束时间（宽松 HH:mm），null 表示清除 */
            String dueEndTime,
            /** 提醒时间（宽松日期时间），null 表示清除 */
            String reminderAt,
            /** 重要（星标） */
            boolean important,
            /** 加入“我的一天”的日期（宽松字符串），null 表示移出我的一天 */
            String myDayDate,
            /** 是否已完成（PUT 全量覆盖语义） */
            boolean completed,
            /** 重复规则类型，宽松解析（见 RepeatType） */
            String repeatType,
            /** 重复间隔；null 或 <=0 按 1 处理 */
            Integer repeatInterval,
            /** 手动排序权重 */
            Double sortOrder,
            /** 任务关联的标签 id 列表；null 表示不修改，非空（含空数组）按全量替换处理 */
            java.util.List<String> tagIds,
            /** 步骤子清单；null 表示不修改，非空按全量替换处理 */
            java.util.List<StepDto.StepRequest> steps
    ) {
    }
}
