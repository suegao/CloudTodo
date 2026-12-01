package com.cloudtodo.android.domain.model

import com.cloudtodo.android.data.local.db.entity.TaskEntity

/** 新建/编辑任务的完整草稿，先落 Room，再由同步队列推送。 */
data class TaskDraft(
    val id: String = "",
    val title: String,
    val listId: String? = null,
    val notes: String? = null,
    val dueDate: String? = null,
    val dueTime: String? = null,
    val dueEndTime: String? = null,
    val reminderAt: String? = null,
    val priority: TaskPriority = TaskPriority.NONE,
    val myDayDate: String? = null,
    val repeatType: String = "NONE",
    val repeatInterval: Int = 1,
    val repeatWeekdays: String? = null,
    val repeatDayOfMonth: Int? = null,
    val repeatUntil: String? = null,
    val repeatCount: Int? = null,
    val repeatOccurrence: Int? = null,
    val tagIds: List<String> = emptyList(),
) {
    companion object {
        fun from(task: TaskEntity) = TaskDraft(
            id = task.id,
            title = task.title,
            listId = task.listId,
            notes = task.notes,
            dueDate = task.dueDate,
            dueTime = task.dueTime,
            dueEndTime = task.dueEndTime,
            reminderAt = task.reminderAt,
            priority = task.effectivePriority,
            myDayDate = task.myDayDate,
            repeatType = task.repeatType,
            repeatInterval = task.repeatInterval,
            repeatWeekdays = task.repeatWeekdays,
            repeatDayOfMonth = task.repeatDayOfMonth,
            repeatUntil = task.repeatUntil,
            repeatCount = task.repeatCount,
            repeatOccurrence = task.repeatOccurrence,
            tagIds = task.tagIds,
        )
    }
}
