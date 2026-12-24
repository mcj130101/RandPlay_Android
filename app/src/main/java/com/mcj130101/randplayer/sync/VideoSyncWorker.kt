package com.mcj130101.randplayer.sync

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.repository.SettingsRepository
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.util.Notifications
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class VideoSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val sourceRepository: SourceRepository,
    private val settingsRepository: SettingsRepository,
    private val syncCoordinator: SyncCoordinator,
    private val syncPolicy: SyncPolicy
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val force = inputData.getBoolean(KEY_FORCE, false)
        val settings = settingsRepository.settingsFlow.first()
        val sources = sourceRepository.getAllSources().first()

        for (source in sources) {
            if (!source.enabled) continue
            if (force || syncPolicy.shouldSync(source, settings)) {
                syncCoordinator.syncSource(source.id)
            }
        }
        return Result.success()
    }

    /** Needed for expedited work on Android < 12, where a foreground service needs no type. Newer versions never call this. */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        Notifications.ensureChannels(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, Notifications.CHANNEL_SYNC)
            .setSmallIcon(R.drawable.ic_stat_dice)
            .setContentTitle(applicationContext.getString(R.string.notif_syncing))
            .setOngoing(true)
            .build()
        return ForegroundInfo(Notifications.ID_SYNC, notification)
    }

    companion object {
        const val KEY_FORCE = "force"
    }
}
