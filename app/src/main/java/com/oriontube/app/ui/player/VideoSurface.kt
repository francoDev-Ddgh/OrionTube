package com.oriontube.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.oriontube.app.player.PlayerController

@Composable
fun VideoSurface(controller: PlayerController, modifier: Modifier = Modifier) {
    Box(modifier.background(Color.Black)) {
        AndroidView(factory = { context -> PlayerView(context).apply {
            useController = false
            player = controller.player
        } }, update = { it.player = controller.player }, modifier = Modifier.fillMaxSize())
        if (controller.qualityUnavailable && !controller.isAudioOnly) Text(
            "No hay vídeo compatible con el límite de calidad. Continúa el audio.", color = Color.White,
            modifier = Modifier.align(Alignment.Center).background(Color.Black).padding(12.dp))
        if (controller.reconnecting) Text("Sin conexión. Reintentando…", color = Color.White,
            modifier = Modifier.align(Alignment.BottomCenter).background(Color.Black).padding(12.dp))
        if (controller.loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
        controller.error?.let { Text("$it\nToca reproducir para reintentar.", color = Color.White,
            modifier = Modifier.align(Alignment.Center).background(Color.Black).padding(12.dp)) }
    }
}
