package com.oriontube.app.data.feed

import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.bestImageUrl
import com.oriontube.app.data.canonicalVideoUrl
import com.oriontube.app.data.stream.NewPipeSource
import com.oriontube.app.data.stream.toVideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** Metadata y páginas de canal; no descarga manifiestos temporales hasta reproducir. */
object FeedSource {
    suspend fun likedVideo(url: String): ViewedVideo = withContext(Dispatchers.IO) {
        NewPipeSource.updateLocalization()
        val info = StreamInfo.getInfo(url)
        ViewedVideo(canonicalVideoUrl(info.url), info.name, info.uploaderUrl.orEmpty(), info.uploaderName.orEmpty(),
            info.thumbnails.bestImageUrl(), info.duration.coerceAtLeast(0) * 1000, 0)
    }

    suspend fun channelVideos(channel: ChannelSubscription): List<VideoItem> = withContext(Dispatchers.IO) {
        NewPipeSource.updateLocalization()
        val info = ChannelInfo.getInfo(channel.channelUrl)
        val service = NewPipe.getServiceByUrl(channel.channelUrl)
        val tab = info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) }
            ?: return@withContext emptyList()
        val extractor = service.getChannelTabExtractor(tab)
        extractor.fetchPage()
        var page = extractor.initialPage
        val result = mutableListOf<VideoItem>()
        for (index in 0 until 3) {
            result.addAll(page.items.filterIsInstance<StreamInfoItem>().map { it.toVideoItem(channel.channelUrl, channel.name) })
            val next = page.nextPage ?: break
            if (index == 2) break
            try { page = extractor.getPage(next) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { break }
        }
        // Una búsqueda adicional puede aportar videos antiguos populares sin confiar
        // en el nombre del canal: solo aceptamos la misma URL de autor.
        if (channel.name.isNotBlank()) {
            try {
                result.addAll(NewPipeSource.search(channel.name).filter { it.channelUrl == channel.channelUrl })
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { /* los recientes siguen disponibles */ }
        }
        result.distinctBy { it.id }
    }

    suspend fun trending(): List<VideoItem> = withContext(Dispatchers.IO) {
        NewPipeSource.updateLocalization()
        val extractor = NewPipe.getService("YouTube").kioskList.defaultKioskExtractor
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }
    }
}
