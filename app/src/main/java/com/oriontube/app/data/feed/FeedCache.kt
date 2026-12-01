package com.oriontube.app.data.feed

import android.content.Context
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.VideoJson

/** Última mezcla del feed para mostrar algo inmediatamente y sin conexión. */
class FeedCache(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("feed_cache", Context.MODE_PRIVATE)

    fun load(): List<VideoItem> = VideoJson.listFromJson(prefs.getString("videos", null))

    fun save(videos: List<VideoItem>) {
        prefs.edit()
            .putString("videos", VideoJson.listToJson(videos))
            .putLong("saved_at", System.currentTimeMillis())
            .apply()
    }

    fun clear() = prefs.edit().clear().apply()
}
