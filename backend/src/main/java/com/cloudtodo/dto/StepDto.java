package com.cloudtodo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** 任务步骤 DTO */
public record StepDto(String id, String taskId, String title, boolean completed, Double sortOrder,
                      Instant createdAt, Instant updatedAt) {

    public record StepRequest(
            String id,
            @NotBlank(message = "步骤标题不能为空") @Size(max = 256, message = "步骤标题最长 256 字符") String title,
            boolean completed,
            Double sortOrder
    ) {
    }
}
