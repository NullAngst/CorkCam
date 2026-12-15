package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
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

/** The theme to use for a screen. The camera screen stays dark unless the setting says otherwise. */
@Composable
fun resolveTheme(s: AppSettings, cameraScreen: Boolean = false): ThemeChoice {
    val systemDark = isSystemInDarkTheme()
    val chosen = if (s.followSystem) (if (systemDark) s.darkVariant else ThemeChoice.LIGHT) else s.theme
    return if (cameraScreen && s.cameraAlwaysDark && chosen == ThemeChoice.LIGHT) s.darkVariant else chosen
}

fun schemeFor(choice: ThemeChoice): ColorScheme = when (choice) {
    ThemeChoice.LIGHT -> LightScheme
    ThemeChoice.DARK -> DarkScheme
    ThemeChoice.OLED -> OledScheme
}

@Composable
fun CorkCamTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = schemeFor(choice), content = content)
}
