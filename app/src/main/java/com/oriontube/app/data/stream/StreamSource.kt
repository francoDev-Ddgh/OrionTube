package com.oriontube.app.data.stream

import android.util.Log
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.canonicalVideoUrl
import com.oriontube.app.player.audioTrackKey
import com.oriontube.app.player.resolveTrackLocale
import com.oriontube.app.player.trackDisplayName
import com.oriontube.app.player.isOriginalTrack
import org.schabi.newpipe.extractor.localization.Localization
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** Las URLs son temporales: resolver de nuevo al abrir cada vídeo. */
data class VideoQuality(val id: String, val stream: Stream, val label: String, val height: Int, val combined: Boolean)
data class AudioQuality(val id: String, val stream: Stream, val label: String, val bitrate: Int,
    val languageTag: String?, val trackId: String?, val original: Boolean)
data class ResolvedStream(val videos: List<VideoQuality>, val audios: List<AudioQuality>,
    val hlsUrl: String?, val dashUrl: String?, val type: StreamType, val duration: Long,
    val channelUrl: String?, val channelName: String?,
    val channelAvatarUrl: String?, val related: List<VideoItem>)
interface StreamSource {
    suspend fun search(query: String): List<VideoItem>
    suspend fun resolve(url: String): ResolvedStream
}

object NewPipeSource : StreamSource {
    private val downloader = ExtractorDownloader()
    private var initializedLocale: Locale? = null
    @Synchronized fun updateLocalization() {
        val locale = Locale.getDefault()
        if (initializedLocale != locale) {
            NewPipe.init(downloader, Localization(locale.language, locale.country))
            initializedLocale = locale
        }
    }
    init { updateLocalization() }

    override suspend fun search(query: String): List<VideoItem> = withContext(Dispatchers.IO) {
        updateLocalization()
        val extractor = NewPipe.getService("YouTube").getSearchExtractor(query)
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }
    }

    override suspend fun resolve(url: String): ResolvedStream = withContext(Dispatchers.IO) {
        updateLocalization()
        val info = StreamInfo.getInfo(url)
        // En YouTube, DASH sin isUrl puede representar OTF o un directo finalizado,
        // no un archivo progresivo. Su manifiesto se crea solo al seleccionar la pista.
        fun canPlay(stream: Stream): Boolean = when (stream.deliveryMethod) {
            DeliveryMethod.PROGRESSIVE_HTTP -> stream.isUrl
            DeliveryMethod.DASH -> stream.isUrl ||
                (stream.itagItem != null && (info.streamType == StreamType.VIDEO_STREAM || info.streamType == StreamType.POST_LIVE_STREAM))
            DeliveryMethod.HLS -> stream.isUrl
            else -> false
        }
        val groups = info.audioStreams.filter(::canPlay).groupBy { audio ->
            audioTrackKey(audio.audioTrackId, audio.audioLocale, audio.audioTrackName, audio.audioTrackType?.name)
        }
        val audios = groups.entries.mapIndexed { index, (key, variants) ->
            // One menu entry per audio track; use its highest available bitrate.
            val audio = variants.maxByOrNull { it.averageBitrate }!!
            val locale = variants.firstNotNullOfOrNull { resolveTrackLocale(it.audioLocale, it.audioTrackId) }
            val name = variants.firstNotNullOfOrNull { it.audioTrackName?.takeIf(String::isNotBlank) }
            val type = variants.firstNotNullOfOrNull { it.audioTrackType?.name }
            if (locale == null && name.isNullOrBlank()) {
                Log.d("OrionTubeAudio", "Sin nombre de pista: trackId=${audio.audioTrackId}, trackName=$name")
            }
            AudioQuality(key, audio, trackDisplayName(locale, name, audio.audioTrackId, type, index + 1),
                audio.averageBitrate, locale?.toLanguageTag(), audio.audioTrackId, isOriginalTrack(type, name))
        }.sortedWith(compareByDescending<AudioQuality> { it.original }.thenByDescending { it.bitrate })
        val separate = if (audios.isNotEmpty()) info.videoOnlyStreams else emptyList()
        val videos = (separate + info.videoStreams)
            .filter(::canPlay)
            .map { video ->
                val details = listOfNotNull(video.resolution?.takeIf { it.isNotBlank() },
                    video.format?.name, video.codec?.takeIf { it.isNotBlank() },
                    if (video.fps > 30) "${video.fps} fps" else null,
                    if (!video.isVideoOnly) "audio incluido" else null).joinToString(" · ")
                VideoQuality("${video.id}:${video.deliveryMethod}", video, details.ifBlank { "Vídeo ${video.id}" },
                    video.height, !video.isVideoOnly)
            }.distinctBy { it.id }.sortedByDescending { it.height }
        val hls = info.hlsUrl?.takeIf { it.isNotBlank() }
        val dash = info.dashMpdUrl?.takeIf { it.isNotBlank() }
        if (videos.isEmpty() && hls == null && dash == null) error("No se encontró un stream compatible para este vídeo")
        ResolvedStream(videos, audios, hls, dash, info.streamType, info.duration,
            info.uploaderUrl, info.uploaderName, info.uploaderAvatars.firstOrNull()?.url,
            info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() })
    }
}

private class ExtractorDownloader : Downloader() {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
    override fun execute(request: Request): Response {
        val builder = okhttp3.Request.Builder().url(request.url())
            .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        val body = request.dataToSend()?.toRequestBody()
            ?: if (request.httpMethod() in setOf("POST", "PUT", "PATCH")) ByteArray(0).toRequestBody() else null
        builder.method(request.httpMethod(), body)
        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) throw ReCaptchaException("YouTube solicita verificación", request.url())
            return Response(response.code, response.message, response.headers.toMultimap(),
                response.body?.string(), response.request.url.toString())
        }
    }
}

fun StreamInfoItem.toVideoItem(fallbackChannelUrl: String? = null, fallbackChannelName: String? = null): VideoItem =
    VideoItem(id = canonicalVideoUrl(url), title = name, channel = uploaderName?.takeIf { it.isNotBlank() } ?: fallbackChannelName.orEmpty(),
        subscribers = "", views = if (viewCount >= 0) "$viewCount vistas" else "",
        published = textualUploadDate ?: "", durationMs = duration.coerceAtLeast(0) * 1000,
        colorA = 0xFF1A73E8, colorB = 0xFF0B2A57,
        thumbnailUrl = thumbnails.firstOrNull()?.url, channelUrl = uploaderUrl?.takeIf { it.isNotBlank() } ?: fallbackChannelUrl,
        viewCount = viewCount, publishedAt = uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli() ?: 0,
        channelAvatarUrl = uploaderAvatars.firstOrNull()?.url)
