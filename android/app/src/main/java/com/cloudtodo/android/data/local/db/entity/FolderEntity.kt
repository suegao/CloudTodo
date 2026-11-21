package com.cloudtodo.android.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 清单分组（Room 缓存，与后端 Folder / 同步协议对齐） */
@Entity(
    tableName = "folders",
    indices = [Index("dirty")],
)
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String = "",
    val sortOrder: Int? = null,
    val deleted: Boolean = false,
    val dirty: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)
