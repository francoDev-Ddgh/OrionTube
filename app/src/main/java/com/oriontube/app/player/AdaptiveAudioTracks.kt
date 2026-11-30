package com.oriontube.app.player

import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Tracks
import com.oriontube.app.data.stream.AudioQuality
import java.util.Locale

/** Media3 groups are not necessarily YouTube audioTrackId groups. Group by the
 * metadata actually exposed by the manifest; never invent a language. */
data class AdaptiveAudioTrack(val key: String, val label: String, val locale: Locale?, val original: Boolean,
                              val group: Tracks.Group, val indices: List<Int>, val selected: Boolean)

fun adaptiveAudioTracks(tracks: Tracks, extracted: List<AudioQuality>): List<AdaptiveAudioTrack> {
    val result = mutableListOf<AdaptiveAudioTrack>()
    tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.forEach { group ->
        val supported = (0 until group.length).filter(group::isTrackSupported)
        val perLanguage = supported.groupBy { index ->
            val f = group.getTrackFormat(index)
            val locale = resolveTrackLocale(f.language?.let(Locale::forLanguageTag), f.id)
            listOf(locale?.toLanguageTag().orEmpty(), f.label.orEmpty(),
                (f.roleFlags and C.ROLE_FLAG_DESCRIBES_VIDEO).toString()).joinToString("|")
        }
        perLanguage.forEach { (key, indices) ->
            val f = group.getTrackFormat(indices.first())
            val locale = resolveTrackLocale(f.language?.let(Locale::forLanguageTag), f.id)
            val matched = extracted.firstOrNull { it.languageTag != null && locale != null &&
                Locale.forLanguageTag(it.languageTag).language == locale.language &&
                Locale.forLanguageTag(it.languageTag).country == locale.country }
            val original = matched?.original ?: isOriginalTrack(null, f.label)
            val type = when {
                original -> "ORIGINAL"
                f.roleFlags and C.ROLE_FLAG_DESCRIBES_VIDEO != 0 -> "DESCRIPTIVE"
                else -> null
            }
            if (locale == null && f.label.isNullOrBlank())
                Log.d("OrionTubeAudio", "Sin nombre de pista: trackId=${f.id}, trackName=${f.label}")
            result.add(AdaptiveAudioTrack(key,
                trackDisplayName(locale, f.label, f.id, type, result.size + 1), locale, original,
                group, indices, indices.any(group::isTrackSelected)))
        }
    }
    // Keep separate representations for distinct languages/roles, not bitrates.
    return result.groupBy { it.key }.values.map { same ->
        same.firstOrNull { it.selected } ?: same.first()
    }.sortedByDescending { it.original }
}
