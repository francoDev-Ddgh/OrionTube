package com.oriontube.app.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.oriontube.app.R
import com.oriontube.app.ui.components.VideoCard
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.stream.NewPipeSource
import androidx.compose.material3.CircularProgressIndicator
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    viewModel: SearchViewModel = viewModel(),
) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf<String?>(null) }

    var videos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(submitted) {
        val q = submitted ?: return@LaunchedEffect
        loading = true
        error = null
        videos = emptyList()
        try { videos = NewPipeSource.search(q) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = "No se pudo buscar: ${e.localizedMessage ?: "error de red"}" }
        finally { loading = false }
    }

    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    fun submit(text: String) {
        val q = text.trim()
        if (q.isEmpty()) return
        query = q
        submitted = q
        viewModel.save(q)
        focusManager.clearFocus()
    }

    // Atrás desde los resultados vuelve a la lista de historial; luego sale de la pantalla.
    BackHandler(enabled = submitted != null) { submitted = null }

    LaunchedEffect(Unit) {
        if (submitted == null) focusRequester.requestFocus()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                title = {
                    TextField(
                        value = query,
                        onValueChange = {
                            query = it
                            submitted = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit(query) }),
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = {
                                    query = ""
                                    submitted = null
                                    focusRequester.requestFocus()
                                }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.clear),
                                    )
                                }
                            }
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                },
            )
        },
    ) { padding ->
        val results = submitted
        if (results != null) {
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
            ) {
                Text(
                    text = stringResource(R.string.search_results_for, results),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(16.dp),
                )
                when {
                    loading -> CircularProgressIndicator(Modifier.padding(16.dp))
                    error != null -> Text(error!!, modifier = Modifier.padding(16.dp))
                    videos.isEmpty() -> Text("Sin resultados", modifier = Modifier.padding(16.dp))
                    else -> LazyColumn { items(videos, key = { it.id }) { video -> VideoCard(video, onClick = { onVideoClick(video) }) } }
                }
            }
        } else {
            val filtered = history.filter { it.query.contains(query.trim(), ignoreCase = true) }
            Column(modifier = Modifier.padding(padding)) {
                if (history.isNotEmpty() && query.isBlank()) {
                    TextButton(
                        onClick = viewModel::clear,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) {
                        Text(stringResource(R.string.clear_history))
                    }
                }
                if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Text(
                            text = stringResource(R.string.search_history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(32.dp),
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.Top) {
                        items(filtered, key = { it.id }) { item ->
                            ListItem(
                                modifier = Modifier.clickable { submit(item.query) },
                                leadingContent = {
                                    Icon(Icons.Filled.History, contentDescription = null)
                                },
                                headlineContent = { Text(item.query) },
                                trailingContent = {
                                    IconButton(onClick = { viewModel.delete(item.id) }) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.clear),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
