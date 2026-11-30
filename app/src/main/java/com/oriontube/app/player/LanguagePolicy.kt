package com.oriontube.app.player

import java.util.Locale

/** Resolve YouTube's track ID, e.g. es-419.4; reject unknown and non-language IDs. */
fun resolveTrackLocale(audioLocale: Locale?, trackId: String?): Locale? {
    if (audioLocale != null && audioLocale.language.isNotBlank() && audioLocale.language != "und") return audioLocale
    val tag = trackId?.substringBefore('.')?.replace('_', '-') ?: return null
    if (!tag.matches(Regex("[A-Za-z]{2,3}(?:-[A-Za-z0-9]{2,8})*"))) return null
    val parsed = Locale.forLanguageTag(tag)
    return parsed.takeIf { it.language.isNotBlank() && it.language != "und" }
}

fun languageScore(candidate: String?, target: Locale): Int {
    val locale = resolveTrackLocale(null, candidate) ?: return 0
    if (!locale.language.equals(target.language, ignoreCase = true)) return 0
    if (target.country.isNotEmpty() && locale.country.equals(target.country, ignoreCase = true)) return 100
    if (target.language.equals("es", ignoreCase = true)) return when (locale.country.uppercase(Locale.ROOT)) {
        "419" -> 80
        "MX" -> 70
        "ES" -> 60
        else -> 50
    }
    return 50
}

fun trackDisplayName(locale: Locale?, trackName: String?, trackId: String?, type: String?,
                     number: Int, displayLocale: Locale = Locale.getDefault()): String {
    val resolved = resolveTrackLocale(locale, trackId)
    val name = resolved?.getDisplayName(displayLocale)?.takeIf { it.isNotBlank() }
        ?: trackName?.trim()?.takeIf { it.isNotEmpty() }
        ?: "Pista $number"
    val capitalized = name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(displayLocale) else it.toString() }
    val actualType = type?.uppercase(Locale.ROOT) ?: if (trackName?.contains("original", true) == true) "ORIGINAL" else null
    val suffix = when (actualType) {
        "ORIGINAL" -> " (original)"
        "DUBBED" -> " (doblaje)"
        "DESCRIPTIVE" -> " (descriptivo)"
        else -> ""
    }
    return if (suffix.isNotEmpty() && capitalized.endsWith(suffix, ignoreCase = true)) capitalized else capitalized + suffix
}

fun isOriginalTrack(type: String?, name: String?): Boolean =
    type == "ORIGINAL" || (type == null && name?.contains("original", ignoreCase = true) == true)

/** Tracks without IDs are grouped only when their available identifying metadata agrees. */
fun audioTrackKey(trackId: String?, locale: Locale?, name: String?, type: String?): String =
    trackId?.takeIf { it.isNotBlank() }?.let { "id:$it" }
        ?: listOf("metadata", locale?.toLanguageTag().orEmpty(), name.orEmpty(), type.orEmpty()).joinToString(":")
