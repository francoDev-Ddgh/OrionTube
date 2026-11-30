package com.oriontube.app.download

/** null indica que no se conoce el tamaño y no se puede calcular un porcentaje real. */
fun downloadPercent(done: Long, total: Long, completed: Boolean = false): Int? {
    if (completed) return 100
    if (total <= 0L) return null
    return (done.toDouble() * 100.0 / total.toDouble()).toInt().coerceIn(0, 100)
}
