package com.oriontube.app.player

import androidx.media3.common.PlaybackException

/** Objetivo del asignador compartido para audio y vídeo; no es almacenamiento en disco. */
const val PLAYBACK_BUFFER_TARGET_BYTES = 80 * 1024 * 1024

fun shouldRetryPlayback(errorCode: Int, httpStatus: Int?): Boolean = when (errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> true
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> httpStatus == 408 || httpStatus == 429 ||
        (httpStatus != null && httpStatus in 500..599)
    else -> false
}

fun retryDelayMs(attempt: Int): Long = when (attempt) {
    0 -> 1_000L
    1 -> 2_000L
    2 -> 4_000L
    3 -> 8_000L
    else -> 15_000L
}
