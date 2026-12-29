package com.cbztagger.app.core

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class PlannedImageEntry<T>(
    val source: T,
    val originalName: String,
    val targetEntryName: String,
)

data class PlannedComicInfoSelection<T>(
    val primaryXml: T?,
    val backupEntries: List<PlannedImageEntry<T>>,
)

/**
 * Pure-Kotlin helper for importing `<path>/<folder_name>/<image_files>` into
 * `<folder_name>.cbz` archives:
 * - Preserves original image filenames without renaming
 * - Orders entries naturally inside the CBZ root
 * - Preserves an existing `ComicInfo.xml` if present in the source folder
 * - Packs entries using `ZipEntry.STORED` (uncompressed / 보관) for fast import
 */
object ExternalFolderImporter {
    private val IMAGE_EXTENSIONS = setOf(
        "webp", "jpg", "jpeg", "png", "gif", "bmp",
        "avif", "heic", "heif", "jxl", "jp2", "j2k",
    )

    // Android ICU-safe regex
    private val ILLEGAL_FILENAME_CHARS = Regex("""[\\/:*?"<>|]""")

    fun isSupportedImageFilename(name: String): Boolean {
        val normalized = name.replace('\\', '/')
        if (normalized.startsWith("__MACOSX/", ignoreCase = true) ||
            normalized.contains("/__MACOSX/", ignoreCase = true)
        ) {
            return false
        }
        val base = normalized.substringAfterLast('/')
        if (base.isBlank() || base.startsWith(".")) return false
        val ext = base.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in IMAGE_EXTENSIONS
    }

    fun isComicInfoFilename(name: String): Boolean =
        name.substringAfterLast('/').equals(ComicInfoXml.FILENAME, ignoreCase = true)

    fun cleanFilename(name: String): String {
        val cleaned = name.replace(ILLEGAL_FILENAME_CHARS, "").trim().trimEnd('.', ' ')
        return cleaned.ifBlank { "comic" }
    }

    fun uniqueCbzFilename(folderName: String, existingNamesLower: Set<String>): String {
        val base = cleanFilename(folderName)
        val first = "$base.cbz"
        if (first.lowercase(Locale.US) !in existingNamesLower) {
            return first
        }
        var counter = 1
        while (true) {
            val candidate = "${base}_${counter}.cbz"
            if (candidate.lowercase(Locale.US) !in existingNamesLower) {
                return candidate
            }
            counter++
        }
    }

