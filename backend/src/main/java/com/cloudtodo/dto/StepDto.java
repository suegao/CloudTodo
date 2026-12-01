package com.cloudtodo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** 任务步骤 DTO */
public record StepDto(String id, String taskId, String title, boolean completed, boolean deleted,
                      Double sortOrder, Instant createdAt, Instant updatedAt) {

    /** 步骤新建/更新请求（PUT 全量覆盖语义） */
    public record StepRequest(
            /** 步骤 id；新建时为空由服务端生成 */
            String id,
            /** 步骤标题 */
            @NotBlank(message = "步骤标题不能为空") @Size(max = 256, message = "步骤标题最长 256 字符") String title,
            /** 是否已勾选完成 */
            boolean completed,
            /** 手动排序权重 */
            Double sortOrder
    ) {
    }
}
