package com.oriontube.app.ui.player

import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.canonicalVideoUrl
import com.oriontube.app.ui.home.mixFeed

/** Entrecruza fuentes y nunca recomienda el vídeo actual ni un dislike local. */
fun mixRecommendations(current: String, blocked: Set<String>, sources: List<List<VideoItem>>): List<VideoItem> {
    val currentUrl = canonicalVideoUrl(current)
    val blockedUrls = blocked.map(::canonicalVideoUrl).toSet()
    return mixFeed(sources).filter { video ->
        val url = canonicalVideoUrl(video.id)
        url != currentUrl && url !in blockedUrls
    }
}
