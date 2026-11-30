package com.oriontube.app.player

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeOtfDashManifestCreator
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubePostLiveStreamDvrDashManifestCreator
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.ByteArrayInputStream

/** Se invoca en IO: la generación de manifiestos OTF puede hacer peticiones de red. */
fun createStreamSource(stream: Stream, type: StreamType, duration: Long,
                       http: DefaultHttpDataSource.Factory): MediaSource {
    val uri = Uri.parse(stream.content)
    val item = MediaItem.fromUri(uri)
    return when (stream.deliveryMethod) {
        DeliveryMethod.PROGRESSIVE_HTTP -> ProgressiveMediaSource.Factory(http).createMediaSource(item)
        DeliveryMethod.HLS -> HlsMediaSource.Factory(http).createMediaSource(item)
        DeliveryMethod.DASH -> if (stream.isUrl) {
            DashMediaSource.Factory(http).createMediaSource(item)
        } else {
            val itag = requireNotNull(stream.itagItem) { "Faltan datos de la pista DASH" }
            val text = when (type) {
                StreamType.VIDEO_STREAM -> YoutubeOtfDashManifestCreator.fromOtfStreamingUrl(stream.content, itag, duration)
                StreamType.POST_LIVE_STREAM -> YoutubePostLiveStreamDvrDashManifestCreator
                    .fromPostLiveStreamDvrStreamingUrl(stream.content, itag, itag.targetDurationSec, duration)
                else -> error("Pista DASH no compatible con este directo")
            }
            val manifest = DashManifestParser().parse(uri, ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))
            DashMediaSource.Factory(http).createMediaSource(manifest, item)
        }
        else -> error("Formato de reproducción no compatible")
    }
}
