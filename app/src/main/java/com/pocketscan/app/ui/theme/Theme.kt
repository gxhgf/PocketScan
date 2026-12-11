package com.pocketscan.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF2F6FED),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF00174A),
    secondary = Color(0xFF575E71),
    onSecondary = Color.White,
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF1A1C22),
    surface = Color.White,
    onSurface = Color(0xFF1A1C22),
    surfaceVariant = Color(0xFFE4E7F0),
    onSurfaceVariant = Color(0xFF4A4F5C),
    outline = Color(0xFF9AA0AE)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFAEC6FF),
    onPrimary = Color(0xFF002E6A),
    primaryContainer = Color(0xFF12479E),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFFBFC6DC),
    onSecondary = Color(0xFF293042),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE3E5EC),
    surface = Color(0xFF191C22),
    onSurface = Color(0xFFE3E5EC),
    surfaceVariant = Color(0xFF2A2E37),
    onSurfaceVariant = Color(0xFFC2C6D2),
    outline = Color(0xFF8C929F)
)

@Composable
fun PocketScanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
