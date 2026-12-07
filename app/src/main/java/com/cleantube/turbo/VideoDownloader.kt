package com.cleantube.turbo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

object VideoDownloader {

    enum class DownloadPreset(val label: String, val isAudio: Boolean, val maxHeight: Int, val audioQuality: String = "0") {
        MP3_HIGH("MP3 320k", true, 0, "0"),
        MP3_STD("MP3 128k", true, 0, "5"),
        VIDEO_360P("360p MP4", false, 360),
        VIDEO_480P("480p MP4", false, 480),
        VIDEO_720P("720p HD MP4", false, 720),
        VIDEO_1080P("1080p MP4", false, 1080),
        VIDEO_1440P("1440p 2K MP4", false, 1440),
        VIDEO_2160P("2160p 4K MP4", false, 2160),
        VIDEO_BEST("Best MP4", false, 0)
    }

    private const val CHANNEL_ID = "cleantube_downloads"
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val notifCounter = AtomicInteger(2000)

    @Volatile
    private var initialized = false

    private fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                val appCtx = context.applicationContext
                YoutubeDL.getInstance().init(appCtx)
                FFmpeg.getInstance().init(appCtx)
                createChannel(appCtx)
                initialized = true
            }
        }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Video and MP3 download progress"
                setShowBadge(false)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun updateEngine(context: Context) {
        val appCtx = context.applicationContext
        toast(appCtx, "Checking yt-dlp engine update...")
        executor.execute {
            try {
                ensureInitialized(appCtx)
                val status = YoutubeDL.getInstance().updateYoutubeDL(appCtx, YoutubeDL.UpdateChannel._STABLE)
                toast(appCtx, "yt-dlp engine: ${status?.name ?: "Up to date"}")
            } catch (e: Exception) {
                toast(appCtx, "Update check failed: ${e.localizedMessage ?: "Try again"}")
            }
        }
    }

    fun startDownload(context: Context, videoUrl: String, displayTitle: String, preset: DownloadPreset) {
        val appCtx = context.applicationContext
        val notifId = notifCounter.incrementAndGet()
        val cleanTitle = displayTitle.replace(" - YouTube", "").trim().ifEmpty { "YouTube Media" }

        toast(appCtx, "Downloading ${preset.label}...")

        executor.execute {
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            try {
                ensureInitialized(appCtx)
                notifyProgress(appCtx, nm, notifId, cleanTitle, "Preparing ${preset.label}...", 0, true)

                val downloadsDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "CleanTube"
                )
                if (!downloadsDir.exists()) downloadsDir.mkdirs()

                val outputTemplate = File(downloadsDir, "%(title).120B [${preset.label}].%(ext)s").absolutePath
                val request = YoutubeDLRequest(videoUrl)
                request.addOption("--no-playlist")
                request.addOption("--no-mtime")
                request.addOption("-o", outputTemplate)

                if (preset.isAudio) {
                    request.addOption("-x")
                    request.addOption("--audio-format", "mp3")
                    request.addOption("--audio-quality", preset.audioQuality)
                    request.addOption("--embed-metadata")
                } else {
                    val formatSelector = if (preset.maxHeight > 0) {
                        "bestvideo[height<=${preset.maxHeight}]+bestaudio/best[height<=${preset.maxHeight}]/best"
                    } else {
                        "bestvideo+bestaudio/best"
                    }
                    request.addOption("-f", formatSelector)
                    request.addOption("--merge-output-format", "mp4")
                }

                var lastNotifTime = 0L
                val processId = "dl_$notifId"

                YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, _ ->
                    val now = System.currentTimeMillis()
                    if (now - lastNotifTime >= 500) {
                        lastNotifTime = now
                        val pct = progress.toInt().coerceIn(0, 100)
                        val statusText = if (etaInSeconds > 0) {
                            "${preset.label} • $pct% (${etaInSeconds}s left)"
                        } else {
                            "${preset.label} • $pct%"
                        }
                        notifyProgress(appCtx, nm, notifId, cleanTitle, statusText, pct, progress < 0f)
                    }
                }

                // Trigger MediaScanner on the Downloads/CleanTube directory so Gallery & Music apps see it immediately
                val files = downloadsDir.listFiles()?.map { it.absolutePath }?.toTypedArray()
                if (!files.isNullOrEmpty()) {
                    MediaScannerConnection.scanFile(appCtx, files, null, null)
                }

                val doneNotif = NotificationCompat.Builder(appCtx, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("Download Complete (${preset.label})")
                    .setContentText("$cleanTitle • Saved to Downloads/CleanTube")
                    .setAutoCancel(true)
                    .build()
                nm.notify(notifId, doneNotif)
                toast(appCtx, "Saved to Downloads/CleanTube")
            } catch (e: Exception) {
                val errMsg = e.localizedMessage ?: "Download failed"
                val failNotif = NotificationCompat.Builder(appCtx, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_notify_error)
                    .setContentTitle("Download Failed")
                    .setContentText(errMsg)
                    .setAutoCancel(true)
                    .build()
                nm.notify(notifId, failNotif)
                toast(appCtx, "Download failed: $errMsg")
            }
        }
    }

    private fun notifyProgress(
        context: Context,
        nm: NotificationManager,
        notifId: Int,
        title: String,
        subtitle: String,
        progress: Int,
        indeterminate: Boolean
    ) {
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
            .build()
        nm.notify(notifId, notif)
    }

    private fun toast(context: Context, message: String) {
        mainHandler.post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}
