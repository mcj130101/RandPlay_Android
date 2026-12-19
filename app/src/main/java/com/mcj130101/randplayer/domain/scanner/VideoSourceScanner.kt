package com.mcj130101.randplayer.domain.scanner

import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import kotlinx.coroutines.flow.Flow

sealed interface ScanEvent {
    data object Started : ScanEvent
    data class FileFound(val video: VideoEntity) : ScanEvent
    data class Progress(val scanned: Int, val discovered: Int) : ScanEvent
    /** [complete] is false when some folders could not be read; stale-row cleanup is skipped then. */
    data class Completed(val added: Int, val updated: Int, val deleted: Int, val complete: Boolean = true) : ScanEvent
    data class Error(val message: String) : ScanEvent
}

interface VideoSourceScanner {
    fun scan(source: VideoSourceEntity): Flow<ScanEvent>
}
