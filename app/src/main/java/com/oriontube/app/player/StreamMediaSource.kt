package com.oriontube.app.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import com.oriontube.app.data.stream.SubtitleTrack
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeOtfDashManifestCreator
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubePostLiveStreamDvrDashManifestCreator
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.ByteArrayInputStream

/** Se invoca en IO: la generación de manifiestos OTF puede hacer peticiones de red. */
@OptIn(UnstableApi::class)
fun createStreamSource(
    stream: Stream,
    type: StreamType,
    duration: Long,
    http: DefaultHttpDataSource.Factory,
    subtitles: List<SubtitleTrack> = emptyList(),
): MediaSource {
    val uri = Uri.parse(stream.content)
    val subtitleConfigurations = subtitles.map { subtitle ->
        MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
            .setMimeType(subtitle.mimeType)
            .setLanguage(subtitle.languageTag)
            .setLabel(subtitle.label)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
    }
    val mediaItem = MediaItem.Builder()
        .setUri(uri)
        .apply {
            stream.format?.mimeType?.takeIf { it.isNotBlank() }?.let(::setMimeType)
            if (subtitleConfigurations.isNotEmpty()) setSubtitleConfigurations(subtitleConfigurations)
        }
        .build()
    return when (stream.deliveryMethod) {
        DeliveryMethod.PROGRESSIVE_HTTP ->
            DefaultMediaSourceFactory(http).createMediaSource(mediaItem)
        DeliveryMethod.HLS ->
            DefaultMediaSourceFactory(http).createMediaSource(
                mediaItem.buildUpon().setMimeType(MimeTypes.APPLICATION_M3U8).build()
            )
        DeliveryMethod.DASH -> if (stream.isUrl) {
            DefaultMediaSourceFactory(http).createMediaSource(
                mediaItem.buildUpon().setMimeType(MimeTypes.APPLICATION_MPD).build()
            )
        } else {
            val itag = requireNotNull(stream.itagItem) { "Faltan datos de la pista DASH" }
            val text = when (type) {
                StreamType.VIDEO_STREAM -> YoutubeOtfDashManifestCreator.fromOtfStreamingUrl(stream.content, itag, duration)
                StreamType.POST_LIVE_STREAM -> YoutubePostLiveStreamDvrDashManifestCreator
                    .fromPostLiveStreamDvrStreamingUrl(stream.content, itag, itag.targetDurationSec, duration)
                else -> error("Pista DASH no compatible con este directo")
            }
            val manifest = DashManifestParser().parse(uri, ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))
            // Los manifiestos OTF generados no admiten subtítulos sideloaded de forma fiable.
            DashMediaSource.Factory(http).createMediaSource(manifest, MediaItem.fromUri(uri))
        }
        else -> error("Formato de reproducción no compatible")
    }
}
