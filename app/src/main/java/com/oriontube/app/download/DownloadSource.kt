package com.oriontube.app.download

import com.oriontube.app.data.stream.NewPipeSource
import com.oriontube.app.player.languageScore
import com.oriontube.app.player.resolveTrackLocale
import com.oriontube.app.player.isOriginalTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo

data class DownloadChoice(val videoId: String?, val audioId: String?, val label: String, val mode: String)
data class DownloadSources(val choices: List<DownloadChoice>, val urls: Map<String, String>)

/** Primera versión: MP4/M4A progresivos. No se afirma que DASH/HLS sean descargables. */
suspend fun downloadSources(url: String): DownloadSources = withContext(Dispatchers.IO) {
    NewPipeSource.updateLocalization()
    val info = StreamInfo.getInfo(url)
    val audios = info.audioStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.format == MediaFormat.M4A }
    val videos = (info.videoStreams + info.videoOnlyStreams).filter {
        it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.format == MediaFormat.MPEG_4
    }
    fun audioKey(a: org.schabi.newpipe.extractor.stream.AudioStream): String =
        "audio:${a.id}:${a.audioTrackId.orEmpty()}:${a.audioLocale?.toLanguageTag().orEmpty()}:${a.averageBitrate}"
    fun videoKey(v: org.schabi.newpipe.extractor.stream.VideoStream): String = "video:${v.id}"
    val urls = videos.associate { videoKey(it) to it.content } + audios.associate { audioKey(it) to it.content }
    val bestAudio = audios.maxWithOrNull(compareBy<org.schabi.newpipe.extractor.stream.AudioStream> {
        languageScore(resolveTrackLocale(it.audioLocale, it.audioTrackId)?.toLanguageTag(), java.util.Locale.getDefault())
    }.thenBy { isOriginalTrack(it.audioTrackType?.name, it.audioTrackName) }.thenBy { it.averageBitrate })
    val choices = mutableListOf<DownloadChoice>()
    for (v in videos) {
        if (!v.isVideoOnly || bestAudio != null) {
            choices += DownloadChoice(videoKey(v), if (v.isVideoOnly) bestAudio?.let(::audioKey) else null,
                "${v.resolution ?: "Vídeo"} · MP4${if (v.isVideoOnly) " + audio" else " · audio incluido"}", "video")
        }
    }
    audios.forEachIndexed { index, a ->
        val language = a.audioLocale?.getDisplayName(java.util.Locale.getDefault())
            ?: a.audioTrackName ?: "Pista ${index + 1}"
        choices += DownloadChoice(null, audioKey(a), "$language · M4A · ${a.averageBitrate} kbps", "audio")
    }
    DownloadSources(choices.distinctBy { Triple(it.videoId, it.audioId, it.mode) }, urls)
}
