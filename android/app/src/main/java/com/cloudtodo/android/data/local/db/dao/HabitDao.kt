package com.cloudtodo.android.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.cloudtodo.android.data.local.db.entity.HabitEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {

    @Query("SELECT * FROM habits")
    fun observeAll(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getById(id: String): HabitEntity?

    @Query("SELECT * FROM habits WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE dirty = 1")
    suspend fun dirtyHabits(): List<HabitEntity>

    @Upsert
    suspend fun upsert(habit: HabitEntity)

    @Upsert
    suspend fun upsertAll(habits: List<HabitEntity>)

    @Query("UPDATE habits SET dirty = 0 WHERE id = :id AND updatedAt IS :updatedAt")
    suspend fun markCleanIfUpdatedAt(id: String, updatedAt: String?)

    @Query("DELETE FROM habits")
    suspend fun deleteAll()
}
