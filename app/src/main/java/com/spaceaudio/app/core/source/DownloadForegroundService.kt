package com.spaceaudio.app.core.source

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.spaceaudio.app.MainActivity
import com.spaceaudio.app.R
import com.spaceaudio.app.SpaceAudioApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground service with PARTIAL_WAKE_LOCK that keeps batch audio downloads
 * running reliably even when the phone screen is turned off or the user switches apps.
 */
class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var observerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SpaceAudio:BatchDownload").apply {
            setReferenceCounted(false)
            acquire(60 * 60 * 1000L) // Up to 60 minutes max safety timeout
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initialNotif = buildProgressNotification(0, 0, "Preparando descargas...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotif)
        }

        val manager = (application as SpaceAudioApplication).appContainer.batchDownloadManager
        observerJob?.cancel()
        observerJob = serviceScope.launch {
            manager.state.collectLatest { state ->
                val notifManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (state.isRunning) {
                    val notif = buildProgressNotification(
                        current = state.currentIndex,
                        total = state.totalCount,
                        subtitle = "${state.succeededTracks.size} guardadas • ${state.currentUrl}"
                    )
                    notifManager.notify(NOTIFICATION_ID, notif)
                } else if (state.completed) {
                    val doneNotif = NotificationCompat.Builder(this@DownloadForegroundService, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_notification)
                        .setContentTitle("Descarga completada")
                        .setContentText("${state.succeededTracks.size} nuevas, ${state.skippedCount} saltadas, ${state.failedItems.size} fallidas")
                        .setAutoCancel(true)
                        .setContentIntent(createMainPendingIntent())
                        .build()
                    stopForeground(STOP_FOREGROUND_DETACH)
                    notifManager.notify(NOTIFICATION_ID, doneNotif)
                    stopSelf()
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun buildProgressNotification(current: Int, total: Int, subtitle: String): Notification {
        val title = if (total > 0) "Descargando $current de $total..." else "Descargando lista..."
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total.coerceAtLeast(1), current, total <= 0)
            .setContentIntent(createMainPendingIntent())
            .build()
    }

    private fun createMainPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            1,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Descargas en segundo plano",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Muestra el progreso de descarga de listas aunque apagues la pantalla"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        observerJob?.cancel()
        serviceScope.cancel()
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {}
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "space_audio_download_channel"
        const val NOTIFICATION_ID = 1002
    }
}
