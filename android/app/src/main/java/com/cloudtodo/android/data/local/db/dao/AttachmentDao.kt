package com.cloudtodo.android.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.cloudtodo.android.data.local.db.entity.AttachmentEntity
import kotlinx.coroutines.flow.Flow

/** 附件 DAO（附件不参与 push 协议，仅展示与 pull 合并） */
@Dao
interface AttachmentDao {

    /** 某任务的未删除附件 */
    @Query("SELECT * FROM attachments WHERE taskId = :taskId AND deleted = 0")
    fun observeByTask(taskId: String): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE id = :id")
    suspend fun getById(id: String): AttachmentEntity?

    @Upsert
    suspend fun upsert(attachment: AttachmentEntity)

    @Upsert
    suspend fun upsertAll(attachments: List<AttachmentEntity>)

    @Query("DELETE FROM attachments WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM attachments")
    suspend fun deleteAll()
}
