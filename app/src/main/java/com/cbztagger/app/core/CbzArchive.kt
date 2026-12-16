package com.cbztagger.app.core

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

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
)

/**
 * Pure JVM/Android CBZ (ZIP) reader & writer with configurable ZIP compression levels:
 * -1: keep original entry compression method (STORED stays STORED, DEFLATED stays DEFLATED)
 *  0: ZIP_STORED (no compression, stores all entries uncompressed)
 * 1-9: ZIP_DEFLATED with Deflater level 1..9 for compressible entries (e.g. jpg, jpeg, png, bmp, ComicInfo.xml),
 *      while automatically storing Deflate-inefficient image formats (webp, gif, avif, heic, heif, jxl, jp2, j2k) as ZIP_STORED.
 */
object CbzArchive {
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")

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
        ZipFile(file).use { zf ->
            val pages = mutableListOf<String>()
            var hasXml = false
            var comicInfo = ComicInfo()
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

                if (entry.name.equals(ComicInfoXml.FILENAME, ignoreCase = true)) {
                    val xmlBytes = zf.getInputStream(entry).use { it.readBytes() }
                    val parsed = ComicInfoXml.parse(xmlBytes)
                    if (parsed != null) {
                        hasXml = true
                        comicInfo = parsed
                    }
                } else if (isImageEntry(entry.name)) {
                    pages += entry.name
                    when (entry.method) {
                        ZipEntry.STORED -> storedCount++
                        ZipEntry.DEFLATED -> deflatedCount++
                    }
                }
            }

            pages.sortWith(NaturalOrderComparator)
            val compressionSummary = when {
                storedCount > 0 && deflatedCount == 0 -> "Store (무압축)"
                deflatedCount > 0 && storedCount == 0 -> "Deflate"
                storedCount > 0 && deflatedCount > 0 -> "혼합 (Store/Deflate)"
                else -> "없음"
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
        ZipFile(file).use { zf ->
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

    fun planSequentialPageRenames(pageNames: List<String>): List<Pair<String, String>> {
        if (pageNames.isEmpty()) return emptyList()
        val padWidth = maxOf(3, (pageNames.size - 1).coerceAtLeast(0).toString().length)
        return pageNames.mapIndexed { index, oldName ->
            val base = oldName.substringAfterLast('/')
            val dotIdx = base.lastIndexOf('.')
            val extWithDot = if (dotIdx >= 0) base.substring(dotIdx) else ""
            val newName = String.format(Locale.US, "%0${padWidth}d%s", index, extWithDot)
            oldName to newName
        }
    }

    fun needsSequentialPageRename(pageNames: List<String>): Boolean =
        planSequentialPageRenames(pageNames).any { (old, new) -> old != new }

    fun writeComicInfo(
        file: File,
        comicInfo: ComicInfo,
        compressionLevel: Int = -1,
        entryRenames: Map<String, String> = emptyMap(),
        skipInefficientCompression: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
    ): CbzWriteResult {
        val level = compressionLevel.coerceIn(-1, 9)
        val beforeBytes = file.length()

        var existingXml: ByteArray? = null
        var pageCount = 0
        ZipFile(file).use { zf ->
            val entries = zf.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                if (entry.name.equals(ComicInfoXml.FILENAME, ignoreCase = true)) {
                    existingXml = zf.getInputStream(entry).use { it.readBytes() }
                } else if (isImageEntry(entry.name)) {
                    pageCount++
                }
            }
        }

        val finalInfo = comicInfo.copy(
            pageCount = pageCount,
            pages = mergeDefaultPages(comicInfo.pages, pageCount),
        )
        val xmlBytes = ComicInfoXml.serialize(finalInfo, existingXml)

        rebuildZip(
            sourceFile = file,
            compressionLevel = level,
            replaceEntries = mapOf(ComicInfoXml.FILENAME to xmlBytes),
            removeEntryNames = emptySet(),
            entryRenames = entryRenames,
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
        removeEntryNames: Set<String>,
        entryRenames: Map<String, String> = emptyMap(),
        skipInefficientCompression: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit,
    ) {
        val parentDir = sourceFile.parentFile ?: File(".")
        val tempFile = File.createTempFile("comictag_", ".cbz.tmp", parentDir)
        val skipLower = (replaceEntries.keys + removeEntryNames).map { it.lowercase() }.toSet()

        try {
            // Fast raw-copy path for "Keep Original" (-1): copies existing image payloads verbatim
            // without decompressing/recompressing, while compressing replacement ComicInfo.xml at level 9.
            if (compressionLevel < 0 && entryRenames.isEmpty()) {
                val rawOk = RawZipRewriter.rewriteKeepOriginal(
                    sourceFile = sourceFile,
                    targetTempFile = tempFile,
                    skipNames = skipLower,
                    replaceEntries = replaceEntries,
                    entryRenames = entryRenames,
                    forceBestCompression = ::isComicInfoOrBackupEntry,
                    onProgress = onProgress,
                )
                if (rawOk) {
                    replaceAtomically(tempFile, sourceFile)
                    return
                }
                tempFile.delete()
            }

            ZipFile(sourceFile).use { zin ->
                val rawEntries = zin.entries().toList()
                val orderedEntries = if (entryRenames.isEmpty()) {
                    rawEntries
                } else {
                    val renamedFiles = mutableListOf<Pair<ZipEntry, String>>()
                    val otherFiles = mutableListOf<ZipEntry>()
                    val dirEntries = mutableListOf<ZipEntry>()
                    for (entry in rawEntries) {
                        if (!entry.isDirectory && entry.name.lowercase() in skipLower) continue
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

                val totalSteps = orderedEntries.size + replaceEntries.size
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

                        if (!entry.isDirectory && entry.name.lowercase() in skipLower) {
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
                        val entryMethod = resolveTargetMethod(
                            entryName = name,
                            compressionLevel = compressionLevel,
                            originalMethod = ZipEntry.DEFLATED,
                            skipInefficientCompression = skipInefficientCompression,
                        )
                        if (isXml) zout.setLevel(Deflater.BEST_COMPRESSION)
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
                        if (isXml) zout.setLevel(baseDeflateLevel)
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
        if (tempFile.renameTo(targetFile)) return
        // Fallback for Windows / filesystems where renameTo fails if destination exists
        if (targetFile.exists() && !targetFile.delete()) {
            // Stream overwrite as last resort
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

object NaturalOrderComparator : Comparator<String> {
    private val TOKEN_REGEX = Regex("\\d+|\\D+")

    override fun compare(a: String, b: String): Int {
        val tokensA = TOKEN_REGEX.findAll(a.lowercase()).map { it.value }.toList()
        val tokensB = TOKEN_REGEX.findAll(b.lowercase()).map { it.value }.toList()
        val limit = minOf(tokensA.size, tokensB.size)

        for (i in 0 until limit) {
            val ta = tokensA[i]
            val tb = tokensB[i]
            if (ta == tb) continue
            val na = ta.toBigIntegerOrNull()
            val nb = tb.toBigIntegerOrNull()
            val cmp = if (na != null && nb != null) {
                na.compareTo(nb)
            } else {
                ta.compareTo(tb)
            }
            if (cmp != 0) return cmp
        }
        return tokensA.size.compareTo(tokensB.size)
    }
}
