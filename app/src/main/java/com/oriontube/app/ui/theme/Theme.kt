package com.oriontube.app.ui.theme

import android.content.SharedPreferences
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.oriontube.app.data.settings.AppPreferences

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
    darkOverride: Boolean? = null,
    dynamicOverride: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val preferences = remember(context) { AppPreferences(context) }
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(preferences) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "theme_mode" || key == "dynamic_color") version++
        }
        preferences.register(listener)
        onDispose { preferences.unregister(listener) }
    }
    val systemDark = isSystemInDarkTheme()
    val dark = darkOverride ?: when (preferences.themeMode) {
        AppPreferences.THEME_LIGHT -> false
        AppPreferences.THEME_DARK -> true
        else -> systemDark
    }
    val dynamic = dynamicOverride ?: preferences.dynamicColor
    val colors = remember(dark, dynamic, version) {
        if (dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            if (dark) DarkColors else LightColors
        }
    }
    MaterialTheme(colorScheme = colors, content = content)
}
