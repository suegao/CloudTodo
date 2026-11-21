package com.cloudtodo.android.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 清单（Room 缓存，与后端 List / 同步协议对齐） */
@Entity(
    tableName = "lists",
    indices = [Index("folderId"), Index("dirty")],
)
data class ListEntity(
    @PrimaryKey val id: String,
    val name: String = "",
    val folderId: String? = null,
    /** 主题色（#RRGGBB） */
    val color: String? = null,
    /** 清单图标（emoji） */
    val icon: String? = null,
    val deleted: Boolean = false,
    val dirty: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)
