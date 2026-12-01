package com.cloudtodo.android

import com.cloudtodo.android.sync.DirtyCleanPolicy
import com.cloudtodo.android.sync.SyncWaterlinePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPoliciesTest {

    @Test
    fun postPushPull_startsAtPushStartTime() {
        assertEquals(
            "2026-12-01T10:00:01Z",
            SyncWaterlinePolicy.pullSinceAfterPush("2026-12-01T10:00:00Z", "2026-12-01T10:00:01Z"),
        )
        assertEquals(
            "2026-12-01T10:00:00Z",
            SyncWaterlinePolicy.pullSinceAfterPush("2026-12-01T10:00:00Z", ""),
        )
    }

    @Test
    fun finalWaterline_usesPostPushPullServerTime() {
        assertEquals(
            "2026-12-01T10:00:02Z",
            SyncWaterlinePolicy.finalServerTime("2026-12-01T10:00:00Z", "2026-12-01T10:00:01Z", "2026-12-01T10:00:02Z"),
        )
    }

    @Test
    fun dirtyClean_onlyWhenVersionStillMatchesPushedSnapshot() {
        assertTrue(DirtyCleanPolicy.shouldClean("2026-12-01T10:00:00Z", "2026-12-01T10:00:00Z"))
        assertFalse(DirtyCleanPolicy.shouldClean("2026-12-01T10:00:00Z", "2026-12-01T10:00:01Z"))
        assertFalse(DirtyCleanPolicy.shouldClean("2026-12-01T10:00:00Z", null))
    }
}
