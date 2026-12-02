package com.cloudtodo.dto;

import com.cloudtodo.entity.Priority;
import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 任务 DTO。steps 内联返回，减少移动端同步往返。
 */
public record TaskDto(
        /** 任务 id（客户端可生成的 UUID） */
        @Schema(description = "任务 id，由客户端生成或同步时指定", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6") String id,
        /** 所属清单 id，null 表示未归类 */
        String listId,
        /** 所属清单名称（冗余返回，便于列表展示） */
        String listName,
        /** 任务标题 */
        @Schema(description = "任务标题", example = "准备项目周报") String title,
        /** 备注，可为空 */
        String notes,
        /** 截止日期，可空 */
        @Schema(description = "截止日期，可为空", example = "2026-12-02") LocalDate dueDate,
        /** 任务开始时间（HH:mm），null = 全天任务 */
        @JsonFormat(pattern = "HH:mm") LocalTime dueTime,
        /** 任务结束时间（HH:mm），null = 无时长 */
        @JsonFormat(pattern = "HH:mm") LocalTime dueEndTime,
        /** 提醒时间 */
        LocalDateTime reminderAt,
        /** 重要（星标），由 priority=HIGH 派生 */
        boolean important,
        /** 优先级 NONE/LOW/MEDIUM/HIGH */
        @Schema(description = "任务优先级", example = "HIGH") Priority priority,
        /** 加入“我的一天”的日期，null = 不在我的一天 */
        LocalDate myDayDate,
        /** 是否已完成 */
        @Schema(description = "是否已完成", example = "false") boolean completed,
        /** 完成时间；未完成为 null */
        Instant completedAt,
        /** 软删除标记 */
        @Schema(description = "是否软删除（进入回收站）", example = "false") boolean deleted,
        /** 彻底清除标记；记录保留但不再出现在回收站 */
        boolean purged,
        /** 重复规则类型（NONE/DAILY/WEEKLY/MONTHLY/YEARLY） */
        String repeatType,
        /** 重复间隔，如每 N 天/周/月/年 */
        int repeatInterval,
        /** 自定义重复星期，逗号分隔 ISO 星期 1=周一 ... 7=周日 */
        String repeatWeekdays,
        /** 每月指定日 1-31，可空 */
        Integer repeatDayOfMonth,
        /** 重复结束日期（含当天），可空 */
        LocalDate repeatUntil,
        /** 重复总出现次数（含当前这一次），可空 */
        Integer repeatCount,
        /** 当前第几次出现，从 1 开始 */
        int repeatOccurrence,
        /** 手动排序权重 */
        Double sortOrder,
        /** 任务关联的标签 id 列表（跨清单的用户级标签，一个任务可挂多个） */
        List<String> tagIds,
        /** 内联返回的步骤子清单（含已删除） */
        List<StepDto> steps,
        /** 附件数量（不含附件内容） */
        int attachmentCount,
        /** 创建时间 */
        Instant createdAt,
        /** 最后更新时间（同步水位线） */
        @Schema(description = "最后更新时间，作为同步水位线", example = "2026-12-02T08:00:00Z") Instant updatedAt
) {

    /**
     * 任务创建/更新请求。
     * id 为空时由服务端生成；非空且不存在则按该 id 创建（支持客户端离线生成 id 后同步）。
     * 日期字段除 repeatUntil 外为宽松字符串（"2026-11-19" / "2026-11-19T09:00"），null 表示清除。
     * 时间字段为宽松字符串（"HH:mm" / "HH:mm:ss"），null 表示清除。
     * steps 为 null 表示不修改步骤；非空时按全量替换语义处理。
     */
    public record TaskRequest(
            /** 任务 id；为空时服务端生成，非空且不存在则按该 id 创建（支持离线生成后同步） */
            @Schema(description = "任务 id；为空时由服务端生成，非空且不存在则按该 id 创建以支持离线同步", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6") String id,
            /** 所属清单 id，null 表示未归类 */
            String listId,
            /** 任务标题 */
            @NotBlank(message = "任务标题不能为空") @Size(max = 512, message = "任务标题最长 512 字符")
            @Schema(description = "任务标题，必填，最长 512 字符", example = "准备项目周报") String title,
            /** 备注，可空 */
            String notes,
            /** 截止日期（宽松字符串），null 表示清除 */
            @Schema(description = "截止日期宽松字符串，null 表示清除", example = "2026-12-02") String dueDate,
            /** 任务开始时间（宽松 HH:mm），null 表示清除 */
            String dueTime,
            /** 任务结束时间（宽松 HH:mm），null 表示清除 */
            String dueEndTime,
            /** 提醒时间（宽松日期时间），null 表示清除 */
            String reminderAt,
            /** 旧版重要字段；未提供 priority 且为 true 时映射为 HIGH */
            Boolean important,
            /** 优先级；提供时以它为准并同步 important */
            @Schema(description = "优先级；提供时以它为准并同步 important", example = "HIGH") Priority priority,
            /** 加入“我的一天”的日期（宽松字符串），null 表示移出我的一天 */
            String myDayDate,
            /** 是否已完成（PUT 全量覆盖语义） */
            boolean completed,
            /** 重复规则类型，宽松解析（见 RepeatType） */
            String repeatType,
            /** 重复间隔；null 或 <=0 按 1 处理 */
            Integer repeatInterval,
            /** 自定义重复星期（1=周一 ... 7=周日），null 回退旧周期规则 */
            String repeatWeekdays,
            /** 每月指定日 1-31，null 沿用截止日期所在日 */
            Integer repeatDayOfMonth,
            /** 重复结束日期（含当天） */
            LocalDate repeatUntil,
            /** 重复总出现次数（含当前这一次） */
            Integer repeatCount,
            /** 当前第几次出现，null 按 1 */
            Integer repeatOccurrence,
            /** 手动排序权重 */
            Double sortOrder,
            /** 任务关联的标签 id 列表；null 表示不修改，非空（含空数组）按全量替换处理 */
            List<String> tagIds,
            /** 步骤子清单；null 表示不修改，非空按全量替换处理 */
            List<StepDto.StepRequest> steps,
            /** 彻底清除标记；true 时任务同时视为已删除 */
            @Schema(description = "彻底清除标记；true 时任务同时视为已删除", example = "false") boolean purged
    ) {
    }
}