    /**
     * Collects all supported image files sorted in natural path order while preserving
     * any relative subfolder structure (e.g. `1장/001.jpg`, `2장/001.jpg`).
     * When [sequentialRename] is true, renames entries sequentially starting at `000`
     * within each folder (`000.ext`, `1장/000.ext`, ...) while preserving file extensions.
     * Otherwise preserves original filenames and relative paths and prevents case-insensitive duplicates.
     */
    fun <T> planImageEntries(
        items: List<T>,
        sequentialRename: Boolean = false,
        nameSelector: (T) -> String,
    ): List<PlannedImageEntry<T>> {
        data class SourceEntry(
            val item: T,
            val dirPrefix: String,
            val baseName: String,
            val relativePath: String,
        )

        val filtered = items.mapNotNull { item ->
            val rawPath = nameSelector(item)
            val (dirPrefix, baseName) = splitRelativePath(rawPath)
            if (isSupportedImageFilename("$dirPrefix$baseName")) {
                SourceEntry(item, dirPrefix, baseName, "$dirPrefix$baseName")
            } else {
                null
            }
        }

        if (sequentialRename) {
            val planned = mutableListOf<PlannedImageEntry<T>>()
            val groups = filtered.groupBy { it.dirPrefix.lowercase(Locale.US) }
                .values
                .sortedWith(compareBy(NaturalOrderComparator) { it.first().dirPrefix })

            for (groupItems in groups) {
                val canonicalDirPrefix = groupItems
                    .map { it.dirPrefix }
                    .minWithOrNull(NaturalOrderComparator)
                    .orEmpty()
                val sortedGroup = groupItems.sortedWith(compareBy(NaturalOrderComparator) { it.baseName })
                val padWidth = maxOf(3, (sortedGroup.size - 1).coerceAtLeast(0).toString().length)
                sortedGroup.forEachIndexed { index, entry ->
                    val extWithDot = extractExtWithDot(entry.baseName)
                    val target = "$canonicalDirPrefix${String.format(Locale.US, "%0${padWidth}d%s", index, extWithDot)}"
                    planned += PlannedImageEntry(entry.item, entry.relativePath, target)
                }
            }
            return planned
        }

        val sorted = filtered.sortedWith(
            compareBy<SourceEntry, String>(NaturalOrderComparator) { it.dirPrefix }
                .thenBy(NaturalOrderComparator) { it.baseName },
        )

        val usedLower = mutableSetOf(ComicInfoXml.FILENAME.lowercase(Locale.US))
        val planned = mutableListOf<PlannedImageEntry<T>>()

        fun reserveEntryName(desired: String): String {
            val key = desired.lowercase(Locale.US)
            if (key !in usedLower) {
                usedLower += key
                return desired
            }
            val slashIdx = desired.lastIndexOf('/')
            val dotIdx = desired.lastIndexOf('.')
            val hasExt = dotIdx > slashIdx + 1
            val stem = if (hasExt) desired.substring(0, dotIdx) else desired
            val ext = if (hasExt) desired.substring(dotIdx) else ""
            var counter = 1
            while (true) {
                val candidate = "${stem}_${counter}$ext"
                val candKey = candidate.lowercase(Locale.US)
                if (candKey !in usedLower) {
                    usedLower += candKey
                    return candidate
                }
                counter++
            }
        }

        for (entry in sorted) {
            val target = reserveEntryName(entry.relativePath)
            planned += PlannedImageEntry(entry.item, entry.relativePath, target)
        }

        planned.sortWith(compareBy(NaturalOrderComparator) { it.targetEntryName })
        return planned
    }

    private fun splitRelativePath(rawPath: String): Pair<String, String> {
        val normalized = rawPath.replace('\\', '/').trim('/')
        val slashIdx = normalized.lastIndexOf('/')
        return if (slashIdx < 0) {
            "" to normalized
        } else {
            normalized.substring(0, slashIdx + 1) to normalized.substring(slashIdx + 1)
        }
    }

    /**
     * Selects the active `ComicInfo.xml` among all discovered `ComicInfo.xml` files in a comic folder
     * (including nested chapter subfolders):
     * - Promotes the one with the latest [lastModifiedSelector] timestamp to CBZ root (`ComicInfo.xml`).
     *   Ties prefer an already root-level `ComicInfo.xml`, then natural path order.
     * - Preserves all remaining `ComicInfo.xml` files in their original subfolders renamed with `.bak`
     *   (e.g. `1장/ComicInfo.xml.bak`) so no metadata is lost while preventing parsers from loading them.
     */
    fun <T> planComicInfoEntries(
        items: List<T>,
        pathSelector: (T) -> String,
        lastModifiedSelector: (T) -> Long,
    ): PlannedComicInfoSelection<T> {
        data class XmlCandidate(
            val item: T,
            val dirPrefix: String,
            val baseName: String,
            val relativePath: String,
            val lastModified: Long,
        )

        val xmlCandidates = items.mapNotNull { item ->
            val (dirPrefix, baseName) = splitRelativePath(pathSelector(item))
            if (isComicInfoFilename(baseName)) {
                XmlCandidate(item, dirPrefix, baseName, "$dirPrefix$baseName", lastModifiedSelector(item))
            } else {
                null
            }
        }
        if (xmlCandidates.isEmpty()) {
            return PlannedComicInfoSelection(null, emptyList())
        }

        val sorted = xmlCandidates.sortedWith(
            compareByDescending<XmlCandidate> { it.lastModified }
                .thenBy { if (it.dirPrefix.isEmpty()) 0 else 1 }
                .thenBy(NaturalOrderComparator) { it.relativePath },
        )
        val primary = sorted.first()
        val others = sorted.drop(1).sortedWith(compareBy(NaturalOrderComparator) { it.relativePath })

        val usedLower = mutableSetOf(ComicInfoXml.FILENAME.lowercase(Locale.US))
        val backups = others.map { candidate ->
            val baseTarget = "${candidate.dirPrefix}${ComicInfoXml.FILENAME}.bak"
            var target = baseTarget
            var counter = 1
            while (target.lowercase(Locale.US) in usedLower) {
                target = "${candidate.dirPrefix}ComicInfo_${counter}.xml.bak"
                counter++
            }
            usedLower += target.lowercase(Locale.US)
            PlannedImageEntry(candidate.item, candidate.relativePath, target)
        }

        return PlannedComicInfoSelection(primary.item, backups)
    }

