package com.cloudtodo.android

import com.cloudtodo.android.domain.model.HabitStats
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class HabitStatsTest {

    @Test
    fun streak_countsThroughYesterdayWhenTodayMissing() {
        val today = LocalDate.of(2026, 12, 2)
        val dates = setOf("2026-11-30", "2026-12-01", "2026-11-29")
        assertEquals(2, HabitStats.currentStreak(dates, today))
    }

    @Test
    fun streak_resetsAfterGapAndIncludesToday() {
        val today = LocalDate.of(2026, 12, 2)
        val dates = setOf("2026-12-02", "2026-12-01", "2026-11-29")
        assertEquals(2, HabitStats.currentStreak(dates, today))
        assertEquals(2, HabitStats.monthCompletedDays(dates, today))
    }

    @Test
    fun monthCompletedDays_ignoresOtherMonths() {
        val today = LocalDate.of(2026, 12, 2)
        val dates = setOf("2026-12-01", "2026-12-02", "2026-11-30")
        assertEquals(2, HabitStats.monthCompletedDays(dates, today))
    }
}
