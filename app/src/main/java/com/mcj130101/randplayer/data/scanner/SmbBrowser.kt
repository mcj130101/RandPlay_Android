package com.mcj130101.randplayer.data.scanner

import com.mcj130101.randplayer.domain.browser.BrowserFileItem
import com.mcj130101.randplayer.data.smb.SmbAuth
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class SmbFileItem(
    val name: String,
    val isDirectory: Boolean,
    val path: String // relative to share root or absolute smb url
)

@Singleton
class SmbBrowser @Inject constructor(
    private val contextProvider: SmbContextProvider
) {

    private fun getJcifsContext(auth: SmbAuth) = contextProvider.contextFor(auth)

    suspend fun listShares(server: String, auth: SmbAuth): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            kotlinx.coroutines.withTimeout(6000L) {
                val context = getJcifsContext(auth)
                val url = "smb://$server/"
                
                SmbFile(url, context).use { serverFile ->
                    val shares = serverFile.list()
                        .map { it.removeSuffix("/") }
                        .filter { !it.endsWith("$") }
                        .sorted()
                    Result.success(shares)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listFolders(server: String, share: String, path: String, auth: SmbAuth): Result<List<SmbFileItem>> = withContext(Dispatchers.IO) {
        try {
            kotlinx.coroutines.withTimeout(8000L) {
                val context = getJcifsContext(auth)
                val baseUrl = "smb://$server/${share.trim('/')}/"
                val fullUrl = if (path.isEmpty()) baseUrl else "$baseUrl${path.trim('/')}/"
                
                SmbFile(fullUrl, context).use { folder ->
                    val folders = folder.listFiles()
                        .filter { it.isDirectory }
                        .map { file ->
                            val name = file.name.removeSuffix("/")
                            val relativePath = if (path.isEmpty()) name else "${path.trim('/')}/$name"
                            SmbFileItem(
                                name = name,
                                isDirectory = true,
                                path = relativePath
                            )
                        }
                        .sortedBy { it.name.lowercase() }
                    Result.success(folders)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Checks that [url] can be opened with [auth], without listing what is in it. */
    suspend fun check(url: String, auth: SmbAuth): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            SmbFile(url, getJcifsContext(auth)).use { folder ->
                if (folder.exists()) Result.success(Unit)
                else Result.failure(java.io.FileNotFoundException("This folder no longer exists on the server"))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listFiles(url: String, auth: SmbAuth): Result<List<BrowserFileItem>> = withContext(Dispatchers.IO) {
        try {
            val context = getJcifsContext(auth)
            SmbFile(url, context).use { folder ->
                val items = folder.listFiles()
                    .map { file ->
                        BrowserFileItem(
                            id = file.url.toString(),
                            name = file.name.removeSuffix("/"),
                            isDirectory = file.isDirectory,
                            size = if (file.isDirectory) 0 else file.length(),
                            lastModified = file.lastModified(),
                            path = file.url.toString(),
                            mimeType = null // JCIFS doesn't give mime type easily
                        )
                    }
                    .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                Result.success(items)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun delete(url: String, auth: SmbAuth): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val context = getJcifsContext(auth)
            SmbFile(url, context).use { file ->
                file.delete()
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun rename(url: String, newName: String, auth: SmbAuth): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val context = getJcifsContext(auth)
            SmbFile(url, context).use { file ->
                val parent = file.parent
                val newFile = SmbFile(parent + newName, context)
                file.renameTo(newFile)
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createDirectory(url: String, auth: SmbAuth): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val context = getJcifsContext(auth)
            SmbFile(url, context).use { file ->
                file.mkdir()
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
