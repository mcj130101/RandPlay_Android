package com.mcj130101.randplayer.playback

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.smb.SmbStreamServer
import com.mcj130101.randplayer.util.Notifications
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Keeps the process (and so the local SMB proxy) alive while an external player streams from
 * it. Stops itself after [IDLE_TIMEOUT_MS] without any connection.
 */
@AndroidEntryPoint
class StreamingService : Service() {

    @Inject lateinit var server: SmbStreamServer

    private val handler = Handler(Looper.getMainLooper())
    private val idleCheck = object : Runnable {
        override fun run() {
            val idleFor = System.currentTimeMillis() - server.lastActivityAt
            if (server.activeConnections == 0 && idleFor > IDLE_TIMEOUT_MS) {
                stopEverything()
            } else {
                handler.postDelayed(this, CHECK_INTERVAL_MS)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEverything()
            return START_NOT_STICKY
        }
        Notifications.ensureChannels(this)
        val stopIntent = PendingIntent.getService(
            this, 0, Intent(this, StreamingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, Notifications.CHANNEL_STREAMING)
            .setSmallIcon(R.drawable.ic_stat_dice)
            .setContentTitle(getString(R.string.notif_streaming_title))
            .setContentText(getString(R.string.notif_streaming_text))
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, getString(R.string.action_stop), stopIntent)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else 0
        ServiceCompat.startForeground(this, Notifications.ID_STREAMING, notification, type)
        handler.removeCallbacks(idleCheck)
        handler.postDelayed(idleCheck, CHECK_INTERVAL_MS)
        return START_NOT_STICKY
    }

    private fun stopEverything() {
        handler.removeCallbacks(idleCheck)
        server.stop()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(idleCheck)
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "com.mcj130101.randplayer.STOP_STREAMING"
        private const val IDLE_TIMEOUT_MS = 10 * 60 * 1000L
        private const val CHECK_INTERVAL_MS = 60 * 1000L

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, StreamingService::class.java))
            } catch (_: Exception) {
                // Background-start restrictions: the server still works while the app is alive.
            }
        }
    }
}
