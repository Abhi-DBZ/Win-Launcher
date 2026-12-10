package com.winlauncher.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ClockTextTest {
    @Test
    fun stopwatchShowsHundredths() {
        assertEquals("0:00.00", ClockData.stopwatchText(0))
        assertEquals("1:15.30", ClockData.stopwatchText(75_300))
        assertEquals("1:02:03.40", ClockData.stopwatchText(3_723_400))
    }

    @Test
    fun timerRoundsUpToTheSecond() {
        assertEquals("5:00", ClockData.timerText(300_000))
        assertEquals("5:00", ClockData.timerText(299_001))
        assertEquals("0:01", ClockData.timerText(1))
        assertEquals("0:00", ClockData.timerText(0))
        assertEquals("1:00:00", ClockData.timerText(3_600_000))
    }

    @Test
    fun lapsSurviveSaving() {
        assertEquals(listOf(3000L, 1000L), ClockData.parseLaps("3000,1000"))
        assertEquals(emptyList<Long>(), ClockData.parseLaps(""))
    }
}
