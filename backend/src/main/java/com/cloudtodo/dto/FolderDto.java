package com.cloudtodo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** 清单分组（文件夹） DTO */
public record FolderDto(String id, String name, Double sortOrder, boolean deleted,
                        Instant createdAt, Instant updatedAt) {

    public record FolderRequest(
            @NotBlank(message = "分组名称不能为空") @Size(max = 128, message = "分组名称最长 128 字符") String name,
            Double sortOrder
    ) {
    }
}
