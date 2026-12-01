package ru.utp.servise.ui

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

internal enum class SeasonalMotionDensity {
    AMBIENT,
    HOME,
    PREVIEW,
}

internal const val AUTUMN_RAIN_INTERVAL_MILLISECONDS = 60 * 60 * 1_000L
internal const val AUTUMN_RAIN_DURATION_MILLISECONDS = 30 * 60 * 1_000L
internal const val AUTUMN_RAIN_POLL_INTERVAL_MILLISECONDS = 60_000L

internal fun seasonalMotionParticleCount(season: String, density: SeasonalMotionDensity): Int =
    when (density) {
        SeasonalMotionDensity.PREVIEW -> when (season) {
            "SPRING", "AUTUMN" -> 3
            "SUMMER" -> 2
            "WINTER" -> 4
            else -> 0
        }

        SeasonalMotionDensity.AMBIENT -> when (season) {
            "SPRING" -> 8
            "SUMMER" -> 3
            "AUTUMN" -> 9
            else -> 0
        }

        SeasonalMotionDensity.HOME -> when (season) {
            "SPRING" -> 15
            "SUMMER" -> 5
            "AUTUMN" -> 16
            else -> 0
        }
    }

internal fun seasonalRainParticleCount(density: SeasonalMotionDensity): Int = when (density) {
    SeasonalMotionDensity.AMBIENT -> 16
    SeasonalMotionDensity.HOME -> 28
    SeasonalMotionDensity.PREVIEW -> 4
}

internal fun isAutumnRainScheduledAtElapsedTime(elapsedMilliseconds: Long): Boolean {
    if (elapsedMilliseconds < AUTUMN_RAIN_INTERVAL_MILLISECONDS) return false
    return elapsedMilliseconds % AUTUMN_RAIN_INTERVAL_MILLISECONDS < AUTUMN_RAIN_DURATION_MILLISECONDS
}

private val springParticleColors = listOf(
    Color(0xFFF8A8D2),
    Color(0xFFFFD166),
    Color(0xFF83E6A0),
    Color(0xFFB6A0FF),
    Color(0xFF8EE8E0),
)

private val autumnParticleColors = listOf(
    Color(0xFFFFC078),
    Color(0xFFED8B4B),
    Color(0xFFE8BE58),
)

@Composable
internal fun rememberSeasonalMotionEnabled(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    var enabled by remember(context) { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }

    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                enabled = ValueAnimator.areAnimatorsEnabled()
            }
        }
        val setting = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        context.contentResolver.registerContentObserver(setting, false, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    return enabled
}

