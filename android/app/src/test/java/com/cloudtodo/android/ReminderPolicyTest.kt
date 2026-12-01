package com.cloudtodo.android

import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.reminder.ReminderPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPolicyTest {

    @Test
    fun reschedule_cancelsEveryKnownTaskIncludingClearedReminder() {
        val tasks = listOf(
            TaskEntity(id = "future", title = "未来", reminderAt = "2099-01-01T09:00"),
            TaskEntity(id = "cleared", title = "远程已清空", reminderAt = null),
            TaskEntity(id = "past", title = "过期", reminderAt = "2000-01-01T09:00"),
            TaskEntity(id = "done", title = "完成", reminderAt = "2099-01-01T09:00", completed = true),
            TaskEntity(id = "deleted", title = "删除", reminderAt = "2099-01-01T09:00", deleted = true),
            TaskEntity(id = "purged", title = "清除", reminderAt = "2099-01-01T09:00", purged = true),
        )
        val now = com.cloudtodo.android.util.DateUtils.parseReminderMillis("2026-01-01T00:00")!!
        val plan = ReminderPolicy.plan(tasks, enabled = true, nowMillis = now)
        assertEquals(tasks.map { it.id }.toSet(), plan.cancelTaskIds)
        assertEquals(listOf("future"), plan.scheduleTasks.map { it.id })
    }

    @Test
    fun notificationsDisabled_cancelsAllAndSchedulesNone() {
        val tasks = listOf(TaskEntity(id = "future", title = "未来", reminderAt = "2099-01-01T09:00"))
        val plan = ReminderPolicy.plan(tasks, enabled = false, nowMillis = 0L)
        assertEquals(setOf("future"), plan.cancelTaskIds)
        assertTrue(plan.scheduleTasks.isEmpty())
    }
}
