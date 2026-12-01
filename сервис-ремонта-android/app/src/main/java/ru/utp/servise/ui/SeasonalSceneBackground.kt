package ru.utp.servise.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import ru.utp.servise.R

private val seasonalMascots = mapOf(
    "SPRING" to R.drawable.seasonal_mascot_spring,
    "SUMMER" to R.drawable.seasonal_mascot_summer,
    "AUTUMN" to R.drawable.seasonal_mascot_autumn,
    "WINTER" to R.drawable.seasonal_mascot_winter,
)

@Composable
internal fun SeasonalSceneBackground(
    season: String,
    density: SeasonalMotionDensity = SeasonalMotionDensity.AMBIENT,
    modifier: Modifier = Modifier,
) {
    val mascotResource = seasonalMascots[season] ?: return

    Box(modifier.fillMaxSize().clearAndSetSemantics { }) {
        if (season != "WINTER") {
            SeasonalMotionLayer(
                season = season,
                density = density,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Image(
            painter = painterResource(mascotResource),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            alignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.64f)
                .fillMaxHeight(0.72f)
                .graphicsLayer(alpha = 0.25f),
        )
        if (season == "WINTER") {
            SeasonalWinterSnowfall(Modifier.fillMaxSize())
        }
    }
}