@Composable
internal fun SeasonalMotionLayer(
    season: String,
    density: SeasonalMotionDensity,
    modifier: Modifier = Modifier,
) {
    if (season == "NONE") return

    val particleCount = seasonalMotionParticleCount(season, density)
    val motionEnabled = rememberSeasonalMotionEnabled()
    val transition = rememberInfiniteTransition(label = "seasonal-motion-$season")
    val progress = if (motionEnabled) {
        val animatedProgress by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 24_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "seasonal-motion-progress-$season",
        )
        animatedProgress
    } else {
        0f
    }
    val summerPulse = if (motionEnabled && season == "SUMMER") {
        val animatedPulse by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4_800, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "summer-glint-pulse",
        )
        animatedPulse
    } else {
        0.5f
    }
    val isRaining = rememberAutumnRain(
        enabled = season == "AUTUMN" && density != SeasonalMotionDensity.PREVIEW,
    ) || density == SeasonalMotionDensity.PREVIEW
    val symbols = when (season) {
        "SPRING" -> listOf("✿", "❀", "✿", "❀", "✿")
        "SUMMER" -> listOf("✦", "✧", "✦", "✧", "✦")
        "AUTUMN" -> listOf("🍂", "🍁", "🍂", "🍁", "🍂")
        "WINTER" -> listOf("❄", "❅", "❄", "❅")
        else -> emptyList()
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize().clearAndSetSemantics { },
    ) {
        if (season == "SUMMER") {
            Canvas(Modifier.fillMaxSize()) {
                val glintCount = particleCount.coerceAtMost(5)
                repeat(glintCount) { index ->
                    val x = size.width * (((index * 37 + 12) % 92) / 100f)
                    val y = size.height * (((index * 29 + 15) % 82) / 100f)
                    val radius = (size.width * (0.11f + (index % 3) * 0.025f))
                    val pulse = if (motionEnabled) summerPulse else 0.35f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFF4C2).copy(alpha = 0.26f + pulse * 0.22f),
                                Color(0xFFFFD166).copy(alpha = 0.12f + pulse * 0.12f),
                                Color.Transparent,
                            ),
                            center = androidx.compose.ui.geometry.Offset(x, y),
                            radius = radius,
                        ),
                        radius = radius,
                        center = androidx.compose.ui.geometry.Offset(x, y),
                    )
                }
            }
        }

        if (season == "AUTUMN" && isRaining) {
            Canvas(Modifier.fillMaxSize()) {
                repeat(seasonalRainParticleCount(density)) { index ->
                    val phaseOffset = ((index * 31 + 11) % 100) / 100f
                    val fallProgress = if (motionEnabled) {
                        (progress * 4f + phaseOffset) % 1f
                    } else {
                        phaseOffset
                    }
                    val left = ((index * 37 + 3) % 100) / 100f
                    val x = size.width * left
                    val y = -18f + (size.height + 36f) * fallProgress
                    drawLine(
                        color = Color(0xFFA9C6D8).copy(alpha = if (density == SeasonalMotionDensity.PREVIEW) 0.34f else 0.18f),
                        start = androidx.compose.ui.geometry.Offset(x, y),
                        end = androidx.compose.ui.geometry.Offset(x - size.width * 0.035f, y + size.width * 0.012f),
                        strokeWidth = if (density == SeasonalMotionDensity.PREVIEW) 1.dp.toPx() else 1.2.dp.toPx(),
                    )
                }
            }
        }

        repeat(particleCount) { index ->
            val phaseOffset = ((index * 29 + 9) % 100) / 100f
            val speed = if (season == "SUMMER") 0.6f else 0.72f + (index % 4) * 0.12f
            val particleProgress = if (motionEnabled) {
                (progress * speed + phaseOffset) % 1f
            } else {
                phaseOffset
            }
            val horizontalFraction = ((index * 43 + 8) % 96) / 100f
            val isSummer = season == "SUMMER"
            val y = if (isSummer) {
                maxHeight * (0.05f + summerPulse * 0.08f)
            } else {
                (-24).dp + (maxHeight + 48.dp) * particleProgress
            }
            val fadeIn = (particleProgress * 5f).coerceAtMost(1f)
            val fadeOut = ((1f - particleProgress) * 5f).coerceAtMost(1f)
            val particleAlpha = when (density) {
                SeasonalMotionDensity.AMBIENT -> 0.24f
                SeasonalMotionDensity.HOME -> 0.4f
                SeasonalMotionDensity.PREVIEW -> 0.9f
            } * if (isSummer) 0.35f + summerPulse * 0.55f else fadeIn * fadeOut
            val rotation = if (isSummer) summerPulse * 24f - 12f else particleProgress * 340f - 25f
            val color = when (season) {
                "SPRING" -> springParticleColors[index % springParticleColors.size]
                "SUMMER" -> MaterialTheme.colorScheme.tertiary
                "AUTUMN" -> autumnParticleColors[index % autumnParticleColors.size]
                else -> Color(0xFFEAF6FF)
            }
            val fontSize = when (density) {
                SeasonalMotionDensity.AMBIENT -> (14 + index % 3 * 2).sp
                SeasonalMotionDensity.HOME -> (17 + index % 4 * 2).sp
                SeasonalMotionDensity.PREVIEW -> (11 + index % 2 * 2).sp
            }

            if (symbols.isNotEmpty()) {
                Text(
                    text = symbols[index % symbols.size],
                    color = color,
                    fontSize = fontSize,
                    lineHeight = fontSize,
                    modifier = Modifier
                        .offset(
                            x = maxWidth * horizontalFraction - 9.dp,
                            y = y,
                        )
                        .graphicsLayer {
                            this.alpha = particleAlpha
                            this.rotationZ = rotation
                        },
                )
            }
        }
    }
}

@Composable
private fun rememberAutumnRain(enabled: Boolean): Boolean {
    var isRaining by remember { mutableStateOf(false) }

    LaunchedEffect(enabled) {
        if (!enabled) {
            isRaining = false
            return@LaunchedEffect
        }

        val activatedAt = SystemClock.elapsedRealtime()
        while (true) {
            isRaining = isAutumnRainScheduledAtElapsedTime(
                SystemClock.elapsedRealtime() - activatedAt,
            )
            delay(AUTUMN_RAIN_POLL_INTERVAL_MILLISECONDS)
        }
    }

    return isRaining
}
