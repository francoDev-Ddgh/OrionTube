package com.oriontube.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.oriontube.app.R
import com.oriontube.app.ui.components.ComingSoonContent

// Cada apartado es una pantalla independiente; hoy comparten plantilla "Próximamente".

@Composable
fun StreamingSettingsScreen(onBack: () -> Unit) =
    SettingsSubScreen(R.string.settings_streaming, onBack)

@Composable
fun DownloadSettingsScreen(onBack: () -> Unit) =
    SettingsSubScreen(R.string.settings_download, onBack)

@Composable
fun CacheSettingsScreen(onBack: () -> Unit) =
    SettingsSubScreen(R.string.settings_cache, onBack)

@Composable
fun ModesSettingsScreen(onBack: () -> Unit) =
    SettingsSubScreen(R.string.settings_modes, onBack)

@Composable
fun PersonalizationSettingsScreen(onBack: () -> Unit) =
    SettingsSubScreen(R.string.settings_personalization, onBack)

@Composable
fun ReportSettingsScreen(onBack: () -> Unit) =
    SettingsSubScreen(R.string.settings_report, onBack)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSubScreen(@StringRes title: Int, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        ComingSoonContent(Modifier.padding(padding))
    }
}
