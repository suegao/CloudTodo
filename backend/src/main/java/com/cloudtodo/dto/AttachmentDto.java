package com.cloudtodo.dto;

import com.cloudtodo.storage.StorageType;

import java.time.Instant;

/**
 * 附件 DTO。downloadUrl 仅 MinIO 模式返回预签名地址；
 * 本地存储通过 /api/attachments/{id}/download 流式下载。
 */
public record AttachmentDto(String id, String taskId, String name, String contentType, long size,
                            StorageType storageType, Instant createdAt, String downloadUrl,
                            boolean deleted) {
}
