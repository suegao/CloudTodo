package com.cloudtodo.android.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.cloudtodo.android.data.local.db.entity.HabitCheckinEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitCheckinDao {

    @Query("SELECT * FROM habit_checkins")
    fun observeAll(): Flow<List<HabitCheckinEntity>>

    @Query("SELECT * FROM habit_checkins WHERE id = :id")
    suspend fun getById(id: String): HabitCheckinEntity?

    @Query("SELECT * FROM habit_checkins WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<HabitCheckinEntity>

    @Query("SELECT * FROM habit_checkins WHERE habitId = :habitId AND checkinDate = :date LIMIT 1")
    suspend fun getByHabitAndDate(habitId: String, date: String): HabitCheckinEntity?

    @Query("SELECT * FROM habit_checkins WHERE dirty = 1")
    suspend fun dirtyCheckins(): List<HabitCheckinEntity>

    @Upsert
    suspend fun upsert(checkin: HabitCheckinEntity)

    @Upsert
    suspend fun upsertAll(checkins: List<HabitCheckinEntity>)

    @Query("UPDATE habit_checkins SET dirty = 0 WHERE id = :id AND updatedAt IS :updatedAt")
    suspend fun markCleanIfUpdatedAt(id: String, updatedAt: String?)

    @Query("DELETE FROM habit_checkins")
    suspend fun deleteAll()
}
