package com.oriontube.app.ui.channel

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.canonicalVideoUrl
import com.oriontube.app.data.channel.ChannelDetails
import com.oriontube.app.data.channel.ChannelSource
import com.oriontube.app.data.feed.FeedDatabase
import com.oriontube.app.data.rating.VideoRatingDatabase
import com.oriontube.app.ui.components.ChannelAvatar
import com.oriontube.app.ui.components.VideoCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(url: String, onBack: () -> Unit, onVideoClick: (VideoItem) -> Unit) {
    val context = LocalContext.current
    val dao = remember { FeedDatabase.get(context).feed() }
    val ratingDao = remember { VideoRatingDatabase.get(context).ratings() }
    val subscribed by remember(url) { dao.isSubscribed(url) }.collectAsState(initial = false)
    val ratings by remember { ratingDao.observeAll() }.collectAsState(initial = emptyList())
    val blocked = ratings.filter { it.rating == -1 }.map { canonicalVideoUrl(it.videoUrl) }.toSet()
    val scope = rememberCoroutineScope()
    var details by remember(url) { mutableStateOf<ChannelDetails?>(null) }
    var loading by remember(url) { mutableStateOf(true) }
    var error by remember(url) { mutableStateOf<String?>(null) }
    var expanded by remember(url) { mutableStateOf(false) }
    var retry by remember(url) { mutableStateOf(0) }
    LaunchedEffect(url, retry) {
        loading = true
        error = null
        try { details = ChannelSource.load(url) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "No se pudo cargar el canal. Revisa tu conexión." }
        finally { loading = false }
    }
    Scaffold(topBar = { TopAppBar(title = { Text(details?.name ?: "Canal") }, navigationIcon = {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás") }
    }) }) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            if (loading) item { CircularProgressIndicator(Modifier.padding(20.dp)) }
            if (error != null) item {
                Text(error!!, modifier = Modifier.padding(16.dp))
                TextButton(onClick = { retry++ }) { Text("Reintentar") }
            }
            details?.let { channel ->
                if (channel.banner != null) item {
                    AsyncImage(model = channel.banner, contentDescription = null,
                        modifier = Modifier.fillMaxWidth().aspectRatio(4f), contentScale = ContentScale.Crop)
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ChannelAvatar(channel.name, 64.dp, imageUrl = channel.avatar)
                        Column(Modifier.weight(1f)) {
                            Text(channel.name, style = MaterialTheme.typography.titleLarge)
                            if (channel.subscribers >= 0) Text("${channel.subscribers} suscriptores", style = MaterialTheme.typography.bodySmall)
                        }
                        if (subscribed) FilledTonalButton(onClick = { scope.launch { dao.toggleSubscription(url, channel.name) } }) { Text("Suscrito") }
                        else Button(onClick = { scope.launch { dao.toggleSubscription(url, channel.name) } }) { Text("Suscribirse") }
                    }
                }
                if (channel.description.isNotBlank()) item {
                    Text(channel.description, maxLines = if (expanded) Int.MAX_VALUE else 3,
                        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium)
                }
                item { Text("Vídeos", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp)) }
                val videos = channel.videos.filterNot { canonicalVideoUrl(it.id) in blocked }
                if (videos.isEmpty()) item { Text("No hay vídeos disponibles.", modifier = Modifier.padding(16.dp)) }
                items(videos, key = { canonicalVideoUrl(it.id) }) { video ->
                    VideoCard(video, onClick = { onVideoClick(video) })
                }
            }
        }
    }
}
