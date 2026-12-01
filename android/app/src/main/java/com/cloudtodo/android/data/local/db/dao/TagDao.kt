package com.cloudtodo.android.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.cloudtodo.android.data.local.db.entity.TagEntity
import kotlinx.coroutines.flow.Flow

/** 标签 DAO */
@Dao
interface TagDao {

    @Query("SELECT * FROM tags")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags WHERE id = :id")
    suspend fun getById(id: String): TagEntity?

    @Query("SELECT * FROM tags WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<TagEntity>

    @Query("SELECT * FROM tags WHERE dirty = 1")
    suspend fun dirtyTags(): List<TagEntity>

    @Upsert
    suspend fun upsert(tag: TagEntity)

    @Upsert
    suspend fun upsertAll(tags: List<TagEntity>)

    @Query("UPDATE tags SET dirty = 0 WHERE id = :id AND updatedAt IS :updatedAt")
    suspend fun markCleanIfUpdatedAt(id: String, updatedAt: String?)

    @Query("DELETE FROM tags")
    suspend fun deleteAll()
}
