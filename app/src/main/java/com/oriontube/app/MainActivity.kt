package com.oriontube.app

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.canonicalVideoUrl
import com.oriontube.app.data.settings.AppPreferences
import com.oriontube.app.data.stream.NewPipeSource
import com.oriontube.app.download.DownloadDatabase
import com.oriontube.app.download.DownloadService
import com.oriontube.app.player.PlaybackService
import com.oriontube.app.player.PlayerController
import com.oriontube.app.ui.onboarding.OnboardingScreen
import com.oriontube.app.ui.player.VideoSurface
import com.oriontube.app.ui.theme.OrionTubeTheme
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private var controller by mutableStateOf<PlayerController?>(null)
    private var pip by mutableStateOf(false)
    private var bound = false
    private var pendingDeepLink: String? = null
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            controller = (service as? PlaybackService.LocalBinder)?.controller
            openPendingDeepLink()
        }
        override fun onServiceDisconnected(name: ComponentName?) { controller = null }
    }

    override fun onResume() { super.onResume(); NewPipeSource.updateLocalization() }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLink(intent)
        lifecycleScope.launch {
            // Recupera solo trabajos interrumpidos; las pausas explícitas permanecen pausadas.
            if (DownloadDatabase.get(applicationContext).tasks().next() != null) {
                try { DownloadService.wake(this@MainActivity) } catch (_: Exception) { }
            }
        }
        bound = bindService(
            Intent(this, PlaybackService::class.java).setAction(PlaybackService.LOCAL_BIND),
            connection,
            Context.BIND_AUTO_CREATE,
        )
        setContent {
            OrionTubeTheme {
                val player = controller
                if (player == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    val preferences = remember { AppPreferences(this) }
                    var showOnboarding by remember { mutableStateOf(!preferences.onboardingDone) }
                    if (showOnboarding) {
                        OnboardingScreen(onDone = {
                            preferences.onboardingDone = true
                            showOnboarding = false
                        })
                    } else {
                        LaunchedEffect(player.current, player.isPlaying, player.isAudioOnly, player.videoAspectRatio) {
                            updatePipParams()
                        }
                        if (pip) VideoSurface(player, Modifier.fillMaxSize()) else OrionTubeApp(player)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        val raw = data.toString()
        if (!raw.contains("youtube.com") && !raw.contains("youtu.be")) return
        pendingDeepLink = canonicalVideoUrl(raw)
        openPendingDeepLink()
    }

    private fun openPendingDeepLink() {
        val url = pendingDeepLink ?: return
        val player = controller ?: return
        pendingDeepLink = null
        player.open(
            VideoItem(
                id = url,
                title = "Vídeo de YouTube",
                channel = "",
                subscribers = "",
                views = "",
                published = "",
                durationMs = 0,
                colorA = 0xFF1A73E8,
                colorB = 0xFF0B2A57,
            )
        )
    }

    private fun servicePending(action: String): PendingIntent = PendingIntent.getService(
        this,
        action.hashCode(),
        Intent(this, PlaybackService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun pipActions(player: PlayerController?): List<RemoteAction> {
        if (Build.VERSION.SDK_INT < 26) return emptyList()
        val toggleIcon = if (player?.isPlaying == true) R.drawable.ic_pip_pause else R.drawable.ic_pip_play
        return listOf(
            RemoteAction(
                Icon.createWithResource(this, toggleIcon),
                "Reproducir o pausar",
                "Reproducir o pausar",
                servicePending(PlaybackService.ACTION_TOGGLE),
            ),
            RemoteAction(
                Icon.createWithResource(this, R.drawable.ic_pip_rewind),
                "Retroceder 10 segundos",
                "Retroceder 10 segundos",
                servicePending(PlaybackService.ACTION_REWIND),
            ),
            RemoteAction(
                Icon.createWithResource(this, R.drawable.ic_pip_forward),
                "Avanzar 10 segundos",
                "Avanzar 10 segundos",
                servicePending(PlaybackService.ACTION_FORWARD),
            ),
        )
    }

    private fun buildPipParams(allowAutoEnter: Boolean): PictureInPictureParams {
        val player = controller
        val ratio = (player?.videoAspectRatio?.takeIf { it.isFinite() } ?: (16f / 9f))
            .coerceIn(0.42f, 2.39f)
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational((ratio * 1000).roundToInt().coerceAtLeast(1), 1000))
            .setActions(pipActions(player))
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setAutoEnterEnabled(
                allowAutoEnter && player != null && player.current != null && player.isPlaying && !player.isAudioOnly
            )
        }
        return builder.build()
    }

    private fun updatePipParams(allow: Boolean = true) {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        setPictureInPictureParams(buildPipParams(allow))
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val p = controller
        if (Build.VERSION.SDK_INT < 31 && p?.current != null && p.isPlaying && !p.isAudioOnly &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            enterPictureInPictureMode(buildPipParams(allowAutoEnter = true))
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip = isInPictureInPictureMode
        controller?.setPipMode(isInPictureInPictureMode)
    }

    fun playAudioInBackground() {
        controller?.updateAudioOnly(true)
        updatePipParams(allow = false)
        moveTaskToBack(true)
    }

    override fun onDestroy() {
        if (bound) { unbindService(connection); bound = false }
        super.onDestroy()
    }
}
