package com.oriontube.app.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import android.content.Context
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.datasource.DefaultHttpDataSource
import com.oriontube.app.data.stream.NewPipeSource
import com.oriontube.app.data.stream.ResolvedStream
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
class PlayerController(private val scope: CoroutineScope, context: Context) {
    private val httpFactory = DefaultHttpDataSource.Factory()
        .setConnectTimeoutMs(30_000)
        .setReadTimeoutMs(60_000)
    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(context.applicationContext).setDataSourceFactory(httpFactory))
        .build()
    private var loadJob: Job? = null
    private var selectionJob: Job? = null
    var trackSelectionVersion by mutableLongStateOf(0L)
        private set
    var adaptiveMode by mutableStateOf<String?>(null)
        private set
    var availableTracks by mutableStateOf(Tracks.EMPTY)
        private set
    var streamOptions by mutableStateOf<ResolvedStream?>(null)
        private set
    var selectedVideoId by mutableStateOf<String?>(null)
        private set
    var selectedAudioId by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(value: Boolean) { isPlaying = value }
            override fun onTracksChanged(tracks: Tracks) { availableTracks = tracks }
            override fun onPlayerError(e: PlaybackException) {
                loading = false
                error = "Error de reproducción: ${e.localizedMessage ?: "stream no disponible"}"
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY || state == Player.STATE_ENDED) loading = false
            }
        })
        scope.launch {
            while (true) {
                positionMs = player.currentPosition.coerceAtLeast(0)
                if (player.duration != C.TIME_UNSET && player.duration > 0) durationMs = player.duration
                delay(250)
            }
        }
    }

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


    fun open(item: VideoItem) {
        scope.launch {
            if (current == null) progress.snapTo(0f)
            switchTo(item)
            progress.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
    }

    private fun switchTo(item: VideoItem) {
        loadJob?.cancel()
        selectionJob?.cancel()
        adaptiveMode = null
        availableTracks = Tracks.EMPTY
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO).clearOverridesOfType(C.TRACK_TYPE_AUDIO).build()
        player.stop()
        player.clearMediaItems()
        current = item
        streamOptions = null
        selectedVideoId = null
        selectedAudioId = null
        positionMs = 0L
        durationMs = item.durationMs
        loading = true
        error = null
        loadJob = scope.launch {
            try {
                val stream = NewPipeSource.resolve(item.id)
                streamOptions = stream
                // Preferir hasta 720p. No se anuncia como adaptación automática.
                val video = stream.videos.filter { it.height in 1..720 }.maxByOrNull { it.height }
                    ?: stream.videos.minByOrNull { if (it.height > 0) it.height else Int.MAX_VALUE }
                val audio = stream.audios.firstOrNull()
                if (video != null) {
                    applySelection(video.id, audio?.id, initial = true)
                } else {
                    selectAdaptive(if (stream.hlsUrl != null) "HLS" else "DASH", initial = true)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                loading = false
                error = "No se pudo abrir el vídeo: ${e.localizedMessage ?: "error de extracción"}"
            }
        }
    }

    private fun applySelection(videoId: String, audioId: String?, initial: Boolean = false) {
        val options = streamOptions ?: return
        val video = options.videos.firstOrNull { it.id == videoId } ?: return
        val audio = if (video.combined) null else options.audios.firstOrNull { it.id == audioId } ?: return
        selectionJob?.cancel()
        loading = true
        error = null
        selectionJob = scope.launch {
            try {
                val source = withContext(Dispatchers.IO) {
                    val videoSource = createStreamSource(video.stream, options.type, options.duration, httpFactory)
                    if (audio == null) videoSource else MergingMediaSource(videoSource,
                        createStreamSource(audio.stream, options.type, options.duration, httpFactory))
                }
                val position = if (initial) 0L else player.currentPosition
                val resume = if (initial) true else player.playWhenReady
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO).clearOverridesOfType(C.TRACK_TYPE_AUDIO).build()
                adaptiveMode = null
                selectedVideoId = video.id
                selectedAudioId = audioId
                player.setMediaSource(source)
                player.prepare()
                if (!initial) player.seekTo(position.coerceAtLeast(0L))
                player.playWhenReady = resume
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                loading = false
                error = "No se pudo cambiar la calidad: ${e.localizedMessage ?: "error de extracción"}"
            }
        }
    }

    fun selectVideo(id: String) {
        if (id == selectedVideoId && adaptiveMode == null) return
        applySelection(id, selectedAudioId ?: streamOptions?.audios?.firstOrNull()?.id)
    }

    fun selectAudio(id: String) {
        val options = streamOptions ?: return
        if (adaptiveMode != null || id == selectedAudioId || options.audios.none { it.id == id } ||
            options.videos.firstOrNull { it.id == selectedVideoId }?.combined != false) return
        selectedVideoId?.let { applySelection(it, id) }
    }

    fun selectAdaptive(mode: String, initial: Boolean = false) {
        val options = streamOptions ?: return
        val url = if (mode == "HLS") options.hlsUrl else options.dashUrl
        if (url == null || (!initial && adaptiveMode == mode)) return
        selectionJob?.cancel()
        val position = if (initial) 0L else player.currentPosition
        val resume = if (initial) true else player.playWhenReady
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO).clearOverridesOfType(C.TRACK_TYPE_AUDIO).build()
        adaptiveMode = mode
        selectedVideoId = null
        availableTracks = Tracks.EMPTY
        loading = true
        error = null
        val mime = if (mode == "HLS") "application/x-mpegURL" else "application/dash+xml"
        player.setMediaItem(MediaItem.Builder().setUri(url).setMimeType(mime).build())
        player.prepare()
        if (!initial && !player.isCurrentMediaItemLive) player.seekTo(position.coerceAtLeast(0L))
        player.playWhenReady = resume
    }

    fun selectAdaptiveTrack(group: Tracks.Group, index: Int) {
        if (adaptiveMode == null || group !in player.currentTracks.groups ||
            index !in 0 until group.length || !group.isTrackSupported(index)) return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index)).build()
        trackSelectionVersion++
    }

    fun resetAdaptiveTrack(type: Int) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(type).build()
        trackSelectionVersion++
    }

    fun isAdaptiveAuto(type: Int): Boolean = player.trackSelectionParameters.overrides.values.none { it.type == type }

    fun expand() {
        scope.launch { progress.animateTo(1f, tween(280, easing = FastOutSlowInEasing)) }
    }

    fun minimize() {
        isFullscreen = false
        scope.launch { progress.animateTo(0f, tween(280, easing = FastOutSlowInEasing)) }
    }

    fun close() {
        loadJob?.cancel()
        selectionJob?.cancel()
        adaptiveMode = null
        availableTracks = Tracks.EMPTY
        player.stop()
        player.clearMediaItems()
        streamOptions = null
        selectedVideoId = null
        selectedAudioId = null
        loading = false
        error = null
        isPlaying = false
        isFullscreen = false
        current = null
    }

    fun updateFullscreen(value: Boolean) {
        isFullscreen = value
    }

    fun togglePlay() {
        if (error != null) { current?.let { switchTo(it) }; return }
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        if (player.isPlaying || player.playWhenReady) player.pause() else player.play()
    }

    fun seekTo(ms: Long) { player.seekTo(ms.coerceIn(0L, durationMs.coerceAtLeast(0L))) }
    fun seekBy(deltaMs: Long) = seekTo(positionMs + deltaMs)
    // No hay cola de reproducción todavía.
    fun playNext() = Unit
    fun playPrevious() = seekTo(0)
    fun release() { loadJob?.cancel(); selectionJob?.cancel(); player.release() }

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
    val context = LocalContext.current
    val controller = remember(scope, context) { PlayerController(scope, context) }
    DisposableEffect(controller) { onDispose { controller.release() } }
    return controller
}
