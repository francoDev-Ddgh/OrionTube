package com.oriontube.app.player

import android.content.Intent
import android.app.PendingIntent
import com.oriontube.app.MainActivity
import android.os.Binder
import android.os.IBinder
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** El reproductor pertenece al servicio, no a la Activity, para sobrevivir al fondo. */
class PlaybackService : MediaSessionService() {
    companion object {
        const val LOCAL_BIND = "com.oriontube.app.LOCAL_PLAYBACK"
        const val ACTION_TOGGLE = "com.oriontube.app.action.TOGGLE"
        const val ACTION_REWIND = "com.oriontube.app.action.REWIND"
        const val ACTION_FORWARD = "com.oriontube.app.action.FORWARD"
    }
    inner class LocalBinder : Binder() {
        val controller: PlayerController get() {
            check(Binder.getCallingUid() == android.os.Process.myUid())
            return this@PlaybackService.controller
        }
    }
    private val binder = LocalBinder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var controller: PlayerController
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        controller = PlayerController(scope, this)
        val openApp = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        session = MediaSession.Builder(this, controller.player).setSessionActivity(openApp).build().also { addSession(it) }
    }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        if (controllerInfo.packageName == packageName || controllerInfo.isTrusted) session else null

    override fun onBind(intent: Intent?): IBinder? = if (intent?.action == LOCAL_BIND) binder else super.onBind(intent)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> controller.togglePlay()
            ACTION_REWIND -> controller.seekBy(-10_000)
            ACTION_FORWARD -> controller.seekBy(10_000)
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        controller.close()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onDestroy() {
        session?.release()
        session = null
        controller.release()
        scope.cancel()
        super.onDestroy()
    }
}
