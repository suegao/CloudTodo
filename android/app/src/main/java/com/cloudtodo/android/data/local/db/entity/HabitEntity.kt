package com.cloudtodo.android.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 每日习惯（Room 缓存 + dirty 离线队列）。 */
@Entity(
    tableName = "habits",
    indices = [Index("dirty"), Index("archived")],
)
data class HabitEntity(
    @PrimaryKey val id: String,
    val name: String = "",
    val icon: String? = null,
    val color: String? = null,
    val archived: Boolean = false,
    val deleted: Boolean = false,
    val dirty: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)
