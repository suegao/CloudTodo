package com.cloudtodo.android.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.cloudtodo.android.data.local.db.entity.StepEntity
import kotlinx.coroutines.flow.Flow

/** 步骤 DAO */
@Dao
interface StepDao {

    /** 某任务的未删除步骤（按 sortOrder 排序） */
    @Query("SELECT * FROM steps WHERE taskId = :taskId AND deleted = 0 ORDER BY sortOrder IS NULL, sortOrder")
    fun observeByTask(taskId: String): Flow<List<StepEntity>>

    @Query("SELECT * FROM steps WHERE id = :id")
    suspend fun getById(id: String): StepEntity?

    @Query("SELECT * FROM steps WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<StepEntity>

    @Query("SELECT * FROM steps WHERE dirty = 1")
    suspend fun dirtySteps(): List<StepEntity>

    @Upsert
    suspend fun upsert(step: StepEntity)

    @Upsert
    suspend fun upsertAll(steps: List<StepEntity>)

    @Query("UPDATE steps SET dirty = 0 WHERE id = :id AND updatedAt IS :updatedAt")
    suspend fun markCleanIfUpdatedAt(id: String, updatedAt: String?)

    @Query("DELETE FROM steps")
    suspend fun deleteAll()
}
