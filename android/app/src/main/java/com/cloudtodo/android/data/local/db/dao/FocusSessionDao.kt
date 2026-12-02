package com.cloudtodo.android.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.cloudtodo.android.data.local.db.entity.FocusSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FocusSessionDao {

    @Query("SELECT * FROM focus_sessions")
    fun observeAll(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions WHERE id = :id")
    suspend fun getById(id: String): FocusSessionEntity?

    @Query("SELECT * FROM focus_sessions WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<FocusSessionEntity>

    @Query("SELECT * FROM focus_sessions WHERE dirty = 1")
    suspend fun dirtySessions(): List<FocusSessionEntity>

    @Upsert
    suspend fun upsert(session: FocusSessionEntity)

    @Upsert
    suspend fun upsertAll(sessions: List<FocusSessionEntity>)

    @Query("UPDATE focus_sessions SET dirty = 0 WHERE id = :id AND updatedAt IS :updatedAt")
    suspend fun markCleanIfUpdatedAt(id: String, updatedAt: String?)

    @Query("DELETE FROM focus_sessions")
    suspend fun deleteAll()
}
