package com.cloudtodo.android.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 附件（Room 缓存，与后端 Attachment 对齐）。
 * 附件不参与 push 协议：上传走 REST 即传，删除走 REST 后本地移除；
 * pull 仅做展示层合并（MinIO 模式带临时 downloadUrl）。
 */
@Entity(
    tableName = "attachments",
    indices = [Index("taskId")],
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val name: String = "",
    val size: Long = 0,
    /** MinIO 模式下的预签名下载地址（7 天有效），LOCAL 模式为空走后端代理 */
    val downloadUrl: String? = null,
    val deleted: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)
