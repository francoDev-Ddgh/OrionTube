package com.oriontube.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.ListItem
import androidx.compose.foundation.clickable
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Tracks
import com.oriontube.app.R
import com.oriontube.app.data.VideoItem
import com.oriontube.app.player.PlayerController
import com.oriontube.app.player.REPEAT_ALL
import com.oriontube.app.player.REPEAT_ONE
import com.oriontube.app.ui.components.formatTime
import com.oriontube.app.ui.components.MenuChoice
import androidx.compose.material3.ListItemDefaults
import kotlinx.coroutines.delay

private const val SKIP_MS = 10_000L

@Composable
fun PlayerControls(
    item: VideoItem,
    controller: PlayerController,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(true) }
    var menu by remember(item.id) { mutableStateOf<String?>(null) }
    var interactions by remember { mutableIntStateOf(0) }
    var skip by remember { mutableIntStateOf(0) }
    var skipTick by remember { mutableIntStateOf(0) }

    val playing = controller.isPlaying
    val ended = controller.durationMs > 0 && controller.positionMs >= controller.durationMs
    val fraction = if (controller.durationMs > 0) {
        (controller.positionMs.toFloat() / controller.durationMs).coerceIn(0f, 1f)
    } else 0f

    // Oculta los controles a los 3 s mientras se reproduce.
    LaunchedEffect(visible, playing, interactions, menu) {
        if (visible && playing && menu == null) {
            delay(3_000)
            visible = false
        }
    }
    LaunchedEffect(skipTick) {
        if (skipTick > 0) {
            delay(600)
            skip = 0
        }
    }

    when (menu) {
        "principal" -> PlayerMenu(onChoose = { menu = it }, onDismiss = { menu = null; interactions++ })
        "calidad" -> QualityDialog(controller, onDismiss = { menu = null; interactions++ }, onBack = { menu = "principal" })
        "idioma" -> LanguageDialog(controller, onDismiss = { menu = null; interactions++ }, onBack = { menu = "principal" })
        "velocidad" -> SpeedDialog(controller, onDismiss = { menu = null; interactions++ }, onBack = { menu = "principal" })
        "subtitulos" -> SubtitleDialog(controller, onDismiss = { menu = null; interactions++ }, onBack = { menu = "principal" })
    }

    Box(
        modifier.pointerInput(Unit) {
            detectTapGestures(
                onTap = { visible = !visible },
                // Doble toque a los lados: ±10 s, como YouTube.
                onDoubleTap = { offset ->
                    val forward = offset.x > size.width / 2f
                    controller.seekBy(if (forward) SKIP_MS else -SKIP_MS)
                    skip = if (forward) 10 else -10
                    skipTick++
                },
            )
        },
    ) {
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                ) {
                    // Arriba: minimizar | subtítulos y más opciones
                    Row(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { controller.minimize() }) {
                            Icon(
                                Icons.Filled.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.player_minimize),
                                modifier = Modifier.size(32.dp),
                            )
                        }
                        Row {
                            IconButton(
                                onClick = { menu = "subtitulos"; interactions++ },
                                enabled = controller.canChooseSubtitles,
                            ) {
                                Icon(
                                    Icons.Filled.ClosedCaption,
                                    contentDescription = stringResource(R.string.player_captions),
                                    tint = if (controller.selectedSubtitleId != null) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                )
                            }
                            IconButton(onClick = { menu = "principal"; interactions++ }) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.player_more),
                                )
                            }
                        }
                    }

                    // Centro: anterior | reproducir/pausar | siguiente
                    Row(
                        Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { controller.playPrevious(); interactions++ },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                Icons.Filled.SkipPrevious,
                                contentDescription = stringResource(R.string.player_previous),
                                modifier = Modifier.size(32.dp),
                            )
                        }
                        IconButton(
                            onClick = { controller.togglePlay(); interactions++ },
                            modifier = Modifier.size(64.dp),
                        ) {
                            Icon(
                                imageVector = when {
                                    ended -> Icons.Filled.Replay
                                    playing -> Icons.Filled.Pause
                                    else -> Icons.Filled.PlayArrow
                                },
                                contentDescription = stringResource(
                                    if (playing) R.string.player_pause else R.string.player_play,
                                ),
                                modifier = Modifier.size(44.dp),
                            )
                        }
                        IconButton(
                            onClick = { controller.playNext(); interactions++ },
                            enabled = controller.current != null,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                Icons.Filled.SkipNext,
                                contentDescription = stringResource(R.string.player_next),
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }

                    // Abajo: tiempo | pantalla completa, y barra de progreso
                    Column(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(start = 16.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${formatTime(controller.positionMs)} / ${formatTime(controller.durationMs)}",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { controller.toggleShuffle(); interactions++ }) {
                                Icon(
                                    Icons.Filled.Shuffle,
                                    contentDescription = stringResource(R.string.player_shuffle),
                                    tint = if (controller.shuffleEnabled) MaterialTheme.colorScheme.primary else Color.White,
                                )
                            }
                            IconButton(onClick = { controller.toggleRepeat(); interactions++ }) {
                                Icon(
                                    if (controller.repeatMode == REPEAT_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                    contentDescription = stringResource(R.string.player_repeat),
                                    tint = if (controller.repeatMode != 0) MaterialTheme.colorScheme.primary else Color.White,
                                )
                            }
                            IconButton(onClick = {
                                controller.updateFullscreen(!controller.isFullscreen)
                                interactions++
                            }) {
                                Icon(
                                    imageVector = if (controller.isFullscreen) {
                                        Icons.Filled.FullscreenExit
                                    } else {
                                        Icons.Filled.Fullscreen
                                    },
                                    contentDescription = stringResource(
                                        if (controller.isFullscreen) {
                                            R.string.player_exit_fullscreen
                                        } else {
                                            R.string.player_fullscreen
                                        },
                                    ),
                                )
                            }
                        }
                        SeekBar(
                            progress = fraction,
                            onSeek = { f ->
                                controller.seekTo((f * controller.durationMs).toLong())
                                interactions++
                            },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
            }
        }

        // Con los controles ocultos queda una línea fina de progreso.
        if (!visible) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(fraction)
                    .height(2.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }

        // Indicador de doble toque (±10 s)
        if (skip != 0) {
            Column(
                Modifier
                    .align(if (skip > 0) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = if (skip > 0) Icons.Filled.FastForward else Icons.Filled.FastRewind,
                    contentDescription = null,
                    tint = Color.White,
                )
                Text(
                    text = stringResource(R.string.player_skip_seconds),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun SeekBar(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val currentOnSeek by rememberUpdatedState(onSeek)
    val shown = if (dragging) dragValue else progress
    val color = MaterialTheme.colorScheme.primary

    Canvas(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { o ->
                    currentOnSeek((o.x / size.width).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        dragging = true
                        dragValue = (o.x / size.width).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        dragging = false
                        currentOnSeek(dragValue)
                    },
                    onDragCancel = { dragging = false },
                    onHorizontalDrag = { change, _ ->
                        dragValue = (change.position.x / size.width).coerceIn(0f, 1f)
                    },
                )
            },
    ) {
        val cy = size.height / 2f
        val stroke = 3.dp.toPx()
        drawLine(
            color = Color.White.copy(alpha = 0.35f),
            start = Offset(0f, cy),
            end = Offset(size.width, cy),
            strokeWidth = stroke,
        )
        drawLine(
            color = color,
            start = Offset(0f, cy),
            end = Offset(size.width * shown, cy),
            strokeWidth = stroke,
        )
        drawCircle(
            color = color,
            radius = if (dragging) 9.dp.toPx() else 6.dp.toPx(),
            center = Offset(size.width * shown, cy),
        )
    }
}

@Composable
private fun QualityDialog(controller: PlayerController, onDismiss: () -> Unit, onBack: () -> Unit) {
    val options = controller.streamOptions
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Calidad de reproducción") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (controller.isLocalFile) {
                    Text("Este archivo se está reproduciendo desde el almacenamiento local.")
                } else if (options == null) {
                    Text(if (controller.error != null) "No se pudieron cargar las calidades." else "Cargando calidades…")
                } else {
                    QualityOption("Usar preferencia general", !controller.manualVideoQuality) {
                        controller.useDefaultVideoQuality(); onDismiss()
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Fuente de reproducción", style = MaterialTheme.typography.titleSmall)
                    if (options.hlsUrl != null) {
                        QualityOption("HLS adaptable", controller.adaptiveMode == "HLS") {
                            controller.selectAdaptive("HLS"); onDismiss()
                        }
                    }
                    if (options.dashUrl != null) {
                        QualityOption("DASH adaptable", controller.adaptiveMode == "DASH") {
                            controller.selectAdaptive("DASH"); onDismiss()
                        }
                    }
                    if (controller.adaptiveMode != null) {
                        // Read selection version so returning to auto updates the dialog even
                        // when the selected track itself has not changed yet.
                        val selectionVersion = controller.trackSelectionVersion
                        val tracks = controller.availableTracks
                        Spacer(Modifier.height(8.dp))
                        AdaptiveQualitySection("Vídeo", C.TRACK_TYPE_VIDEO, tracks,
                            controller.isAdaptiveAuto(C.TRACK_TYPE_VIDEO), selectionVersion, controller, onDismiss)
                    }
                    if (options.videos.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text("Vídeo · calidad fija", style = MaterialTheme.typography.titleSmall)
                        options.videos.forEach { video ->
                            QualityOption(video.label, controller.adaptiveMode == null && video.id == controller.selectedVideoId) {
                                controller.selectVideo(video.id)
                                onDismiss()
                            }
                        }

                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Las opciones dependen del vídeo y del dispositivo.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onBack) { Text("Atrás") } },
    )
}

@Composable
private fun QualityOption(label: String, selected: Boolean, onClick: () -> Unit) =
    MenuChoice(label, selected, onClick)

@Composable
private fun AdaptiveQualitySection(title: String, type: Int, tracks: Tracks, auto: Boolean,
                                   @Suppress("UNUSED_PARAMETER") version: Long,
                                   controller: PlayerController, onDismiss: () -> Unit) {
    val groups = tracks.groups.filter { it.type == type }
    Text(title, style = MaterialTheme.typography.titleSmall)
    if (groups.isEmpty()) {
        Text("Pistas aún no disponibles.", style = MaterialTheme.typography.bodySmall)
        return
    }
    QualityOption("Automático", auto) { controller.resetAdaptiveTrack(type); onDismiss() }
    groups.forEach { group ->
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val format = group.getTrackFormat(i)
            val parts = mutableListOf<String>()
            if (format.height > 0) parts.add("${format.height}p")
            if (format.frameRate > 30) parts.add("${format.frameRate.toInt()} fps")
            if (format.bitrate > 0) parts.add("${format.bitrate / 1000} kbps")
            format.language?.takeIf { it.isNotBlank() && it != "und" }?.let(parts::add)
            format.label?.takeIf { it.isNotBlank() }?.let(parts::add)
            format.codecs?.takeIf { it.isNotBlank() }?.let(parts::add)
            val label = parts.joinToString(" · ").ifBlank { "Pista ${i + 1}" }
            QualityOption(label, !auto && group.isTrackSelected(i)) {
                controller.selectAdaptiveTrack(group, i); onDismiss()
            }
        }
    }
}

