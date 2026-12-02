package com.cloudtodo.entity;

import com.cloudtodo.storage.StorageType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * 任务附件（文件上传记录）。实际文件存放在 本地磁盘 或 MinIO 对象存储。
 */
@Entity
@Table(name = "attachments", indexes = {
        @Index(name = "idx_Attachment_idx01", columnList = "task_id, del"),
        @Index(name = "idx_Attachment_idx02", columnList = "user_id, update_time")
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class Attachment extends BaseEntity {

    /** 所属任务 */
    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "task_id", nullable = false)
    private TodoTask task;

    /** 所属用户（数据按用户隔离的归属方） */
    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 原始文件名 */
    @Column(name = "original_name", nullable = false)
    private String originalName;

    /** MIME 类型（如 image/png），未知时为 application/octet-stream */
    @Column(name = "content_type")
    private String contentType;

    /** 文件大小（字节） */
    @Column(name = "size", nullable = false)
    private Long size;

    /** 存储类型: LOCAL / MINIO */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, name = "storage_type")
    private StorageType storageType;

    /** 存储键（本地为相对路径，MinIO 为对象名） */
    @Column(name = "storage_key", nullable = false)
    private String storageKey;
}
