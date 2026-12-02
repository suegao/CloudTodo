package com.cloudtodo.android

import com.cloudtodo.android.focus.FocusTimerPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusTimerPolicyTest {

    @Test
    fun remainingSeconds_usesEndTimestamp() {
        assertEquals(25, FocusTimerPolicy.remainingSeconds(30_000, 5_000))
        assertEquals(0, FocusTimerPolicy.remainingSeconds(5_000, 10_000))
    }

    @Test
    fun actualSeconds_neverNegativeOrOverTotal() {
        assertEquals(10, FocusTimerPolicy.actualSeconds(25, 15))
        assertEquals(0, FocusTimerPolicy.actualSeconds(25, 30))
        assertEquals(25, FocusTimerPolicy.actualSeconds(25, -5))
    }

    @Test
    fun completionBoundary() {
        assertTrue(FocusTimerPolicy.isComplete(0))
        assertFalse(FocusTimerPolicy.isComplete(1))
    }
}
