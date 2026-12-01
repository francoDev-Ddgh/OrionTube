package com.oriontube.app.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaScannerConnection
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.oriontube.app.MainActivity
import com.oriontube.app.R
import kotlinx.coroutines.*
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.streams.Mp4DashReader
import org.schabi.newpipe.streams.Mp4FromDashWriter
import org.schabi.newpipe.streams.OggFromWebMWriter
import org.schabi.newpipe.streams.WebMReader
import org.schabi.newpipe.streams.WebMWriter
import org.schabi.newpipe.streams.io.FileSharpStream
import org.schabi.newpipe.streams.io.SharpStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit

/** Cola persistente, una transferencia a la vez. No guarda las URLs temporales. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val client = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private val dao by lazy { DownloadDatabase.get(this).tasks() }
    private var runner: Job? = null
    @Volatile private var call: Call? = null
    private var activeId: String? = null
    private class TaskStopped : Exception()

    companion object {
        private const val CHANNEL = "orion_downloads"
        fun wake(context: Context, interruptId: String? = null) {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java).putExtra("interrupt", interruptId))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Descargas", NotificationManager.IMPORTANCE_LOW))
    }
    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun actionPending(action: String, id: String): PendingIntent = PendingIntent.getService(
        this,
        (action + id).hashCode(),
        Intent(this, DownloadService::class.java).putExtra(action, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun notification(
        text: String,
        task: DownloadTask? = null,
        progress: Int = -1,
        indeterminate: Boolean = false,
    ): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Descargas de OrionTube")
            .setContentText(text)
            .setContentIntent(openApp())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (task != null) {
            builder.addAction(0, "Pausar", actionPending("pause", task.id))
            builder.addAction(0, "Cancelar", actionPending("cancel", task.id))
        }
        if (progress >= 0) builder.setProgress(100, progress, indeterminate)
        return builder.build()
    }

    private fun notifyCompleted(task: DownloadTask, target: File) {
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Descarga completada")
            .setContentText(task.title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(target.absolutePath))
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(2102, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(2101, notification("Preparando descargas"))
        intent?.getStringExtra("pause")?.let { id ->
            scope.launch {
                if (dao.userState(id, "paused") > 0 && id == activeId) call?.cancel()
                if (activeId == null) startForeground(2101, notification("Descargas en pausa"))
            }
        }
        intent?.getStringExtra("cancel")?.let { id ->
            scope.launch {
                if (dao.userState(id, "cancelled") > 0 && id == activeId) call?.cancel()
            }
        }
        if (intent?.getStringExtra("interrupt") == activeId && activeId != null) call?.cancel()
        if (runner?.isActive != true) runner = scope.launch { processQueue() }
        return START_NOT_STICKY
    }
    private suspend fun processQueue() {
        while (currentCoroutineContext().isActive) {
            val task = dao.next() ?: break
            if (task.state == "cancelled") {
                File(filesDir, "download-parts/${task.id}").deleteRecursively()
                File(task.directory, ".orion-${task.id}.partial").delete()
                dao.delete(task.id)
                continue
            }
            activeId = task.id
            try {
                if (dao.claim(task.id) == 0) continue
                getSystemService(NotificationManager::class.java).notify(2101, notification(task.title, task))
                withContext(Dispatchers.IO) { runTask(task) }
            } catch (_: TaskStopped) { /* el usuario pausó o canceló */ }
            catch (e: CancellationException) { throw e }
            catch (e: IOException) {
                val current = dao.get(task.id)
                if (current?.state == "running") {
                    dao.state(task.id, "waiting", "Sin conexión o servidor temporalmente inaccesible. Reintentando…")
                    delay(15_000)
                }
            } catch (e: Exception) {
                if (dao.get(task.id)?.state == "running")
                    dao.state(task.id, "failed", e.localizedMessage ?: "No se pudo completar la descarga")
            } finally { activeId = null }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private suspend fun ensureActiveTask(id: String) {
        currentCoroutineContext().ensureActive()
        if (dao.get(id)?.state != "running") throw TaskStopped()
    }
    private fun taskDir(id: String) = File(filesDir, "download-parts/$id").apply { mkdirs() }
    private suspend fun runTask(task: DownloadTask) {
        val dir = taskDir(task.id)
        val sources = downloadSources(task.videoUrl)
        val video = task.videoId?.let { sources.urls[it] ?: throw IllegalStateException("La calidad seleccionada ya no está disponible") }
        val audio = task.audioId?.let { sources.urls[it] ?: throw IllegalStateException("La pista de audio seleccionada ya no está disponible") }
        if (video != null) transfer(task, video, File(dir, "video.part"), false)
        if (audio != null) transfer(task, audio, File(dir, "audio.part"), true)
        ensureActiveTask(task.id)
        val videoContainer = task.videoId?.let { sources.containers[it] }
        val audioContainer = task.audioId?.let { sources.containers[it] }
        if (video != null && audio != null && videoContainer != audioContainer)
            throw IllegalStateException("Las pistas seleccionadas ya no son compatibles entre sí")
        val extension = if (video != null) (videoContainer ?: throw IllegalStateException("Formato de vídeo desconocido"))
            else if (audioContainer == "webm") "ogg" else "m4a"
        val output = when {
            video != null && audio != null -> {
                dao.message(task.id, "Uniendo vídeo y audio…")
                val combined = File(dir, "joined.$extension")
                combine(File(dir, "video.part"), File(dir, "audio.part"), combined, task.id, extension)
                combined
            }
            video != null -> {
                if (task.videoOnly) {
                    dao.message(task.id, "Preparando vídeo…")
                    val result = File(dir, "video.$extension")
                    remuxVideo(File(dir, "video.part"), result, extension)
                    result
                } else File(dir, "video.part")
            }
            extension == "ogg" -> {
                dao.message(task.id, "Preparando audio Opus/Vorbis…")
                val result = File(dir, "audio.ogg")
                remuxAudio(File(dir, "audio.part"), result)
                result
            }
            extension == "m4a" -> {
                dao.message(task.id, "Preparando audio M4A…")
                val result = File(dir, "audio.m4a")
                remuxM4a(File(dir, "audio.part"), result)
                result
            }
            else -> File(dir, "audio.part")
        }
        ensureActiveTask(task.id)
        val validationContainer = when {
            video != null -> videoContainer ?: "mp4"
            extension == "ogg" -> "ogg"
            else -> "mp4"
        }
        validateOutput(output, video != null, audio != null || video == null, validationContainer)
        ensureActiveTask(task.id)
        dao.message(task.id, "Guardando archivo…")
        val targetDir = File(task.directory)
        if (!targetDir.isDirectory || !targetDir.canWrite()) throw IllegalStateException("No se puede escribir en la carpeta elegida")
        val safeName = task.title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(100).ifBlank { "Descarga" }
        var target = File(targetDir, "$safeName.$extension")
        var suffix = 1
        while (target.exists()) target = File(targetDir, "$safeName (${suffix++}).$extension")
        val temp = File(targetDir, ".orion-${task.id}.partial")
        try {
            output.inputStream().use { input -> temp.outputStream().use { out ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    ensureActiveTask(task.id)
                    val count = input.read(buffer)
                    if (count < 0) break
                    out.write(buffer, 0, count)
                }
                out.fd.sync()
            } }
            ensureActiveTask(task.id)
            if (!temp.renameTo(target)) throw IOException("No se pudo crear el archivo final")
            if (dao.complete(task.id, target.absolutePath) == 0) {
                target.delete()
                throw TaskStopped()
            }
            MediaScannerConnection.scanFile(this, arrayOf(target.absolutePath), null, null)
            notifyCompleted(task, target)
            dir.deleteRecursively()
        } catch (e: Exception) { temp.delete(); throw e }
    }

    private suspend fun transfer(task: DownloadTask, url: String, file: File, audio: Boolean) {
        val marker = File(file.path + ".done")
        if (marker.exists() && file.exists()) return
        var offset = file.takeIf { it.exists() }?.length() ?: 0L
        val saved = dao.get(task.id) ?: throw CancellationException()
        var validator = if (audio) saved.audioValidator else saved.videoValidator
        // Sin validador fuerte no se mezclan datos de una posible versión diferente.
        if (offset > 0 && validator == null) { file.delete(); offset = 0 }
        val request = Request.Builder().url(url).header("Accept-Encoding", "identity")
            .apply { if (offset > 0) { header("Range", "bytes=$offset-"); header("If-Range", validator!!) } }.build()
        val activeCall = client.newCall(request)
        call = activeCall
        try {
            activeCall.execute().use { response ->
                ensureActiveTask(task.id)
                if (response.code == 416 && offset > 0) {
                    val totalFromServer = Regex("bytes \\*/(\\d+)", RegexOption.IGNORE_CASE)
                        .matchEntire(response.header("Content-Range").orEmpty())?.groupValues?.get(1)?.toLongOrNull()
                    val serverValidator = response.header("ETag")?.takeUnless { it.startsWith("W/") } ?: response.header("Last-Modified")
                    if (totalFromServer == offset && validator != null && serverValidator == validator) {
                        marker.writeText("ok")
                        return
                    }
                    file.delete()
                    throw IOException("No se pudo validar el archivo parcial; reintentando")
                }
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                if (offset > 0) {
                    val range = response.header("Content-Range")
                    if (!rangeMatches(offset, response.code, range)) {
                        file.delete(); offset = 0
                        if (response.code == 206) throw IOException("Rango incompatible; reintentando desde cero")
                    }
                }
                val etag = response.header("ETag")?.takeUnless { it.startsWith("W/") }
                val newValidator = etag ?: response.header("Last-Modified")
                if (offset > 0 && newValidator != null && validator != newValidator) {
                    file.delete()
                    throw IOException("El contenido cambió; reintentando desde cero")
                }
                validator = newValidator
                if (audio) dao.audioValidator(task.id, validator) else dao.videoValidator(task.id, validator)
                val body = response.body ?: throw IOException("Respuesta vacía")
                val total = body.contentLength().takeIf { it >= 0 }?.plus(offset) ?: 0L
                publishProgress(task, audio, offset, total)
                RandomAccessFile(file, "rw").use { out ->
                    if (offset == 0L) out.setLength(0)
                    out.seek(offset)
                    body.byteStream().use { input ->
                        val buf = ByteArray(128 * 1024)
                        var lastUpdateMs = SystemClock.elapsedRealtime()
                        while (true) {
                            ensureActiveTask(task.id)
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            offset += n
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastUpdateMs >= 200) {
                                publishProgress(task, audio, offset, total)
                                lastUpdateMs = now
                            }
                        }
                        out.fd.sync()
                    }
                }
                if (total > 0 && offset != total) throw IOException("Descarga incompleta")
                publishProgress(task, audio, offset, total)
                marker.writeText("ok")
            }
        } finally { call = null }
    }

    private suspend fun publishProgress(task: DownloadTask, audio: Boolean, done: Long, total: Long) {
        dao.progress(task.id, done, total)
        val progress = downloadPercent(done, total) ?: 0
        val text = (if (audio) "Descargando audio" else "Descargando vídeo") +
            if (total > 0) " · $progress%" else " · Calculando tamaño…"
        getSystemService(NotificationManager::class.java).notify(2101,
            notification(text, task, progress, total <= 0))
    }

    private suspend fun combine(video: File, audio: File, out: File, id: String, container: String) {
        ensureActiveTask(id)
        when (container) {
            "webm" -> muxWebm(video, audio, out)
            else -> muxMp4(video, audio, out)
        }
        ensureActiveTask(id)
    }

    /** Muxer MP4 propio de NewPipe: acepta streams DASH y no depende de MediaMuxer. */
    private fun muxMp4(video: File, audio: File?, out: File) {
        out.delete()
        val videoStream = FileSharpStream(video)
        val audioStream = audio?.let { FileSharpStream(it) }
        try {
            val muxer = if (audioStream != null) Mp4FromDashWriter(videoStream, audioStream)
                else Mp4FromDashWriter(videoStream)
            try {
                muxer.parseSources()
                val videoTrack = muxer.getTracksFromSource(0)
                    .indexOfFirst { it.kind == Mp4DashReader.TrackKind.Video }
                if (videoTrack < 0) throw IllegalStateException("No se encontró una pista de vídeo compatible")
                val indexes = if (audioStream != null) {
                    val audioTrack = muxer.getTracksFromSource(1)
                        .indexOfFirst { it.kind == Mp4DashReader.TrackKind.Audio }
                    if (audioTrack < 0) throw IllegalStateException("No se encontró una pista de audio compatible")
                    intArrayOf(videoTrack, audioTrack)
                } else intArrayOf(videoTrack)
                FileSharpStream(out).use { output ->
                    muxer.selectTracks(*indexes)
                    muxer.build(output)
                    output.flush()
                }
            } finally {
                try { muxer.close() } catch (_: Exception) {}
            }
        } finally {
            runCatching { videoStream.close() }
            runCatching { audioStream?.close() }
        }
        if (!out.exists() || out.length() == 0L) throw IllegalStateException("El muxer MP4 no generó un archivo")
    }

    /** Muxer WebM propio de NewPipe: copia VP8/VP9/AV1 y Opus/Vorbis a un WebM estándar. */
    private fun muxWebm(video: File?, audio: File?, out: File) {
        out.delete()
        val sources = listOfNotNull(video, audio)
        if (sources.isEmpty()) throw IllegalStateException("No hay pistas para unir")
        val streams: List<SharpStream> = sources.map { FileSharpStream(it) }
        try {
            val writer = WebMWriter(*streams.toTypedArray())
            try {
                writer.parseSources()
                val indexes = IntArray(sources.size) { index ->
                    val expected = if (video != null && sources[index] == video) WebMReader.TrackKind.Video
                        else WebMReader.TrackKind.Audio
                    val track = writer.getTracksFromSource(index).indexOfFirst { it.kind == expected }
                    if (track < 0) throw IllegalStateException(
                        "No se encontró una pista de ${expected.name.lowercase()} compatible",
                    )
                    track
                }
                FileSharpStream(out).use { output ->
                    writer.selectTracks(*indexes)
                    writer.build(output)
                    output.flush()
                }
            } finally {
                try { writer.close() } catch (_: Exception) {}
            }
        } finally {
            streams.forEach { runCatching { it.close() } }
        }
        if (!out.exists() || out.length() == 0L) throw IllegalStateException("El muxer WebM no generó un archivo")
    }

    private fun remuxVideo(input: File, output: File, container: String) {
        if (container == "webm") muxWebm(input, null, output) else muxMp4(input, null, output)
    }

    /** Sin recodificación: convierte la pista Opus/Vorbis de WebM al contenedor Ogg. */
    private fun remuxAudio(input: File, output: File) {
        output.delete()
        val source = FileSharpStream(input)
        val target = FileSharpStream(output)
        try {
            val writer = OggFromWebMWriter(source, target)
            try {
                writer.parseSource()
                val track = writer.getTracksFromSource()
                    .indexOfFirst { it.kind == WebMReader.TrackKind.Audio }
                if (track < 0) throw IllegalStateException("No se encontró una pista de audio compatible")
                writer.selectTrack(track)
                writer.build()
                target.flush()
            } finally {
                try { writer.close() } catch (_: Exception) {}
            }
        } finally {
            runCatching { source.close() }
            runCatching { target.close() }
        }
        if (!output.exists() || output.length() == 0L)
            throw IllegalStateException("El demuxer Ogg no generó un archivo")
    }

    /** Convierte el M4A fragmentado de YouTube a un M4A normal; si no, conserva el original. */
    private fun remuxM4a(input: File, output: File) {
        output.delete()
        try {
            val source = FileSharpStream(input)
            try {
                val muxer = Mp4FromDashWriter(source)
                try {
                    muxer.setMainBrand(0x4D344120) // "M4A "
                    muxer.parseSources()
                    val track = muxer.getTracksFromSource(0)
                        .indexOfFirst { it.kind == Mp4DashReader.TrackKind.Audio }
                    if (track < 0) throw IllegalStateException("No se encontró una pista de audio compatible")
                    FileSharpStream(output).use { out ->
                        muxer.selectTracks(track)
                        muxer.build(out)
                        out.flush()
                    }
                } finally {
                    try { muxer.close() } catch (_: Exception) {}
                }
            } finally {
                runCatching { source.close() }
            }
            if (!output.exists() || output.length() == 0L)
                throw IllegalStateException("El muxer M4A no generó un archivo")
        } catch (_: Exception) {
            output.delete()
            input.copyTo(output, overwrite = true)
        }
    }

    /** Comprueba estructura y presencia de pistas antes de publicar, no garantiza todos los reproductores. */
    private fun validateOutput(file: File, requireVideo: Boolean, requireAudio: Boolean, container: String) {
        if (!file.exists() || file.length() < 64)
            throw IllegalStateException("El archivo generado está vacío")
        if (container == "ogg") return
        if (container == "webm") {
            FileSharpStream(file).use { stream ->
                val reader = WebMReader(stream)
                reader.parse()
                val kinds = reader.getAvailableTracks().map { it.kind }.toSet()
                if (requireVideo && WebMReader.TrackKind.Video !in kinds)
                    throw IllegalStateException("El archivo no contiene una pista de vídeo reproducible")
                if (requireAudio && WebMReader.TrackKind.Audio !in kinds)
                    throw IllegalStateException("El archivo no contiene una pista de audio reproducible")
            }
            return
        }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            val formats = (0 until extractor.trackCount).mapNotNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)
            }
            if (requireVideo && formats.none { it.startsWith("video/") })
                throw IllegalStateException("El archivo no contiene una pista de vídeo reproducible")
            if (requireAudio && formats.none { it.startsWith("audio/") })
                throw IllegalStateException("El archivo no contiene una pista de audio reproducible")
        } finally { extractor.release() }
    }

    override fun onDestroy() { call?.cancel(); scope.cancel(); super.onDestroy() }
    override fun onTimeout(startId: Int, fgsType: Int) { call?.cancel(); scope.cancel(); stopSelf() }
}
