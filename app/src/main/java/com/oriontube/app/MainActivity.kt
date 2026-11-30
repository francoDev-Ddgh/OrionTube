package com.oriontube.app

import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.res.Configuration
import android.content.pm.PackageManager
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
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.oriontube.app.download.DownloadDatabase
import com.oriontube.app.download.DownloadService
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.oriontube.app.player.PlaybackService
import com.oriontube.app.player.PlayerController
import com.oriontube.app.data.stream.NewPipeSource
import com.oriontube.app.ui.player.VideoSurface
import com.oriontube.app.ui.theme.OrionTubeTheme

class MainActivity : ComponentActivity() {
    private var controller by mutableStateOf<PlayerController?>(null)
    private var pip by mutableStateOf(false)
    private var bound = false
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            controller = (service as? PlaybackService.LocalBinder)?.controller
        }
        override fun onServiceDisconnected(name: ComponentName?) { controller = null }
    }

    override fun onResume() { super.onResume(); NewPipeSource.updateLocalization() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            // Recupera solo trabajos interrumpidos; las pausas explícitas permanecen pausadas.
            if (DownloadDatabase.get(applicationContext).tasks().next() != null) {
                try { DownloadService.wake(this@MainActivity) } catch (_: Exception) { }
            }
        }
        bound = bindService(Intent(this, PlaybackService::class.java).setAction(PlaybackService.LOCAL_BIND), connection, Context.BIND_AUTO_CREATE)
        setContent {
            OrionTubeTheme {
                val player = controller
                if (player == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else {
                    LaunchedEffect(player.current, player.isPlaying, player.isAudioOnly) { updatePipParams() }
                    if (pip) VideoSurface(player, Modifier.fillMaxSize()) else OrionTubeApp(player)
                }
            }
        }
    }

    private fun updatePipParams(allow: Boolean = true) {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val p = controller
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= 31) builder.setAutoEnterEnabled(allow && p?.current != null && p.isPlaying && !p.isAudioOnly)
        setPictureInPictureParams(builder.build())
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val p = controller
        if (Build.VERSION.SDK_INT < 31 && p?.current != null && p.isPlaying && !p.isAudioOnly &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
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
