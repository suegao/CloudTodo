package com.cloudtodo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** 任务清单 DTO */
public record ListDto(String id, String name, Instant createdAt, Instant updatedAt, boolean deleted) {

    /** 新建/重命名请求 */
    public record ListRequest(
            @NotBlank(message = "清单名称不能为空") @Size(max = 128, message = "清单名称最长 128 字符") String name
    ) {
    }
}
