package com.cloudtodo.android.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import kotlinx.coroutines.flow.Flow

/** 任务 DAO：视图过滤在 Repository 内存中完成，这里只提供全量流与同步所需查询 */
@Dao
interface TaskDao {

    /** 全量任务（含已删除，供回收站/各视图过滤） */
    @Query("SELECT * FROM tasks")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    fun observeById(id: String): Flow<TaskEntity?>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<TaskEntity>

    /** 本地待推送任务 */
    @Query("SELECT * FROM tasks WHERE dirty = 1")
    suspend fun dirtyTasks(): List<TaskEntity>

    /** 所有已知任务，用于远程清空 reminderAt 后也能取消旧闹钟。 */
    @Query("SELECT * FROM tasks")
    suspend fun reminderTasks(): List<TaskEntity>

    /** 所有有效提醒（时区/ISO 格式差异在 ReminderScheduler 中按毫秒精确过滤） */
    @Query("SELECT * FROM tasks WHERE deleted = 0 AND purged = 0 AND completed = 0 AND reminderAt IS NOT NULL")
    suspend fun futureReminders(): List<TaskEntity>

    @Upsert
    suspend fun upsert(task: TaskEntity)

    @Upsert
    suspend fun upsertAll(tasks: List<TaskEntity>)

    /** 推送成功后按推送时版本条件清脏，避免清掉请求期间的新编辑。 */
    @Query("UPDATE tasks SET dirty = 0 WHERE id = :id AND updatedAt IS :updatedAt")
    suspend fun markCleanIfUpdatedAt(id: String, updatedAt: String?)

    /** 彻底清除：本地物理删除单条（服务端保留软删记录） */
    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    /** 登出清库 */
    @Query("DELETE FROM tasks")
    suspend fun deleteAll()
}
