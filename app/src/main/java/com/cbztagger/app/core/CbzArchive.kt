package com.cbztagger.app.core

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ChapterPageRange(
    val chapterNumber: Int,
    val startPage: Int,
    val endPage: Int,
)

data class CbzSummary(
    val pageNames: List<String>,
    val hasComicInfo: Boolean,
    val comicInfo: ComicInfo,
    val compressionSummary: String,
    val totalCompressedBytes: Long,
    val totalUncompressedBytes: Long,
)

data class CbzWriteResult(
    val beforeBytes: Long,
    val afterBytes: Long,
    val pageCount: Int,
    val summary: CbzSummary? = null,
)

/**
 * Pure JVM/Android CBZ (ZIP) reader & writer with configurable ZIP compression levels:
 * -1: keep original entry compression method (STORED stays STORED, DEFLATED stays DEFLATED)
 *  0: ZIP_STORED (no compression, stores all entries uncompressed)
 * 1-9: ZIP_DEFLATED with Deflater level 1..9 for compressible entries (e.g. jpg, jpeg, png, bmp, ComicInfo.xml),
 *      while automatically storing Deflate-inefficient image formats (webp, gif, avif, heic, heif, jxl, jp2, j2k) as ZIP_STORED.
 */
object CbzArchive {
    const val COMPRESSION_STORE = "STORE"
    const val COMPRESSION_DEFLATE = "DEFLATE"
    const val COMPRESSION_MIXED = "MIXED"
    const val COMPRESSION_NONE = "NONE"

