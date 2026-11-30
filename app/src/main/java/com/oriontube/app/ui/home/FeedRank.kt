package com.oriontube.app.ui.home

import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.canonicalVideoUrl

/** Mezcla diversidad por canal, recientes y los más vistos de las páginas recuperadas. */
fun mixFeed(channels: List<List<VideoItem>>): List<VideoItem> {
    val queues = channels.map { items ->
        val recent = items.take(12)
        val popular = items.filter { it.viewCount >= 0 }.sortedByDescending { it.viewCount }.take(12)
        buildList {
            for (i in 0 until maxOf(recent.size, popular.size)) {
                recent.getOrNull(i)?.let(::add)
                popular.getOrNull(i)?.let(::add)
            }
        }.distinctBy { canonicalVideoUrl(it.id) }
    }
    val merged = buildList {
        for (i in 0 until (queues.maxOfOrNull { it.size } ?: 0)) {
            queues.forEach { it.getOrNull(i)?.let(::add) }
        }
    }
    return merged.distinctBy { canonicalVideoUrl(it.id) }
}
