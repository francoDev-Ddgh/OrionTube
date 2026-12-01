package com.oriontube.app.ui.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.imageLoader
import com.oriontube.app.R
import com.oriontube.app.data.feed.FeedCache
import com.oriontube.app.data.playback.PlaybackDatabase
import com.oriontube.app.data.search.SearchDatabase
import com.oriontube.app.data.settings.AppPreferences
import com.oriontube.app.data.stream.NewPipeSource
import com.oriontube.app.player.PlayerController
import com.oriontube.app.ui.downloads.FolderPicker
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSubScreen(@StringRes title: Int, onBack: () -> Unit, content: @Composable () -> Unit) {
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
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .fillMaxWidth(),
        ) {
            content()
        }
    }
}

private fun hasStorageAccess(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
    else ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
        PackageManager.PERMISSION_GRANTED

@Composable
fun DownloadSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("download-settings", Context.MODE_PRIVATE) }
    val defaultFolder = remember {
        java.io.File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "OrionTube",
        ).absolutePath
    }
    var folder by remember { mutableStateOf(prefs.getString("folder", defaultFolder) ?: defaultFolder) }
    var browse by remember { mutableStateOf(false) }
    var permission by remember { mutableStateOf(hasStorageAccess(context)) }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        permission = hasStorageAccess(context)
    }
    val legacyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permission = it
    }
    if (browse) {
        FolderPicker(folder, onDismiss = { browse = false }, onChoose = {
            folder = it
            prefs.edit().putString("folder", it).apply()
            browse = false
        })
    }
    SettingsSubScreen(R.string.settings_download, onBack) {
        ListItem(
            headlineContent = { Text("Carpeta de descargas") },
            supportingContent = { Text(folder) },
            modifier = Modifier.clickable {
                if (permission) browse = true else Toast.makeText(context, "Concede acceso a los archivos primero.", Toast.LENGTH_SHORT).show()
            },
        )
        TextButton(
            onClick = {
                if (permission) browse = true
                else if (Build.VERSION.SDK_INT >= 30) {
                    try {
                        settingsLauncher.launch(
                            Intent(
                                android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:${context.packageName}"),
                            )
                        )
                    } catch (_: Exception) {
                        settingsLauncher.launch(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                } else {
                    legacyLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) { Text(if (permission) "Elegir otra carpeta" else "Conceder acceso a archivos") }
        Text(
            "OrionTube conserva el acceso a todos los archivos porque descarga vídeos de YouTube en carpetas elegidas por ti. También puedes cambiar la carpeta al iniciar cada descarga.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
        ListItem(
            headlineContent = { Text("Descargas en segundo plano") },
            supportingContent = { Text("Se ofrece quitar la optimización de batería al iniciar la primera descarga.") },
        )
    }
}

@Composable
fun CacheSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    val diskSize = remember { runCatching { context.imageLoader.diskCache?.size ?: 0L }.getOrDefault(0L) }
    val memorySize = remember { runCatching { context.imageLoader.memoryCache?.size?.toLong() ?: 0L }.getOrDefault(0L) }
    fun mb(value: Long) = "%.1f MB".format(value / 1024.0 / 1024.0)
    SettingsSubScreen(R.string.settings_cache, onBack) {
        ListItem(
            headlineContent = { Text("Miniaturas y avatares") },
            supportingContent = {
                Text("Disco: ${mb(diskSize)} · Memoria: ${mb(memorySize)}")
            },
        )
        TextButton(
            onClick = {
                context.imageLoader.memoryCache?.clear()
                context.imageLoader.diskCache?.clear()
                message = "Caché de imágenes borrada."
            },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) { Text("Borrar caché de imágenes") }
        ListItem(
            headlineContent = { Text("Feed guardado") },
            supportingContent = { Text("Se usa para abrir Inicio al instante y sin conexión.") },
        )
        TextButton(
            onClick = {
                FeedCache(context).clear()
                message = "Feed guardado borrado."
            },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) { Text("Borrar feed guardado") }
        ListItem(
            headlineContent = { Text("Historial de búsquedas") },
            supportingContent = { Text("Las búsquedas se guardan solo en este dispositivo.") },
        )
        TextButton(
            onClick = {
                scope.launch {
                    SearchDatabase.get(context).searchHistoryDao().clear()
                }
                message = "Historial de búsquedas borrado."
            },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) { Text(stringResource(R.string.clear_history)) }
        ListItem(
            headlineContent = { Text("Progreso de reproducción") },
            supportingContent = { Text("Elimina «Continuar viendo» y los puntos de reanudación.") },
        )
        TextButton(
            onClick = {
                scope.launch {
                    PlaybackDatabase.get(context).progress().clear()
                }
                message = "Progreso de reproducción borrado."
            },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) { Text("Borrar progreso") }
        message?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.primary) }
    }
}

@Composable
fun ModesSettingsScreen(onBack: () -> Unit, controller: PlayerController) {
    val context = LocalContext.current
    val preferences = remember { AppPreferences(context) }
    var incognito by remember { mutableStateOf(preferences.incognito) }
    var autoplay by remember { mutableStateOf(controller.autoplayEnabled) }
    var sponsorBlock by remember { mutableStateOf(preferences.sponsorBlock) }
    SettingsSubScreen(R.string.settings_modes, onBack) {
        ListItem(
            headlineContent = { Text("Modo incógnito") },
            supportingContent = { Text("No guarda historial, búsquedas ni progreso de reproducción.") },
            trailingContent = {
                Switch(checked = incognito, onCheckedChange = {
                    incognito = it
                    preferences.incognito = it
                })
            },
        )
        ListItem(
            headlineContent = { Text("Reproducción automática") },
            supportingContent = { Text("Al terminar un vídeo continúa con el siguiente de la cola.") },
            trailingContent = {
                Switch(checked = autoplay, onCheckedChange = {
                    autoplay = it
                    controller.setAutoplay(it)
                })
            },
        )
        ListItem(
            headlineContent = { Text("SponsorBlock") },
            supportingContent = { Text("Salta patrocinios, introducciones y despedidas cuando hay datos disponibles.") },
            trailingContent = {
                Switch(checked = sponsorBlock, onCheckedChange = {
                    sponsorBlock = it
                    preferences.sponsorBlock = it
                })
            },
        )
        Text(
            "El modo incógnito no afecta a las descargas ni a las listas que crees manualmente.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
fun PersonalizationSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember { AppPreferences(context) }
    var mode by remember { mutableStateOf(preferences.themeMode) }
    var dynamic by remember { mutableStateOf(preferences.dynamicColor) }
    SettingsSubScreen(R.string.settings_personalization, onBack) {
        Text("Tema", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
        listOf(
            AppPreferences.THEME_SYSTEM to "Seguir al sistema",
            AppPreferences.THEME_LIGHT to "Claro",
            AppPreferences.THEME_DARK to "Oscuro",
        ).forEach { (value, label) ->
            ListItem(
                headlineContent = { Text(label) },
                leadingContent = {
                    RadioButton(selected = mode == value, onClick = {
                        mode = value
                        preferences.themeMode = value
                    })
                },
                modifier = Modifier.clickable {
                    mode = value
                    preferences.themeMode = value
                },
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ListItem(
                headlineContent = { Text("Colores dinámicos (Material You)") },
                supportingContent = { Text("Usa los colores del fondo de pantalla del dispositivo.") },
                trailingContent = {
                    Switch(checked = dynamic, onCheckedChange = {
                        dynamic = it
                        preferences.dynamicColor = it
                    })
                },
            )
        }
    }
}

@Composable
fun AccountSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember { AppPreferences(context) }
    var cookies by remember { mutableStateOf(preferences.cookies) }
    var saved by remember { mutableStateOf(false) }
    SettingsSubScreen(R.string.settings_account, onBack) {
        Text(
            "Pega la cabecera Cookie de una sesión de YouTube para acceder a contenido que requiere iniciar sesión (edad, países, suscripciones). Se guarda solo en este dispositivo.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp),
        )
        OutlinedTextField(
            value = cookies,
            onValueChange = { cookies = it; saved = false },
            label = { Text("Cookie de YouTube") },
            minLines = 4,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        RowButtons {
            Button(onClick = {
                preferences.cookies = cookies
                NewPipeSource.updateCookies(cookies)
                saved = true
            }) { Text("Guardar cookies") }
            TextButton(onClick = {
                cookies = ""
                preferences.cookies = ""
                NewPipeSource.updateCookies(null)
                saved = true
            }) { Text("Borrar") }
        }
        if (saved) {
            Text("Cookies actualizadas para las próximas peticiones.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.primary)
        }
        Text(
            "No se admite el inicio de sesión con contraseña ni OAuth. Si YouTube invalida la sesión, vuelve a copiar la cookie.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun RowButtons(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun ReportSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
    val diagnostics = remember(version) {
        "OrionTube $version\nAndroid ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n" +
            "${Build.MANUFACTURER} ${Build.MODEL}\nIdioma: ${java.util.Locale.getDefault().toLanguageTag()}"
    }
    SettingsSubScreen(R.string.settings_report, onBack) {
        Text(
            "Si algo falla, abre una incidencia con los datos técnicos. No incluyas cookies ni enlaces privados.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp),
        )
        Text(
            diagnostics,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(8.dp),
        )
        RowButtons {
            Button(onClick = {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/francoDev-Ddgh/OrionTube/issues/new"))
                try { context.startActivity(intent) } catch (_: Exception) {
                    Toast.makeText(context, "No se pudo abrir el navegador.", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Abrir incidencia") }
            TextButton(onClick = {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText("OrionTube diagnostics", diagnostics))
                Toast.makeText(context, "Datos copiados.", Toast.LENGTH_SHORT).show()
            }) { Text("Copiar datos") }
        }
    }
}
