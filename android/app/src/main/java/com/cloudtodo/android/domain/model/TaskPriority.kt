package com.cloudtodo.android.domain.model

import com.cloudtodo.android.data.local.db.entity.TaskEntity

/** 服务端优先级契约；important 仅作为 HIGH 的旧协议兼容字段。 */
enum class TaskPriority(val label: String) {
    NONE("无"),
    LOW("低"),
    MEDIUM("中"),
    HIGH("高"),
    ;

    companion object {
        fun from(value: String?, important: Boolean = false): TaskPriority {
            val explicit = entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
            return when {
                explicit != null && (explicit != NONE || !important) -> explicit
                important -> HIGH
                else -> explicit ?: NONE
            }
        }
    }
}

/** 旧数据只有 important=true 时按 HIGH 展示；显式低/中优先级不被 important 覆盖。 */
val TaskEntity.effectivePriority: TaskPriority
    get() = TaskPriority.from(priority, important)

val TaskEntity.isHighPriority: Boolean
    get() = effectivePriority == TaskPriority.HIGH
