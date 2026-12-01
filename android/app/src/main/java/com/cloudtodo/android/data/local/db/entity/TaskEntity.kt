package com.cloudtodo.android.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 任务（Room 缓存，字段与后端 Todo 实体/同步协议对齐）。
 * dirty=1 表示本地有未推送的修改；LWW 以 updatedAt 字典序比较。
 * 时间约定：dueDate/myDayDate = "yyyy-MM-dd"；dueTime/dueEndTime = "HH:mm"；
 * reminderAt/createdAt/updatedAt = ISO "yyyy-MM-ddTHH:mm[:ss][Z]"。
 */
@Entity(
    tableName = "tasks",
    indices = [Index("listId"), Index("dueDate"), Index("dirty"), Index("reminderAt")],
)
data class TaskEntity(
    @PrimaryKey val id: String,
    val listId: String? = null,
    val title: String = "",
    val notes: String? = null,
    val dueDate: String? = null,
    /** 任务开始时间（HH:mm），空 = 全天任务 */
    val dueTime: String? = null,
    /** 任务结束时间（HH:mm），需晚于开始时间 */
    val dueEndTime: String? = null,
    val reminderAt: String? = null,
    /** 旧协议兼容字段；HIGH 优先级同步为 true */
    val important: Boolean = false,
    /** NONE | LOW | MEDIUM | HIGH */
    val priority: String = "NONE",
    val myDayDate: String? = null,
    val completed: Boolean = false,
    /** NONE | DAILY | WEEKLY | MONTHLY | YEARLY */
    val repeatType: String = "NONE",
    val repeatInterval: Int = 1,
    /** 自定义周重复，周一=1 … 周日=7，逗号分隔 */
    val repeatWeekdays: String? = null,
    val repeatDayOfMonth: Int? = null,
    val repeatUntil: String? = null,
    val repeatCount: Int? = null,
    val repeatOccurrence: Int? = null,
    val sortOrder: Double? = null,
    /** 任务关联的标签 id 列表（跨清单的用户级标签，一个任务可挂多个） */
    val tagIds: List<String> = emptyList(),
    /** 软删除标记（经同步传播） */
    val deleted: Boolean = false,
    /** 已彻底清除（服务端 purged，不可恢复） */
    val purged: Boolean = false,
    /** 本地有未推送修改 */
    val dirty: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)
