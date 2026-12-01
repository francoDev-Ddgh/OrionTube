package com.oriontube.app.player

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.canonicalVideoUrl
import com.oriontube.app.data.feed.FeedDatabase
import com.oriontube.app.data.feed.ViewedVideo
import com.oriontube.app.data.playback.PlaybackDatabase
import com.oriontube.app.data.playback.PlaybackQueueStore
import com.oriontube.app.data.playback.WatchProgress
import com.oriontube.app.data.settings.AppPreferences
import com.oriontube.app.data.sponsor.SponsorBlockSource
import com.oriontube.app.data.sponsor.SponsorSegment
import com.oriontube.app.data.stream.AudioQuality
import com.oriontube.app.data.stream.Chapter
import com.oriontube.app.data.stream.NewPipeSource
import com.oriontube.app.data.stream.ResolvedStream
import com.oriontube.app.data.stream.SubtitleTrack
import com.oriontube.app.data.stream.VideoQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Estado del reproductor y de la cola de reproducción.
 * La cola, la posición y las pistas se conservan al cambiar de pantalla.
 */
@Stable
class PlayerController(private val scope: CoroutineScope, context: Context) {
    private val appContext = context.applicationContext
    private val feedDao = FeedDatabase.get(context).feed()
    private val progressDao = PlaybackDatabase.get(context).progress()
    private val queueStore = PlaybackQueueStore(context)
    private val preferences = StreamingPreferences(context)
    private val appPreferences = AppPreferences(context)

    private var inPip = false
    private var automaticAdaptiveQuality = true
    var manualVideoQuality by mutableStateOf(false)
        private set
    var isAudioOnly by mutableStateOf(false)
        private set
    var qualityUnavailable by mutableStateOf(false)
        private set

