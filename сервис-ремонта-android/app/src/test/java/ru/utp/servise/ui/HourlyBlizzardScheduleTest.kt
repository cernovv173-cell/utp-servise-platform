package ru.utp.servise.ui

import java.time.LocalDateTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HourlyBlizzardScheduleTest {
    @Test
    fun blizzardRunsDuringTheFirstTwentyMinutesOfEveryHour() {
        assertTrue(isBlizzardScheduledAt(LocalDateTime.of(2026, 1, 15, 0, 0)))
        assertTrue(isBlizzardScheduledAt(LocalDateTime.of(2026, 1, 15, 14, 19)))
        assertFalse(isBlizzardScheduledAt(LocalDateTime.of(2026, 1, 15, 14, 20)))
        assertFalse(isBlizzardScheduledAt(LocalDateTime.of(2026, 1, 15, 14, 59)))
    }
}
