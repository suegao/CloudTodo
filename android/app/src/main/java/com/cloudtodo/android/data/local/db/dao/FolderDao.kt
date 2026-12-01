package com.cloudtodo.android.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.cloudtodo.android.data.local.db.entity.FolderEntity
import kotlinx.coroutines.flow.Flow

/** 分组 DAO */
@Dao
interface FolderDao {

    @Query("SELECT * FROM folders")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun getById(id: String): FolderEntity?

    @Query("SELECT * FROM folders WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE dirty = 1")
    suspend fun dirtyFolders(): List<FolderEntity>

    @Upsert
    suspend fun upsert(folder: FolderEntity)

    @Upsert
    suspend fun upsertAll(folders: List<FolderEntity>)

    @Query("UPDATE folders SET dirty = 0 WHERE id = :id AND updatedAt IS :updatedAt")
    suspend fun markCleanIfUpdatedAt(id: String, updatedAt: String?)

    @Query("DELETE FROM folders")
    suspend fun deleteAll()
}
