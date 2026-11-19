package com.cloudtodo.android.domain.model

/** 智能视图类型（对应微软 To Do 的智能列表） */
enum class TaskFilter(val label: String, val icon: String) {
    MY_DAY("我的一天", "☀"),
    IMPORTANT("重要", "★"),
    PLANNED("已计划", "📅"),
    ALL("所有任务", "📋"),
    COMPLETED("已完成", "✅"),
    LIST("清单", "📂"),
}

/** 当前视图：智能列表或指定清单 */
data class FilterSpec(
    val filter: TaskFilter = TaskFilter.MY_DAY,
    val listId: String? = null,
) {
    val key: String get() = if (filter == TaskFilter.LIST) "list:${listId ?: ""}" else filter.name
}
