package com.mcj130101.randplayer.util

import java.net.URLDecoder

/** Turns a source's stored address into something a person can read. Network addresses are readable already. */
object SourceLocation {
    fun readable(location: String): String {
        if (!location.startsWith("content://")) return location
        val treeId = location.substringAfter("/tree/", "").substringBefore('/')
        if (treeId.isEmpty()) return FALLBACK
        return readableTreeId(decode(treeId))
    }

    /** "primary:Movies/Trips" becomes "Internal storage/Movies/Trips". */
    fun readableTreeId(id: String): String {
        val volume = id.substringBefore(':')
        val path = id.substringAfter(':', "").trim('/')
        return when {
            volume == "raw" -> readableFile("/$path")
            volume == "primary" -> join("Internal storage", path)
            volume == "home" -> join("Internal storage/Documents", path)
            volume == "downloads" -> "Downloads"
            SD_CARD.matches(volume) -> join("Memory card", path)
            else -> FALLBACK
        }
    }

    private fun readableFile(path: String) =
        if (path.startsWith(INTERNAL)) join("Internal storage", path.removePrefix(INTERNAL).trim('/')) else path

    private fun join(root: String, path: String) = if (path.isEmpty()) root else "$root/$path"

    /**
     * Name of the folder a video is in. [folderPath] is a document address for phone folders
     * and a path inside the share for network ones; empty means the source's top folder.
     */
    fun folderName(folderPath: String): String {
        if (!folderPath.startsWith("content://")) return folderPath.trim('/').substringAfterLast('/')
        val id = folderPath.substringAfter("/document/", "").substringBefore('/')
        return decode(id).trimEnd('/').substringAfterLast('/').substringAfterLast(':')
    }

    /** A plus sign is a real character in these addresses, not a space. */
    private fun decode(text: String) = try {
        URLDecoder.decode(text.replace("+", "%2B"), "UTF-8")
    } catch (_: IllegalArgumentException) {
        text
    }

    private const val INTERNAL = "/storage/emulated/0"
    private const val FALLBACK = "Folder on this device"
    private val SD_CARD = Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")
}
