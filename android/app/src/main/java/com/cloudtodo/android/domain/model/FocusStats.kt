package com.cloudtodo.android.domain.model

import com.cloudtodo.android.data.local.db.entity.FocusSessionEntity
import java.time.LocalDate

data class DailyFocusStat(
    val date: LocalDate,
    val minutes: Int,
    val completedCount: Int,
)

/** 专注统计：提前结束记录计入实际分钟，但不计入完成番茄数。 */
object FocusStats {

    fun lastDays(sessions: List<FocusSessionEntity>, today: LocalDate, days: Int = 7): List<DailyFocusStat> {
        val live = sessions.filter { !it.deleted }
        return (days - 1 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val daily = live.filter { it.focusDate == date.toString() }
            DailyFocusStat(
                date = date,
                minutes = daily.sumOf { it.actualDurationSeconds } / 60,
                completedCount = daily.count { it.status == "COMPLETED" },
            )
        }
    }

    fun todayMinutes(sessions: List<FocusSessionEntity>, today: LocalDate): Int =
        sessions.filter { !it.deleted && it.focusDate == today.toString() }.sumOf { it.actualDurationSeconds } / 60

    fun todayCompleted(sessions: List<FocusSessionEntity>, today: LocalDate): Int =
        sessions.count { !it.deleted && it.focusDate == today.toString() && it.status == "COMPLETED" }
}
