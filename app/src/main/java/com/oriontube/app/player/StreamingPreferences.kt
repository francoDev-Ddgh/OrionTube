package com.oriontube.app.player

import android.content.Context

class StreamingPreferences(context: Context) {
    val prefs = context.applicationContext.getSharedPreferences("streaming_preferences", Context.MODE_PRIVATE)
    val normal: Int get() = prefs.getInt("normal_height", 720)
    val pip: Int get() = prefs.getInt("pip_height", 360)
    fun save(isPip: Boolean, height: Int) {
        require(height in qualities)
        prefs.edit().putInt(if (isPip) "pip_height" else "normal_height", height).apply()
    }
    companion object { val qualities = listOf(144, 240, 360, 480, 720, 1080, 1440, 2160) }
}

/** No sube si no existe una opción válida en o debajo del límite. */
fun bestHeight(heights: List<Int>, maximum: Int): Int? = heights.filter { it in 1..maximum }.maxOrNull()
