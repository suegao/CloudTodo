package com.cloudtodo.android.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 任务步骤（Room 缓存，与后端 TaskStep / 同步协议对齐） */
@Entity(
    tableName = "steps",
    indices = [Index("taskId"), Index("dirty")],
)
data class StepEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val title: String = "",
    val completed: Boolean = false,
    val sortOrder: Int? = null,
    val deleted: Boolean = false,
    val dirty: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)
