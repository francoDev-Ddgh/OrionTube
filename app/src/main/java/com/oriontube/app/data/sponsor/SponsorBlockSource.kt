package com.oriontube.app.data.sponsor

import android.util.Log
import com.oriontube.app.data.canonicalVideoUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

data class SponsorSegment(val startMs: Long, val endMs: Long, val category: String)

/** Consulta SponsorBlock; cualquier fallo se trata como «sin segmentos». */
object SponsorBlockSource {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val cache = mutableMapOf<String, List<SponsorSegment>>()

    suspend fun segments(videoUrl: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        val id = youtubeId(videoUrl) ?: return@withContext emptyList()
        synchronized(cache) { cache[id] }?.let { return@withContext it }
        val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$id"
        try {
            val request = Request.Builder().url(url).header("User-Agent", "OrionTube/0.1").build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList<SponsorSegment>()
                val body = response.body?.string().orEmpty()
                if (body.isBlank() || body == "[]") {
                    synchronized(cache) { cache[id] = emptyList() }
                    return@use emptyList<SponsorSegment>()
                }
                val array = JSONArray(body)
                val result = buildList {
                    for (index in 0 until array.length()) {
                        val entry = array.optJSONObject(index) ?: continue
                        val pair = entry.optJSONArray("segment") ?: continue
                        if (pair.length() < 2) continue
                        val start = (pair.optDouble(0, 0.0) * 1000).toLong()
                        val end = (pair.optDouble(1, 0.0) * 1000).toLong()
                        if (end <= start) continue
                        add(SponsorSegment(start, end, entry.optString("category", "sponsor")))
                    }
                }.sortedBy { it.startMs }
                synchronized(cache) { cache[id] = result }
                result
            }
        } catch (e: Exception) {
            Log.d("OrionTubeSponsor", "No se pudo consultar SponsorBlock", e)
            emptyList()
        }
    }

    fun youtubeId(url: String): String? {
        val canonical = canonicalVideoUrl(url)
        if (!canonical.startsWith("https://www.youtube.com/watch?v=")) return null
        return Regex("[?&]v=([A-Za-z0-9_-]{11})").find(canonical)?.groupValues?.get(1)
    }
}
