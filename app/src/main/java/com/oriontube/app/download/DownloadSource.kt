package com.oriontube.app.download

import android.os.Build
import com.oriontube.app.data.stream.NewPipeSource
import com.oriontube.app.player.languageScore
import com.oriontube.app.player.resolveTrackLocale
import com.oriontube.app.player.isOriginalTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo

data class DownloadChoice(val videoId: String?, val audioId: String?, val label: String, val mode: String,
                          val container: String = "mp4")
data class DownloadSources(val choices: List<DownloadChoice>, val urls: Map<String, String>,
                           val containers: Map<String, String>)

/** Sólo pistas progresivas para las que tenemos un contenedor y procesamiento conocidos. */
suspend fun downloadSources(url: String): DownloadSources = withContext(Dispatchers.IO) {
    NewPipeSource.updateLocalization()
    val info = StreamInfo.getInfo(url)
    fun downloadable(stream: org.schabi.newpipe.extractor.stream.Stream): Boolean =
        stream.isUrl && (stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP ||
            stream.deliveryMethod == DeliveryMethod.DASH)
    val audios = info.audioStreams.filter {
        downloadable(it) &&
            (it.format == MediaFormat.M4A || (Build.VERSION.SDK_INT >= 29 && it.format == MediaFormat.WEBMA_OPUS))
    }
    val videos = (info.videoStreams + info.videoOnlyStreams).filter {
        downloadable(it) &&
            (it.format == MediaFormat.MPEG_4 || (Build.VERSION.SDK_INT >= 29 && it.format == MediaFormat.WEBM &&
                isWebmMuxableVideoCodec(it.codec)))
    }
    fun audioKey(a: org.schabi.newpipe.extractor.stream.AudioStream): String =
        "audio:${a.id}:${a.audioTrackId.orEmpty()}:${a.audioLocale?.toLanguageTag().orEmpty()}:${a.averageBitrate}"
    fun videoKey(v: org.schabi.newpipe.extractor.stream.VideoStream): String = "video:${v.id}"
    fun audioContainer(a: org.schabi.newpipe.extractor.stream.AudioStream) = if (a.format == MediaFormat.M4A) "mp4" else "webm"
    fun videoContainer(v: org.schabi.newpipe.extractor.stream.VideoStream) = if (v.format == MediaFormat.MPEG_4) "mp4" else "webm"
    val urls = videos.associate { videoKey(it) to it.content } + audios.associate { audioKey(it) to it.content }
    val containers = videos.associate { videoKey(it) to videoContainer(it) } + audios.associate { audioKey(it) to audioContainer(it) }
    val choices = mutableListOf<DownloadChoice>()
    for (v in videos) {
        val container = videoContainer(v)
        val compatible = audios.filter { audioContainer(it) == container }
        val bestAudio = compatible.maxWithOrNull(compareBy<org.schabi.newpipe.extractor.stream.AudioStream> {
            languageScore(resolveTrackLocale(it.audioLocale, it.audioTrackId)?.toLanguageTag(), java.util.Locale.getDefault())
        }.thenBy { isOriginalTrack(it.audioTrackType?.name, it.audioTrackName) }.thenBy { it.averageBitrate })
        if (!v.isVideoOnly || bestAudio != null) {
            val source = if (v.deliveryMethod == DeliveryMethod.DASH) " · DASH" else ""
            choices += DownloadChoice(videoKey(v), if (v.isVideoOnly) bestAudio?.let(::audioKey) else null,
                "${v.resolution ?: "Vídeo"} · ${container.uppercase()}$source${if (v.isVideoOnly) " + audio" else " · audio incluido"}", "video", container)
        }
    }
    audios.forEachIndexed { index, a ->
        val language = a.audioLocale?.getDisplayName(java.util.Locale.getDefault())
            ?: a.audioTrackName ?: "Pista ${index + 1}"
        val container = audioContainer(a)
        val format = if (container == "mp4") "M4A" else "Opus → Ogg"
        choices += DownloadChoice(null, audioKey(a), "$language · $format · ${a.averageBitrate} kbps", "audio", container)
    }
    DownloadSources(choices.distinctBy { Triple(it.videoId, it.audioId, it.mode) }, urls, containers)
}
