package com.zeus.tv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Purple500 = Color(0xFF3A8DFF)
private val Purple700 = Color(0xFF2A6CCF)
private val Pink400 = Color(0xFFFF6B35)

private val Gray900 = Color(0xFF1A1A1A)
private val Gray800 = Color(0xFF0D0D0D)
private val Gray700 = Color(0xFF2A2A2A)

private val DarkColorScheme = darkColorScheme(
    primary = Purple500,
    onPrimary = Color.White,
    primaryContainer = Purple700,
    onPrimaryContainer = Color.White,
    secondary = Pink400,
    onSecondary = Color.White,
    secondaryContainer = Purple700,
    onSecondaryContainer = Color.White,
    surface = Gray900,
    onSurface = Color.White,
    surfaceVariant = Gray700,
    onSurfaceVariant = Color.White,
    background = Gray800,
    onBackground = Color.White,
    error = Color(0xFFFF0000),
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF185ABC),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E2FF),
    onPrimaryContainer = Color(0xFF001A41),
    secondary = Color(0xFF9A3D18),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDBCC),
    onSecondaryContainer = Color(0xFF380D00),
    surface = Color(0xFFFFFBFF),
    onSurface = Color(0xFF1B1B1F),
    surfaceVariant = Color(0xFFE2E2E9),
    onSurfaceVariant = Color(0xFF45464F),
    background = Color(0xFFF8F8FC),
    onBackground = Color(0xFF1B1B1F),
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

@Composable
fun ZeusTvTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = zeusTvTypography(),
        shapes = zeusTvShapes(),
        content = content
    )
}
