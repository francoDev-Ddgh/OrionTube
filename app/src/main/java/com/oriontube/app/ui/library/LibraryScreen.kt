package com.oriontube.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.oriontube.app.data.canonicalVideoUrl
import com.oriontube.app.data.feed.FeedDatabase
import com.oriontube.app.data.playback.PlaybackDatabase
import com.oriontube.app.data.playlists.PlaylistRepository
import com.oriontube.app.data.saved.SavedRepository
import com.oriontube.app.ui.components.VideoCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onVideoClick: (VideoItem) -> Unit,
    onPlaylistClick: (Long) -> Unit,
) {
    val context = LocalContext.current
    val dao = remember(context.applicationContext) { FeedDatabase.get(context).feed() }
    val progressDao = remember(context.applicationContext) { PlaybackDatabase.get(context).progress() }
    val savedRepository = remember(context.applicationContext) { SavedRepository(context) }
    val playlistRepository = remember(context.applicationContext) { PlaylistRepository(context) }
    val subscriptions by dao.observeSubscriptions().collectAsStateWithLifecycle(initialValue = emptyList())
    val history by dao.observeHistory().collectAsStateWithLifecycle(initialValue = emptyList())
    val progress by progressDao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val saved by savedRepository.observe().collectAsStateWithLifecycle(initialValue = emptyList())
    val playlists by playlistRepository.observeSummaries().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val continueWatching = progress.mapNotNull { entry ->
        val watched = history.firstOrNull { canonicalVideoUrl(it.videoUrl) == entry.videoUrl } ?: return@mapNotNull null
        val fraction = if (entry.durationMs > 0) entry.positionMs.toFloat() / entry.durationMs else 0f
        if (fraction !in 0.02f..0.95f) null else watched.toVideo() to fraction
    }.distinctBy { it.first.id }.take(8)

    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text(stringResource(R.string.playlists_new)) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text(stringResource(R.string.playlists_name)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newPlaylistName.isNotBlank(),
                    onClick = {
                        val name = newPlaylistName.trim()
                        scope.launch {
                            playlistRepository.create(name)
                            newPlaylistName = ""
                            showCreatePlaylist = false
                        }
                    },
                ) { Text(stringResource(R.string.playlists_create)) }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.library_title)) }) }) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            if (continueWatching.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.library_continue)) }
                items(continueWatching, key = { it.first.id }) { (video, fraction) ->
                    VideoCard(video, onClick = { onVideoClick(video) }, progress = fraction)
                }
            }

            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SectionTitle(stringResource(R.string.library_saved))
                    TextButton(onClick = { showCreatePlaylist = true }) {
                        Icon(Icons.Outlined.PlaylistAdd, contentDescription = null)
                        Text(stringResource(R.string.playlists_new))
                    }
                }
            }
            if (saved.isEmpty()) {
                item { EmptyText(stringResource(R.string.library_saved_empty)) }
            } else {
                items(saved, key = { it.videoUrl }) { entry ->
                    VideoCard(
                        item = entry.toVideo(),
                        onClick = { onVideoClick(entry.toVideo()) },
                        trailing = {
                            IconButton(onClick = {
                                scope.launch { savedRepository.remove(entry.videoUrl) }
                            }) {
                                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.library_remove))
                            }
                        },
                    )
                }
            }

            item { SectionTitle(stringResource(R.string.playlists_title)) }
            if (playlists.isEmpty()) {
                item { EmptyText(stringResource(R.string.playlists_empty)) }
            } else {
                items(playlists, key = { it.id }) { playlist ->
                    ListItem(
                        modifier = Modifier.clickable { onPlaylistClick(playlist.id) },
                        headlineContent = { Text(playlist.name) },
                        supportingContent = {
                            Text(stringResource(R.string.playlists_count, playlist.itemCount))
                        },
                    )
                }
            }

            item { SectionTitle(stringResource(R.string.library_subscriptions)) }
            if (subscriptions.isEmpty()) item { EmptyText(stringResource(R.string.library_subscriptions_empty)) }
            items(subscriptions, key = { it.channelUrl }) { channel ->
                ListItem(headlineContent = { Text(channel.name) }, trailingContent = {
                    TextButton(onClick = {
                        scope.launch { dao.toggleSubscription(channel.channelUrl, channel.name) }
                    }) { Text(stringResource(R.string.library_unsubscribe)) }
                })
            }

            item { SectionTitle(stringResource(R.string.library_history)) }
            val watched = history.filter { it.viewedAt > 0 }
            if (watched.isEmpty()) item { EmptyText(stringResource(R.string.library_history_empty)) }
            items(watched, key = { it.videoUrl }) { entry ->
                val video = entry.toVideo()
                VideoCard(video, onClick = { onVideoClick(video) })
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun EmptyText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}
