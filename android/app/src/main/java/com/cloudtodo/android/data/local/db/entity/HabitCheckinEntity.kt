package com.cloudtodo.android.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.UniqueConstraint

/** 习惯每日打卡；同一习惯同一天只有一条记录。 */
@Entity(
    tableName = "habit_checkins",
    indices = [Index("habitId"), Index("checkinDate"), Index("dirty")],
    uniqueConstraints = [UniqueConstraint("habitId", "checkinDate")],
)
data class HabitCheckinEntity(
    @PrimaryKey val id: String,
    val habitId: String,
    val checkinDate: String,
    val completed: Boolean = false,
    val checkedAt: String? = null,
    val deleted: Boolean = false,
    val dirty: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)
