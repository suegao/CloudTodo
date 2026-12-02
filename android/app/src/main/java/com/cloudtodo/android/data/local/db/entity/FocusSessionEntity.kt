package com.cloudtodo.android.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 已结束的专注记录；活动计时器只保存在当前设备。 */
@Entity(
    tableName = "focus_sessions",
    indices = [Index("focusDate"), Index("taskId"), Index("dirty")],
)
data class FocusSessionEntity(
    @PrimaryKey val id: String,
    val taskId: String? = null,
    val taskTitle: String = "自由专注",
    val focusDate: String,
    val startedAt: String,
    val endedAt: String,
    val plannedDurationSeconds: Int,
    val actualDurationSeconds: Int,
    val status: String,
    val deleted: Boolean = false,
    val dirty: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)
