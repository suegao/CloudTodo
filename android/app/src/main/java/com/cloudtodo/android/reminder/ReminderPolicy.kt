package com.cloudtodo.android.reminder

import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.util.DateUtils

/** 重排计划：所有已知任务先取消，再仅安排有效未来提醒。 */
object ReminderPolicy {
    data class Plan(val cancelTaskIds: Set<String>, val scheduleTasks: List<TaskEntity>)

    fun plan(allTasks: List<TaskEntity>, enabled: Boolean, nowMillis: Long = System.currentTimeMillis()): Plan {
        val cancelIds = allTasks.mapTo(mutableSetOf()) { it.id }
        if (!enabled) return Plan(cancelIds, emptyList())
        val schedule = allTasks.filter { task ->
            !task.deleted && !task.purged && !task.completed &&
                (DateUtils.parseReminderMillis(task.reminderAt) ?: 0L) > nowMillis
        }
        return Plan(cancelIds, schedule)
    }
}
