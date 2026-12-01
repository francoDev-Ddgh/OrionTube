package com.oriontube.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.oriontube.app.R
import com.oriontube.app.navigation.Routes

private data class SettingsEntry(
    val route: String,
    @StringRes val title: Int,
    val icon: ImageVector,
)

private val entries = listOf(
    SettingsEntry(Routes.SETTINGS_STREAMING, R.string.settings_streaming, Icons.Outlined.PlayCircle),
    SettingsEntry(Routes.SETTINGS_DOWNLOAD, R.string.settings_download, Icons.Outlined.Download),
    SettingsEntry(Routes.SETTINGS_CACHE, R.string.settings_cache, Icons.Outlined.Storage),
    SettingsEntry(Routes.SETTINGS_MODES, R.string.settings_modes, Icons.Outlined.Tune),
    SettingsEntry(Routes.SETTINGS_PERSONALIZATION, R.string.settings_personalization, Icons.Outlined.Palette),
    SettingsEntry(Routes.SETTINGS_ACCOUNT, R.string.settings_account, Icons.Outlined.AccountCircle),
    SettingsEntry(Routes.SETTINGS_REPORT, R.string.settings_report, Icons.Outlined.BugReport),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onNavigate: (String) -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.settings_title)) }) },
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding)) {
            items(entries, key = { it.route }) { entry ->
                ListItem(
                    modifier = Modifier.clickable { onNavigate(entry.route) },
                    leadingContent = {
                        Icon(
                            imageVector = entry.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    headlineContent = { Text(stringResource(entry.title)) },
                    trailingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                        )
                    },
                )
            }
        }
    }
}