@Composable
private fun PlayerMenu(onChoose: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Opciones de reproducción") },
        text = { Column {
            listOf("calidad" to "Calidad", "idioma" to "Idioma", "subtitulos" to "Subtítulos",
                "velocidad" to "Velocidad de reproducción").forEach { (key, label) ->
                ListItem(headlineContent = { Text(label) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    trailingContent = { Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).clickable { onChoose(key) })
            }
        } }, confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } })
}

@Composable
internal fun LanguageDialog(controller: PlayerController, onDismiss: () -> Unit, onBack: () -> Unit) {
    val adaptive = controller.adaptiveMode != null
    val tracks = controller.availableTracks
    val audios = controller.streamOptions?.audios.orEmpty()
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Idioma del audio") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            if (!controller.canChooseLanguage) {
                Text("No hay pistas de idioma seleccionables para esta fuente.")
            } else if (adaptive) {
                controller.adaptiveAudioOptions.forEach { track ->
                    AudioTrackOption(track.label, track.selected) {
                        controller.chooseAdaptiveLanguage(track); onDismiss()
                    }
                }
            } else {
                audios.forEach { audio ->
                    AudioTrackOption(audio.label,
                        audio.id == controller.selectedAudioId) {
                        controller.chooseLanguage(audio.id); onDismiss()
                    }
                }
            }
        } }, confirmButton = { TextButton(onClick = onBack) { Text("Atrás") } })
}

