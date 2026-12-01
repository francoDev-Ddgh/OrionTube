package com.oriontube.app.ui.player

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import kotlinx.coroutines.launch

@Composable
fun PlaylistDialog(item: VideoItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val repository = remember(context.applicationContext) { PlaylistRepository(context) }
    val playlists by repository.observeSummaries().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.playlists_add)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (playlists.isEmpty()) {
                    Text(
                        stringResource(R.string.playlists_empty),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(8.dp),
                    )
                }
                playlists.forEach { playlist ->
                    ListItem(
                        headlineContent = { Text(playlist.name) },
                        supportingContent = {
                            Text(stringResource(R.string.playlists_count, playlist.itemCount))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch {
                                    repository.add(playlist.id, item)
                                    Toast.makeText(context, R.string.playlists_added, Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                }
                            },
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.playlists_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val title = name.trim()
                        scope.launch {
                            val id = repository.create(title)
                            repository.add(id, item)
                            Toast.makeText(context, R.string.playlists_added, Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    },
                ) { Text(stringResource(R.string.playlists_create_and_add)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
