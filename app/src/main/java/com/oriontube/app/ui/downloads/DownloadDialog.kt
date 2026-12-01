package com.oriontube.app.ui.downloads

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.widget.Toast
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.oriontube.app.data.VideoItem
import com.oriontube.app.download.*
import com.oriontube.app.ui.components.MenuChoice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private fun allowed(context: Context): Boolean = if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
    else ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

@Composable
fun DownloadDialog(item: VideoItem, dismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("download-settings", 0) }
    val defaultFolder = remember { File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "OrionTube").absolutePath }
    var folder by remember { mutableStateOf(prefs.getString("folder", defaultFolder) ?: defaultFolder) }
    var browse by remember { mutableStateOf(false) }
    var batteryPrompt by remember { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    var choices by remember(item.id) { mutableStateOf<List<DownloadChoice>>(emptyList()) }
    var selected by remember(item.id) { mutableStateOf<DownloadChoice?>(null) }
    var mode by remember { mutableStateOf("video") }
    var selectedAudio by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var permission by remember { mutableStateOf(allowed(context)) }
    val scope = rememberCoroutineScope()
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { permission = allowed(context) }
    val legacyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permission = it }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(item.id) {
        try { choices = downloadSources(item.id).choices }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "No se pudieron consultar los formatos de descarga." }
        finally { loading = false }
    }
    LaunchedEffect(choices, mode) { selected = choices.firstOrNull { it.mode == mode } }
    LaunchedEffect(selected) { selectedAudio = selected?.audioId }
    fun startDownload(requestBatteryExemption: Boolean) {
        val choice = selected ?: return
        if (starting) return
        starting = true
        scope.launch {
            try {
                val directory = File(folder)
                if (!directory.exists() && !directory.mkdirs()) throw IllegalStateException("No se pudo crear la carpeta")
                if (!directory.isDirectory || !directory.canWrite()) throw IllegalStateException("No se puede escribir en esta carpeta")
                val compatibleAudio = choices.firstOrNull { it.mode == "audio" && it.container == choice.container && it.audioId == selectedAudio }?.audioId
                val task = DownloadTask(UUID.randomUUID().toString(), item.id, item.title, folder, choice.mode,
                    choice.videoId, if (choice.mode == "video" && choice.audioId != null) (compatibleAudio ?: choice.audioId) else choice.audioId,
                    choice.label, item.thumbnailUrl, videoOnly = choice.videoOnly)
                DownloadDatabase.get(context).tasks().insert(task)
                DownloadService.wake(context)
                if (batteryPrompt) prefs.edit().putBoolean("battery_prompt_asked", true).apply()
                if (requestBatteryExemption) {
                    try {
                        context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:${context.packageName}")))
                    } catch (_: Exception) {
                        Toast.makeText(context, "No se pudo abrir el ajuste de batería. La descarga continuará igualmente.", Toast.LENGTH_LONG).show()
                    }
                }
                dismiss()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.localizedMessage ?: "No se pudo iniciar la descarga"; batteryPrompt = false }
            finally { starting = false }
        }
    }
    if (batteryPrompt) AlertDialog(onDismissRequest = { batteryPrompt = false },
        title = { Text("Permitir descargas en segundo plano") },
        text = { Text("Puedes quitar la optimización de batería para reducir las interrupciones de las descargas. Es opcional: si no lo permites, la descarga también comenzará, aunque Android podría pausarla.") },
        confirmButton = { TextButton(enabled = !starting, onClick = { startDownload(true) }) { Text("Solicitar") } },
        dismissButton = { TextButton(enabled = !starting, onClick = { startDownload(false) }) { Text("Ahora no") } })
    else if (browse) FolderPicker(folder, onDismiss = { browse = false }, onChoose = {
        folder = it; prefs.edit().putString("folder", it).apply(); browse = false
    })
    else AlertDialog(onDismissRequest = dismiss, title = { Text("Descargar") }, text = {
        Column(Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState())) {
            Text(item.title, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Row {
                FilterChip(selected = mode == "video", onClick = { mode = "video" }, label = { Text("Vídeo") })
                Spacer(Modifier.width(8.dp))
                FilterChip(selected = mode == "audio", onClick = { mode = "audio" }, label = { Text("Solo audio") })
            }
            if (loading) CircularProgressIndicator(Modifier.padding(12.dp))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            val filtered = choices.filter { it.mode == mode }
            if (!loading && error == null && filtered.isEmpty()) Text("No hay pistas compatibles disponibles para descargar. Prueba a actualizar el vídeo o revisa las cookies de la cuenta.")
            filtered.forEach { choice -> MenuChoice(choice.label, selected == choice) { selected = choice } }
            if (mode == "video" && selected?.audioId != null) {
                Text("Pista de audio", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                choices.filter { it.mode == "audio" && it.container == selected?.container }.forEach { audio ->
                    MenuChoice(audio.label, selectedAudio == audio.audioId) { selectedAudio = audio.audioId }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Carpeta: $folder", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { if (permission) browse = true else error = "Concede acceso a los archivos para elegir una carpeta." }) { Text("Elegir carpeta") }
            if (!permission) {
                Text("Para guardar en carpetas elegidas por ti, activa el acceso a todos los archivos.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    if (Build.VERSION.SDK_INT >= 30) {
                        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                        try { permissionLauncher.launch(intent) }
                        catch (_: Exception) { permissionLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                    } else legacyLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }) { Text("Conceder acceso") }
            }
        }
    }, confirmButton = {
        TextButton(enabled = selected != null && permission && !starting, onClick = {
            val power = context.getSystemService(PowerManager::class.java)
            if (!prefs.getBoolean("battery_prompt_asked", false) && !power.isIgnoringBatteryOptimizations(context.packageName))
                batteryPrompt = true
            else startDownload(false)
        }) { Text("Descargar") }
    }, dismissButton = { TextButton(onClick = dismiss) { Text("Cancelar") } })
}

@Composable
internal fun FolderPicker(initial: String, onDismiss: () -> Unit, onChoose: (String) -> Unit) {
    var current by remember {
        val initialFile = File(initial)
        mutableStateOf(if (initialFile.isDirectory) initialFile else Environment.getExternalStorageDirectory())
    }
    val children = remember(current) { current.listFiles()?.filter { it.isDirectory && it.canRead() }?.sortedBy { it.name.lowercase() }.orEmpty() }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Elegir carpeta") }, text = {
        Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
            Text(current.absolutePath, style = MaterialTheme.typography.bodySmall)
            current.parentFile?.takeIf { it.absolutePath.startsWith("/storage") }?.let { parent ->
                ListItem(headlineContent = { Text("..") }, modifier = Modifier.clickable { current = parent },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent))
            }
            children.forEach { child ->
                ListItem(headlineContent = { Text(child.name) }, modifier = Modifier.clickable { current = child },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent))
            }
            if (children.isEmpty()) Text("No hay carpetas accesibles aquí.", modifier = Modifier.padding(12.dp))
        }
    }, confirmButton = { TextButton(onClick = { onChoose(current.absolutePath) }) { Text("Usar esta carpeta") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}
