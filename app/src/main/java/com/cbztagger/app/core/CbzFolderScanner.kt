package com.cbztagger.app.core

import java.util.Locale

data class FolderEntry(
    val id: String,
    val name: String,
    val isDirectory: Boolean,
)

data class DiscoveredCbzFile(
    val id: String,
    val name: String,
    val parentId: String,
    val relativeFolder: String,
)

object CbzFolderScanner {
    fun isCbzFilename(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        return lower.endsWith(".cbz") || lower.endsWith(".zip")
    }

    /**
     * Iteratively traverses [rootId] and all nested non-hidden subdirectories to collect
     * CBZ/ZIP files, guarding against cyclic directory IDs and unreadable subdirectories.
     */
    fun collectRecursively(
        rootId: String,
        listChildren: (dirId: String) -> List<FolderEntry>,
    ): List<DiscoveredCbzFile> {
        val discovered = mutableListOf<DiscoveredCbzFile>()
        val visitedDirs = HashSet<String>().apply { add(rootId) }
        val queue = ArrayDeque<Pair<String, String>>().apply { addLast(rootId to "") }

        while (queue.isNotEmpty()) {
            val (dirId, relFolder) = queue.removeFirst()
            val children = runCatching { listChildren(dirId) }.getOrDefault(emptyList())
            val subDirs = mutableListOf<FolderEntry>()
            val cbzFiles = mutableListOf<FolderEntry>()

            for (child in children) {
                if (child.name.isBlank() || child.name.startsWith(".")) continue
                if (child.isDirectory) {
                    subDirs += child
                } else if (isCbzFilename(child.name)) {
                    cbzFiles += child
                }
            }

            cbzFiles.sortWith(compareBy(NaturalOrderComparator) { it.name })
            for (file in cbzFiles) {
                discovered += DiscoveredCbzFile(
                    id = file.id,
                    name = file.name,
                    parentId = dirId,
                    relativeFolder = relFolder,
                )
            }

            subDirs.sortWith(compareBy(NaturalOrderComparator) { it.name })
            for (dir in subDirs) {
                if (visitedDirs.add(dir.id)) {
                    val nextRel = if (relFolder.isEmpty()) dir.name else "$relFolder/${dir.name}"
                    queue.addLast(dir.id to nextRel)
                }
            }
        }

        return discovered
    }
}
