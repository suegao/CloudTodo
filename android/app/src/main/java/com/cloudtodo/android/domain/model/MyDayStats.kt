package com.cloudtodo.android.domain.model

import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.domain.model.effectivePriority
import com.cloudtodo.android.domain.model.isHighPriority

/**
 * 「我的一天」面板的今日数据切分与统计。
 *
 * 纯函数、不依赖 Android 运行时，可 JVM 单元测试（与 AdaptiveLayoutPolicy 同风格）。
 * 排序对齐服务端智能排序：未完成在前，组内重要优先、按截止日期（无截止排最后）、
 * 再按手动权重、创建时间；已完成按更新时间倒序（最近完成的在前）。
 */
data class MyDayStats(
    /** 今日未完成任务（已排序） */
    val pending: List<TaskEntity>,
    /** 今日已完成任务（按更新时间倒序） */
    val completed: List<TaskEntity>,
    /** 未完成中截止日期已过的数量 */
    val overdueCount: Int,
) {
    val total: Int get() = pending.size + completed.size
    val completedCount: Int get() = completed.size
    val pendingCount: Int get() = pending.size

    companion object {
        /** 空统计（无今日任务） */
        val Empty = MyDayStats(pending = emptyList(), completed = emptyList(), overdueCount = 0)

        /**
         * @param tasks 今日任务全集（含已完成，由仓库层按「我的一天」语义过滤）
         * @param today 今天日期 "yyyy-MM-dd"（字典序即可比较，测试可固定）
         */
        fun of(tasks: List<TaskEntity>, today: String): MyDayStats {
            val pending = tasks.filter { !it.completed }.sortedWith(
                compareBy(
                    { !it.isHighPriority },
                    { it.effectivePriority.ordinal },
                    { it.dueDate ?: "9999-99-99" },
                    { it.sortOrder ?: Double.MAX_VALUE },
                    { it.createdAt ?: "" },
                    { it.id },
                ),
            )
            val completed = tasks.filter { it.completed }
                .sortedWith(compareByDescending<TaskEntity> { it.updatedAt ?: "" }.thenBy { it.id })
            val overdue = pending.count { !it.dueDate.isNullOrBlank() && it.dueDate!! < today }
            return MyDayStats(pending = pending, completed = completed, overdueCount = overdue)
        }
    }
}
