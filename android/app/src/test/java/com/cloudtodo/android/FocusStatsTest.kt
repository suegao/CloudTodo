package com.cloudtodo.android

import com.cloudtodo.android.data.local.db.entity.FocusSessionEntity
import com.cloudtodo.android.domain.model.FocusStats
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class FocusStatsTest {

    @Test
    fun stoppedSessionsCountMinutesButNotCompletedPomodoros() {
        val today = LocalDate.of(2026, 12, 2)
        val sessions = listOf(
            session("a", "2026-12-02", 1500, "COMPLETED"),
            session("b", "2026-12-02", 600, "STOPPED"),
            session("c", "2026-12-01", 1500, "COMPLETED"),
        )
        assertEquals(35, FocusStats.todayMinutes(sessions, today))
        assertEquals(1, FocusStats.todayCompleted(sessions, today))
        assertEquals(7, FocusStats.lastDays(sessions, today).size)
    }

    @Test
    fun deletedSessionsAreExcluded() {
        val today = LocalDate.of(2026, 12, 2)
        val sessions = listOf(
            session("a", "2026-12-02", 1500, "COMPLETED").copy(deleted = true),
            session("b", "2026-12-02", 600, "STOPPED"),
        )
        assertEquals(10, FocusStats.todayMinutes(sessions, today))
        assertEquals(0, FocusStats.todayCompleted(sessions, today))
    }

    private fun session(id: String, date: String, seconds: Int, status: String) = FocusSessionEntity(
        id = id,
        taskId = null,
        taskTitle = "自由专注",
        focusDate = date,
        startedAt = "${date}T09:00:00",
        endedAt = "${date}T09:25:00",
        plannedDurationSeconds = 1500,
        actualDurationSeconds = seconds,
        status = status,
    )
}
