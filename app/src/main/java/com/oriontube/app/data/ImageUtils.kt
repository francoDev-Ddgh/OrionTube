package com.oriontube.app.data

import org.schabi.newpipe.extractor.Image

/** Elige la imagen de mayor resolución; los tamaños desconocidos (-1) no ganan. */
fun List<Image>.bestImageUrl(): String? = maxByOrNull { image ->
    image.width.coerceAtLeast(1).toLong() * image.height.coerceAtLeast(1).toLong()
}?.url

fun List<Image>.bestImage(): Image? = maxByOrNull { image ->
    image.width.coerceAtLeast(1).toLong() * image.height.coerceAtLeast(1).toLong()
}
