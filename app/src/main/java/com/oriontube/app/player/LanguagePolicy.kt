package com.oriontube.app.player

import java.util.Locale

/** Exact locale, then same language; null and und are unknown, never guessed. */
fun languageScore(candidate: String?, target: Locale): Int {
    if (candidate.isNullOrBlank()) return 0
    val locale = Locale.forLanguageTag(candidate.replace('_', '-'))
    if (locale.language.isBlank() || locale.language == "und" ||
        !locale.language.equals(target.language, ignoreCase = true)) return 0
    return if (locale.toLanguageTag().equals(target.toLanguageTag(), ignoreCase = true)) 2 else 1
}
