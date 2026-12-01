package com.oriontube.app.ui.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.oriontube.app.R
import com.oriontube.app.data.VideoItem
import com.oriontube.app.download.DownloadDatabase
import com.oriontube.app.download.DownloadService
import com.oriontube.app.download.downloadPercent
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(onPlay: (VideoItem, String) -> Unit) {
    val context = LocalContext.current
    val dao = remember { DownloadDatabase.get(context).tasks() }
    val tasks by remember { dao.observe() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var actionError by remember { mutableStateOf<String?>(null) }
    fun action(id: String, state: String) {
        scope.launch {
            try {
                if (dao.userState(id, state) > 0) DownloadService.wake(context, id)
            } catch (e: Exception) { actionError = e.localizedMessage ?: "No se pudo actualizar la descarga." }
        }
    }
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.downloads_title)) }) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            if (tasks.isEmpty()) item { Text(stringResource(R.string.downloads_empty), Modifier.padding(20.dp)) }
            actionError?.let { message -> item { Text(message, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) } }
            items(tasks, key = { it.id }) { task ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        AsyncImage(
                            model = task.thumbnailUrl,
                            contentDescription = task.title,
                            modifier = Modifier
                                .width(120.dp)
                                .height(68.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop,
                            placeholder = painterResource(R.drawable.ic_placeholder_video),
                            error = painterResource(R.drawable.ic_placeholder_video),
                        )
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(task.title, style = MaterialTheme.typography.titleMedium)
                            Text(task.label, style = MaterialTheme.typography.bodySmall)
                            Text(stateLabel(task.state), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    val percent = downloadPercent(task.doneBytes, task.totalBytes, task.state == "done")
                    if (percent == null && task.doneBytes > 0) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    } else {
                        LinearProgressIndicator(progress = { (percent ?: 0) / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                    val multipleTracks = task.videoId != null && task.audioId != null
                    val prefix = if (multipleTracks) "Pista actual: " else ""
                    val progressText = when {
                        task.state == "done" -> "100%"
                        percent != null -> "$prefix$percent% · ${task.doneBytes / 1024 / 1024} / ${task.totalBytes / 1024 / 1024} MiB"
                        task.doneBytes == 0L -> "${prefix}0% · Calculando tamaño…"
                        else -> "$prefix${task.doneBytes / 1024 / 1024} MiB · Tamaño desconocido"
                    }
                    Text(progressText, style = MaterialTheme.typography.bodySmall)
                    task.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    task.outputPath?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (task.state == "done" && task.outputPath != null) {
                            TextButton(onClick = {
                                val path = task.outputPath
                                if (path != null && File(path).exists()) onPlay(task.toVideo(), path)
                                else actionError = "El archivo ya no existe en esa carpeta."
                            }) { Text(stringResource(R.string.downloads_play)) }
                        }
                        if (task.state in listOf("queued", "running", "waiting")) TextButton(onClick = { action(task.id, "paused") }) { Text(stringResource(R.string.downloads_pause)) }
                        if (task.state in listOf("paused", "failed")) TextButton(onClick = { action(task.id, "queued") }) { Text(stringResource(R.string.downloads_resume)) }
                        if (task.state !in listOf("done", "cancelled")) TextButton(onClick = { action(task.id, "cancelled") }) { Text(stringResource(R.string.downloads_cancel)) }
                        if (task.state in listOf("done", "failed", "cancelled")) {
                            TextButton(onClick = {
                                scope.launch {
                                    task.outputPath?.let { runCatching { File(it).delete() } }
                                    dao.delete(task.id)
                                }
                            }) { Text(stringResource(R.string.delete)) }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

private fun stateLabel(state: String): String = when (state) {
    "queued" -> "En cola"
    "running" -> "Descargando"
    "waiting" -> "Esperando conexión"
    "paused" -> "Pausada"
    "failed" -> "Error"
    "done" -> "Completada"
    else -> "Cancelando"
}
