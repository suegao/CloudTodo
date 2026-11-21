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
        @Index(columnList = "task_id, deleted"),
        @Index(columnList = "user_id, updated_at")
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class Attachment extends BaseEntity {

    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "task_id", nullable = false)
    private TodoTask task;

    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 原始文件名 */
    @Column(nullable = false)
    private String originalName;

    private String contentType;

    private long size;

    /** 存储类型: LOCAL / MINIO */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private StorageType storageType;

    /** 存储键（本地为相对路径，MinIO 为对象名） */
    @Column(nullable = false)
    private String storageKey;
}
