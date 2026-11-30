package com.oriontube.app.download

/** MediaMuxer WebM soporta VP8/VP9, no AV1; una etiqueta desconocida no basta. */
fun isWebmMuxableVideoCodec(codec: String?): Boolean {
    val value = codec?.trim()?.lowercase() ?: return false
    return value.startsWith("vp8") || value.startsWith("vp08") ||
        value.startsWith("vp9") || value.startsWith("vp09")
}
