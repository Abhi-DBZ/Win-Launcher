package com.winlauncher.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test
    fun newerVersionsAreRecognised() {
        assertTrue(Updater.isNewer("0.4.0", "0.3.0"))
        assertTrue(Updater.isNewer("0.10.0", "0.9.9"))
        assertTrue(Updater.isNewer("1.0", "0.99.1"))
        assertFalse(Updater.isNewer("0.3.0", "0.3.0"))
        assertFalse(Updater.isNewer("0.2.1", "0.3.0"))
        assertFalse(Updater.isNewer("0.3", "0.3.0"))
    }

    @Test
    fun stepHistoryRoundTrips() {
        val days = mapOf("2026-12-08" to 5400, "2026-12-09" to 12001)
        assertEquals(days, LiveInfo.parseHistory(LiveInfo.historyJson(days)))
        assertEquals(emptyMap<String, Int>(), LiveInfo.parseHistory(null))
        assertEquals(emptyMap<String, Int>(), LiveInfo.parseHistory("broken"))
    }
}
