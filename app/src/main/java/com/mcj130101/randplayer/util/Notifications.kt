package com.mcj130101.randplayer.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.mcj130101.randplayer.R

object Notifications {
    const val CHANNEL_SYNC = "sync"
    const val CHANNEL_STREAMING = "streaming"
    const val ID_SYNC = 1001
    const val ID_STREAMING = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SYNC, context.getString(R.string.channel_sync), NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STREAMING, context.getString(R.string.channel_streaming), NotificationManager.IMPORTANCE_LOW)
        )
    }
}
