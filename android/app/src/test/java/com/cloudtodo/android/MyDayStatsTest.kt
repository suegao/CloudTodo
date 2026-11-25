package com.cloudtodo.android

import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.domain.model.MyDayStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「我的一天」面板统计的纯 JVM 单元测试（不依赖设备 / 模拟器）。
 * 日期固定为 2026-11-25，避免时间依赖导致 flaky（参考 DateUtils 测试约定）。
 */
class MyDayStatsTest {

    private val today = "2026-11-25"

    private fun task(
        id: String,
        important: Boolean = false,
        dueDate: String? = null,
        completed: Boolean = false,
        myDayDate: String? = null,
        sortOrder: Double? = null,
        updatedAt: String? = null,
    ) = TaskEntity(
        id = id,
        title = "任务$id",
        important = important,
        dueDate = dueDate,
        completed = completed,
        myDayDate = myDayDate,
        sortOrder = sortOrder,
        updatedAt = updatedAt,
    )

    @Test
    fun of_splitsPendingAndCompleted() {
        val stats = MyDayStats.of(
            listOf(
                task("a", myDayDate = today),
                task("b", myDayDate = today, completed = true),
                task("c", dueDate = today),
            ),
            today,
        )
        // 排序：无截止日期的排在有截止的之后
        assertEquals(listOf("c", "a"), stats.pending.map { it.id })
        assertEquals(listOf("b"), stats.completed.map { it.id })
        assertEquals(2, stats.pendingCount)
        assertEquals(1, stats.completedCount)
        assertEquals(3, stats.total)
        assertEquals(0, stats.overdueCount)
    }

    @Test
    fun of_empty() {
        val stats = MyDayStats.of(emptyList(), today)
        assertEquals(MyDayStats.Empty, stats)
        assertEquals(0, stats.total)
        assertEquals(0, stats.overdueCount)
    }

    @Test
    fun of_sortsPendingImportantFirstThenDueNullsLast() {
        val stats = MyDayStats.of(
            listOf(
                task("plain-future", dueDate = "2026-11-30"),
                task("star", important = true, dueDate = "2026-11-30"),
                task("no-due", myDayDate = today),
                task("due-today", dueDate = today),
                task("star-no-due", important = true, myDayDate = today),
            ),
            today,
        )
        // 重要优先；组内按截止日期（无截止排最后）
        assertEquals(
            listOf("star", "star-no-due", "due-today", "plain-future", "no-due"),
            stats.pending.map { it.id },
        )
    }

    @Test
    fun of_countsOverdueOnlyForPending() {
        val stats = MyDayStats.of(
            listOf(
                task("overdue", dueDate = "2026-11-20"),
                task("today", dueDate = today),
                task("future", dueDate = "2026-11-30"),
                task("done-overdue", dueDate = "2026-11-20", completed = true),
            ),
            today,
        )
        assertEquals(1, stats.overdueCount)
        assertEquals(3, stats.pendingCount)
    }

    @Test
    fun of_sortsCompletedByUpdatedAtDesc() {
        val stats = MyDayStats.of(
            listOf(
                task("old", completed = true, updatedAt = "2026-11-25T07:00:00"),
                task("new", completed = true, updatedAt = "2026-11-25T09:30:00"),
                task("mid", completed = true, updatedAt = "2026-11-25T08:00:00"),
            ),
            today,
        )
        assertEquals(listOf("new", "mid", "old"), stats.completed.map { it.id })
    }

    @Test
    fun of_tieBreaksBySortOrderThenCreatedAt() {
        val stats = MyDayStats.of(
            listOf(
                task("b", dueDate = today, sortOrder = 20.0),
                task("a", dueDate = today, sortOrder = 10.0),
            ),
            today,
        )
        assertTrue(stats.pending.map { it.id } == listOf("a", "b"))
    }
}
