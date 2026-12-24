package com.mcj130101.randplayer.domain.random

import com.mcj130101.randplayer.data.local.dao.DiceFilter
import com.mcj130101.randplayer.data.local.dao.RandomQueries
import com.mcj130101.randplayer.data.local.dao.VideoDao
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.domain.model.AppSettings
import com.mcj130101.randplayer.domain.model.RandomMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Picks a random eligible video according to the configured [RandomMode] and dice filters.
 * All selection happens in SQL (count + OFFSET) so it stays fast on large libraries.
 */
@Singleton
class RandomVideoPicker @Inject constructor(
    private val videoDao: VideoDao
) {
    suspend fun pick(settings: AppSettings, avoidIds: Set<String> = emptySet()): VideoEntity? {
        val filter = DiceFilter(
            favoritesOnly = settings.diceFavoritesOnly,
            unwatchedOnly = settings.diceUnwatchedOnly,
            sourceIds = settings.diceSourceIds
        )
        // Retry a couple of times if we hit a video the caller already tried (e.g. unreachable file).
        repeat(3) {
            val candidate = when (settings.randomMode) {
                RandomMode.UNIFORM -> uniform(filter)
                RandomMode.SMART_SHUFFLE -> smart(filter, settings.smartShuffleHistoryLimit)
                RandomMode.WEIGHTED -> weighted(filter, avoidIds)
                RandomMode.RANDOM_FOLDER -> randomFolder(filter)
            } ?: return null
            if (candidate.id !in avoidIds) return candidate
        }
        // Small libraries: chance alone may keep hitting avoided videos, so leave them out outright.
        return videoDao.rawCandidates(RandomQueries.candidates(filter))
            .filter { it.id !in avoidIds }.randomOrNull()?.let { videoDao.getVideoById(it.id) }
    }

    private suspend fun uniform(filter: DiceFilter, excludeRecent: Int = 0): VideoEntity? {
        val count = videoDao.rawCount(RandomQueries.count(filter, excludeRecent))
        if (count == 0) return null
        return videoDao.rawVideo(RandomQueries.atOffset(filter, Random.nextInt(count), excludeRecent))
    }

    /** Excludes the last N played videos in one query; falls back to uniform when all were played. */
    private suspend fun smart(filter: DiceFilter, historyLimit: Int): VideoEntity? =
        uniform(filter, historyLimit) ?: uniform(filter)

    /**
     * Favours videos that were played less often, with favourites counting double.
     * weight = (fav ? 2 : 1) / (1 + playCount)
     */
    private suspend fun weighted(filter: DiceFilter, avoidIds: Set<String>): VideoEntity? {
        val candidates = videoDao.rawCandidates(RandomQueries.candidates(filter)).filter { it.id !in avoidIds }
        if (candidates.isEmpty()) return null
        val weights = DoubleArray(candidates.size) { i ->
            val c = candidates[i]
            (if (c.isFavorite) 2.0 else 1.0) / (1.0 + c.playCount)
        }
        var r = Random.nextDouble() * weights.sum()
        for (i in candidates.indices) {
            r -= weights[i]
            if (r <= 0) return videoDao.getVideoById(candidates[i].id)
        }
        return videoDao.getVideoById(candidates.last().id)
    }

    /** Picks a random folder first, then a random video inside it, so big folders don't dominate. */
    private suspend fun randomFolder(filter: DiceFilter): VideoEntity? {
        val folder = videoDao.rawFolder(RandomQueries.randomFolder(filter)) ?: return null
        return videoDao.rawVideo(RandomQueries.randomInFolder(filter, folder))
    }
}