    private val IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "bmp",
        "avif", "heic", "heif", "jxl", "jp2", "j2k",
    )

    private val ZIP_FALLBACK_CHARSETS: List<Charset> by lazy {
        listOf("UTF-8", "MS949", "EUC-KR", "Shift_JIS", "ISO-8859-1")
            .mapNotNull { name -> runCatching { Charset.forName(name) }.getOrNull() }
            .distinct()
    }

    /**
     * Opens a [ZipFile] trying UTF-8 first, then falling back to legacy encodings
     * (MS949/EUC-KR, Shift_JIS, ISO-8859-1) when entry names trigger MALFORMED errors.
     */
    internal fun openZipFile(file: File): ZipFile {
        var lastError: Throwable? = null
        for (charset in ZIP_FALLBACK_CHARSETS) {
            var zf: ZipFile? = null
            try {
                zf = ZipFile(file, charset)
                val entries = zf.entries()
                while (entries.hasMoreElements()) {
                    entries.nextElement()
                }
                return zf
            } catch (e: IllegalArgumentException) {
                runCatching { zf?.close() }
                lastError = e
            } catch (e: java.util.zip.ZipException) {
                runCatching { zf?.close() }
                lastError = e
            } catch (e: Throwable) {
                runCatching { zf?.close() }
                throw e
            }
        }
        throw (lastError ?: IllegalArgumentException("Failed to open ZIP file: ${file.name}"))
    }

    /**
     * CBZ image formats where ZIP Deflate compression is inefficient.
     * Note: jpg/jpeg/png and ComicInfo.xml are intentionally compressed when compressionLevel is 1..9.
     */
    private val INCOMPRESSIBLE_EXTENSIONS = setOf(
        "webp", "gif", "avif", "heic", "heif", "jxl", "jp2", "j2k",
    )

    fun isImageEntry(name: String): Boolean {
        val fileName = name.substringAfterLast('/')
        if (fileName.isEmpty() || fileName.startsWith(".") || name.contains("__MACOSX/")) return false
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in IMAGE_EXTENSIONS
    }

    /**
     * Returns true when [entryName] should be stored uncompressed (`ZipEntry.STORED`)
     * even if ZIP compression (level 1..9) is requested.
     */
    fun shouldStoreUncompressed(entryName: String): Boolean {
        if (isComicInfoOrBackupEntry(entryName)) return false
        val fileName = entryName.substringAfterLast('/')
        val dotIdx = fileName.lastIndexOf('.')
        if (dotIdx <= 0 || dotIdx == fileName.lastIndex) return false
        val ext = fileName.substring(dotIdx + 1).lowercase(Locale.US)
        return ext in INCOMPRESSIBLE_EXTENSIONS
    }

    private fun isRootComicInfo(entryName: String): Boolean =
        entryName.equals(ComicInfoXml.FILENAME, ignoreCase = true)

    internal fun isAnyComicInfo(entryName: String): Boolean =
        entryName.substringAfterLast('/').equals(ComicInfoXml.FILENAME, ignoreCase = true)

    internal fun isComicInfoOrBackupEntry(entryName: String): Boolean {
        val fileName = entryName.substringAfterLast('/')
        return fileName.equals(ComicInfoXml.FILENAME, ignoreCase = true) ||
            fileName.equals("${ComicInfoXml.FILENAME}.bak", ignoreCase = true) ||
            fileName.equals("ComicInfo.bak", ignoreCase = true) ||
            (fileName.startsWith("comicinfo_", ignoreCase = true) &&
                fileName.endsWith(".xml.bak", ignoreCase = true))
    }

    internal fun resolveTargetMethod(
        entryName: String,
        compressionLevel: Int,
        originalMethod: Int,
        skipInefficientCompression: Boolean = false,
    ): Int = when {
        // ComicInfo.xml and its .bak backups are always stored with Deflate level 9
        isComicInfoOrBackupEntry(entryName) -> ZipEntry.DEFLATED
        compressionLevel == 0 -> ZipEntry.STORED
        compressionLevel in 1..9 -> {
            if (skipInefficientCompression && shouldStoreUncompressed(entryName)) {
                ZipEntry.STORED
            } else {
                ZipEntry.DEFLATED
            }
        }
        else -> originalMethod // -1: keep original method per entry
    }

    fun inspect(file: File): CbzSummary {
        openZipFile(file).use { zf ->
            val pages = mutableListOf<String>()
            var rootXmlEntry: ZipEntry? = null
            val nestedXmlEntries = mutableListOf<ZipEntry>()
            var storedCount = 0
            var deflatedCount = 0
            var totalCompressed = 0L
            var totalUncompressed = 0L

            val entries = zf.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue

                if (entry.compressedSize >= 0) totalCompressed += entry.compressedSize
                if (entry.size >= 0) totalUncompressed += entry.size

                if (isRootComicInfo(entry.name)) {
                    rootXmlEntry = entry
                } else if (isAnyComicInfo(entry.name)) {
                    nestedXmlEntries += entry
                } else if (isImageEntry(entry.name)) {
                    pages += entry.name
                    when (entry.method) {
                        ZipEntry.STORED -> storedCount++
                        ZipEntry.DEFLATED -> deflatedCount++
                    }
                }
            }

            var hasXml = false
            var comicInfo = ComicInfo()
            val selectedXmlEntry = rootXmlEntry ?: nestedXmlEntries.maxWithOrNull(
                compareBy<ZipEntry> { it.time }.thenComparator { a, b -> NaturalOrderComparator.compare(b.name, a.name) },
            )
            if (selectedXmlEntry != null) {
                val xmlBytes = zf.getInputStream(selectedXmlEntry).use { it.readBytes() }
                val parsed = ComicInfoXml.parse(xmlBytes)
                if (parsed != null) {
                    hasXml = true
                    comicInfo = parsed
                }
            }

            pages.sortWith(NaturalOrderComparator)
            val compressionSummary = when {
                storedCount > 0 && deflatedCount == 0 -> COMPRESSION_STORE
                deflatedCount > 0 && storedCount == 0 -> COMPRESSION_DEFLATE
                storedCount > 0 && deflatedCount > 0 -> COMPRESSION_MIXED
                else -> COMPRESSION_NONE
            }

            val mergedPages = mergeDefaultPages(comicInfo.pages, pages.size)
            val enriched = comicInfo.copy(
                pageCount = comicInfo.pageCount ?: pages.size,
                pages = mergedPages,
            )

            return CbzSummary(
                pageNames = pages,
                hasComicInfo = hasXml,
                comicInfo = enriched,
                compressionSummary = compressionSummary,
                totalCompressedBytes = totalCompressed,
                totalUncompressedBytes = totalUncompressed,
            )
        }
    }

    fun readEntryBytes(file: File, entryName: String): ByteArray? {
        openZipFile(file).use { zf ->
            val entry = zf.getEntry(entryName) ?: return null
            return zf.getInputStream(entry).use { it.readBytes() }
        }
    }

    /**
     * Streams a ZIP input until [entryName] is found and stops immediately without reading the
     * remainder of the archive. Ideal for cover thumbnails (usually the first entry) over SAF.
     */
    fun readEntryBytes(input: InputStream, entryName: String): ByteArray? {
        ZipInputStream(BufferedInputStream(input, 64 * 1024)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (!entry.isDirectory && entry.name == entryName) {
                    return zis.readBytes()
                }
                zis.closeEntry()
            }
        }
        return null
    }

    private val CHAPTER_PREFIX_REGEX = Regex("""^(\d+)_""")

    fun planSequentialPageRenames(
        pageNames: List<String>,
        chapterRanges: List<ChapterPageRange> = emptyList(),
    ): List<Pair<String, String>> {
        if (pageNames.isEmpty()) return emptyList()
        val padWidth = maxOf(3, (pageNames.size - 1).coerceAtLeast(0).toString().length)
        val validRanges = chapterRanges.filter { it.chapterNumber > 0 && it.endPage > it.startPage }
        val chapterPadWidth = if (validRanges.isEmpty()) {
            0
        } else {
            maxOf(2, validRanges.maxOf { it.chapterNumber }.toString().length)
        }
        val chapterByZeroIndex = HashMap<Int, Int>()
        for (range in validRanges) {
            val startIdx = (range.startPage - 1).coerceIn(0, pageNames.lastIndex)
            val endIdx = (range.endPage - 1).coerceIn(0, pageNames.lastIndex)
            for (idx in startIdx..endIdx) {
                chapterByZeroIndex[idx] = range.chapterNumber
            }
        }
        var lastSeenChapter: Int? = null
        return pageNames.mapIndexed { index, oldName ->
            val base = oldName.substringAfterLast('/')
            val dotIdx = base.lastIndexOf('.')
            val extWithDot = if (dotIdx >= 0) base.substring(dotIdx) else ""
            val seqName = String.format(Locale.US, "%0${padWidth}d%s", index, extWithDot)
            val newName = if (validRanges.isEmpty()) {
                seqName
            } else {
                val chapterNum = chapterByZeroIndex[index]
                if (chapterNum != null) {
                    lastSeenChapter = chapterNum
                    String.format(Locale.US, "%0${chapterPadWidth}d_%s", chapterNum, seqName)
                } else if (lastSeenChapter == null) {
                    String.format(Locale.US, "%0${chapterPadWidth}d_%s", 0, seqName)
                } else {
                    String.format(Locale.US, "%0${chapterPadWidth}da_%s", lastSeenChapter, seqName)
                }
            }
            oldName to newName
        }
    }

    fun parseExistingChapterRanges(pageNames: List<String>): List<ChapterPageRange> {
        if (pageNames.isEmpty()) return emptyList()
        val ranges = mutableListOf<ChapterPageRange>()
        var currentChapter: Int? = null
        var runStart1Based = 0
        pageNames.forEachIndexed { idx, name ->
            val base = name.substringAfterLast('/')
            val rawCh = CHAPTER_PREFIX_REGEX.find(base)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val ch = rawCh?.takeIf { it > 0 }
            if (ch != currentChapter) {
                val prevCh = currentChapter
                if (prevCh != null && idx > runStart1Based) {
                    ranges += ChapterPageRange(prevCh, runStart1Based, idx)
                }
                currentChapter = ch
                runStart1Based = idx + 1
            }
        }
        val lastCh = currentChapter
        if (lastCh != null && pageNames.size > runStart1Based) {
            ranges += ChapterPageRange(lastCh, runStart1Based, pageNames.size)
        }
        return ranges
    }

    fun needsSequentialPageRename(pageNames: List<String>): Boolean {
        val existingChapters = parseExistingChapterRanges(pageNames)
        return planSequentialPageRenames(pageNames, existingChapters).any { (old, new) -> old != new }
    }

    fun writeComicInfo(
        file: File,
        comicInfo: ComicInfo,
        compressionLevel: Int = -1,
        entryRenames: Map<String, String> = emptyMap(),
        removeEntryNames: Set<String> = emptySet(),
        addEntries: Map<String, ByteArray> = emptyMap(),
        addEntryFiles: Map<String, File> = emptyMap(),
        addEntriesCompressionLevel: Int = 0,
        skipInefficientCompression: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
    ): CbzWriteResult {
        val level = compressionLevel.coerceIn(-1, 9)
        val beforeBytes = file.length()
        val removeLower = removeEntryNames.map { it.lowercase(Locale.US) }.toSet()

        var existingXml: ByteArray? = null
        var pageCount = 0
        openZipFile(file).use { zf ->
            var rootXmlEntry: ZipEntry? = null
            val nestedXmlEntries = mutableListOf<ZipEntry>()
            val entries = zf.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                if (isRootComicInfo(entry.name)) {
                    rootXmlEntry = entry
                } else if (isAnyComicInfo(entry.name)) {
                    nestedXmlEntries += entry
                } else if (isImageEntry(entry.name) && entry.name.lowercase(Locale.US) !in removeLower) {
                    pageCount++
                }
            }
            val selectedXmlEntry = rootXmlEntry ?: nestedXmlEntries.maxWithOrNull(
                compareBy<ZipEntry> { it.time }.thenComparator { a, b -> NaturalOrderComparator.compare(b.name, a.name) },
            )
            if (selectedXmlEntry != null) {
                existingXml = zf.getInputStream(selectedXmlEntry).use { it.readBytes() }
            }
        }
        val addedKeys = (addEntries.keys + addEntryFiles.keys).distinctBy { it.lowercase(Locale.US) }
        pageCount += addedKeys.count { isImageEntry(it) }

        val finalInfo = comicInfo.copy(
            pageCount = pageCount,
            pages = mergeDefaultPages(comicInfo.pages, pageCount),
        )
        val xmlBytes = ComicInfoXml.serialize(finalInfo, existingXml)

        rebuildZip(
            sourceFile = file,
            compressionLevel = level,
            replaceEntries = addEntries + (ComicInfoXml.FILENAME to xmlBytes),
            replaceEntryFiles = addEntryFiles,
            removeEntryNames = removeEntryNames,
            skipPredicate = ::isAnyComicInfo,
            entryRenames = entryRenames,
            addEntriesCompressionLevel = addEntriesCompressionLevel.coerceIn(0, 9),
            skipInefficientCompression = skipInefficientCompression,
            onProgress = onProgress,
        )

        return CbzWriteResult(
            beforeBytes = beforeBytes,
            afterBytes = file.length(),
            pageCount = pageCount,
        )
    }

    fun removeComicInfo(
        file: File,
        compressionLevel: Int = -1,
        skipInefficientCompression: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
    ): CbzWriteResult {
        val level = compressionLevel.coerceIn(-1, 9)
        val beforeBytes = file.length()
        val summary = inspect(file)

        rebuildZip(
            sourceFile = file,
            compressionLevel = level,
            replaceEntries = emptyMap(),
            removeEntryNames = setOf(ComicInfoXml.FILENAME),
            skipPredicate = ::isAnyComicInfo,
            skipInefficientCompression = skipInefficientCompression,
            onProgress = onProgress,
        )

        return CbzWriteResult(
            beforeBytes = beforeBytes,
            afterBytes = file.length(),
            pageCount = summary.pageNames.size,
        )
    }

    fun recompressOnly(
        file: File,
        compressionLevel: Int,
        skipInefficientCompression: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
    ): CbzWriteResult {
        val level = compressionLevel.coerceIn(0, 9)
        val beforeBytes = file.length()
        val summary = inspect(file)

        rebuildZip(
            sourceFile = file,
            compressionLevel = level,
            replaceEntries = emptyMap(),
            removeEntryNames = emptySet(),
            skipInefficientCompression = skipInefficientCompression,
            onProgress = onProgress,
        )

        return CbzWriteResult(
            beforeBytes = beforeBytes,
            afterBytes = file.length(),
            pageCount = summary.pageNames.size,
        )
    }

    private fun rebuildZip(
        sourceFile: File,
        compressionLevel: Int,
        replaceEntries: Map<String, ByteArray>,
        replaceEntryFiles: Map<String, File> = emptyMap(),
        removeEntryNames: Set<String>,
        skipPredicate: (String) -> Boolean = { false },
        entryRenames: Map<String, String> = emptyMap(),
        addEntriesCompressionLevel: Int = 0,
        skipInefficientCompression: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit,
    ) {
        val parentDir = sourceFile.parentFile ?: File(".")
        val tempFile = File.createTempFile("comictag_", ".cbz.tmp", parentDir)
        val removeLower = removeEntryNames.map { it.lowercase(Locale.US) }.toSet()
        val replaceLower = (replaceEntries.keys + replaceEntryFiles.keys)
            .map { it.lowercase(Locale.US) }
            .toSet()
        fun shouldSkipOriginal(entryName: String): Boolean {
            if (entryName.lowercase(Locale.US) in removeLower || skipPredicate(entryName)) return true
            val targetName = entryRenames[entryName] ?: entryName
            return targetName.lowercase(Locale.US) in replaceLower
        }

        try {
            // Fast raw-copy path for "Keep Original" (-1): copies existing image payloads verbatim
            // without decompressing/recompressing (even when renaming/reordering entries),
            // while compressing replacement ComicInfo.xml at level 9.
            if (compressionLevel < 0) {
                val rawOk = RawZipRewriter.rewriteKeepOriginal(
                    sourceFile = sourceFile,
                    targetTempFile = tempFile,
                    skipNames = removeEntryNames,
                    replaceEntries = replaceEntries,
                    entryRenames = entryRenames,
                    skipPredicate = skipPredicate,
                    forceBestCompression = ::isComicInfoOrBackupEntry,
                    addedEntryCompressionLevel = addEntriesCompressionLevel.coerceIn(0, 9),
                    skipInefficientCompression = skipInefficientCompression,
                    shouldStoreUncompressed = ::shouldStoreUncompressed,
                    replaceEntryFiles = replaceEntryFiles,
                    onProgress = onProgress,
                )
                if (rawOk) {
                    replaceAtomically(tempFile, sourceFile)
                    return
                }
                tempFile.delete()
            }

            openZipFile(sourceFile).use { zin ->
                val rawEntries = zin.entries().toList()
                val orderedEntries = if (entryRenames.isEmpty()) {
                    rawEntries
                } else {
                    val renamedFiles = mutableListOf<Pair<ZipEntry, String>>()
                    val otherFiles = mutableListOf<ZipEntry>()
                    val dirEntries = mutableListOf<ZipEntry>()
                    for (entry in rawEntries) {
                        if (!entry.isDirectory && shouldSkipOriginal(entry.name)) continue
                        when {
                            entry.isDirectory -> dirEntries += entry
                            entry.name in entryRenames -> renamedFiles += entry to entryRenames.getValue(entry.name)
                            else -> otherFiles += entry
                        }
                    }
                    renamedFiles.sortWith(compareBy(NaturalOrderComparator) { it.second })
                    val keptOtherNames = otherFiles.map { it.name }
                    val keptDirs = dirEntries.filter { dir ->
                        keptOtherNames.any { it.startsWith(dir.name) }
                    }
                    renamedFiles.map { it.first } + keptDirs + otherFiles
                }

                val totalSteps = orderedEntries.size + replaceEntries.size + replaceEntryFiles.size
                var processed = 0

                ZipOutputStream(BufferedOutputStream(FileOutputStream(tempFile), 64 * 1024)).use { zout ->
                    val baseDeflateLevel = if (compressionLevel in 1..9) {
                        compressionLevel
                    } else {
                        Deflater.DEFAULT_COMPRESSION
                    }
                    zout.setLevel(baseDeflateLevel)

                    val buffer = ByteArray(64 * 1024)
                    for (entry in orderedEntries) {
                        processed++
                        onProgress(processed, totalSteps)

                        if (!entry.isDirectory && shouldSkipOriginal(entry.name)) {
                            continue
                        }

                        if (entry.isDirectory) {
                            val dirEntry = ZipEntry(entry.name).apply {
                                time = entry.time
                                method = ZipEntry.STORED
                                size = 0L
                                compressedSize = 0L
                                crc = 0L
                            }
                            zout.putNextEntry(dirEntry)
                            zout.closeEntry()
                            continue
                        }

                        val targetEntryName = entryRenames[entry.name] ?: entry.name
                        val isSmartCompareCandidate = compressionLevel in 1..9 &&
                            !skipInefficientCompression &&
                            shouldStoreUncompressed(targetEntryName)

                        if (isSmartCompareCandidate) {
                            // Compare compressed vs uncompressed size and pick whichever is smaller
                            val data = readStreamBytes(zin.getInputStream(entry), buffer)
                            val trialSmaller = data.isNotEmpty() &&
                                data.size <= 32 * 1024 * 1024 &&
                                RawZipRewriter.deflateRaw(data, baseDeflateLevel).size < data.size
                            if (trialSmaller) {
                                val outEntry = ZipEntry(targetEntryName).apply {
                                    time = entry.time
                                    comment = entry.comment
                                    method = ZipEntry.DEFLATED
                                }
                                zout.putNextEntry(outEntry)
                                zout.write(data)
                                zout.closeEntry()
                            } else {
                                val crc32 = CRC32().apply { update(data) }.value
                                val outEntry = ZipEntry(targetEntryName).apply {
                                    time = entry.time
                                    comment = entry.comment
                                    method = ZipEntry.STORED
                                    size = data.size.toLong()
                                    compressedSize = data.size.toLong()
                                    crc = crc32
                                }
                                zout.putNextEntry(outEntry)
                                zout.write(data)
                                zout.closeEntry()
                            }
                            continue
                        }

                        val targetMethod = resolveTargetMethod(
                            entryName = targetEntryName,
                            compressionLevel = compressionLevel,
                            originalMethod = entry.method,
                            skipInefficientCompression = skipInefficientCompression,
                        )

                        if (targetMethod == ZipEntry.STORED) {
                            // Need exact uncompressed size and CRC32 for STORED entries
                            val data = readStreamBytes(zin.getInputStream(entry), buffer)
                            val crc32 = CRC32().apply { update(data) }.value
                            val outEntry = ZipEntry(targetEntryName).apply {
                                time = entry.time
                                comment = entry.comment
                                method = ZipEntry.STORED
                                size = data.size.toLong()
                                compressedSize = data.size.toLong()
                                crc = crc32
                            }
                            zout.putNextEntry(outEntry)
                            zout.write(data)
                            zout.closeEntry()
                        } else {
                            val isXml = isComicInfoOrBackupEntry(targetEntryName)
                            if (isXml) zout.setLevel(Deflater.BEST_COMPRESSION)
                            val outEntry = ZipEntry(targetEntryName).apply {
                                time = entry.time
                                comment = entry.comment
                                method = ZipEntry.DEFLATED
                            }
                            zout.putNextEntry(outEntry)
                            zin.getInputStream(entry).use { input ->
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    zout.write(buffer, 0, read)
                                }
                            }
                            zout.closeEntry()
                            if (isXml) zout.setLevel(baseDeflateLevel)
                        }
                    }

                    // Write replacement/new entries (e.g. ComicInfo.xml is always Deflate level 9)
                    for ((name, bytes) in replaceEntries) {
                        processed++
                        onProgress(processed, totalSteps)
                        val isXml = isComicInfoOrBackupEntry(name)
                        val effectiveLevel = if (compressionLevel >= 0) {
                            compressionLevel
                        } else {
                            addEntriesCompressionLevel.coerceIn(0, 9)
                        }
                        val entryMethod = if (!isXml && effectiveLevel in 1..9 && !skipInefficientCompression && shouldStoreUncompressed(name)) {
                            val trialSmaller = bytes.isNotEmpty() &&
                                bytes.size <= 32 * 1024 * 1024 &&
                                RawZipRewriter.deflateRaw(bytes, effectiveLevel).size < bytes.size
                            if (trialSmaller) ZipEntry.DEFLATED else ZipEntry.STORED
                        } else {
                            resolveTargetMethod(
                                entryName = name,
                                compressionLevel = effectiveLevel,
                                originalMethod = if (isXml) ZipEntry.DEFLATED else ZipEntry.STORED,
                                skipInefficientCompression = skipInefficientCompression,
                            )
                        }
                        val customLevel = when {
                            isXml -> Deflater.BEST_COMPRESSION
                            entryMethod == ZipEntry.DEFLATED && effectiveLevel in 1..9 -> effectiveLevel
                            else -> null
                        }
                        if (customLevel != null) zout.setLevel(customLevel)
                        val outEntry = ZipEntry(name).apply {
                            time = System.currentTimeMillis()
                            method = entryMethod
                            if (entryMethod == ZipEntry.STORED) {
                                size = bytes.size.toLong()
                                compressedSize = bytes.size.toLong()
                                crc = CRC32().apply { update(bytes) }.value
                            }
                        }
                        zout.putNextEntry(outEntry)
                        zout.write(bytes)
                        zout.closeEntry()
                        if (customLevel != null) zout.setLevel(baseDeflateLevel)
                    }
                    // Write file-backed new entries via streaming (avoids loading all added images into RAM)
                    for ((name, addFile) in replaceEntryFiles) {
                        processed++
                        onProgress(processed, totalSteps)
                        val isXml = isComicInfoOrBackupEntry(name)
                        val effectiveLevel = if (compressionLevel >= 0) {
                            compressionLevel
                        } else {
                            addEntriesCompressionLevel.coerceIn(0, 9)
                        }
                        val entryMethod = resolveTargetMethod(
                            entryName = name,
                            compressionLevel = effectiveLevel,
                            originalMethod = if (isXml) ZipEntry.DEFLATED else ZipEntry.STORED,
                            skipInefficientCompression = skipInefficientCompression,
                        )
                        val customLevel = when {
                            isXml -> Deflater.BEST_COMPRESSION
                            entryMethod == ZipEntry.DEFLATED && effectiveLevel in 1..9 -> effectiveLevel
                            else -> null
                        }
                        if (customLevel != null) zout.setLevel(customLevel)
                        val outEntry = ZipEntry(name).apply {
                            time = System.currentTimeMillis()
                            method = entryMethod
                            if (entryMethod == ZipEntry.STORED) {
                                val crcCalc = CRC32()
                                var totalLen = 0L
                                BufferedInputStream(FileInputStream(addFile), 64 * 1024).use { input ->
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read <= 0) break
                                        crcCalc.update(buffer, 0, read)
                                        totalLen += read
                                    }
                                }
                                size = totalLen
                                compressedSize = totalLen
                                crc = crcCalc.value
                            }
                        }
                        zout.putNextEntry(outEntry)
                        BufferedInputStream(FileInputStream(addFile), 64 * 1024).use { input ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                zout.write(buffer, 0, read)
                            }
                        }
                        zout.closeEntry()
                        if (customLevel != null) zout.setLevel(baseDeflateLevel)
                    }
                }
            }

            replaceAtomically(tempFile, sourceFile)
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    private fun readStreamBytes(input: java.io.InputStream, buffer: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        input.use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    private fun replaceAtomically(tempFile: File, targetFile: File) {
        val srcPath = tempFile.toPath()
        val dstPath = targetFile.toPath()
        val movedAtomically = runCatching {
            Files.move(srcPath, dstPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            true
        }.getOrDefault(false)
        if (movedAtomically) return

        val movedReplacing = runCatching {
            Files.move(srcPath, dstPath, StandardCopyOption.REPLACE_EXISTING)
            true
        }.getOrDefault(false)
        if (movedReplacing) return

        if (tempFile.renameTo(targetFile)) return
        // Fallback for filesystems where rename/move fails if destination exists
        if (targetFile.exists() && !targetFile.delete()) {
            tempFile.inputStream().use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            tempFile.delete()
            return
        }
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
    }

    private fun mergeDefaultPages(existing: List<PageInfo>, pageCount: Int): List<PageInfo> {
        if (pageCount <= 0) return emptyList()
        val byIndex = existing.associateBy { it.image }
        return (0 until pageCount).map { idx ->
            byIndex[idx] ?: PageInfo(
                image = idx,
                type = if (idx == 0) PageType.FRONT_COVER.xmlValue else "",
            )
        }
    }
}

/**
 * Zero-allocation natural order comparator (case-insensitive, compares numeric runs by value).
 */
object NaturalOrderComparator : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var ia = 0
        var ib = 0
        val lenA = a.length
        val lenB = b.length

        while (ia < lenA && ib < lenB) {
            val ca = a[ia]
            val cb = b[ib]
            val digitA = ca in '0'..'9'
            val digitB = cb in '0'..'9'

            if (digitA && digitB) {
                var endA = ia
                while (endA < lenA && a[endA] in '0'..'9') endA++
                var endB = ib
                while (endB < lenB && b[endB] in '0'..'9') endB++

                // Skip leading zeros for numeric value comparison
                var nzA = ia
                while (nzA < endA && a[nzA] == '0') nzA++
                var nzB = ib
                while (nzB < endB && b[nzB] == '0') nzB++

                val sigLenA = endA - nzA
                val sigLenB = endB - nzB
                if (sigLenA != sigLenB) {
                    return sigLenA.compareTo(sigLenB)
                }
                for (k in 0 until sigLenA) {
                    val da = a[nzA + k]
                    val db = b[nzB + k]
                    if (da != db) return da.compareTo(db)
                }
                ia = endA
                ib = endB
            } else if (!digitA && !digitB) {
                val la = ca.lowercaseChar()
                val lb = cb.lowercaseChar()
                if (la != lb) return la.compareTo(lb)
                ia++
                ib++
            } else {
                // Match previous String.compareTo behavior between digit and non-digit tokens
                return ca.lowercaseChar().compareTo(cb.lowercaseChar())
            }
        }
        return (lenA - ia).compareTo(lenB - ib)
    }
}
