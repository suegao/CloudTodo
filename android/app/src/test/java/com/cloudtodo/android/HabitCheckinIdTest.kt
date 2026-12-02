package com.cloudtodo.android

import com.cloudtodo.android.domain.model.HabitCheckinId
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

class HabitCheckinIdTest {

    @Test
    fun deterministicIdIsStableAndUuidShaped() {
        val habitId = "3fa85f64-5717-4562-b3fc-2c963f66afa6"
        val date = LocalDate.of(2026, 12, 2)
        val first = HabitCheckinId.of(habitId, date)
        assertEquals(first, HabitCheckinId.of(habitId, date))
        assertEquals(3, UUID.fromString(first).version())
    }
}
