package com.oriontube.app.data.channel

import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.bestImageUrl
import com.oriontube.app.data.feed.ChannelSubscription
import com.oriontube.app.data.feed.FeedSource
import com.oriontube.app.data.stream.NewPipeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.channel.ChannelInfo

data class ChannelDetails(val url: String, val name: String, val avatar: String?, val banner: String?,
                          val subscribers: Long, val description: String, val videos: List<VideoItem>)

object ChannelSource {
    suspend fun load(url: String): ChannelDetails = coroutineScope {
        val metadata = async(Dispatchers.IO) {
            NewPipeSource.updateLocalization()
            ChannelInfo.getInfo(url)
        }
        val info = metadata.await()
        val videos = FeedSource.channelVideos(ChannelSubscription(url, info.name, 0))
        ChannelDetails(url, info.name, info.avatars.bestImageUrl(), info.banners.bestImageUrl(),
            info.subscriberCount, info.description.orEmpty(), videos)
    }
}
