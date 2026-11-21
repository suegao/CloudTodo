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

    /* 字段说明：name=原始文件名；contentType=MIME 类型；size=文件大小（字节）；
       storageType=存储类型（LOCAL/MINIO）；downloadUrl=MinIO 预签名地址（LOCAL 模式为 null）；
       deleted=软删除标记 */
}
