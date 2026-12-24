package com.mcj130101.randplayer.ui.explorer

/** A step in the breadcrumb trail; [id] is a folder address in the source's own format. */
data class PathStep(val name: String, val id: String)

/** Splits folder addresses into breadcrumbs that start at the source's top folder. */
object ExplorerPaths {
    /** [rootUrl] and [currentUrl] look like smb://host/share/folder/. */
    fun smb(sourceName: String, rootUrl: String, currentUrl: String): List<PathStep> =
        steps(sourceName, rootUrl, currentUrl, separator = "/", closing = "/")

    /** Document ids look like "primary:Movies/Trips". Ids of other shapes give just the top folder and the current one. */
    fun document(sourceName: String, rootId: String, currentId: String): List<PathStep> =
        steps(sourceName, rootId, currentId, separator = "/", closing = "")

    private fun steps(sourceName: String, root: String, current: String, separator: String, closing: String): List<PathStep> {
        val top = PathStep(sourceName, root)
        if (current == root) return listOf(top)
        val base = if (root.endsWith(separator) || root.endsWith(":")) root else root + separator
        if (!current.startsWith(base)) {
            return listOf(top, PathStep(current.trimEnd('/').substringAfterLast('/').substringAfterLast(':'), current))
        }
        var address = base
        return listOf(top) + current.removePrefix(base).split(separator).filter { it.isNotEmpty() }.map { name ->
            val step = PathStep(name, address + name + closing)
            address += name + separator
            step
        }
    }
}
