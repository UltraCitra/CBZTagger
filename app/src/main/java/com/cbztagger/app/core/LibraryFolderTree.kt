package com.cbztagger.app.core

data class LibraryFolderNode(
    val fullPath: String,
    val displayName: String,
    val bookCount: Int,
    val subfolderCount: Int,
)

data class LibraryFolderView<T>(
    val currentPath: String,
    val breadcrumbs: List<Pair<String, String>>,
    val folders: List<LibraryFolderNode>,
    val files: List<T>,
)

/**
 * Pure-Kotlin helper that projects a flat list of CBZ items (each carrying a root-relative folder path)
 * into an explorer-style folder view at [currentPath].
 */
object LibraryFolderTree {

    fun normalizePath(raw: String): String {
        if (raw.isBlank()) return ""
        return raw.replace('\\', '/')
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("/")
    }

    fun parentPath(currentPath: String): String {
        val norm = normalizePath(currentPath)
        if (norm.isEmpty()) return ""
        val slashIdx = norm.lastIndexOf('/')
        return if (slashIdx < 0) "" else norm.substring(0, slashIdx)
    }

    fun <T> buildView(
        items: List<T>,
        currentPath: String,
        folderSelector: (T) -> String,
    ): LibraryFolderView<T> {
        val normalizedItems = items.map { it to normalizePath(folderSelector(it)) }

        // If currentPath no longer contains any items (e.g. after deletion), walk up to nearest valid ancestor
        var safePath = normalizePath(currentPath)
        while (safePath.isNotEmpty()) {
            val prefix = "$safePath/"
            val hasAny = normalizedItems.any { (_, folder) ->
                folder == safePath || folder.startsWith(prefix)
            }
            if (hasAny) break
            safePath = parentPath(safePath)
        }

        val prefix = if (safePath.isEmpty()) "" else "$safePath/"
        val directFiles = mutableListOf<T>()
        val childBookCounts = linkedMapOf<String, Int>()
        val childSubfolders = linkedMapOf<String, MutableSet<String>>()

        for ((item, folder) in normalizedItems) {
            if (folder == safePath) {
                directFiles += item
            } else if (safePath.isEmpty() || folder.startsWith(prefix)) {
                val remainder = if (safePath.isEmpty()) folder else folder.removePrefix(prefix)
                val slashIdx = remainder.indexOf('/')
                val childName = if (slashIdx < 0) remainder else remainder.substring(0, slashIdx)
                if (childName.isNotEmpty()) {
                    val childFullPath = if (safePath.isEmpty()) childName else "$safePath/$childName"
                    childBookCounts[childFullPath] = (childBookCounts[childFullPath] ?: 0) + 1
                    val nestedSet = childSubfolders.getOrPut(childFullPath) { linkedSetOf() }
                    if (slashIdx >= 0) {
                        val nextRest = remainder.substring(slashIdx + 1)
                        val nextSlash = nextRest.indexOf('/')
                        val grandChild = if (nextSlash < 0) nextRest else nextRest.substring(0, nextSlash)
                        if (grandChild.isNotEmpty()) {
                            nestedSet += grandChild
                        }
                    }
                }
            }
        }

        val folders = childBookCounts.entries
            .map { (fullPath, count) ->
                val displayName = fullPath.substringAfterLast('/')
                LibraryFolderNode(
                    fullPath = fullPath,
                    displayName = displayName,
                    bookCount = count,
                    subfolderCount = childSubfolders[fullPath]?.size ?: 0,
                )
            }
            .sortedWith(compareBy(NaturalOrderComparator) { it.displayName })

        val breadcrumbs = buildList {
            if (safePath.isNotEmpty()) {
                val segments = safePath.split('/')
                var acc = ""
                for (seg in segments) {
                    acc = if (acc.isEmpty()) seg else "$acc/$seg"
                    add(acc to seg)
                }
            }
        }

        return LibraryFolderView(
            currentPath = safePath,
            breadcrumbs = breadcrumbs,
            folders = folders,
            files = directFiles,
        )
    }

    /**
     * Packs [items] into E-Ink pages using per-item heights so shorter folder cards and taller
     * book cards each use their own height without forcing conservative page breaks.
     */
    fun <T> paginateByHeight(
        items: List<T>,
        availableHeightPx: Float,
        spacingPx: Float,
        itemHeightPx: (T) -> Float,
    ): List<List<T>> {
        if (items.isEmpty()) return listOf(emptyList())
        if (availableHeightPx <= 0f) return listOf(items)

        val pages = mutableListOf<List<T>>()
        var currentPage = mutableListOf<T>()
        var usedHeight = 0f

        for (item in items) {
            val h = itemHeightPx(item).coerceAtLeast(1f)
            val addedHeight = if (currentPage.isEmpty()) h else spacingPx + h
            if (currentPage.isNotEmpty() && usedHeight + addedHeight > availableHeightPx) {
                pages += currentPage
                currentPage = mutableListOf(item)
                usedHeight = h
            } else {
                currentPage += item
                usedHeight += addedHeight
            }
        }
        if (currentPage.isNotEmpty()) {
            pages += currentPage
        }
        return pages
    }
}
