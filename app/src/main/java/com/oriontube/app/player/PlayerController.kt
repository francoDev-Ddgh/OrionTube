package com.oriontube.app.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.oriontube.app.data.DemoVideos
import com.oriontube.app.data.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Estado del reproductor. Hoy la reproducción es simulada (UI); luego se conecta a Media3.
 */
@Stable
class PlayerController(private val scope: CoroutineScope) {

    var current by mutableStateOf<VideoItem?>(null)
        private set

    var isPlaying by mutableStateOf(false)
        private set

    var positionMs by mutableLongStateOf(0L)
        private set

    var isFullscreen by mutableStateOf(false)
        private set

    /** 1f = reproductor expandido, 0f = mini reproductor. */
    val progress = Animatable(1f)

    private val durationMs: Long get() = current?.durationMs ?: 0L

    fun open(item: VideoItem) {
        scope.launch {
            if (current == null) progress.snapTo(0f)
            switchTo(item)
            progress.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
    }

    private fun switchTo(item: VideoItem) {
        current = item
        positionMs = 0L
        isPlaying = true
    }

    fun expand() {
        scope.launch { progress.animateTo(1f, tween(280, easing = FastOutSlowInEasing)) }
    }

    fun minimize() {
        isFullscreen = false
        scope.launch { progress.animateTo(0f, tween(280, easing = FastOutSlowInEasing)) }
    }

    fun close() {
        isPlaying = false
        isFullscreen = false
        current = null
    }

    fun setFullscreen(value: Boolean) {
        isFullscreen = value
    }

    fun togglePlay() {
        if (!isPlaying && positionMs >= durationMs) positionMs = 0L
        isPlaying = !isPlaying
    }

    fun seekTo(ms: Long) {
        positionMs = ms.coerceIn(0L, durationMs)
    }

    fun seekBy(deltaMs: Long) = seekTo(positionMs + deltaMs)

    fun playNext() {
        val list = DemoVideos.all
        val i = list.indexOfFirst { it.id == current?.id }
        switchTo(list[(i + 1) % list.size])
    }

    fun playPrevious() {
        if (positionMs > 3_000L) {
            seekTo(0L)
            return
        }
        val list = DemoVideos.all
        val i = list.indexOfFirst { it.id == current?.id }
        switchTo(list[(i - 1 + list.size) % list.size])
    }

    /** Llamado por el reloj simulado mientras "reproduce". */
    internal fun advance(ms: Long) {
        if (!isPlaying) return
        positionMs = (positionMs + ms).coerceAtMost(durationMs)
        if (positionMs >= durationMs) isPlaying = false
    }

    // ---- Gestos de arrastre vertical (minimizar / expandir) ----

    fun dragBy(deltaFraction: Float) {
        scope.launch {
            progress.snapTo((progress.value + deltaFraction).coerceIn(0f, 1f))
        }
    }

    fun onVerticalDragEnd(velocity: Float) {
        val p = progress.value
        when {
            // En pantalla completa, deslizar hacia abajo sale de pantalla completa.
            isFullscreen -> if (velocity > FLING) isFullscreen = false
            // Expandido, deslizar hacia arriba entra en pantalla completa.
            p >= 0.98f && velocity < -FLING -> isFullscreen = true
            // En el mini reproductor, deslizar hacia abajo detiene y cierra.
            p <= 0.02f && velocity > FLING -> close()
            else -> settle(velocity)
        }
    }

    private fun settle(velocity: Float) {
        val target = when {
            velocity > FLING -> 0f
            velocity < -FLING -> 1f
            progress.value < 0.5f -> 0f
            else -> 1f
        }
        scope.launch { progress.animateTo(target, tween(250, easing = FastOutSlowInEasing)) }
    }

    private companion object {
        const val FLING = 800f
    }
}

@Composable
fun rememberPlayerController(): PlayerController {
    val scope = rememberCoroutineScope()
    return remember(scope) { PlayerController(scope) }
}
