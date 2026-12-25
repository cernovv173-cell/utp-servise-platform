package ru.utp.webuchet

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Three calm, high-contrast workbench looks with restrained lacquer and brass accents. */
internal enum class SamuraiSkin(
    val id: String,
    val title: String,
    val description: String,
    val palette: SamuraiPalette,
) {
    RICE_PAPER(
        id = "rice-paper",
        title = "Тихая мастерская",
        description = "Светлая бумага, графитовый текст, киноварь и латунь — спокойный рабочий стиль.",
        palette = SamuraiPalette(
            canvas = Color(0xFFF3F0E8),
            surface = Color(0xFFFFFEFA),
            ink = Color(0xFF282A27),
            muted = Color(0xFF74756E),
            primary = Color(0xFFA83D35),
            onPrimary = Color.White,
            secondary = Color(0xFF98702F),
            onSecondary = Color.White,
            softPrimary = Color(0xFFF4E2DF),
            softSecondary = Color(0xFFF2EAD7),
            softSurface = Color(0xFFECE9E1),
            border = Color(0xFFE1DED5),
            danger = Color(0xFFB43832),
            softDanger = Color(0xFFF7E3DF),
            success = Color(0xFF4F7259),
            softSuccess = Color(0xFFE1EDE2),
            brandPanel = Color(0xFF252C2A),
            brandText = Color(0xFFFFF9ED),
            brandAccent = Color(0xFFE4C47E),
            isDark = false,
        ),
    ),
    LACQUER_RED(
        id = "lacquer-red",
        title = "Киноварь",
        description = "Чуть глубже красный лак и тёплые золотые акценты.",
        palette = SamuraiPalette(
            canvas = Color(0xFFF3ECE8),
            surface = Color(0xFFFFFAF7),
            ink = Color(0xFF332724),
            muted = Color(0xFF786B65),
            primary = Color(0xFF842D32),
            onPrimary = Color.White,
            secondary = Color(0xFF946A2D),
            onSecondary = Color.White,
            softPrimary = Color(0xFFF0DEDC),
            softSecondary = Color(0xFFF2E5D2),
            softSurface = Color(0xFFEAE0DC),
            border = Color(0xFFE0D3CF),
            danger = Color(0xFFA92F33),
            softDanger = Color(0xFFF4DFDD),
            success = Color(0xFF4B6E55),
            softSuccess = Color(0xFFE1EBE1),
            brandPanel = Color(0xFF2A2021),
            brandText = Color(0xFFFFF5E9),
            brandAccent = Color(0xFFE7BD70),
            isDark = false,
        ),
    ),
    NIGHT_DOJO(
        id = "night-dojo",
        title = "Ночной додзё",
        description = "Глубокий графит, мягкий светлый текст, красный и латунное золото.",
        palette = SamuraiPalette(
            canvas = Color(0xFF151A21),
            surface = Color(0xFF202832),
            ink = Color(0xFFF1EBDD),
            muted = Color(0xFFB8B2A7),
            primary = Color(0xFFB74338),
            onPrimary = Color.White,
            secondary = Color(0xFFD3A653),
            onSecondary = Color(0xFF251C0C),
            softPrimary = Color(0xFF402B2D),
            softSecondary = Color(0xFF393326),
            softSurface = Color(0xFF29323C),
            border = Color(0xFF39434D),
            danger = Color(0xFFFF8278),
            softDanger = Color(0xFF472E30),
            success = Color(0xFF9BC5A0),
            softSuccess = Color(0xFF293B32),
            brandPanel = Color(0xFF101720),
            brandText = Color(0xFFFFF5E8),
            brandAccent = Color(0xFFE4B566),
            isDark = true,
        ),
    ),
}

internal data class SamuraiPalette(
    val canvas: Color,
    val surface: Color,
    val ink: Color,
    val muted: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val onSecondary: Color,
    val softPrimary: Color,
    val softSecondary: Color,
    val softSurface: Color,
    val border: Color,
    val danger: Color,
    val softDanger: Color,
    val success: Color,
    val softSuccess: Color,
    val brandPanel: Color,
    val brandText: Color,
    val brandAccent: Color,
    val isDark: Boolean,
) {
    fun colorScheme(): ColorScheme = if (isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            secondary = secondary,
            onSecondary = onSecondary,
            background = canvas,
            onBackground = ink,
            surface = surface,
            onSurface = ink,
            surfaceVariant = softSurface,
            onSurfaceVariant = muted,
            outline = border,
            error = danger,
            onError = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            secondary = secondary,
            onSecondary = onSecondary,
            background = canvas,
            onBackground = ink,
            surface = surface,
            onSurface = ink,
            surfaceVariant = softSurface,
            onSurfaceVariant = muted,
            outline = border,
            error = danger,
            onError = Color.White,
        )
    }
}

/** Snapshot state makes palette token getters below recompose when the user changes their skin. */
internal object SamuraiThemeRuntime {
    var skin by mutableStateOf(SamuraiSkin.RICE_PAPER)
    val palette: SamuraiPalette get() = skin.palette
}

internal class SamuraiAppearanceStore(context: Context) {
    private val preferences = context.getSharedPreferences("samurai_appearance", Context.MODE_PRIVATE)

    fun load(): SamuraiSkin {
        val savedId = preferences.getString(KEY_SKIN_ID, null)
        return SamuraiSkin.entries.firstOrNull { it.id == savedId } ?: SamuraiSkin.RICE_PAPER
    }

    fun save(skin: SamuraiSkin) {
        preferences.edit().putString(KEY_SKIN_ID, skin.id).apply()
    }

    private companion object {
        const val KEY_SKIN_ID = "skin_id"
    }
}
