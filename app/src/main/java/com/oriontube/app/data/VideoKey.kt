package com.oriontube.app.data

import java.net.URI
import java.net.URLDecoder
import java.util.Locale

/** Una identidad estable para watch, shorts, live y youtu.be; no modifica otras plataformas. */
fun canonicalVideoUrl(value: String): String = try {
    val uri = URI(value)
    val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
    val path = uri.path.orEmpty().trim('/')
    val id = when {
        host == "youtu.be" -> path.substringBefore('/')
        host == "youtube.com" || host.endsWith(".youtube.com") -> when {
            path == "watch" -> uri.rawQuery.orEmpty().split('&').mapNotNull {
                val pair = it.split('=', limit = 2)
                if (pair.size == 2 && pair[0] == "v") URLDecoder.decode(pair[1], "UTF-8") else null
            }.firstOrNull()
            path.startsWith("shorts/") || path.startsWith("live/") || path.startsWith("embed/") -> path.substringAfter('/').substringBefore('/')
            else -> null
        }
        else -> null
    }
    if (id != null && id.matches(Regex("[A-Za-z0-9_-]{11}"))) "https://www.youtube.com/watch?v=$id" else value
} catch (_: Exception) { value }

/** El bloqueo solo desaparece al cambiarlo a like; un segundo like elimina el like. */
fun nextRating(previous: Int?, selected: Int): Int? {
    require(selected == 1 || selected == -1)
    return if (previous == 1 && selected == 1) null else selected
}
