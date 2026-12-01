package ru.utp.servise.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonalMotionConfigTest {
    @Test
    fun homePageHasMoreSeasonalParticlesThanWorkScreens() {
        assertTrue(
            seasonalMotionParticleCount("SPRING", SeasonalMotionDensity.HOME) >
                seasonalMotionParticleCount("SPRING", SeasonalMotionDensity.AMBIENT),
        )
        assertTrue(
            seasonalMotionParticleCount("AUTUMN", SeasonalMotionDensity.HOME) >
                seasonalMotionParticleCount("AUTUMN", SeasonalMotionDensity.AMBIENT),
        )
    }

    @Test
    fun settingsPreviewIncludesEverySeason() {
        listOf("SPRING", "SUMMER", "AUTUMN", "WINTER").forEach { season ->
            assertTrue(
                seasonalMotionParticleCount(season, SeasonalMotionDensity.PREVIEW) > 0,
            )
        }
    }

    @Test
    fun autumnRainStartsAfterOneHourAndLastsThirtyMinutesPerHourlyCycle() {
        assertFalse(isAutumnRainScheduledAtElapsedTime(AUTUMN_RAIN_INTERVAL_MILLISECONDS - 1))
        assertTrue(isAutumnRainScheduledAtElapsedTime(AUTUMN_RAIN_INTERVAL_MILLISECONDS))
        assertTrue(
            isAutumnRainScheduledAtElapsedTime(
                AUTUMN_RAIN_INTERVAL_MILLISECONDS + AUTUMN_RAIN_DURATION_MILLISECONDS - 1,
            ),
        )
        assertFalse(
            isAutumnRainScheduledAtElapsedTime(
                AUTUMN_RAIN_INTERVAL_MILLISECONDS + AUTUMN_RAIN_DURATION_MILLISECONDS,
            ),
        )
        assertTrue(isAutumnRainScheduledAtElapsedTime(AUTUMN_RAIN_INTERVAL_MILLISECONDS * 2))
    }
}
