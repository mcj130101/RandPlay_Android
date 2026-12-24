package com.mcj130101.randplayer.sync

import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.domain.model.AppSettings
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncPolicy @Inject constructor() {

    fun shouldSync(source: VideoSourceEntity, settings: AppSettings, now: Long = System.currentTimeMillis()): Boolean {
        if (!source.enabled) return false
        if (!settings.autoSyncEnabled) return false
        
        val lastSync = source.lastSyncAt ?: return true
        val intervalMs = settings.syncIntervalHours * 60 * 60 * 1000L
        
        // The worker runs once per interval, counted from its start, and a sync finishes later than
        // that. Without some slack every other run would come just too early and be skipped.
        return now - lastSync >= intervalMs * 9 / 10
    }
}
