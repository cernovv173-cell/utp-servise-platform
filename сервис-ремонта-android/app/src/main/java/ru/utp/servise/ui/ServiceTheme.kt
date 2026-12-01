package ru.utp.servise.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val UtpBlue: Color
    @Composable get() = MaterialTheme.colorScheme.primary
val UtpInk: Color
    @Composable get() = MaterialTheme.colorScheme.onBackground
val UtpMuted: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val UtpPale: Color
    @Composable get() = MaterialTheme.colorScheme.background
val UtpGreen: Color
    @Composable get() = MaterialTheme.colorScheme.secondary
val UtpMint: Color
    @Composable get() = MaterialTheme.colorScheme.secondaryContainer
val UtpAmber: Color
    @Composable get() = MaterialTheme.colorScheme.tertiary

private fun seasonalColorScheme(base: ColorScheme, season: String): ColorScheme {
    val accent = when (season) {
        "SPRING" -> Color(0xFF83E6A0)
        "SUMMER" -> Color(0xFFFFD166)
        "AUTUMN" -> Color(0xFFFFB382)
        "WINTER" -> Color(0xFFFFBF72)
        else -> return base
    }
    val onAccent = Color(0xFF102030)
    val accentContainer = when (season) {
        "SPRING" -> Color(0xFF14532D)
        "SUMMER" -> Color(0xFF693F00)
        "AUTUMN" -> Color(0xFF713414)
        "WINTER" -> Color(0xFF5A3520)
        else -> Color(0xFF124A5B)
    }
    val onAccentContainer = when (season) {
        "SPRING" -> Color(0xFFD2FADF)
        "SUMMER" -> Color(0xFFFFE9B0)
        "AUTUMN" -> Color(0xFFFFDCC6)
        "WINTER" -> Color(0xFFFFE2C2)
        else -> Color(0xFFC7F3FC)
    }
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentContainer,
        onPrimaryContainer = onAccentContainer,
    )
}

@Composable
fun UtpServiseTheme(
    season: String = "NONE",
    isHomePage: Boolean = false,
    content: @Composable () -> Unit,
) {
    val baseColors = darkColorScheme(
        primary = Color(0xFF83E8FF),
        onPrimary = Color(0xFF002B44),
        primaryContainer = Color(0xFF173B74),
        onPrimaryContainer = Color(0xFFBBDFFF),
        secondary = Color(0xFFD2B8FF),
        secondaryContainer = Color(0xFF37235F),
        onSecondaryContainer = Color(0xFFE8D9FF),
        tertiary = Color(0xFFFFC66E),
        background = Color(0xFF0B1024),
        onBackground = Color.White,
        surface = Color(0xFF16203D),
        onSurface = Color.White,
        surfaceVariant = Color(0xFF202E52),
        onSurfaceVariant = Color(0xFFDDE6F5),
        outline = Color(0xFF7183B2),
    )
    val colors = seasonalColorScheme(baseColors, season)
    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(16.dp),
            extraLarge = RoundedCornerShape(24.dp),
        ),
        content = {
            CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
                Box(Modifier.fillMaxSize().background(colors.background)) {
                    SeasonalSceneBackground(
                        season = season,
                        density = if (isHomePage) {
                            SeasonalMotionDensity.HOME
                        } else {
                            SeasonalMotionDensity.AMBIENT
                        },
                    )
                    content()
                }
            }
        },
    )
}
