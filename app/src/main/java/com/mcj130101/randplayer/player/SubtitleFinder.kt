package com.mcj130101.randplayer.player

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.media3.common.MimeTypes
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class FoundSubtitle(val uri: Uri, val mimeType: String, val label: String)

/** Finds subtitle files next to a video with the same base name (movie.mkv -> movie.srt, movie.en.srt). */
@Singleton
class SubtitleFinder @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val smbContextProvider: SmbContextProvider
) {
    suspend fun find(video: VideoEntity, source: VideoSourceEntity?): List<FoundSubtitle> = withContext(Dispatchers.IO) {
        val base = video.fileName.substringBeforeLast('.')
        try {
            if (video.id.startsWith("smb://", ignoreCase = true)) findSmb(video, base, source)
            else findLocal(video, base)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun findSmb(video: VideoEntity, base: String, source: VideoSourceEntity?): List<FoundSubtitle> {
        source ?: return emptyList()
        val ctx = smbContextProvider.contextForSource(source)
        val folderUrl = video.id.substringBeforeLast('/') + "/"
        // Let the server filter by name ("movie*") instead of listing a possibly huge folder.
        val names = SmbFile(folderUrl, ctx).use { dir ->
            try {
                dir.listFiles("$base*").map { f -> f.use { it.name.trimEnd('/') } }
            } catch (_: Exception) {
                dir.list().toList()
            }
        }
        return names.mapNotNull { name -> match(base, name) { mime ->
            val url = folderUrl + name
            smbContextProvider.registerUrl(url, source)
            Uri.parse(url) to mime
        } }
    }

    private fun findLocal(video: VideoEntity, base: String): List<FoundSubtitle> {
        val folder = Uri.parse(video.folderPath)
        val dirId = DocumentsContract.getDocumentId(folder)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, dirId)
        val result = mutableListOf<FoundSubtitle>()
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                match(base, name) { mime ->
                    DocumentsContract.buildDocumentUriUsingTree(folder, id) to mime
                }?.let(result::add)
            }
        }
        return result
    }

    private inline fun match(base: String, name: String, toUri: (String) -> Pair<Uri, String>): FoundSubtitle? {
        if (!name.startsWith(base, ignoreCase = true)) return null
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = when (ext) {
            "srt" -> MimeTypes.APPLICATION_SUBRIP
            "vtt" -> MimeTypes.TEXT_VTT
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "ttml", "dfxp" -> MimeTypes.APPLICATION_TTML
            else -> return null
        }
        // "movie.en.srt" -> label "en"; "movie.srt" -> file name
        val middle = name.substring(base.length).removeSuffix(".$ext").trim('.', ' ', '_', '-')
        val (uri, m) = toUri(mime)
        return FoundSubtitle(uri, m, middle.ifEmpty { name })
    }
}
