package com.oriontube.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = OrionBlue,
    onPrimary = Color.White,
    primaryContainer = OrionBlueContainer,
    onPrimaryContainer = Color(0xFF0B2A57),
    secondaryContainer = OrionBlueContainer,
    onSecondaryContainer = Color(0xFF0B2A57),
    background = Color.White,
    surface = Color.White,
    surfaceContainer = Color.White,
    surfaceVariant = Color(0xFFF2F2F2),
    onSurfaceVariant = Color(0xFF606060),
    outlineVariant = Color(0xFFD9D9D9),
)

private val DarkColors = darkColorScheme(
    primary = OrionBlueLight,
    onPrimary = Color(0xFF062E6F),
    primaryContainer = OrionBlueContainerDark,
    onPrimaryContainer = OrionBlueContainer,
    secondaryContainer = OrionBlueContainerDark,
    onSecondaryContainer = OrionBlueContainer,
    background = Color(0xFF0F0F0F),
    surface = Color(0xFF0F0F0F),
    surfaceContainer = Color(0xFF0F0F0F),
    surfaceVariant = Color(0xFF272727),
    onSurfaceVariant = Color(0xFFAAAAAA),
    outlineVariant = Color(0xFF3F3F3F),
)

@Composable
fun OrionTubeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
