package com.oriontube.app.ui.library

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oriontube.app.R
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.feed.FeedDatabase
import com.oriontube.app.ui.components.VideoCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(onVideoClick: (VideoItem) -> Unit) {
    val context = LocalContext.current
    val dao = remember(context.applicationContext) { FeedDatabase.get(context).feed() }
    val subscriptions by dao.observeSubscriptions().collectAsStateWithLifecycle(initialValue = emptyList())
    val history by dao.observeHistory().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.library_title)) }) }) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            item { Text("Suscripciones locales", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp)) }
            if (subscriptions.isEmpty()) item { Text("Aún no sigues ningún canal.", modifier = Modifier.padding(16.dp)) }
            items(subscriptions, key = { it.channelUrl }) { channel ->
                ListItem(headlineContent = { Text(channel.name) }, trailingContent = {
                    TextButton(onClick = { scope.launch { dao.toggleSubscription(channel.channelUrl, channel.name) } }) { Text("Dejar de seguir") }
                })
            }
            item { Text("Historial", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp)) }
            val watched = history.filter { it.viewedAt > 0 }
            if (watched.isEmpty()) item { Text("Aún no hay videos en el historial.", modifier = Modifier.padding(16.dp)) }
            items(watched, key = { it.videoUrl }) { entry ->
                val video = entry.toVideo()
                VideoCard(video, onClick = { onVideoClick(video) })
            }
        }
    }
}
