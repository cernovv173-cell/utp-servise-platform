package ru.utp.servise.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.LocalDateTime

@Composable
internal fun SeasonalWinterSnowfall(modifier: Modifier = Modifier) {
    val blizzardActive = rememberHourlyBlizzard()
    val motionEnabled = rememberSeasonalMotionEnabled()
    val transition = rememberInfiniteTransition(label = "winter-snowfall")
    val progress = if (motionEnabled) {
        val animatedProgress by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 60_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "winter-snowfall-progress",
        )
        animatedProgress
    } else {
        0f
    }

    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        val regularFlakeCount = 56
        val stormFlakeCount = if (blizzardActive && motionEnabled) 28 else 0

        repeat(regularFlakeCount + stormFlakeCount) { index ->
            val isStormFlake = index >= regularFlakeCount
            val seed = index
            val speed = if (isStormFlake) 6f + seed % 2 else 3f + seed % 3
            val phaseOffset = ((seed * 29 + 7) % 100) / 100f
            val fallProgress = if (motionEnabled) {
                (progress * speed + phaseOffset) % 1f
            } else {
                phaseOffset
            }
            val left = ((seed * 37 + 11) % 100) / 100f
            val drift = when {
                isStormFlake -> 0.42f + ((seed * 13) % 12) / 100f
                blizzardActive -> 0.18f + ((seed * 13) % 8) / 100f
                else -> 0.018f + ((seed * 11) % 4) / 100f
            }
            val x = (size.width * left + size.width * drift * fallProgress) % size.width
            val y = -16f + (size.height + 32f) * fallProgress
            val flakeSize = if (isStormFlake) 2.5f + seed % 4 else 2f + seed % 3
            val alpha = when {
                isStormFlake -> 0.52f + (seed % 4) * 0.08f
                else -> 0.32f + (seed % 4) * 0.1f
            }

            drawCircle(
                color = Color(0xFFEAF6FF).copy(alpha = alpha),
                radius = flakeSize.dp.toPx() / 2f,
                center = Offset(x, y),
            )
        }

        if (blizzardActive && motionEnabled) {
            repeat(12) { index ->
                val phaseOffset = ((index * 37 + 13) % 100) / 100f
                val streakProgress = (progress * 7f + phaseOffset) % 1f
                val left = ((index * 61 + 17) % 100) / 100f
                val x = (size.width * left + size.width * 0.4f * streakProgress) % size.width
                val y = -12f + (size.height + 24f) * streakProgress

                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = Offset(x, y),
                    end = Offset(x - size.width * 0.025f, y + size.width * 0.01f),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun rememberHourlyBlizzard(): Boolean {
    var active by remember { mutableStateOf(isBlizzardScheduledAt(LocalDateTime.now())) }

    LaunchedEffect(Unit) {
        while (true) {
            val now = LocalDateTime.now()
            active = isBlizzardScheduledAt(now)
            val delayToNextMinute =
                60_000L - now.second * 1_000L - now.nano / 1_000_000L
            delay(delayToNextMinute.coerceAtLeast(100L))
        }
    }

    return active
}
