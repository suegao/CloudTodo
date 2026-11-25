package com.cloudtodo.android.domain.model

/** 智能视图类型（对应微软 To Do 的智能列表） */
enum class TaskFilter(val label: String, val icon: String) {
    MY_DAY("我的一天", "☀"),
    IMPORTANT("重要", "★"),
    PLANNED("已计划", "📅"),
    /** 日历（月/周双视图，对齐 Web 端） */
    CALENDAR("日历", "🗓"),
    ALL("所有任务", "📋"),
    COMPLETED("已完成", "✅"),
    TRASH("回收站", "🗑"),
    SEARCH("搜索", "🔍"),
    LIST("清单", "📂"),
    TAG("标签", "#"),
}

/** 当前视图：智能列表、搜索、指定清单或指定标签 */
data class FilterSpec(
    val filter: TaskFilter = TaskFilter.MY_DAY,
    val listId: String? = null,
    val tagId: String? = null,
    val keyword: String = "",
    val includeCompleted: Boolean = false,
) {
    val key: String get() = when (filter) {
        TaskFilter.LIST -> "list:${listId ?: ""}"
        TaskFilter.TAG -> "tag:${tagId ?: ""}"
        TaskFilter.SEARCH -> "search:$keyword:$includeCompleted"
        else -> filter.name
    }
}
