package com.mcj130101.randplayer.data.scanner

import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.repository.SettingsRepository
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import com.mcj130101.randplayer.data.smb.SourceAccess
import com.mcj130101.randplayer.data.smb.SourceProblem
import com.mcj130101.randplayer.domain.scanner.ScanEvent
import com.mcj130101.randplayer.domain.scanner.VideoSourceScanner
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmbVideoScanner @Inject constructor(
    private val contextProvider: SmbContextProvider,
    private val settingsRepository: SettingsRepository
) : VideoSourceScanner {

    override fun scan(source: VideoSourceEntity): Flow<ScanEvent> = channelFlow {
        send(ScanEvent.Started)

        if (source.location.isBlank()) {
            send(ScanEvent.Error("Invalid SMB location: empty"))
            return@channelFlow
        }

        val supportedExtensions = settingsRepository.settingsFlow.first().supportedExtensions.toSet()
        val context = contextProvider.contextForSource(source)
        val rootUrl = contextProvider.rootUrl(source)

        val scanned = AtomicInteger(0)
        val discovered = AtomicInteger(0)
        val complete = AtomicBoolean(true)
        // Directory listings are network round-trips; run a few in parallel.
        val permits = Semaphore(PARALLEL_LISTINGS)

        suspend fun walk(url: String, relativePath: String) {
            val files = permits.withPermit {
                try {
                    SmbFile(url, context).use { it.listFiles() }
                } catch (e: Exception) {
                    if (url == rootUrl) throw e
                    complete.set(false)
                    null
                }
            } ?: return

            coroutineScope {
                for (file in files) {
                    val name = file.name.removeSuffix("/")
                    if (name == "." || name == "..") continue
                    val count = scanned.incrementAndGet()
                    val childPath = if (relativePath.isEmpty()) name else "$relativePath/$name"

                    if (file.isDirectory) {
                        if (source.recursive) launch { walk(file.url.toString(), childPath) }
                    } else {
                        val ext = name.substringAfterLast('.', "").lowercase()
                        if (ext in supportedExtensions) {
                            discovered.incrementAndGet()
                            send(
                                ScanEvent.FileFound(
                                    VideoEntity(
                                        id = file.url.toString(),
                                        sourceId = source.id,
                                        path = childPath,
                                        fileName = name,
                                        folderPath = relativePath,
                                        extension = ext,
                                        sizeBytes = file.length(),
                                        modifiedTimestamp = file.lastModified(),
                                        durationMs = null,
                                        isFavorite = false,
                                        isExcluded = false,
                                        playCount = 0,
                                        lastPlayedAt = null,
                                        indexedAt = System.currentTimeMillis()
                                    )
                                )
                            )
                        }
                    }
                    if (count % 50 == 0) send(ScanEvent.Progress(count, discovered.get()))
                }
            }
        }

        try {
            walk(rootUrl, "")
            send(ScanEvent.Completed(discovered.get(), 0, 0, complete.get()))
        } catch (e: Exception) {
            val needsSignIn = SourceAccess.isAuthError(e)
            send(ScanEvent.Error(if (needsSignIn) SourceProblem.SIGN_IN.code else "SMB Scan Error: $e"))
        }
    }.flowOn(Dispatchers.IO)

    private companion object {
        const val PARALLEL_LISTINGS = 4
    }
}