    private fun extractExtWithDot(filename: String): String {
        val dotIdx = filename.lastIndexOf('.')
        return if (dotIdx >= 0) filename.substring(dotIdx) else ""
    }

    /**
     * Packs all planned image entries (and an optional existing `ComicInfo.xml`) into `outputFile`
     * at archive root using `ZipEntry.STORED` (uncompressed / 보관).
     * Uses a single scratch file so memory usage stays constant regardless of image sizes.
     */
    fun <T> packEntriesToStoredCbz(
        entries: List<PlannedImageEntry<T>>,
        comicInfoXmlBytes: ByteArray?,
        outputFile: File,
        scratchDir: File,
        openStream: (T) -> InputStream,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
        extraEntries: List<PlannedImageEntry<T>> = emptyList(),
    ): Long {
        val scratchFile = File.createTempFile("import_entry_", ".tmp", scratchDir)
        val hasXml = comicInfoXmlBytes != null && comicInfoXmlBytes.isNotEmpty()
        val allFileEntries = if (extraEntries.isEmpty()) entries else entries + extraEntries
        val totalSteps = allFileEntries.size + if (hasXml) 1 else 0
        var processed = 0
        val buffer = ByteArray(64 * 1024)

        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile), 64 * 1024)).use { zout ->
                zout.setLevel(Deflater.BEST_COMPRESSION)
                for (planned in allFileEntries) {
                    processed++
                    onProgress(processed, totalSteps)

                    if (CbzArchive.isComicInfoOrBackupEntry(planned.targetEntryName)) {
                        val zipEntry = ZipEntry(planned.targetEntryName).apply {
                            time = System.currentTimeMillis()
                            method = ZipEntry.DEFLATED
                        }
                        zout.putNextEntry(zipEntry)
                        openStream(planned.source).use { input ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                zout.write(buffer, 0, read)
                            }
                        }
                        zout.closeEntry()
                        continue
                    }

                    val crc = CRC32()
                    var entrySize = 0L
                    openStream(planned.source).use { input ->
                        FileOutputStream(scratchFile).use { scratchOut ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                crc.update(buffer, 0, read)
                                scratchOut.write(buffer, 0, read)
                                entrySize += read
                            }
                        }
                    }

                    val zipEntry = ZipEntry(planned.targetEntryName).apply {
                        time = System.currentTimeMillis()
                        method = ZipEntry.STORED
                        size = entrySize
                        compressedSize = entrySize
                        this.crc = crc.value
                    }
                    zout.putNextEntry(zipEntry)
                    FileInputStream(scratchFile).use { scratchIn ->
                        while (true) {
                            val read = scratchIn.read(buffer)
                            if (read <= 0) break
                            zout.write(buffer, 0, read)
                        }
                    }
                    zout.closeEntry()
                }

                if (hasXml) {
                    processed++
                    onProgress(processed, totalSteps)
                    val xmlEntry = ZipEntry(ComicInfoXml.FILENAME).apply {
                        time = System.currentTimeMillis()
                        method = ZipEntry.DEFLATED
                    }
                    zout.putNextEntry(xmlEntry)
                    zout.write(comicInfoXmlBytes)
                    zout.closeEntry()
                }
            }
            return outputFile.length()
        } finally {
            scratchFile.delete()
        }
    }
}
