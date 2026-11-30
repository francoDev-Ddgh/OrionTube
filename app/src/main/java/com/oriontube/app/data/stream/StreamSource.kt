package com.oriontube.app.data.stream

import com.oriontube.app.data.VideoItem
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
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** Las URLs son temporales: resolver de nuevo al abrir cada vídeo. */
data class ResolvedStream(val videoUrl: String, val audioUrl: String? = null, val hls: Boolean = false)
interface StreamSource {
    suspend fun search(query: String): List<VideoItem>
    suspend fun resolve(url: String): ResolvedStream
}

object NewPipeSource : StreamSource {
    init { NewPipe.init(ExtractorDownloader()) }

    override suspend fun search(query: String): List<VideoItem> = withContext(Dispatchers.IO) {
        val extractor = NewPipe.getService("YouTube").getSearchExtractor(query)
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<StreamInfoItem>().map {
            VideoItem(id = it.url, title = it.name, channel = it.uploaderName ?: "",
                subscribers = "", views = if (it.viewCount >= 0) "${it.viewCount} vistas" else "",
                published = it.textualUploadDate ?: "", durationMs = it.duration.coerceAtLeast(0) * 1000,
                colorA = 0xFF1A73E8, colorB = 0xFF0B2A57,
                thumbnailUrl = it.thumbnails.firstOrNull()?.url)
        }
    }

    override suspend fun resolve(url: String): ResolvedStream = withContext(Dispatchers.IO) {
        val info = StreamInfo.getInfo(url)
        // Los streams separados permiten más calidad; limitar a 720p para un inicio razonable.
        val video = info.videoOnlyStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .filter { it.height in 1..720 }.maxByOrNull { it.height }
        val audio = info.audioStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .maxByOrNull { it.averageBitrate }
        val combined = info.videoStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .maxByOrNull { it.height }
        when {
            video != null && audio != null -> ResolvedStream(video.content, audio.content)
            combined != null -> ResolvedStream(combined.content)
            !info.hlsUrl.isNullOrBlank() -> ResolvedStream(info.hlsUrl, hls = true)
            else -> error("No se encontró un stream compatible para este vídeo")
        }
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
