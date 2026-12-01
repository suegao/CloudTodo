package com.cloudtodo.android.domain.model

import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.util.DateUtils

data class TaskGroup(val label: String, val tasks: List<TaskEntity>)

/** 列表分组纯函数：已计划五段、已完成按日期、其余未完成/已完成。 */
object TaskGrouper {
    fun group(tasks: List<TaskEntity>, filter: TaskFilter, today: String = DateUtils.today()): List<TaskGroup> {
        if (tasks.isEmpty()) return emptyList()
        return when (filter) {
            TaskFilter.PLANNED -> planned(tasks, today)
            TaskFilter.COMPLETED -> completed(tasks, today)
            else -> listOfNotNull(
                TaskGroup("未完成", tasks.filter { !it.completed }).takeIf { it.tasks.isNotEmpty() },
                TaskGroup("已完成", tasks.filter { it.completed }).takeIf { it.tasks.isNotEmpty() },
            )
        }
    }

    private fun planned(tasks: List<TaskEntity>, today: String): List<TaskGroup> {
        val tomorrow = DateUtils.plusDays(today, 1)
        val weekEnd = runCatching { java.time.LocalDate.parse(today) }
            .getOrNull()?.let { it.plusDays((7 - it.dayOfWeek.value).toLong()).toString() }
            ?: DateUtils.plusDays(today, 7)
        val definitions = listOf(
            "已逾期" to { t: TaskEntity -> !t.dueDate.isNullOrBlank() && t.dueDate!! < today },
            "今天" to { t: TaskEntity -> t.dueDate == today },
            "明天" to { t: TaskEntity -> t.dueDate == tomorrow },
            "本周" to { t: TaskEntity -> !t.dueDate.isNullOrBlank() && t.dueDate!! > tomorrow && t.dueDate!! <= weekEnd },
            "以后" to { t: TaskEntity -> !t.dueDate.isNullOrBlank() && t.dueDate!! > weekEnd },
        )
        return definitions.mapNotNull { (label, predicate) ->
            TaskGroup(label, tasks.filter(predicate)).takeIf { it.tasks.isNotEmpty() }
        }
    }

    private fun completed(tasks: List<TaskEntity>, today: String): List<TaskGroup> =
        tasks.filter { it.completed }
            .groupBy { (it.updatedAt ?: it.createdAt)?.take(10) ?: today }
            .toSortedMap(compareByDescending<String> { it })
            .map { (date, items) ->
                val label = when (date) {
                    today -> "今天完成"
                    else -> runCatching {
                        val d = java.time.LocalDate.parse(date)
                        "${d.monthValue}月${d.dayOfMonth}日完成"
                    }.getOrDefault("$date 完成")
                }
                TaskGroup(label, items)
            }
}
