package com.cloudtodo.android.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 标签（Room 缓存，与后端 Tag / 同步协议对齐）。
 *
 * 标签是跨清单的用户级对象；任务侧的引用见 [TaskEntity.tagIds]。
 */
@Entity(
    tableName = "tags",
    indices = [Index("dirty")],
)
data class TagEntity(
    @PrimaryKey val id: String,
    val name: String = "",
    val deleted: Boolean = false,
    /** 本地未推送的修改标记 */
    val dirty: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)
