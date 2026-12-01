package com.oriontube.app.download

import com.oriontube.app.data.stream.NewPipeSource
import com.oriontube.app.player.languageScore
import com.oriontube.app.player.resolveTrackLocale
import com.oriontube.app.player.isOriginalTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.VideoStream

data class DownloadChoice(
    val videoId: String?,
    val audioId: String?,
    val label: String,
    val mode: String,
    val container: String = "mp4",
    val videoOnly: Boolean = false,
)

data class DownloadSources(
    val choices: List<DownloadChoice>,
    val urls: Map<String, String>,
    val containers: Map<String, String>,
)

/**
 * Descargas progresivas al estilo de NewPipe: se baja el vídeo y el audio por separado y se
 * unen localmente. Así se cubren las calidades adaptativas de YouTube sin ffmpeg.
 */
suspend fun downloadSources(url: String): DownloadSources = withContext(Dispatchers.IO) {
    NewPipeSource.updateLocalization()
    val info = StreamInfo.getInfo(url)
    fun downloadable(stream: Stream): Boolean =
        stream.isUrl && stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP

    val audios = info.audioStreams.filter {
        downloadable(it) && it.format in setOf(
            MediaFormat.M4A,
            MediaFormat.WEBMA_OPUS,
            MediaFormat.WEBMA,
        )
    }
    // Los muxers propios escriben el contenedor sin depender de MediaMuxer ni de la API 29:
    // VP8/VP9/AV1 + Opus/Vorbis y AVC + AAC se pueden descargar en cualquier Android 8+.
    val videos = (info.videoStreams + info.videoOnlyStreams).filter {
        downloadable(it) && it.format in setOf(MediaFormat.MPEG_4, MediaFormat.WEBM)
    }

    fun audioKey(a: AudioStream): String =
        "audio:${a.id}:${a.format?.name ?: "desconocido"}:${a.audioTrackId.orEmpty()}:" +
            "${a.audioLocale?.toLanguageTag().orEmpty()}:${a.averageBitrate}"
    fun videoKey(v: VideoStream): String = "video:${v.id}"
    fun audioContainer(a: AudioStream) =
        if (a.format == MediaFormat.M4A) "mp4" else "webm"
    fun videoContainer(v: VideoStream) =
        if (v.format == MediaFormat.MPEG_4) "mp4" else "webm"
    fun audioFormat(a: AudioStream) = when (a.format) {
        MediaFormat.M4A -> "M4A"
        MediaFormat.WEBMA_OPUS -> "Opus → Ogg"
        MediaFormat.WEBMA -> "Vorbis → Ogg"
        else -> a.format?.name ?: "Desconocido"
    }

    val urls = videos.associate { videoKey(it) to it.content } +
        audios.associate { audioKey(it) to it.content }
    val containers = videos.associate { videoKey(it) to videoContainer(it) } +
        audios.associate { audioKey(it) to audioContainer(it) }
    val choices = mutableListOf<DownloadChoice>()
    for (v in videos) {
        val container = videoContainer(v)
        val compatible = audios.filter { audioContainer(it) == container }
        val bestAudio = compatible.maxWithOrNull(
            compareBy<AudioStream> {
                languageScore(
                    resolveTrackLocale(it.audioLocale, it.audioTrackId)?.toLanguageTag(),
                    java.util.Locale.getDefault(),
                )
            }.thenBy { isOriginalTrack(it.audioTrackType?.name, it.audioTrackName) }
                .thenBy { it.averageBitrate },
        )
        if (v.isVideoOnly && bestAudio == null && audios.isNotEmpty()) continue
        val suffix = when {
            !v.isVideoOnly -> " · audio incluido"
            bestAudio != null -> " + audio"
            else -> " · sin audio"
        }
        choices += DownloadChoice(
            videoKey(v),
            if (v.isVideoOnly) bestAudio?.let(::audioKey) else null,
            "${v.resolution ?: "Vídeo"} · ${container.uppercase()}$suffix",
            "video",
            container,
            v.isVideoOnly,
        )
    }
    audios.forEachIndexed { index, a ->
        val language = a.audioLocale?.getDisplayName(java.util.Locale.getDefault())
            ?: a.audioTrackName ?: "Pista ${index + 1}"
        val container = audioContainer(a)
        choices += DownloadChoice(
            null,
            audioKey(a),
            "$language · ${audioFormat(a)} · ${a.averageBitrate} kbps",
            "audio",
            container,
        )
    }
    DownloadSources(
        choices.distinctBy { Triple(it.videoId, it.audioId, it.mode) },
        urls,
        containers,
    )
}
