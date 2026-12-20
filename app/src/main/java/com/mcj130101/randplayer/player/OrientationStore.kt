package com.mcj130101.randplayer.player

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orientation picked by hand for each video ("this clip stays portrait"). Videos without a saved
 * choice follow the video's own shape (AUTO_VIDEO). Kept small: oldest entries are dropped.
 */
@Singleton
class OrientationStore @Inject constructor(@param:ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("player_orientation", Context.MODE_PRIVATE)

    fun get(videoId: String?): OrientationMode {
        if (videoId == null) return OrientationMode.AUTO_VIDEO
        val raw = prefs.getString(key(videoId), null)?.substringBefore('|') ?: return OrientationMode.AUTO_VIDEO
        return runCatching { OrientationMode.valueOf(raw) }.getOrDefault(OrientationMode.AUTO_VIDEO)
    }

    fun set(videoId: String?, mode: OrientationMode) {
        if (videoId == null) return
        val editor = prefs.edit()
        if (mode == OrientationMode.AUTO_VIDEO) editor.remove(key(videoId))
        else editor.putString(key(videoId), "${mode.name}|${System.currentTimeMillis()}")
        // Drop the oldest choices once there are many.
        val all = prefs.all
        if (all.size > MAX_ENTRIES) {
            all.entries.sortedBy { (it.value as? String)?.substringAfter('|')?.toLongOrNull() ?: 0L }
                .take(all.size - MAX_ENTRIES).forEach { editor.remove(it.key) }
        }
        editor.apply()
    }

    private fun key(videoId: String) = videoId

    private companion object { const val MAX_ENTRIES = 500 }
}
