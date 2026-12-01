package com.oriontube.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.oriontube.app.data.VideoItem
import com.oriontube.app.player.PlayerController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

val MiniPlayerHeight = 64.dp

/**
 * Reproductor que flota sobre toda la app (como YouTube):
 *  - Desliza el video hacia abajo → mini reproductor sobre la barra inferior.
 *  - Toca o desliza hacia arriba el mini → vuelve a expandirse.
 *  - Desliza el mini hacia abajo o a los lados → se cierra.
 *  - Expandido, desliza hacia arriba → pantalla completa; hacia abajo → sale.
 *  - El gesto/botón Atrás minimiza (no cierra la app).
 */
@Composable
fun PlayerHost(
    controller: PlayerController,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
    onChannelClick: (String) -> Unit,
) {
    val expanded by remember { derivedStateOf { controller.progress.value > 0.5f } }

    BackHandler(enabled = controller.current != null && expanded) {
        if (controller.isFullscreen) controller.updateFullscreen(false) else controller.minimize()
    }

    FullscreenEffect(controller.isFullscreen)

    val snackbar = remember { SnackbarHostState() }
    val notice = controller.languageNotice
    LaunchedEffect(notice) { if (notice != null) snackbar.showSnackbar(notice.message) }
    val sponsorNotice = controller.sponsorNotice
    LaunchedEffect(sponsorNotice) { if (sponsorNotice != null) snackbar.showSnackbar(sponsorNotice.message) }
    val item = controller.current
    if (item != null) {
        Box(Modifier.fillMaxSize()) {
            PlayerContent(item, controller, bottomInset, modifier, onChannelClick)
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 16.dp))
        }
    }
}

@Composable
private fun PlayerContent(
    item: VideoItem,
    controller: PlayerController,
    bottomInset: Dp,
    modifier: Modifier,
    onChannelClick: (String) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val dismissX = remember { Animatable(0f) }
    val noRipple = remember { MutableInteractionSource() }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val fullscreen = controller.isFullscreen
        val statusTop = if (fullscreen) 0f else WindowInsets.statusBars.getTop(density).toFloat()
        val miniH = with(density) { MiniPlayerHeight.toPx() }
        val miniW = miniH * 16f / 9f
        val bottomPx = with(density) { bottomInset.toPx() }
        val p = controller.progress.value

        // Geometría interpolada entre mini (p = 0) y expandido (p = 1)
        val miniTop = h - bottomPx - miniH
        val top = lerp(miniTop, 0f, p)
        val containerH = lerp(miniH, h, p)
        val videoW = lerp(miniW, w, p)
        val videoH = lerp(miniH, if (fullscreen) h else w * 9f / 16f, p)
        val videoTop = lerp(0f, statusTop, p)
        val headerH = videoTop + videoH
        val dragRange = miniTop.coerceAtLeast(1f)

        val headerDp = with(density) { headerH.toDp() }
        val videoWDp = with(density) { videoW.toDp() }
        val videoHDp = with(density) { videoH.toDp() }

        val verticalDragState = rememberDraggableState { delta ->
            if (!controller.isFullscreen) controller.dragBy(-delta / dragRange)
        }
        val horizontalDragState = rememberDraggableState { delta ->
            scope.launch { dismissX.snapTo(dismissX.value + delta) }
        }

        // Oscurece la app de fondo mientras el reproductor sube
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f * p)),
        )

        Surface(
            modifier = Modifier
                .offset { IntOffset(dismissX.value.roundToInt(), top.roundToInt()) }
                .graphicsLayer { alpha = 1f - (abs(dismissX.value) / w).coerceIn(0f, 1f) }
                .fillMaxWidth()
                .height(with(density) { containerH.toDp() }),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = lerp(6f, 0f, p).dp,
        ) {
            Box(Modifier.fillMaxSize().clipToBounds()) {

                // Detalles bajo el video (título, canal, acciones, relacionados)
                if (p > 0.02f && !fullscreen) {
                    PlayerDetails(
                        item = item,
                        controller = controller,
                        onChannelClick = onChannelClick,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = headerDp)
                            .graphicsLayer { alpha = p },
                    )
                }

                // Cabecera arrastrable: video + (mini info | controles)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(headerDp)
                        .draggable(
                            state = verticalDragState,
                            orientation = Orientation.Vertical,
                            onDragStopped = { velocity -> controller.onVerticalDragEnd(velocity) },
                        )
                        .draggable(
                            state = horizontalDragState,
                            orientation = Orientation.Horizontal,
                            enabled = p < 0.02f && !fullscreen,
                            onDragStopped = { velocity ->
                                val far = abs(dismissX.value) > w * 0.35f || abs(velocity) > 1500f
                                if (far) {
                                    val dir = if (dismissX.value != 0f) sign(dismissX.value) else sign(velocity)
                                    dismissX.animateTo(dir * w, tween(180))
                                    controller.close()
                                    dismissX.snapTo(0f)
                                } else {
                                    dismissX.animateTo(0f, tween(180))
                                }
                            },
                        )
                        .clickable(
                            interactionSource = noRipple,
                            indication = null,
                            enabled = p < 0.02f,
                            onClick = { controller.expand() },
                        ),
                ) {
                    // Superficie de video + controles
                    Box(
                        Modifier
                            .offset { IntOffset(0, videoTop.roundToInt()) }
                            .size(videoWDp, videoHDp),
                    ) {
                        VideoSurface(controller, Modifier.fillMaxSize())
                        if (p > 0.6f) {
                            val controlsAlpha = ((p - 0.6f) / 0.4f).coerceIn(0f, 1f)
                            PlayerControls(
                                item = item,
                                controller = controller,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = controlsAlpha },
                            )
                        }
                    }

                    // Mini reproductor: título, canal, play/pausa y cerrar
                    if (p < 0.5f) {
                        MiniPlayerInfo(
                            item = item,
                            controller = controller,
                            modifier = Modifier
                                .offset { IntOffset(videoW.roundToInt(), videoTop.roundToInt()) }
                                .width(with(density) { (w - videoW).toDp() })
                                .height(MiniPlayerHeight)
                                .graphicsLayer { alpha = (1f - p * 2f).coerceIn(0f, 1f) },
                        )
                        // Barra de progreso fina
                        val fraction = if (controller.durationMs > 0) {
                            (controller.positionMs.toFloat() / controller.durationMs).coerceIn(0f, 1f)
                        } else 0f
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth(fraction)
                                .height(2.dp)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullscreenEffect(fullscreen: Boolean) {
    val context = LocalContext.current
    DisposableEffect(fullscreen) {
        val activity = context.findActivity()
        if (activity != null) {
            val window = activity.window
            val insets = WindowCompat.getInsetsController(window, window.decorView)
            if (fullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insets.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                insets.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
