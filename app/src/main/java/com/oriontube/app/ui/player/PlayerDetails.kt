package com.oriontube.app.ui.player

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.PlaylistAdd
import com.oriontube.app.MainActivity
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oriontube.app.R
import com.oriontube.app.data.rating.VideoRatingDatabase
import com.oriontube.app.data.feed.FeedDatabase
import com.oriontube.app.data.saved.SavedRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.canonicalVideoUrl
import com.oriontube.app.data.feed.ChannelSubscription
import com.oriontube.app.data.feed.FeedSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import com.oriontube.app.player.PlayerController
import com.oriontube.app.ui.downloads.DownloadDialog
import com.oriontube.app.ui.components.ChannelAvatar
import com.oriontube.app.ui.components.VideoCard

@Composable
fun PlayerDetails(
    item: VideoItem,
    controller: PlayerController,
    onChannelClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var titleExpanded by remember(item.id) { mutableStateOf(false) }
    var showDownload by remember(item.id) { mutableStateOf(false) }
    var showPlaylist by remember(item.id) { mutableStateOf(false) }
    if (showDownload) DownloadDialog(item) { showDownload = false }
    if (showPlaylist) PlaylistDialog(item, onDismiss = { showPlaylist = false })
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedRepository = remember(context.applicationContext) { SavedRepository(context) }
    val savedFlow = remember(item.id) { savedRepository.isSaved(item.id) }
    val isSaved by savedFlow.collectAsState(initial = false)
    val feedDao = remember(context.applicationContext) { FeedDatabase.get(context).feed() }
    val channelUrl = item.channelUrl.orEmpty()
    val subscriptionFlow = remember(channelUrl) { feedDao.isSubscribed(channelUrl) }
    val subscribed by key(channelUrl) { subscriptionFlow.collectAsState(initial = false) }
    fun toggleSubscription() {
        if (channelUrl.isBlank()) return
        scope.launch {
            try { feedDao.toggleSubscription(channelUrl, item.channel) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { Toast.makeText(context, "No se pudo guardar la suscripción", Toast.LENGTH_SHORT).show() }
        }
    }
    val dao = remember(context.applicationContext) { VideoRatingDatabase.get(context).ratings() }
    val ratingFlow = remember(item.id) { dao.observe(item.id) }
    val rating by key(item.id) { ratingFlow.collectAsState(initial = null) }
    fun vote(value: Int) {
        scope.launch {
            try { dao.toggle(item.id, value) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { Toast.makeText(context, R.string.player_rating_error, Toast.LENGTH_SHORT).show() }
        }
    }
    val history by remember(feedDao) { feedDao.observeHistory() }.collectAsState(initial = emptyList())
    val subscriptions by remember(feedDao) { feedDao.observeSubscriptions() }.collectAsState(initial = emptyList())
    val ratings by remember(dao) { dao.observeAll() }.collectAsState(initial = emptyList())
    val liked = ratings.filter { it.rating == 1 }.map { canonicalVideoUrl(it.videoUrl) }.toSet()
    val blocked = ratings.filter { it.rating == -1 }.map { canonicalVideoUrl(it.videoUrl) }.toSet()
    val channels = (listOfNotNull(channelUrl.takeIf { it.isNotBlank() }?.let { ChannelSubscription(it, item.channel, 0) }) +
        subscriptions + history.filter { canonicalVideoUrl(it.videoUrl) in liked && it.channelUrl.isNotBlank() }
            .map { ChannelSubscription(it.channelUrl, it.channelName, 0) })
        .distinctBy { it.channelUrl }.take(4)
    var channelResults by remember(item.id) { mutableStateOf<List<List<VideoItem>>>(emptyList()) }
    LaunchedEffect(item.id, channels) {
        channelResults = coroutineScope {
            channels.map { channel -> async {
                try { FeedSource.channelVideos(channel) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { emptyList() }
            } }.awaitAll()
        }
    }
    val fromVideo = controller.streamOptions?.related.orEmpty()
    val related = mixRecommendations(item.id, blocked, listOf(fromVideo) + channelResults)

    LazyColumn(
        modifier = modifier,
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
    ) {
        // Título + vistas
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { titleExpanded = !titleExpanded }
                    .padding(12.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = if (titleExpanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${item.views} · ${item.published} ${stringResource(R.string.player_more_text)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Canal + suscribirse
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChannelAvatar(item.channel, 40.dp, modifier = Modifier.clickable(enabled = channelUrl.isNotBlank()) { onChannelClick(channelUrl) }, imageUrl = item.channelAvatarUrl)
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(enabled = channelUrl.isNotBlank()) { onChannelClick(channelUrl) }
                        .padding(horizontal = 12.dp),
                ) {
                    Text(
                        text = item.channel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.subscribers,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (subscribed) {
                    FilledTonalButton(onClick = { toggleSubscription() }, enabled = channelUrl.isNotBlank()) {
                        Text(stringResource(R.string.player_subscribed))
                    }
                } else {
                    Button(onClick = { toggleSubscription() }, enabled = channelUrl.isNotBlank()) {
                        Text(stringResource(R.string.player_subscribe))
                    }
                }
            }
        }

        // Acciones: me gusta / no me gusta, compartir, descargar, guardar
        item {
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier
                            .selectable(selected = rating == 1, role = Role.Button, onClick = { vote(1) })
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (rating == 1) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, contentDescription = null, tint = if (rating == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.player_like), style = MaterialTheme.typography.labelLarge)
                    }
                    Box(
                        Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    Icon(
                        if (rating == -1) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                        contentDescription = stringResource(R.string.player_dislike),
                        tint = if (rating == -1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .selectable(selected = rating == -1, role = Role.Button, onClick = { vote(-1) })
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .size(20.dp),
                    )
                }
                ActionPill(Icons.Outlined.Share, stringResource(R.string.player_share)) {
                    try {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, item.id)
                        }
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.player_share)))
                    } catch (e: ActivityNotFoundException) {
                        Toast.makeText(context, R.string.player_share_error, Toast.LENGTH_SHORT).show()
                    }
                }
                ActionPill(Icons.Outlined.Headphones, if (controller.isAudioOnly) "Vídeo" else "Audio") {
                    if (controller.isAudioOnly) controller.updateAudioOnly(false)
                    else (context as? MainActivity)?.playAudioInBackground()
                }
                ActionPill(Icons.Outlined.Download, stringResource(R.string.player_download)) { showDownload = true }
                ActionPill(
                    if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    stringResource(if (isSaved) R.string.player_saved else R.string.player_save),
                ) {
                    scope.launch {
                        try {
                            savedRepository.toggle(item)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            Toast.makeText(context, R.string.player_save_error, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                ActionPill(Icons.Outlined.PlaylistAdd, stringResource(R.string.playlists_add)) { showPlaylist = true }
            }
        }

        if (controller.chapters.isNotEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Text(
                        stringResource(R.string.player_chapters),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        controller.chapters.forEach { chapter ->
                            AssistChip(
                                onClick = { controller.seekToChapter(chapter) },
                                label = { Text(chapter.title) },
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(stringResource(R.string.player_local_rating), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
        }

        item { ReadOnlyComments(item.id) }
        if (related.isNotEmpty()) item {
            Text("Para seguir viendo", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
        }

        // Relacionados
        items(related, key = { it.id }) { video ->
            VideoCard(item = video, onClick = { controller.open(video, related) })
        }
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit = {},
) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}