    private val selector = DefaultTrackSelector(context).apply {
        setParameters(buildUponParameters().setExceedVideoConstraintsIfNecessary(false))
    }
    private val prefListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if ((inPip && key == "pip_height") || (!inPip && key == "normal_height")) refreshVideoQuality()
    }
    private val httpFactory = DefaultHttpDataSource.Factory()
        .setConnectTimeoutMs(30_000)
        .setReadTimeoutMs(60_000)
    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setMediaSourceFactory(
            androidx.media3.exoplayer.source.DefaultMediaSourceFactory(context.applicationContext)
                .setDataSourceFactory(httpFactory)
        )
        .setTrackSelector(selector)
        .setLoadControl(DefaultLoadControl.Builder()
            .setTargetBufferBytes(PLAYBACK_BUFFER_TARGET_BYTES)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBufferDurationsMs(900_000, 900_000, 2_500, 5_000)
            .build())
        .setAudioAttributes(AudioAttributes.DEFAULT, true)
        .build()

    private var loadJob: Job? = null
    private var selectionJob: Job? = null
    private var retryJob: Job? = null
    private var tickerJob: Job? = null
    private var retryAttempts = 0
    private var lastProgressSave = 0L

    var reconnecting by mutableStateOf(false)
        private set
    private val systemLocale: Locale get() = Locale.getDefault()
    private var manualLanguageTag: String? = null
    private val targetLocale: Locale get() = manualLanguageTag?.let { Locale.forLanguageTag(it) } ?: systemLocale
    private var resumeAfterWarning = true
    private var awaitingAdaptiveLanguage = false
    private var manualTrackId: String? = null
    private var manualAdaptiveKey: String? = null
    private var manualChoice = false
    private var warnedForVideo = false

    data class LanguageNotice(val message: String, val sequence: Long)
    var languageNotice by mutableStateOf<LanguageNotice?>(null)
        private set
    var sponsorNotice by mutableStateOf<LanguageNotice?>(null)
        private set
    private var noticeSequence = 0L

    var speed by mutableStateOf(1f)
        private set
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

    var current by mutableStateOf<VideoItem?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var isFullscreen by mutableStateOf(false)
        private set
    var videoAspectRatio by mutableFloatStateOf(16f / 9f)
        private set
    var isLocalFile by mutableStateOf(false)
        private set

    // Cola persistente y opciones de reproducción.
    var queue by mutableStateOf<List<VideoItem>>(emptyList())
        private set
    var queueIndex by mutableIntStateOf(0)
        private set
    var repeatMode by mutableIntStateOf(REPEAT_OFF)
        private set
    var shuffleEnabled by mutableStateOf(false)
        private set
    var autoplayEnabled by mutableStateOf(true)
        private set

    // Subtítulos y capítulos del vídeo actual.
    var subtitles by mutableStateOf<List<SubtitleTrack>>(emptyList())
        private set
    var selectedSubtitleId by mutableStateOf<String?>(null)
        private set
    var chapters by mutableStateOf<List<Chapter>>(emptyList())
        private set

    private var sponsorSegments: List<SponsorSegment> = emptyList()
    private val skippedSponsors = mutableSetOf<Long>()

    /** 1f = reproductor expandido, 0f = mini reproductor. */
    val progress = Animatable(1f)

    init {
        val stored = queueStore.load()
        queue = stored.items
        queueIndex = stored.index.coerceIn(0, maxOf(0, stored.items.lastIndex))
        repeatMode = stored.repeatMode.coerceIn(REPEAT_OFF, REPEAT_ONE)
        shuffleEnabled = stored.shuffle
        autoplayEnabled = appPreferences.autoplay

        preferences.prefs.registerOnSharedPreferenceChangeListener(prefListener)
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(value: Boolean) {
                isPlaying = value
                if (value) startTicker() else {
                    stopTicker()
                    saveProgressAsync()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                availableTracks = tracks
                if (adaptiveMode != null && automaticAdaptiveQuality) applyAdaptiveQuality(tracks)
                if (awaitingAdaptiveLanguage && tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO }) checkAdaptiveLanguage()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = videoSize.width * (videoSize.pixelWidthHeightRatio.takeIf { it > 0f } ?: 1f) / videoSize.height
                    if (ratio in 0.1f..10f) videoAspectRatio = ratio
                }
            }

            override fun onPlayerError(e: PlaybackException) {
                loading = false
                val httpStatus = generateSequence(e.cause) { it.cause }
                    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
                if (current != null && shouldRetryPlayback(e.errorCode, httpStatus)) {
                    reconnecting = true
                    error = null
                    retryJob?.cancel()
                    val wait = retryDelayMs(retryAttempts++)
                    retryJob = scope.launch {
                        delay(wait)
                        if (current != null && player.playbackState == Player.STATE_IDLE) {
                            player.prepare()
                        }
                    }
                } else {
                    reconnecting = false
                    error = "Error de reproducción: ${e.localizedMessage ?: "stream no disponible"}"
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY || state == Player.STATE_ENDED) loading = false
                if (state == Player.STATE_READY) {
                    retryJob?.cancel()
                    retryJob = null
                    retryAttempts = 0
                    reconnecting = false
                    updatePosition()
                }
                if (state == Player.STATE_READY && awaitingAdaptiveLanguage) checkAdaptiveLanguage()
                if (state == Player.STATE_ENDED && current != null && autoplayEnabled) {
                    if (repeatMode == REPEAT_ONE) {
                        player.seekTo(0)
                        player.play()
                    } else {
                        playNext()
                    }
                }
            }
        })
        updatePosition()
    }

    fun open(item: VideoItem, queueItems: List<VideoItem>? = null) {
        if (queueItems != null && queueItems.isNotEmpty()) {
            val normalized = queueItems.distinctBy { canonicalVideoUrl(it.id) }
            queue = normalized
            queueIndex = normalized.indexOfFirst { canonicalVideoUrl(it.id) == canonicalVideoUrl(item.id) }
                .coerceAtLeast(0)
        } else {
            val existing = queue.indexOfFirst { canonicalVideoUrl(it.id) == canonicalVideoUrl(item.id) }
            if (existing >= 0) {
                queueIndex = existing
            } else {
                queue = listOf(item)
                queueIndex = 0
            }
        }
        persistQueue()
        scope.launch(AndroidUiDispatcher.Main) {
            if (current == null) progress.snapTo(0f)
            switchTo(item)
            progress.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
    }

    /** Reproduce un archivo ya descargado sin pasar por el extractor. */
    fun openLocal(item: VideoItem, path: String) {
        retryJob?.cancel()
        loadJob?.cancel()
        selectionJob?.cancel()
        retryAttempts = 0
        reconnecting = false
        queue = listOf(item)
        queueIndex = 0
        persistQueue()
        player.stop()
        player.clearMediaItems()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .build()
        current = item
        streamOptions = null
        subtitles = emptyList()
        chapters = emptyList()
        selectedSubtitleId = null
        selectedVideoId = null
        selectedAudioId = null
        adaptiveMode = null
        availableTracks = Tracks.EMPTY
        sponsorSegments = emptyList()
        skippedSponsors.clear()
        isLocalFile = true
        qualityUnavailable = false
        loading = false
        error = null
        positionMs = 0L
        durationMs = item.durationMs
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
        player.prepare()
        player.playWhenReady = true
        scope.launch(AndroidUiDispatcher.Main) { progress.animateTo(1f, tween(300, easing = FastOutSlowInEasing)) }
    }

    private fun switchTo(item: VideoItem) {
        retryJob?.cancel()
        retryAttempts = 0
        reconnecting = false
        loadJob?.cancel()
        selectionJob?.cancel()
        adaptiveMode = null
        manualVideoQuality = false
        languageNotice = null
        sponsorNotice = null
        manualLanguageTag = null
        manualTrackId = null
        manualAdaptiveKey = null
        manualChoice = false
        warnedForVideo = false
        awaitingAdaptiveLanguage = false
        availableTracks = Tracks.EMPTY
        subtitles = emptyList()
        chapters = emptyList()
        selectedSubtitleId = null
        sponsorSegments = emptyList()
        skippedSponsors.clear()
        isLocalFile = false
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .build()
        player.stop()
        player.clearMediaItems()
        current = item
        streamOptions = null
        selectedVideoId = null
        selectedAudioId = null
        qualityUnavailable = false
        positionMs = 0L
        durationMs = item.durationMs
        loading = true
        error = null
        loadJob = scope.launch {
            try {
                val stream = NewPipeSource.resolve(item.id)
                streamOptions = stream
                subtitles = stream.subtitles
                chapters = stream.chapters
                val enriched = item.copy(
                    channelUrl = stream.channelUrl?.takeIf { it.isNotBlank() } ?: item.channelUrl,
                    channel = stream.channelName?.takeIf { it.isNotBlank() } ?: item.channel,
                    channelAvatarUrl = stream.channelAvatarUrl ?: item.channelAvatarUrl,
                )
                current = enriched
                durationMs = maxOf(item.durationMs, stream.duration.coerceAtLeast(0) * 1000)
                appendRelated(stream.related)
                sponsorSegments = if (appPreferences.sponsorBlock) {
                    runCatching { SponsorBlockSource.segments(item.id) }.getOrDefault(emptyList())
                } else emptyList()
                if (!appPreferences.incognito) {
                    try {
                        feedDao.markViewed(ViewedVideo.from(enriched))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("OrionTubeFeed", "No se pudo guardar el historial", e)
                    }
                }
                val resume = resumePosition(enriched, stream)
                // Preferir hasta 720p. No se anuncia como adaptación automática.
                val candidates = stream.videos.filter { !it.combined && stream.audios.isNotEmpty() }
                    .ifEmpty { stream.videos.filter { it.combined } }
                val allowed = candidates.filter { resolutionOf(it) in 1..qualityLimit() }
                qualityUnavailable = candidates.isNotEmpty() && allowed.isEmpty()
                val preferredHeight = bestHeight(allowed.map(::resolutionOf), qualityLimit())
                val video = allowed.firstOrNull { resolutionOf(it) == preferredHeight }
                    ?: candidates.minByOrNull { resolutionOf(it).let { h -> if (h > 0) h else Int.MAX_VALUE } }
                if (video != null) {
                    val audios = if (video.combined) emptyList() else stream.audios
                    val best = chooseDefaultAudio(audios)
                    if (best == null) notifyMissing(null, false)
                    applySelection(video.id, best?.id, initial = true, startPosition = resume)
                } else {
                    selectAdaptive(if (stream.hlsUrl != null) "HLS" else "DASH", initial = true, startPosition = resume)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loading = false
                error = "No se pudo abrir el vídeo: ${e.localizedMessage ?: "error de extracción"}"
            }
        }
    }

    private suspend fun resumePosition(item: VideoItem, stream: ResolvedStream): Long {
        if (appPreferences.incognito) return 0L
        val saved = withContext(Dispatchers.IO) {
            runCatching { progressDao.get(canonicalVideoUrl(item.id)) }.getOrNull()
        } ?: return 0L
        val total = if (stream.duration > 0) stream.duration * 1000 else item.durationMs
        val position = saved.positionMs
        return if (position > 3_000 && (total <= 0 || position < total - 5_000)) position else 0L
    }

    private fun appendRelated(related: List<VideoItem>) {
        if (!autoplayEnabled || related.isEmpty()) return
        val known = queue.map { canonicalVideoUrl(it.id) }.toMutableSet()
        known.add(canonicalVideoUrl(current?.id.orEmpty()))
        val additions = related.filter { canonicalVideoUrl(it.id) !in known }.take(20)
        if (additions.isEmpty()) return
        queue = queue + additions
        persistQueue()
    }

    private fun persistQueue() {
        queueStore.save(
            PlaybackQueueStore.State(
                items = queue,
                index = queueIndex,
                repeatMode = repeatMode,
                shuffle = shuffleEnabled,
                autoplay = autoplayEnabled,
            )
        )
    }

    private fun playAt(index: Int) {
        if (index !in queue.indices) return
        queueIndex = index
        persistQueue()
        scope.launch(AndroidUiDispatcher.Main) {
            switchTo(queue[index])
            progress.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
    }

    fun playNext() {
        if (current == null) return
        if (repeatMode == REPEAT_ONE) {
            player.seekTo(0)
            player.play()
            return
        }
        val random = if (shuffleEnabled) Random.nextInt(queue.size.coerceAtLeast(1)) else null
        val next = nextQueueIndex(queue.size, queueIndex, repeatMode, shuffleEnabled, random) ?: return
        if (next == queueIndex) {
            player.seekTo(0)
            player.play()
        } else {
            playAt(next)
        }
    }

    fun playPrevious() {
        if (current == null) return
        if (positionMs > 5_000) {
            seekTo(0)
            return
        }
        val previous = previousQueueIndex(queue.size, queueIndex, repeatMode)
        if (previous != null) playAt(previous) else seekTo(0)
    }

    fun toggleRepeat() {
        repeatMode = when (repeatMode) {
            REPEAT_OFF -> REPEAT_ALL
            REPEAT_ALL -> REPEAT_ONE
            else -> REPEAT_OFF
        }
        persistQueue()
    }

    fun toggleShuffle() {
        shuffleEnabled = !shuffleEnabled
        persistQueue()
    }

    fun setAutoplay(value: Boolean) {
        autoplayEnabled = value
        appPreferences.autoplay = value
        persistQueue()
    }

    fun selectSubtitle(track: SubtitleTrack?) {
        selectedSubtitleId = track?.id
        if (isLocalFile) return
        val mode = adaptiveMode
        if (mode != null) {
            selectAdaptive(mode, force = true)
        } else {
            val videoId = selectedVideoId ?: return
            applySelection(videoId, selectedAudioId)
        }
    }

    fun selectedSubtitle(): SubtitleTrack? = subtitles.firstOrNull { it.id == selectedSubtitleId }

    fun seekToChapter(chapter: Chapter) = seekTo(chapter.startMs)

    private fun applySelection(
        videoId: String,
        audioId: String?,
        initial: Boolean = false,
        resumeOverride: Boolean? = null,
        startPosition: Long = 0L,
    ) {
        val options = streamOptions ?: return
        val video = options.videos.firstOrNull { it.id == videoId } ?: return
        val audio = if (video.combined) null else options.audios.firstOrNull { it.id == audioId } ?: return
        selectionJob?.cancel()
        retryJob?.cancel()
        retryAttempts = 0
        reconnecting = false
        loading = true
        error = null
        isLocalFile = false
        selectionJob = scope.launch {
            try {
                val subtitle = listOfNotNull(selectedSubtitle())
                val source = withContext(Dispatchers.IO) {
                    val videoSource = createStreamSource(
                        video.stream, options.type, options.duration, httpFactory, subtitle,
                    )
                    if (audio == null) videoSource else MergingMediaSource(
                        videoSource,
                        createStreamSource(audio.stream, options.type, options.duration, httpFactory),
                    )
                }
                val position = if (initial) startPosition else player.currentPosition
                val resume = resumeOverride ?: if (initial) true else player.playWhenReady
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, isAudioOnly || qualityUnavailable).build()
                adaptiveMode = null
                selectedVideoId = video.id
                selectedAudioId = audioId
                player.setMediaSource(source)
                player.prepare()
                if (position > 0) player.seekTo(position.coerceAtLeast(0L))
                player.playWhenReady = resume
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loading = false
                error = "No se pudo cambiar la calidad: ${e.localizedMessage ?: "error de extracción"}"
            }
        }
    }

    fun selectVideo(id: String) {
        val options = streamOptions ?: return
        val video = options.videos.firstOrNull { it.id == id } ?: return
        manualVideoQuality = true
        qualityUnavailable = false
        if (id == selectedVideoId && adaptiveMode == null) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, isAudioOnly).build()
            return
        }
        val chosen = options.audios.firstOrNull { it.id == selectedAudioId }
            ?: options.audios.firstOrNull { it.trackId != null && it.trackId == manualTrackId }
            ?: chooseDefaultAudio(options.audios)
        applySelection(id, if (video.combined) null else chosen?.id)
    }

    fun selectAudio(id: String) {
        val options = streamOptions ?: return
        if (adaptiveMode != null || id == selectedAudioId || options.audios.none { it.id == id } ||
            options.videos.firstOrNull { it.id == selectedVideoId }?.combined != false
        ) return
        selectedVideoId?.let { applySelection(it, id) }
    }

    fun selectAdaptive(mode: String, initial: Boolean = false, force: Boolean = false, startPosition: Long = 0L) {
        val options = streamOptions ?: return
        val url = if (mode == "HLS") options.hlsUrl else options.dashUrl
        if (url == null || (!initial && !force && adaptiveMode == mode)) return
        selectionJob?.cancel()
        retryJob?.cancel()
        retryAttempts = 0
        reconnecting = false
        val position = if (initial) startPosition else player.currentPosition
        val resume = if (initial) true else player.playWhenReady
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setMaxVideoSize(Int.MAX_VALUE, qualityLimit())
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, isAudioOnly).build()
        qualityUnavailable = false
        adaptiveMode = mode
        manualVideoQuality = false
        automaticAdaptiveQuality = true
        selectedVideoId = null
        availableTracks = Tracks.EMPTY
        loading = true
        error = null
        isLocalFile = false
        val mime = if (mode == "HLS") "application/x-mpegURL" else "application/dash+xml"
        awaitingAdaptiveLanguage = true
        resumeAfterWarning = resume
        player.playWhenReady = false
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMimeType(mime)
            .apply {
                val configs = subtitleConfigurations()
                if (configs.isNotEmpty()) setSubtitleConfigurations(configs)
            }
            .build()
        player.setMediaItem(mediaItem)
        player.prepare()
        if (position > 0 && !player.isCurrentMediaItemLive) player.seekTo(position.coerceAtLeast(0L))
    }

    private fun subtitleConfigurations(): List<MediaItem.SubtitleConfiguration> =
        listOfNotNull(selectedSubtitle()).map { subtitle ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
                .setMimeType(subtitle.mimeType)
                .setLanguage(subtitle.languageTag)
                .setLabel(subtitle.label)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
        }

    fun selectAdaptiveTrack(group: Tracks.Group, index: Int) {
        if (adaptiveMode == null || group !in player.currentTracks.groups ||
            index !in 0 until group.length || !group.isTrackSupported(index)
        ) return
        if (group.type == C.TRACK_TYPE_VIDEO) {
            automaticAdaptiveQuality = false
            manualVideoQuality = true
            qualityUnavailable = false
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, isAudioOnly).build()
        }
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index)).build()
        trackSelectionVersion++
    }

    fun resetAdaptiveTrack(type: Int) {
        if (type == C.TRACK_TYPE_VIDEO) {
            manualVideoQuality = false
            automaticAdaptiveQuality = true
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setMaxVideoSize(Int.MAX_VALUE, qualityLimit()).build()
            applyAdaptiveQuality(availableTracks)
            trackSelectionVersion++
            return
        }
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(type).build()
        trackSelectionVersion++
    }

    fun isAdaptiveAuto(type: Int): Boolean = if (type == C.TRACK_TYPE_VIDEO) automaticAdaptiveQuality
    else player.trackSelectionParameters.overrides.values.none { it.type == type }

    private fun notifyMissing(name: String?, known: Boolean) {
        if (warnedForVideo || manualChoice) return
        warnedForVideo = true
        val systemName = systemLocale.getDisplayName(Locale.getDefault()).ifBlank { systemLocale.toLanguageTag() }
        val message = if (known)
            "Este video no tiene audio en $systemName. Reproduciendo: ${name ?: "Pista 1"}."
        else "No se pudo identificar el idioma de audio. Reproduciendo: ${name ?: "Pista 1"}."
        languageNotice = LanguageNotice(message, ++noticeSequence)
    }

    private fun chooseDefaultAudio(audios: List<AudioQuality>): AudioQuality? {
        if (audios.isEmpty()) return null
        if (manualChoice) return audios.firstOrNull { it.trackId != null && it.trackId == manualTrackId }
            ?: audios.firstOrNull { it.languageTag != null && it.languageTag == manualLanguageTag }
            ?: audios.first()
        val best = audios.maxWithOrNull(compareBy<AudioQuality> {
            languageScore(it.languageTag, targetLocale)
        }.thenBy { it.original }.thenBy { it.bitrate })!!
        if (languageScore(best.languageTag, targetLocale) > 0) return best
        val fallback = if (manualChoice) audios.firstOrNull { it.trackId != null && it.trackId == manualTrackId }
            ?: audios.firstOrNull { it.languageTag == manualLanguageTag && manualLanguageTag != null }
        else audios.firstOrNull { it.original }
        val result = fallback ?: audios.first()
        if (!manualChoice) notifyMissing(result.label, audios.any { it.languageTag != null })
        return result
    }

    val adaptiveAudioOptions: List<AdaptiveAudioTrack>
        get() = adaptiveAudioTracks(availableTracks, streamOptions?.audios.orEmpty())

    private fun checkAdaptiveLanguage() {
        if (!awaitingAdaptiveLanguage) return
        val candidates = adaptiveAudioOptions
        if (candidates.isEmpty() && player.playbackState != Player.STATE_READY) return
        awaitingAdaptiveLanguage = false
        val preferred = candidates.maxWithOrNull(compareBy<AdaptiveAudioTrack> {
            languageScore(it.locale?.toLanguageTag(), targetLocale)
        }.thenBy { it.original })
        val matching = if (manualChoice) candidates.firstOrNull { it.key == manualAdaptiveKey }
            ?: candidates.firstOrNull { manualLanguageTag != null && it.locale?.toLanguageTag() == manualLanguageTag }
        else preferred?.takeIf { languageScore(it.locale?.toLanguageTag(), targetLocale) > 0 }
        val chosen = matching ?: if (manualChoice) null else candidates.firstOrNull { it.original } ?: candidates.firstOrNull()
        if (matching == null && !manualChoice) notifyMissing(chosen?.label, candidates.any { it.locale != null })
        if (chosen != null) selectAdaptiveAudioTrack(chosen)
        if (resumeAfterWarning) player.play() else player.pause()
    }

    val canChooseLanguage: Boolean
        get() = if (adaptiveMode != null) adaptiveAudioOptions.isNotEmpty()
        else streamOptions?.audios?.isNotEmpty() == true &&
            streamOptions?.videos?.firstOrNull { it.id == selectedVideoId }?.combined == false

    val canChooseSubtitles: Boolean get() = subtitles.isNotEmpty()

    private fun selectAdaptiveAudioTrack(track: AdaptiveAudioTrack) {
        if (adaptiveMode == null || track.group !in player.currentTracks.groups) return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(track.group.mediaTrackGroup, track.indices)).build()
        trackSelectionVersion++
    }

    fun chooseLanguage(id: String) {
        val chosen = streamOptions?.audios?.firstOrNull { it.id == id } ?: return
        manualChoice = true
        manualTrackId = chosen.trackId
        manualAdaptiveKey = null
        manualLanguageTag = chosen.languageTag
        selectAudio(id)
    }

    fun chooseAdaptiveLanguage(track: AdaptiveAudioTrack) {
        manualChoice = true
        manualLanguageTag = track.locale?.toLanguageTag()
        manualAdaptiveKey = track.key
        manualTrackId = streamOptions?.audios?.firstOrNull { it.label == track.label }?.trackId
        selectAdaptiveAudioTrack(track)
    }

    fun updateSpeed(value: Float) {
        speed = value.coerceIn(0.25f, 2f)
        player.setPlaybackSpeed(speed)
    }

    private fun qualityLimit(): Int = if (inPip) preferences.pip else preferences.normal

    private fun resolutionOf(video: VideoQuality): Int =
        Regex("(\\d{3,4})p").find(video.label)?.groupValues?.get(1)?.toIntOrNull()
            ?: video.height

    private fun applyAdaptiveQuality(tracks: Tracks) {
        val groups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
        if (groups.isEmpty()) return
        val eligible = groups.flatMap { group ->
            (0 until group.length).mapNotNull { index ->
                val height = group.getTrackFormat(index).height
                if (group.isTrackSupported(index) && height in 1..qualityLimit()) Triple(group, index, height) else null
            }
        }
        val best = eligible.maxByOrNull { it.third }
        qualityUnavailable = best == null
        val params = player.trackSelectionParameters
        val disabled = isAudioOnly || qualityUnavailable
        if (best == null) {
            if (!params.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO))
                player.trackSelectionParameters = params.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
            return
        }
        val override = TrackSelectionOverride(best.first.mediaTrackGroup, best.second)
        if (params.overrides[best.first.mediaTrackGroup] != override ||
            params.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO) != disabled
        ) {
            player.trackSelectionParameters = params.buildUpon().setOverrideForType(override)
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disabled).build()
        }
    }

    /** Cambios de modo o ajustes no tocan el idioma ni la pista de audio elegida. */
    private fun refreshVideoQuality() {
        if (manualVideoQuality) return
        val options = streamOptions ?: return
        if (adaptiveMode != null) {
            automaticAdaptiveQuality = true
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .setMaxVideoSize(Int.MAX_VALUE, qualityLimit())
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, isAudioOnly).build()
            applyAdaptiveQuality(availableTracks)
            return
        }
        val currentVideo = options.videos.firstOrNull { it.id == selectedVideoId } ?: return
        val candidates = if (currentVideo.combined) listOf(currentVideo) else options.videos.filter { !it.combined }
        val preferredHeight = bestHeight(candidates.map(::resolutionOf), qualityLimit())
        val video = candidates.firstOrNull { resolutionOf(it) == preferredHeight }
        qualityUnavailable = video == null
        if (video == null || video.id == selectedVideoId) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, isAudioOnly || qualityUnavailable).build()
        } else applySelection(video.id, selectedAudioId)
    }

    fun useDefaultVideoQuality() {
        manualVideoQuality = false
        refreshVideoQuality()
    }

    fun setPipMode(value: Boolean) {
        if (inPip == value) return
        inPip = value
        refreshVideoQuality()
    }

    fun updateAudioOnly(value: Boolean) {
        isAudioOnly = value
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, value || qualityUnavailable).build()
        if (!value) refreshVideoQuality()
    }

    fun expand() {
        scope.launch(AndroidUiDispatcher.Main) { progress.animateTo(1f, tween(280, easing = FastOutSlowInEasing)) }
    }

    fun minimize() {
        isFullscreen = false
        scope.launch(AndroidUiDispatcher.Main) { progress.animateTo(0f, tween(280, easing = FastOutSlowInEasing)) }
    }

    fun close() {
        saveProgressAsync()
        retryJob?.cancel()
        retryAttempts = 0
        reconnecting = false
        loadJob?.cancel()
        selectionJob?.cancel()
        adaptiveMode = null
        languageNotice = null
        sponsorNotice = null
        awaitingAdaptiveLanguage = false
        availableTracks = Tracks.EMPTY
        subtitles = emptyList()
        chapters = emptyList()
        selectedSubtitleId = null
        sponsorSegments = emptyList()
        skippedSponsors.clear()
        isAudioOnly = false
        qualityUnavailable = false
        isLocalFile = false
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
        positionMs = 0L
        durationMs = 0L
    }

    fun updateFullscreen(value: Boolean) {
        isFullscreen = value
    }

    fun togglePlay() {
        if (error != null) {
            current?.let { switchTo(it) }
            return
        }
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        if (player.isPlaying || player.playWhenReady) player.pause() else player.play()
    }

    fun seekTo(ms: Long) {
        val position = ms.coerceIn(0L, durationMs.coerceAtLeast(0L))
        player.seekTo(position)
        positionMs = position
    }

    fun seekBy(deltaMs: Long) = seekTo(positionMs + deltaMs)

    fun seekToSponsorEnd() {
        val segment = sponsorSegments.firstOrNull { positionMs in it.startMs until it.endMs }
        if (segment != null) seekTo(segment.endMs)
    }

    fun release() {
        saveProgressAsync()
        preferences.prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        tickerJob?.cancel()
        loadJob?.cancel()
        selectionJob?.cancel()
        retryJob?.cancel()
        player.release()
    }

    // ---- Ticker y progreso ----

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                updatePosition()
                delay(250)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
        updatePosition()
    }

    private fun updatePosition() {
        positionMs = player.currentPosition.coerceAtLeast(0)
        if (player.duration != C.TIME_UNSET && player.duration > 0) durationMs = player.duration
        if (player.isPlaying) {
            skipSponsorIfNeeded()
            val now = SystemClock.elapsedRealtime()
            if (!appPreferences.incognito && now - lastProgressSave >= 5_000) {
                lastProgressSave = now
                saveProgressAsync()
            }
        }
    }

    private fun skipSponsorIfNeeded() {
        if (!appPreferences.sponsorBlock || sponsorSegments.isEmpty()) return
        val segment = sponsorSegments.firstOrNull {
            positionMs >= it.startMs && positionMs < it.endMs && it.startMs !in skippedSponsors
        } ?: return
        skippedSponsors.add(segment.startMs)
        player.seekTo(segment.endMs)
        positionMs = segment.endMs
        sponsorNotice = LanguageNotice(
            "Se saltó ${sponsorCategoryLabel(segment.category)}",
            ++noticeSequence,
        )
    }

    private fun sponsorCategoryLabel(category: String): String = when (category) {
        "sponsor" -> "patrocinio"
        "selfpromo" -> "autopromoción"
        "interaction" -> "petición de interacción"
        "intro" -> "introducción"
        "outro" -> "despedida"
        "preview" -> "avance"
        "music_offtopic" -> "música no oficial"
        "filler" -> "relleno"
        else -> "segmento"
    }

    private fun saveProgressAsync() {
        val item = current ?: return
        if (appPreferences.incognito) return
        val position = player.currentPosition.coerceAtLeast(0)
        if (position < 3_000) return
        val total = durationMs.coerceAtLeast(item.durationMs)
        scope.launch(Dispatchers.IO) {
            runCatching {
                progressDao.upsert(
                    WatchProgress(
                        videoUrl = canonicalVideoUrl(item.id),
                        positionMs = position,
                        durationMs = total,
                        updatedAt = System.currentTimeMillis(),
                    )
                )
            }
        }
    }

    // ---- Gestos de arrastre vertical (minimizar / expandir) ----

    fun dragBy(deltaFraction: Float) {
        scope.launch(AndroidUiDispatcher.Main) {
            progress.snapTo((progress.value + deltaFraction).coerceIn(0f, 1f))
        }
    }

    fun onVerticalDragEnd(velocity: Float) {
        val p = progress.value
        when {
            isFullscreen -> if (velocity > FLING) isFullscreen = false
            p >= 0.98f && velocity < -FLING -> isFullscreen = true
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
        scope.launch(AndroidUiDispatcher.Main) { progress.animateTo(target, tween(250, easing = FastOutSlowInEasing)) }
    }

    private companion object {
        const val FLING = 800f
    }
}
