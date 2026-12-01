package com.cloudtodo.android

import com.cloudtodo.android.data.remote.ServerSwitchPolicy
import com.cloudtodo.android.data.remote.ServerUrls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerUrlsTest {

    @Test
    fun normalize_addsTrailingSlashAndKeepsPath() {
        assertEquals("https://example.com/", ServerUrls.normalize("https://example.com"))
        assertEquals("https://example.com/api/", ServerUrls.normalize("https://example.com/api"))
    }

    @Test
    fun invalidUrls_areRejected() {
        listOf("ftp://example.com", "example.com", "https://", "https://user:pass@example.com", "https://example.com?x=1", "https://example.com/#frag")
            .forEach { value -> assertThrows(IllegalArgumentException::class.java) { ServerUrls.normalize(value) } }
    }

    @Test
    fun serverSwitch_sameAddressKeepsData_differentClears() {
        assertFalse(ServerSwitchPolicy.shouldResetData("https://a.example/", "https://a.example"))
        assertFalse(ServerSwitchPolicy.shouldResetData("https://a.example/api/", "https://a.example/api"))
        assertTrue(ServerSwitchPolicy.shouldResetData("https://a.example/", "https://b.example/"))
    }
}
