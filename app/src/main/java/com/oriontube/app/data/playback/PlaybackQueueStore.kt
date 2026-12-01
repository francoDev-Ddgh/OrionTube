package com.oriontube.app.data.playback

import android.content.Context
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.VideoJson

/** Cola y preferencias de reproducción persistentes entre cierres de la app. */
class PlaybackQueueStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("playback_queue", Context.MODE_PRIVATE)

    data class State(
        val items: List<VideoItem> = emptyList(),
        val index: Int = 0,
        val repeatMode: Int = 0,
        val shuffle: Boolean = false,
        val autoplay: Boolean = true,
    )

    fun load(): State = State(
        items = VideoJson.listFromJson(prefs.getString("items", null)),
        index = prefs.getInt("index", 0),
        repeatMode = prefs.getInt("repeat", 0),
        shuffle = prefs.getBoolean("shuffle", false),
        autoplay = prefs.getBoolean("autoplay", true),
    )

    fun save(state: State) {
        prefs.edit()
            .putString("items", VideoJson.listToJson(state.items))
            .putInt("index", state.index)
            .putInt("repeat", state.repeatMode)
            .putBoolean("shuffle", state.shuffle)
            .putBoolean("autoplay", state.autoplay)
            .apply()
    }

    fun clear() = prefs.edit().clear().apply()
}
