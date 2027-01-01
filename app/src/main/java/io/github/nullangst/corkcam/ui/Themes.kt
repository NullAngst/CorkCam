package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.nullangst.corkcam.R
import io.github.nullangst.corkcam.core.storage.AppSettings
import io.github.nullangst.corkcam.core.storage.ThemeChoice

private val Copper = Color(0xFFC8733A)
private val Cream = Color(0xFFEFE6D2)
private val Ink = Color(0xFF16130F)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF9A5424),
    onPrimary = Color.White,
    secondary = Color(0xFF6B5B4B),
    background = Color(0xFFFAF6EE),
    surface = Color(0xFFFAF6EE),
    surfaceVariant = Color(0xFFEDE4D4),
    onBackground = Ink,
    onSurface = Ink,
)

private val DarkScheme = darkColorScheme(
    primary = Copper,
    onPrimary = Ink,
    secondary = Color(0xFFCDBBA6),
    background = Color(0xFF1C1915),
    surface = Color(0xFF1C1915),
    surfaceVariant = Color(0xFF2C2722),
    onBackground = Cream,
    onSurface = Cream,
)

private val OledScheme = DarkScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF141210),
)

/** The camera screen's own colors. It's black in every theme, like looking into a viewfinder. */
object FinderColors {
    val Black = Color.Black
    val Cream = io.github.nullangst.corkcam.ui.Cream
    val Ink = io.github.nullangst.corkcam.ui.Ink
    val Copper = io.github.nullangst.corkcam.ui.Copper
    val Muted = Color(0xFFCDBBA6)
    /** Copper for text on black, which needs to be brighter to read. */
    val Glow = Color(0xFFF6A264)
    val Needle = Color(0xFFF08A3C)
    val Red = Color(0xFFC4442E)
    val Warning = Color(0xFFA8331F)
    val Strip = Color(0xFF1C1915)
    /** The base of a strip of film, and the orange of an undeveloped negative. */
    val FilmBase = Color(0xFF1D1008)
    val Negative = Color(0xFFE0863F)
}

/** Lettering like the engraving on a lens: narrow, even, readable small. */
val FinderFont = FontFamily(
    Font(R.font.barlow_semi_condensed_medium, FontWeight.Medium),
    Font(R.font.barlow_semi_condensed_semibold, FontWeight.SemiBold),
)

/** The theme for every screen but the camera, which has [FinderColors]. */
@Composable
fun resolveTheme(s: AppSettings): ThemeChoice =
    if (s.followSystem) (if (isSystemInDarkTheme()) s.darkVariant else ThemeChoice.LIGHT) else s.theme

fun schemeFor(choice: ThemeChoice): ColorScheme = when (choice) {
    ThemeChoice.LIGHT -> LightScheme
    ThemeChoice.DARK -> DarkScheme
    ThemeChoice.OLED -> OledScheme
}

@Composable
fun CorkCamTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = schemeFor(choice), content = content)
}
