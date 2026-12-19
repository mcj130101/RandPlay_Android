package com.mcj130101.randplayer.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.mcj130101.randplayer.data.repository.SettingsRepository
import com.mcj130101.randplayer.domain.model.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the periodic sync job in step with the user's sync settings. */
@Singleton
class SyncScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository
) {
    private data class Config(val enabled: Boolean, val hours: Int, val wifiOnly: Boolean, val charging: Boolean)

    private val workManager get() = WorkManager.getInstance(context)

    fun start(scope: CoroutineScope) {
        settingsRepository.settingsFlow
            .map { Config(it.autoSyncEnabled, it.syncIntervalHours, it.syncWifiOnly, it.syncWhileCharging) }
            .distinctUntilChanged()
            .onEach { apply(it) }
            .launchIn(scope)
    }

    private fun apply(config: Config) {
        if (!config.enabled) {
            workManager.cancelUniqueWork(PERIODIC_WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<VideoSyncWorker>(
            config.hours.coerceAtLeast(1).toLong(), TimeUnit.HOURS
        )
            .setConstraints(constraints(config.wifiOnly, config.charging))
            .build()
        workManager.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /** Runs a sync soon, e.g. before playback. [force] ignores the interval policy. */
    fun syncNow(settings: AppSettings, force: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<VideoSyncWorker>()
            .setConstraints(constraints(settings.syncWifiOnly, charging = false))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(workDataOf(VideoSyncWorker.KEY_FORCE to force))
            .build()
        workManager.enqueueUniqueWork(ONE_TIME_WORK, ExistingWorkPolicy.KEEP, request)
    }

    private fun constraints(wifiOnly: Boolean, charging: Boolean) = Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresCharging(charging)
        .build()

    private companion object {
        const val PERIODIC_WORK = "periodic_video_sync"
        const val ONE_TIME_WORK = "one_time_video_sync"
    }
}
