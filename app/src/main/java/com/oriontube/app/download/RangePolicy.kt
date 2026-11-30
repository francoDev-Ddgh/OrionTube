package com.oriontube.app.download

/** Solo anexar si el servidor confirma inequívocamente el desplazamiento solicitado. */
fun rangeMatches(offset: Long, code: Int, header: String?): Boolean {
    if (offset <= 0 || code != 206 || header == null) return false
    val match = Regex("bytes (\\d+)-(\\d+)/(\\d+|\\*)", RegexOption.IGNORE_CASE).matchEntire(header.trim()) ?: return false
    val start = match.groupValues[1].toLongOrNull() ?: return false
    val end = match.groupValues[2].toLongOrNull() ?: return false
    val total = match.groupValues[3].toLongOrNull()
    return start == offset && end >= start && (total == null || end < total)
}
