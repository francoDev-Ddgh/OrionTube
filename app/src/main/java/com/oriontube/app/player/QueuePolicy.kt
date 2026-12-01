package com.oriontube.app.player

const val REPEAT_OFF = 0
const val REPEAT_ALL = 1
const val REPEAT_ONE = 2

/**
 * Siguiente índice de la cola. `randomIndex` se inyecta para poder probar la lógica
 * de aleatorio sin depender del reloj o de Random.
 */
fun nextQueueIndex(size: Int, current: Int, repeat: Int, shuffle: Boolean, randomIndex: Int? = null): Int? {
    if (size <= 0) return null
    if (repeat == REPEAT_ONE) return current
    if (shuffle && size > 1) {
        val candidate = randomIndex ?: return null
        return candidate.coerceIn(0, size - 1).takeIf { it != current }
            ?: ((current + 1) % size)
    }
    if (current + 1 < size) return current + 1
    return if (repeat == REPEAT_ALL) 0 else null
}

fun previousQueueIndex(size: Int, current: Int, repeat: Int): Int? {
    if (size <= 0) return null
    if (current - 1 >= 0) return current - 1
    return if (repeat == REPEAT_ALL) size - 1 else null
}
