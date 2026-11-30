package com.oriontube.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.oriontube.app.data.comments.CommentsPage
import com.oriontube.app.data.comments.CommentsSource
import com.oriontube.app.data.comments.ReadOnlyComment
import com.oriontube.app.ui.components.ChannelAvatar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page

@Composable
fun ReadOnlyComments(videoUrl: String) {
    var expanded by remember(videoUrl) { mutableStateOf(false) }
    var loaded by remember(videoUrl) { mutableStateOf(false) }
    var loading by remember(videoUrl) { mutableStateOf(false) }
    var disabled by remember(videoUrl) { mutableStateOf(false) }
    var error by remember(videoUrl) { mutableStateOf<String?>(null) }
    var comments by remember(videoUrl) { mutableStateOf<List<ReadOnlyComment>>(emptyList()) }
    var next by remember(videoUrl) { mutableStateOf<Page?>(null) }
    val scope = rememberCoroutineScope()
    fun load(page: Page? = null) {
        if (loading) return
        scope.launch {
            loading = true
            error = null
            try {
                val result: CommentsPage = if (page == null) CommentsSource.first(videoUrl) else CommentsSource.more(videoUrl, page)
                comments = if (page == null) result.comments else (comments + result.comments).distinctBy { it.id }
                disabled = result.disabled
                next = result.next
                loaded = true
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "No se pudieron cargar los comentarios." }
            finally { loading = false }
        }
    }
    Column(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.fillMaxWidth().clickable {
            expanded = !expanded
            if (expanded && !loaded && !loading) load()
        }.padding(14.dp)) {
            Text("Comentarios", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(if (expanded) "Cerrar" else "Ver", color = MaterialTheme.colorScheme.primary)
        }
        if (expanded) {
            Text("Solo lectura", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 14.dp))
            if (disabled) Text("Los comentarios no están disponibles para este vídeo.", modifier = Modifier.padding(14.dp))
            else if (loaded && comments.isEmpty()) Text("No hay comentarios disponibles.", modifier = Modifier.padding(14.dp))
            comments.forEach { comment ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    ChannelAvatar(comment.author, 32.dp, imageUrl = comment.avatar)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(listOf(comment.author, comment.date).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelMedium)
                        Text(comment.text, style = MaterialTheme.typography.bodyMedium)
                        if (comment.likes.isNotBlank()) Text("♥ ${comment.likes}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (loading) CircularProgressIndicator(Modifier.padding(14.dp))
            if (error != null) {
                Text(error!!, modifier = Modifier.padding(horizontal = 14.dp))
                TextButton(onClick = { load(if (loaded) next else null) }) { Text("Reintentar") }
            } else if (loaded && next != null && !loading) {
                TextButton(onClick = { next?.let { load(it) } }) { Text("Mostrar más") }
            }
        }
    }
}
