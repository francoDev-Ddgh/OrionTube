package com.oriontube.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.oriontube.app.data.VideoItem

/**
 * Aquí se conectará Media3 (PlayerView dentro de AndroidView).
 * Por ahora pinta un degradado del color del video.
 */
@Composable
fun VideoSurface(item: VideoItem, modifier: Modifier = Modifier) {
    Box(
        modifier.background(
            Brush.linearGradient(listOf(Color(item.colorA), Color(item.colorB))),
        ),
    )
}
