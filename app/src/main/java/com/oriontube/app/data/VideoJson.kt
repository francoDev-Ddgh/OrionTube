package com.oriontube.app.data

import org.json.JSONArray
import org.json.JSONObject

/** Serialización ligera para conservar colas y cachés sin añadir otra base de datos. */
object VideoJson {
    fun toJson(item: VideoItem): JSONObject = JSONObject().apply {
        put("id", item.id)
        put("title", item.title)
        put("channel", item.channel)
        put("subscribers", item.subscribers)
        put("views", item.views)
        put("published", item.published)
        put("durationMs", item.durationMs)
        put("colorA", item.colorA)
        put("colorB", item.colorB)
        put("thumbnailUrl", item.thumbnailUrl)
        put("channelUrl", item.channelUrl)
        put("viewCount", item.viewCount)
        put("publishedAt", item.publishedAt)
        put("channelAvatarUrl", item.channelAvatarUrl)
    }

    fun fromJson(value: JSONObject): VideoItem = VideoItem(
        id = value.optString("id"),
        title = value.optString("title"),
        channel = value.optString("channel"),
        subscribers = value.optString("subscribers"),
        views = value.optString("views"),
        published = value.optString("published"),
        durationMs = value.optLong("durationMs", 0L),
        colorA = value.optLong("colorA", 0xFF1A73E8),
        colorB = value.optLong("colorB", 0xFF0B2A57),
        thumbnailUrl = value.nullableString("thumbnailUrl"),
        channelUrl = value.nullableString("channelUrl"),
        viewCount = value.optLong("viewCount", -1L),
        publishedAt = value.optLong("publishedAt", 0L),
        channelAvatarUrl = value.nullableString("channelAvatarUrl"),
    )

    fun listToJson(items: List<VideoItem>): String = JSONArray().apply {
        items.forEach { put(toJson(it)) }
    }.toString()

    fun listFromJson(text: String?): List<VideoItem> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(text)
            buildList {
                for (index in 0 until array.length()) {
                    val value = array.optJSONObject(index) ?: continue
                    add(fromJson(value))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun JSONObject.nullableString(key: String): String? =
        if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null
}
