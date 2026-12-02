package com.cloudtodo.android.domain.model

import java.time.LocalDate

/** 习惯连续天数与本月完成天数统计。 */
object HabitStats {

    fun currentStreak(checkedDates: Set<String>, today: LocalDate): Int {
        var cursor = if (checkedDates.contains(today.toString())) today else today.minusDays(1)
        var count = 0
        while (checkedDates.contains(cursor.toString())) {
            count += 1
            cursor = cursor.minusDays(1)
        }
        return count
    }

    fun monthCompletedDays(checkedDates: Set<String>, today: LocalDate): Int {
        val prefix = today.toString().take(7)
        return checkedDates.count { it.startsWith(prefix) }
    }
}
