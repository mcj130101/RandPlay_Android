package com.mcj130101.randplayer.data.browser

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.mcj130101.randplayer.domain.browser.BrowserFileItem
import com.mcj130101.randplayer.domain.browser.FileBrowser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

class LocalFileBrowser @Inject constructor(
    @ApplicationContext private val context: Context
) : FileBrowser {

    /** One provider query for the whole folder; asking DocumentFile about each child is far slower. */
    override suspend fun listFiles(path: String): Result<List<BrowserFileItem>> = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(path)
            val dirId = if (DocumentsContract.isDocumentUri(context, uri)) DocumentsContract.getDocumentId(uri)
            else DocumentsContract.getTreeDocumentId(uri)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri, dirId)
            val items = ArrayList<BrowserFileItem>()
            val cursor = context.contentResolver.query(children, PROJECTION, null, null, null)
                ?: return@withContext Result.failure(IOException("This folder can't be opened"))
            cursor.use { c ->
                while (c.moveToNext()) {
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(uri, c.getString(0) ?: continue).toString()
                    val mime = c.getString(2)
                    items += BrowserFileItem(
                        id = docUri,
                        name = c.getString(1) ?: "Unknown",
                        isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                        size = if (c.isNull(3)) 0L else c.getLong(3),
                        lastModified = if (c.isNull(4)) 0L else c.getLong(4),
                        path = docUri,
                        mimeType = mime
                    )
                }
            }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun delete(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val doc = DocumentFile.fromSingleUri(context, Uri.parse(path))
            if (doc != null && doc.exists()) {
                if (doc.delete()) Result.success(Unit)
                else Result.failure(Exception("Failed to delete $path"))
            } else {
                Result.failure(Exception("File not found: $path"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun rename(path: String, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // Not DocumentFile.fromSingleUri(): its renameTo() always throws.
            DocumentsContract.renameDocument(context.contentResolver, Uri.parse(path), newName)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun copy(sourcePath: String, targetDirectoryPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        // SAF doesn't have a direct copy method for DocumentFile. 
        // We would need to open streams. For now, let's mark it as Not Supported or implement via streams.
        // Implementing via streams is safer for a "complete" explorer.
        Result.failure(Exception("Copy not supported yet for local SAF"))
    }

    override suspend fun move(sourcePath: String, targetDirectoryPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        // SAF supports move if both are within the same provider, using DocumentsContract.moveDocument
        // But for simplicity and broad compatibility, we can skip for now or use rename if it's just a rename.
        Result.failure(Exception("Move not supported yet for local SAF"))
    }

    override suspend fun createDirectory(parentPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val parent = DocumentFile.fromTreeUri(context, Uri.parse(parentPath))
            if (parent != null && parent.isDirectory) {
                val newDir = parent.createDirectory(name)
                if (newDir != null) Result.success(Unit)
                else Result.failure(Exception("Failed to create directory $name"))
            } else {
                Result.failure(Exception("Invalid parent directory: $parentPath"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private companion object {
        val PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
    }
}
