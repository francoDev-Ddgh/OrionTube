package com.oriontube.app.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oriontube.app.R
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.oriontube.app.data.canonicalVideoUrl
import com.oriontube.app.data.VideoItem
import com.oriontube.app.ui.components.VideoCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onSearchClick: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    viewModel: HomeViewModel = viewModel(),
) {
    val ratings by viewModel.ratings.collectAsStateWithLifecycle()
    val blocked = ratings.filter { it.rating == -1 }.map { canonicalVideoUrl(it.videoUrl) }.toSet()
    val displayed = viewModel.videos.filterNot { canonicalVideoUrl(it.id) in blocked }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.SmartDisplay,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Actualizar Inicio")
                    }
                    IconButton(onClick = onSearchClick) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = stringResource(R.string.search),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (viewModel.loading) CircularProgressIndicator(Modifier.padding(16.dp))
            viewModel.error?.let { message ->
                Text(message, modifier = Modifier.padding(horizontal = 16.dp))
                TextButton(onClick = viewModel::refresh) { Text("Reintentar") }
            }
            if (!viewModel.loading && displayed.isEmpty()) {
                Text("No hay videos para mostrar. Busca y mira videos o suscríbete a canales para personalizar Inicio.",
                    modifier = Modifier.padding(24.dp))
            }
            LazyColumn {
                items(displayed, key = { canonicalVideoUrl(it.id) }) { video ->
                    VideoCard(item = video, onClick = { onVideoClick(video) })
                }
            }
        }
    }
}
