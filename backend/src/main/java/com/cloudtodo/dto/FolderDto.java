package com.cloudtodo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** 清单分组（文件夹） DTO */
public record FolderDto(String id, String name, Double sortOrder, boolean deleted,
                        Instant createdAt, Instant updatedAt) {

    /** 新建/更新分组请求 */
    public record FolderRequest(
            /** 分组名称 */
            @NotBlank(message = "分组名称不能为空") @Size(max = 128, message = "分组名称最长 128 字符") String name,
            /** 分组排序权重 */
            Double sortOrder
    ) {
    }
}
