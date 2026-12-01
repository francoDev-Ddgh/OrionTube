package com.oriontube.app.ui.playlist

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oriontube.app.R
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.playlists.PlaylistRepository
import com.oriontube.app.ui.components.VideoCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistScreen(
    playlistId: Long,
    onBack: () -> Unit,
    onPlay: (List<VideoItem>, Int) -> Unit,
) {
    val context = LocalContext.current
    val repository = remember(context.applicationContext) { PlaylistRepository(context) }
    val playlist by repository.observePlaylist(playlistId).collectAsStateWithLifecycle(initialValue = null)
    val entries by repository.observeItems(playlistId).collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val videos = entries.map { it.toVideo() }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.playlists_delete)) },
            text = { Text(stringResource(R.string.playlists_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        repository.delete(playlistId)
                        confirmDelete = false
                        onBack()
                    }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(playlist?.name ?: stringResource(R.string.playlists_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (playlist != null) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.playlists_delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            item {
                Button(
                    onClick = { onPlay(videos, 0) },
                    enabled = videos.isNotEmpty(),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Text(stringResource(R.string.playlists_play_all))
                }
            }
            if (videos.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.playlists_empty_detail),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            itemsIndexed(videos, key = { _, video -> video.id }) { index, video ->
                VideoCard(
                    item = video,
                    onClick = { onPlay(videos, index) },
                    trailing = {
                        IconButton(onClick = {
                            scope.launch { repository.remove(playlistId, video.id) }
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.library_remove))
                        }
                    },
                )
            }
        }
    }
}
