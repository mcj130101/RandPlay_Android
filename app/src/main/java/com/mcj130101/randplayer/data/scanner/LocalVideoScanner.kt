package com.mcj130101.randplayer.data.scanner

import com.mcj130101.randplayer.util.SourceLocation
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.repository.SettingsRepository
import com.mcj130101.randplayer.domain.scanner.ScanEvent
import com.mcj130101.randplayer.domain.scanner.VideoSourceScanner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Scans a SAF tree with one DocumentsContract query per directory. DocumentFile.listFiles()
 * + name/length/isDirectory per child costs several provider round-trips per file; this is
 * typically 10-50x faster on large folders.
 */
@Singleton
class LocalVideoScanner @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository
) : VideoSourceScanner {

    private val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED
    )

    override fun scan(source: VideoSourceEntity): Flow<ScanEvent> = flow {
        emit(ScanEvent.Started)

        val treeUri = Uri.parse(source.location)
        val rootDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (e: Exception) {
            emit(ScanEvent.Error("Could not access local folder: ${SourceLocation.readable(source.location)}"))
            return@flow
        }

        val supportedExtensions = settingsRepository.settingsFlow.first().supportedExtensions.toSet()
        var scanned = 0
        var discovered = 0
        var complete = true

        // Iterative walk to avoid deep recursion on nested trees.
        val stack = ArrayDeque<String>().apply { add(rootDocId) }
        var isRoot = true
        while (stack.isNotEmpty()) {
            val dirId = stack.removeLast()
            val dirUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, dirId)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirId)
            val cursor = try {
                context.contentResolver.query(childrenUri, projection, null, null, null)
            } catch (e: Exception) {
                null
            }
            if (cursor == null) {
                if (isRoot) {
                    emit(ScanEvent.Error("Could not access local folder: ${SourceLocation.readable(source.location)}"))
                    return@flow
                }
                complete = false
                continue
            }
            isRoot = false

            cursor.use { c ->
                while (c.moveToNext()) {
                    scanned++
                    val docId = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (source.recursive) stack.add(docId)
                    } else {
                        val ext = name.substringAfterLast('.', "").lowercase()
                        if (ext in supportedExtensions) {
                            discovered++
                            val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId).toString()
                            emit(
                                ScanEvent.FileFound(
                                    VideoEntity(
                                        id = uri,
                                        sourceId = source.id,
                                        path = uri,
                                        fileName = name,
                                        folderPath = dirUri.toString(),
                                        extension = ext,
                                        sizeBytes = if (c.isNull(3)) null else c.getLong(3),
                                        modifiedTimestamp = if (c.isNull(4)) null else c.getLong(4),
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
                    if (scanned % 100 == 0) emit(ScanEvent.Progress(scanned, discovered))
                }
            }
        }
        emit(ScanEvent.Completed(discovered, 0, 0, complete))
    }.flowOn(Dispatchers.IO)
}