@Composable
private fun AudioTrackOption(label: String, selected: Boolean, onClick: () -> Unit) =
    MenuChoice(label, selected, onClick)

@Composable
private fun SubtitleDialog(controller: PlayerController, onDismiss: () -> Unit, onBack: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Subtítulos") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (controller.subtitles.isEmpty()) {
                    Text("Este vídeo no tiene subtítulos compatibles (TTML o WebVTT).")
                } else {
                    MenuChoice("Desactivados", controller.selectedSubtitleId == null) {
                        controller.selectSubtitle(null)
                        onDismiss()
                    }
                    controller.subtitles.forEach { track ->
                        MenuChoice(track.label, controller.selectedSubtitleId == track.id) {
                            controller.selectSubtitle(track)
                            onDismiss()
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Los subtítulos se cargan desde YouTube y no se guardan en el dispositivo.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onBack) { Text("Atrás") } },
    )
}

@Composable
private fun SpeedDialog(controller: PlayerController, onDismiss: () -> Unit, onBack: () -> Unit) {
    var speed by remember { mutableFloatStateOf(controller.speed) }
    val presets = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Velocidad de reproducción") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            Text(if (speed == 1f) "Normal" else "${"%.2f".format(speed)}×")
            Slider(value = speed, onValueChange = { speed = it; controller.updateSpeed(it) },
                valueRange = 0.25f..2f, steps = 34)
            presets.forEach { value ->
                QualityOption(if (value == 1f) "Normal" else "${value}×", kotlin.math.abs(speed - value) < 0.001f) {
                    controller.updateSpeed(value); onDismiss()
                }
            }
        } }, confirmButton = { TextButton(onClick = onBack) { Text("Atrás") } })
}
