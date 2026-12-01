package com.cloudtodo.android.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.cloudtodo.android.data.local.db.entity.ListEntity
import kotlinx.coroutines.flow.Flow

/** 清单 DAO */
@Dao
interface ListDao {

    @Query("SELECT * FROM lists")
    fun observeAll(): Flow<List<ListEntity>>

    @Query("SELECT * FROM lists WHERE id = :id")
    suspend fun getById(id: String): ListEntity?

    @Query("SELECT * FROM lists WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<ListEntity>

    @Query("SELECT * FROM lists WHERE dirty = 1")
    suspend fun dirtyLists(): List<ListEntity>

    @Upsert
    suspend fun upsert(list: ListEntity)

    @Upsert
    suspend fun upsertAll(lists: List<ListEntity>)

    @Query("UPDATE lists SET dirty = 0 WHERE id = :id AND updatedAt IS :updatedAt")
    suspend fun markCleanIfUpdatedAt(id: String, updatedAt: String?)

    @Query("DELETE FROM lists")
    suspend fun deleteAll()
}
