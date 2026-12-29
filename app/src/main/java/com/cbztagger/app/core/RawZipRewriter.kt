package com.cbztagger.app.core

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.Calendar
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater
import java.util.zip.ZipEntry

/**
 * Raw ZIP rewriter for "Keep Original" (`compressionLevel == -1`) operations.
 *
 * Copies existing entry payloads verbatim (raw compressed or stored bytes) without
 * decompressing or recompressing them, while compressing replacement entries
 * (such as `ComicInfo.xml`) with Deflate level 9 (`Deflater.BEST_COMPRESSION`).
 *
 * Returns `false` for ZIP64 or non-standard archives so callers can safely fall back
 * to standard `ZipFile` + `ZipOutputStream` rewriting.
 */
internal object RawZipRewriter {
    private const val SIG_LFH = 0x04034b50
    private const val SIG_CDH = 0x02014b50
    private const val SIG_EOCD = 0x06054b50
    private const val FLAG_DATA_DESCRIPTOR = 0x0008
    private const val FLAG_UTF8 = 0x0800
    private const val MAX_STANDARD_UINT32 = 0xFFFFFFFEL
    private const val MAX_CD_SIZE_BYTES = 32L * 1024L * 1024L
    private const val STREAM_DEFLATE_THRESHOLD = 4L * 1024L * 1024L

    private data class CdEntry(
        val name: String,
        val rawNameBytes: ByteArray,
        val versionMadeBy: Int,
        val versionNeeded: Int,
        val gpFlag: Int,
        val method: Int,
        val dosTime: Int,
        val dosDate: Int,
        val crc32: Long,
        val compressedSize: Long,
        val uncompressedSize: Long,
        val internalAttr: Int,
        val externalAttr: Long,
        val localHeaderOffset: Long,
        val extra: ByteArray,
        val comment: ByteArray,
    )

    private data class OutCdEntry(
        val nameBytes: ByteArray,
        val versionMadeBy: Int,
        val versionNeeded: Int,
        val gpFlag: Int,
        val method: Int,
        val dosTime: Int,
        val dosDate: Int,
        val crc32: Long,
        val compressedSize: Long,
        val uncompressedSize: Long,
        val internalAttr: Int,
        val externalAttr: Long,
        val localHeaderOffset: Long,
        val extra: ByteArray,
        val comment: ByteArray,
    )

    fun rewriteKeepOriginal(
        sourceFile: File,
        targetTempFile: File,
        skipNames: Set<String>,
        replaceEntries: Map<String, ByteArray>,
        entryRenames: Map<String, String>,
        skipPredicate: (String) -> Boolean = { false },
        forceBestCompression: (String) -> Boolean = { false },
        addedEntryCompressionLevel: Int = 0,
        skipInefficientCompression: Boolean = false,
        shouldStoreUncompressed: (String) -> Boolean = { false },
        replaceEntryFiles: Map<String, File> = emptyMap(),
        onProgress: (Int, Int) -> Unit,
    ): Boolean {
        return runCatching {
            val removeLower = skipNames.map { it.lowercase(Locale.US) }.toSet()
            val replaceLower = (replaceEntries.keys + replaceEntryFiles.keys)
                .map { it.lowercase(Locale.US) }
                .toSet()
            fun shouldSkipOriginal(entryName: String): Boolean {
                if (entryName.lowercase(Locale.US) in removeLower || skipPredicate(entryName)) return true
                val targetName = entryRenames[entryName] ?: entryName
                return targetName.lowercase(Locale.US) in replaceLower
            }
            RandomAccessFile(sourceFile, "r").use { raf ->
                val fileLen = raf.length()
                if (fileLen < 22L || fileLen > MAX_STANDARD_UINT32) return false

                val eocdOffset = findEocdOffset(raf, fileLen) ?: return false
                raf.seek(eocdOffset)
                val eocdBuf = ByteArray(22)
                raf.readFully(eocdBuf)
                val eocd = ByteBuffer.wrap(eocdBuf).order(ByteOrder.LITTLE_ENDIAN)
                if (eocd.getInt(0) != SIG_EOCD) return false

                val diskNum = eocd.getShort(4).toInt() and 0xFFFF
                val cdDiskNum = eocd.getShort(6).toInt() and 0xFFFF
                val totalEntries = eocd.getShort(10).toInt() and 0xFFFF
                val cdSize = eocd.getInt(12).toLong() and 0xFFFFFFFFL
                val cdOffset = eocd.getInt(16).toLong() and 0xFFFFFFFFL

                // Reject multi-disk or ZIP64 sentinel values
                if (diskNum != 0 || cdDiskNum != 0 ||
                    totalEntries == 0xFFFF ||
                    cdSize == 0xFFFFFFFFL ||
                    cdOffset == 0xFFFFFFFFL ||
                    cdOffset + cdSize > eocdOffset
                ) {
                    return false
                }

                val cdEntries = readCentralDirectory(raf, cdOffset, cdSize, totalEntries) ?: return false
                val fileNames = cdEntries.asSequence()
                    .filter { !it.name.endsWith("/") }
                    .map { it.name }
                    .toSet()
                val fileNamesLower = fileNames.map { it.lowercase(Locale.US) }.toSet()
                // Fall back to standard ZipFile path if any non-ASCII skip name or rename key was decoded differently (e.g. CP949/Shift-JIS)
                if (skipNames.any { name -> name.any { ch -> ch.code > 0x7F } && name.lowercase(Locale.US) !in fileNamesLower }) {
                    return false
                }
                if (entryRenames.keys.any { it !in fileNames }) return false

                // Separate image/data additions (placed in natural order when renaming/reordering) from XML/metadata replacements (written at end)
                val frontReplacements = mutableListOf<Pair<String, Any>>()
                val tailReplacements = mutableListOf<Pair<String, Any>>()
                for ((name, bytes) in replaceEntries) {
                    if (forceBestCompression(name)) {
                        tailReplacements += name to bytes
                    } else {
                        frontReplacements += name to bytes
                    }
                }
                for ((name, file) in replaceEntryFiles) {
                    if (forceBestCompression(name)) {
                        tailReplacements += name to file
                    } else {
                        frontReplacements += name to file
                    }
                }
                frontReplacements.sortWith(compareBy(NaturalOrderComparator) { it.first })

                val orderedItems: List<Any> = if (entryRenames.isEmpty() && frontReplacements.isEmpty()) {
                    cdEntries
                } else if (entryRenames.isEmpty()) {
                    // Place newly added images before existing entries if they sort ahead (e.g. new front cover)
                    frontReplacements + cdEntries
                } else {
                    val renamedItems = mutableListOf<Pair<Any, String>>()
                    val otherFiles = mutableListOf<CdEntry>()
                    val dirEntries = mutableListOf<CdEntry>()
                    for (entry in cdEntries) {
                        val isDir = entry.name.endsWith("/")
                        if (!isDir && shouldSkipOriginal(entry.name)) {
                            continue
                        }
                        when {
                            isDir -> dirEntries += entry
                            entry.name in entryRenames -> renamedItems += entry to entryRenames.getValue(entry.name)
                            else -> otherFiles += entry
                        }
                    }
                    for (pair in frontReplacements) {
                        renamedItems += pair to pair.first
                    }
                    renamedItems.sortWith(compareBy(NaturalOrderComparator) { it.second })
                    val keptOtherNames = otherFiles.map { it.name }
                    val keptDirs = dirEntries.filter { dir ->
                        keptOtherNames.any { it.startsWith(dir.name) }
                    }
                    renamedItems.map { it.first } + keptDirs + otherFiles
                }
                val totalSteps = orderedItems.size + tailReplacements.size
                var processed = 0
                val outCdEntries = ArrayList<OutCdEntry>(totalSteps)
                val buffer = ByteArray(64 * 1024)
                val (nowDosTime, nowDosDate) = currentDosDateTime()

                BufferedOutputStream(FileOutputStream(targetTempFile), 64 * 1024).use { bos ->
                    val out = CountingOutputStream(bos)

                    fun writeNewEntry(name: String, source: Any): Boolean {
                        val nameBytes = name.toByteArray(Charsets.UTF_8)
                        val useDeflateBest = forceBestCompression(name)
                        val newLocalOffset = out.bytesWritten
                        if (newLocalOffset > MAX_STANDARD_UINT32) return false

                        if (source is ByteArray) {
                            val crc = CRC32().apply { update(source) }.value
                            val (outMethod, payloadBytes) = if (useDeflateBest) {
                                ZipEntry.DEFLATED to deflateRaw(source, Deflater.BEST_COMPRESSION)
                            } else if (addedEntryCompressionLevel in 1..9) {
                                val inefficient = shouldStoreUncompressed(name)
                                if (skipInefficientCompression && inefficient) {
                                    ZipEntry.STORED to source
                                } else if (!skipInefficientCompression && inefficient) {
                                    if (source.isNotEmpty() && source.size <= 32 * 1024 * 1024) {
                                        val deflated = deflateRaw(source, addedEntryCompressionLevel)
                                        if (deflated.size < source.size) ZipEntry.DEFLATED to deflated else ZipEntry.STORED to source
                                    } else {
                                        ZipEntry.STORED to source
                                    }
                                } else {
                                    ZipEntry.DEFLATED to deflateRaw(source, addedEntryCompressionLevel)
                                }
                            } else {
                                ZipEntry.STORED to source
                            }
                            writeLocalFileHeader(
                                out = out,
                                versionNeeded = 20,
                                gpFlag = FLAG_UTF8,
                                method = outMethod,
                                dosTime = nowDosTime,
                                dosDate = nowDosDate,
                                crc32 = crc,
                                compressedSize = payloadBytes.size.toLong(),
                                uncompressedSize = source.size.toLong(),
                                nameBytes = nameBytes,
                                extra = ByteArray(0),
                            )
                            out.write(payloadBytes)
                            outCdEntries += OutCdEntry(
                                nameBytes = nameBytes,
                                versionMadeBy = 20,
                                versionNeeded = 20,
                                gpFlag = FLAG_UTF8,
                                method = outMethod,
                                dosTime = nowDosTime,
                                dosDate = nowDosDate,
                                crc32 = crc,
                                compressedSize = payloadBytes.size.toLong(),
                                uncompressedSize = source.size.toLong(),
                                internalAttr = 0,
                                externalAttr = 0L,
                                localHeaderOffset = newLocalOffset,
                                extra = ByteArray(0),
                                comment = ByteArray(0),
                            )
                            return true
                        }

                        val file = source as File
                        val (fileLen, fileCrc) = computeFileCrcAndLength(file, buffer)
                        val shouldDeflate = useDeflateBest ||
                            (addedEntryCompressionLevel in 1..9 && (!skipInefficientCompression || !shouldStoreUncompressed(name)))
                        val effectiveLevel = if (useDeflateBest) Deflater.BEST_COMPRESSION else addedEntryCompressionLevel

                        if (!shouldDeflate) {
                            writeLocalFileHeader(
                                out = out,
                                versionNeeded = 20,
                                gpFlag = FLAG_UTF8,
                                method = ZipEntry.STORED,
                                dosTime = nowDosTime,
                                dosDate = nowDosDate,
                                crc32 = fileCrc,
                                compressedSize = fileLen,
                                uncompressedSize = fileLen,
                                nameBytes = nameBytes,
                                extra = ByteArray(0),
                            )
                            streamFileTo(file, out, buffer)
                            outCdEntries += OutCdEntry(
                                nameBytes = nameBytes,
                                versionMadeBy = 20,
                                versionNeeded = 20,
                                gpFlag = FLAG_UTF8,
                                method = ZipEntry.STORED,
                                dosTime = nowDosTime,
                                dosDate = nowDosDate,
                                crc32 = fileCrc,
                                compressedSize = fileLen,
                                uncompressedSize = fileLen,
                                internalAttr = 0,
                                externalAttr = 0L,
                                localHeaderOffset = newLocalOffset,
                                extra = ByteArray(0),
                                comment = ByteArray(0),
                            )
                            return true
                        }

                        // Deflate file via scratch temp file (no full-file RAM buffer)
                        val scratch = File.createTempFile("rawdef_", ".tmp", targetTempFile.parentFile)
                        try {
                            val deflatedSize = deflateFileToRaw(file, scratch, effectiveLevel, buffer)
                            val smartFallbackToStored = !useDeflateBest &&
                                !skipInefficientCompression &&
                                shouldStoreUncompressed(name) &&
                                deflatedSize >= fileLen
                            if (smartFallbackToStored) {
                                writeLocalFileHeader(
                                    out = out,
                                    versionNeeded = 20,
                                    gpFlag = FLAG_UTF8,
                                    method = ZipEntry.STORED,
                                    dosTime = nowDosTime,
                                    dosDate = nowDosDate,
                                    crc32 = fileCrc,
                                    compressedSize = fileLen,
                                    uncompressedSize = fileLen,
                                    nameBytes = nameBytes,
                                    extra = ByteArray(0),
                                )
                                streamFileTo(file, out, buffer)
                                outCdEntries += OutCdEntry(
                                    nameBytes = nameBytes,
                                    versionMadeBy = 20,
                                    versionNeeded = 20,
                                    gpFlag = FLAG_UTF8,
                                    method = ZipEntry.STORED,
                                    dosTime = nowDosTime,
                                    dosDate = nowDosDate,
                                    crc32 = fileCrc,
                                    compressedSize = fileLen,
                                    uncompressedSize = fileLen,
                                    internalAttr = 0,
                                    externalAttr = 0L,
                                    localHeaderOffset = newLocalOffset,
                                    extra = ByteArray(0),
                                    comment = ByteArray(0),
                                )
                            } else {
                                writeLocalFileHeader(
                                    out = out,
                                    versionNeeded = 20,
                                    gpFlag = FLAG_UTF8,
                                    method = ZipEntry.DEFLATED,
                                    dosTime = nowDosTime,
                                    dosDate = nowDosDate,
                                    crc32 = fileCrc,
                                    compressedSize = deflatedSize,
                                    uncompressedSize = fileLen,
                                    nameBytes = nameBytes,
                                    extra = ByteArray(0),
                                )
                                streamFileTo(scratch, out, buffer)
                                outCdEntries += OutCdEntry(
                                    nameBytes = nameBytes,
                                    versionMadeBy = 20,
                                    versionNeeded = 20,
                                    gpFlag = FLAG_UTF8,
                                    method = ZipEntry.DEFLATED,
                                    dosTime = nowDosTime,
                                    dosDate = nowDosDate,
                                    crc32 = fileCrc,
                                    compressedSize = deflatedSize,
                                    uncompressedSize = fileLen,
                                    internalAttr = 0,
                                    externalAttr = 0L,
                                    localHeaderOffset = newLocalOffset,
                                    extra = ByteArray(0),
                                    comment = ByteArray(0),
                                )
                            }
                        } finally {
                            scratch.delete()
                        }
                        return true
                    }

                    for (item in orderedItems) {
                        processed++
                        onProgress(processed, totalSteps)

                        if (item is Pair<*, *>) {
                            val name = item.first as String
                            val source = item.second ?: return false
                            if (!writeNewEntry(name, source)) return false
                            continue
                        }
                        val entry = item as CdEntry

                        val isDir = entry.name.endsWith("/")
                        if (!isDir && shouldSkipOriginal(entry.name)) {
                            continue
                        }

                        // Verify local file header & locate raw payload bytes
                        if (entry.localHeaderOffset < 0L || entry.localHeaderOffset + 30L > fileLen) {
                            return false
                        }
                        raf.seek(entry.localHeaderOffset)
                        val lfhBuf = ByteArray(30)
                        raf.readFully(lfhBuf)
                        val lfh = ByteBuffer.wrap(lfhBuf).order(ByteOrder.LITTLE_ENDIAN)
                        if (lfh.getInt(0) != SIG_LFH) return false

                        val localNameLen = lfh.getShort(26).toInt() and 0xFFFF
                        val localExtraLen = lfh.getShort(28).toInt() and 0xFFFF
                        val localExtra = if (localExtraLen > 0) {
                            ByteArray(localExtraLen).also {
                                raf.seek(entry.localHeaderOffset + 30L + localNameLen)
                                raf.readFully(it)
                            }
                        } else {
                            ByteArray(0)
                        }
                        val dataOffset = entry.localHeaderOffset + 30L + localNameLen + localExtraLen
                        if (dataOffset + entry.compressedSize > fileLen) return false

                        val renamed = entryRenames[entry.name]
                        val outNameBytes: ByteArray
                        val outGpFlag: Int
                        if (renamed != null) {
                            outNameBytes = renamed.toByteArray(Charsets.UTF_8)
                            outGpFlag = (entry.gpFlag and FLAG_DATA_DESCRIPTOR.inv()) or FLAG_UTF8
                        } else {
                            outNameBytes = entry.rawNameBytes
                            outGpFlag = entry.gpFlag and FLAG_DATA_DESCRIPTOR.inv()
                        }

                        val newLocalOffset = out.bytesWritten
                        if (newLocalOffset > MAX_STANDARD_UINT32) return false

                        val shouldRecompressBest = !isDir &&
                            forceBestCompression(renamed ?: entry.name) &&
                            (entry.method == ZipEntry.STORED || entry.method == ZipEntry.DEFLATED) &&
                            entry.uncompressedSize in 0L..(32L * 1024L * 1024L) &&
                            entry.compressedSize in 0L..(32L * 1024L * 1024L)

                        if (shouldRecompressBest) {
                            val rawPayload = ByteArray(entry.compressedSize.toInt())
                            if (rawPayload.isNotEmpty()) {
                                raf.seek(dataOffset)
                                raf.readFully(rawPayload)
                            }
                            val uncompressed = when (entry.method) {
                                ZipEntry.STORED -> rawPayload
                                ZipEntry.DEFLATED -> inflateRaw(rawPayload, entry.uncompressedSize.toInt())
                                    ?: return false
                                else -> return false
                            }
                            if (uncompressed.size.toLong() != entry.uncompressedSize) return false
                            val actualCrc = CRC32().apply { update(uncompressed) }.value
                            if (actualCrc != entry.crc32) return false
                            val recompressed = deflateRaw(uncompressed, Deflater.BEST_COMPRESSION)
                            val outVersionNeeded = maxOf(entry.versionNeeded, 20)

                            writeLocalFileHeader(
                                out = out,
                                versionNeeded = outVersionNeeded,
                                gpFlag = outGpFlag,
                                method = ZipEntry.DEFLATED,
                                dosTime = entry.dosTime,
                                dosDate = entry.dosDate,
                                crc32 = entry.crc32,
                                compressedSize = recompressed.size.toLong(),
                                uncompressedSize = entry.uncompressedSize,
                                nameBytes = outNameBytes,
                                extra = localExtra,
                            )
                            if (recompressed.isNotEmpty()) {
                                out.write(recompressed, 0, recompressed.size)
                            }

                            outCdEntries += OutCdEntry(
                                nameBytes = outNameBytes,
                                versionMadeBy = entry.versionMadeBy,
                                versionNeeded = outVersionNeeded,
                                gpFlag = outGpFlag,
                                method = ZipEntry.DEFLATED,
                                dosTime = entry.dosTime,
                                dosDate = entry.dosDate,
                                crc32 = entry.crc32,
                                compressedSize = recompressed.size.toLong(),
                                uncompressedSize = entry.uncompressedSize,
                                internalAttr = entry.internalAttr,
                                externalAttr = entry.externalAttr,
                                localHeaderOffset = newLocalOffset,
                                extra = entry.extra,
                                comment = entry.comment,
                            )
                            continue
                        }

                        writeLocalFileHeader(
                            out = out,
                            versionNeeded = entry.versionNeeded,
                            gpFlag = outGpFlag,
                            method = entry.method,
                            dosTime = entry.dosTime,
                            dosDate = entry.dosDate,
                            crc32 = entry.crc32,
                            compressedSize = entry.compressedSize,
                            uncompressedSize = entry.uncompressedSize,
                            nameBytes = outNameBytes,
                            extra = localExtra,
                        )

                        // Copy raw payload bytes verbatim without decompressing/recompressing
                        if (entry.compressedSize > 0L) {
                            raf.seek(dataOffset)
                            var remaining = entry.compressedSize
                            while (remaining > 0L) {
                                val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                                val read = raf.read(buffer, 0, toRead)
                                if (read <= 0) return false
                                out.write(buffer, 0, read)
                                remaining -= read
                            }
                        }

                        outCdEntries += OutCdEntry(
                            nameBytes = outNameBytes,
                            versionMadeBy = entry.versionMadeBy,
                            versionNeeded = entry.versionNeeded,
                            gpFlag = outGpFlag,
                            method = entry.method,
                            dosTime = entry.dosTime,
                            dosDate = entry.dosDate,
                            crc32 = entry.crc32,
                            compressedSize = entry.compressedSize,
                            uncompressedSize = entry.uncompressedSize,
                            internalAttr = entry.internalAttr,
                            externalAttr = entry.externalAttr,
                            localHeaderOffset = newLocalOffset,
                            extra = entry.extra,
                            comment = entry.comment,
                        )
                    }

                    // Write remaining metadata replacements (e.g. ComicInfo.xml at Deflate level 9)
                    for ((name, source) in tailReplacements) {
                        processed++
                        onProgress(processed, totalSteps)
                        if (!writeNewEntry(name, source)) return false
                    }

                    if (outCdEntries.size >= 0xFFFF) return false
                    val outCdOffset = out.bytesWritten
                    if (outCdOffset > MAX_STANDARD_UINT32) return false

                    for (cd in outCdEntries) {
                        writeCentralDirectoryHeader(out, cd)
                    }
                    val outCdSize = out.bytesWritten - outCdOffset
                    if (outCdSize > MAX_STANDARD_UINT32) return false

                    writeEocd(out, outCdEntries.size, outCdSize, outCdOffset)
                    out.flush()
                }
                true
            }
        }.getOrDefault(false)
    }

    private fun findEocdOffset(raf: RandomAccessFile, fileLen: Long): Long? {
        val searchSize = minOf(fileLen, 65_557L).toInt()
        val start = fileLen - searchSize
        raf.seek(start)
        val tail = ByteArray(searchSize)
        raf.readFully(tail)
        for (i in searchSize - 22 downTo 0) {
            if (tail[i] == 0x50.toByte() &&
                tail[i + 1] == 0x4b.toByte() &&
                tail[i + 2] == 0x05.toByte() &&
                tail[i + 3] == 0x06.toByte()
            ) {
                val commentLen = (tail[i + 20].toInt() and 0xFF) or ((tail[i + 21].toInt() and 0xFF) shl 8)
                if (i + 22 + commentLen == searchSize) {
                    return start + i
                }
            }
        }
        return null
    }

    private fun computeFileCrcAndLength(file: File, buffer: ByteArray): Pair<Long, Long> {
        val crc = CRC32()
        var total = 0L
        BufferedInputStream(FileInputStream(file), 64 * 1024).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                crc.update(buffer, 0, read)
                total += read
            }
        }
        return total to crc.value
    }

    private fun streamFileTo(file: File, out: OutputStream, buffer: ByteArray) {
        BufferedInputStream(FileInputStream(file), 64 * 1024).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
            }
        }
    }

    private fun deflateFileToRaw(file: File, scratch: File, level: Int, buffer: ByteArray): Long {
        val deflater = Deflater(level.coerceIn(1, 9), true)
        try {
            BufferedOutputStream(FileOutputStream(scratch), 64 * 1024).use { fos ->
                DeflaterOutputStream(fos, deflater, 64 * 1024).use { dos ->
                    BufferedInputStream(FileInputStream(file), 64 * 1024).use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            dos.write(buffer, 0, read)
                        }
                    }
                    dos.finish()
                }
            }
        } finally {
            deflater.end()
        }
        return scratch.length()
    }

    private fun readCentralDirectory(
        raf: RandomAccessFile,
        cdOffset: Long,
        cdSize: Long,
        expectedCount: Int,
    ): List<CdEntry>? {
        if (cdSize < 0L || cdSize > MAX_CD_SIZE_BYTES) return null
        val cdBytes = ByteArray(cdSize.toInt())
        raf.seek(cdOffset)
        raf.readFully(cdBytes)
        val buf = ByteBuffer.wrap(cdBytes).order(ByteOrder.LITTLE_ENDIAN)
        val entries = ArrayList<CdEntry>(expectedCount)
        var pos = 0
        repeat(expectedCount) {
            if (pos + 46 > cdBytes.size) return null
            if (buf.getInt(pos) != SIG_CDH) return null

            val versionMadeBy = buf.getShort(pos + 4).toInt() and 0xFFFF
            val versionNeeded = buf.getShort(pos + 6).toInt() and 0xFFFF
            val gpFlag = buf.getShort(pos + 8).toInt() and 0xFFFF
            val method = buf.getShort(pos + 10).toInt() and 0xFFFF
            val dosTime = buf.getShort(pos + 12).toInt() and 0xFFFF
            val dosDate = buf.getShort(pos + 14).toInt() and 0xFFFF
            val crc32 = buf.getInt(pos + 16).toLong() and 0xFFFFFFFFL
            val compSize = buf.getInt(pos + 20).toLong() and 0xFFFFFFFFL
            val uncompSize = buf.getInt(pos + 24).toLong() and 0xFFFFFFFFL
            val nameLen = buf.getShort(pos + 28).toInt() and 0xFFFF
            val extraLen = buf.getShort(pos + 30).toInt() and 0xFFFF
            val commentLen = buf.getShort(pos + 32).toInt() and 0xFFFF
            val internalAttr = buf.getShort(pos + 36).toInt() and 0xFFFF
            val externalAttr = buf.getInt(pos + 38).toLong() and 0xFFFFFFFFL
            val localOffset = buf.getInt(pos + 42).toLong() and 0xFFFFFFFFL

            // Reject encrypted entries or ZIP64 sentinel sizes/offsets
            if ((gpFlag and 0x0001) != 0 ||
                compSize == 0xFFFFFFFFL ||
                uncompSize == 0xFFFFFFFFL ||
                localOffset == 0xFFFFFFFFL
            ) {
                return null
            }

            val endPos = pos + 46 + nameLen + extraLen + commentLen
            if (endPos > cdBytes.size) return null

            val rawName = cdBytes.copyOfRange(pos + 46, pos + 46 + nameLen)
            val extra = cdBytes.copyOfRange(pos + 46 + nameLen, pos + 46 + nameLen + extraLen)
            val comment = cdBytes.copyOfRange(pos + 46 + nameLen + extraLen, endPos)
            val charset: Charset = if ((gpFlag and FLAG_UTF8) != 0) Charsets.UTF_8 else Charset.forName("CP437")
            val name = String(rawName, charset)

            entries += CdEntry(
                name = name,
                rawNameBytes = rawName,
                versionMadeBy = versionMadeBy,
                versionNeeded = versionNeeded,
                gpFlag = gpFlag,
                method = method,
                dosTime = dosTime,
                dosDate = dosDate,
                crc32 = crc32,
                compressedSize = compSize,
                uncompressedSize = uncompSize,
                internalAttr = internalAttr,
                externalAttr = externalAttr,
                localHeaderOffset = localOffset,
                extra = extra,
                comment = comment,
            )
            pos = endPos
        }
        return entries
    }

    private fun writeLocalFileHeader(
        out: OutputStream,
        versionNeeded: Int,
        gpFlag: Int,
        method: Int,
        dosTime: Int,
        dosDate: Int,
        crc32: Long,
        compressedSize: Long,
        uncompressedSize: Long,
        nameBytes: ByteArray,
        extra: ByteArray,
    ) {
        val header = ByteBuffer.allocate(30).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(SIG_LFH)
            putShort(versionNeeded.toShort())
            putShort(gpFlag.toShort())
            putShort(method.toShort())
            putShort(dosTime.toShort())
            putShort(dosDate.toShort())
            putInt(crc32.toInt())
            putInt(compressedSize.toInt())
            putInt(uncompressedSize.toInt())
            putShort(nameBytes.size.toShort())
            putShort(extra.size.toShort())
        }.array()
        out.write(header)
        out.write(nameBytes)
        if (extra.isNotEmpty()) out.write(extra)
    }

    private fun writeCentralDirectoryHeader(out: OutputStream, cd: OutCdEntry) {
        val header = ByteBuffer.allocate(46).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(SIG_CDH)
            putShort(cd.versionMadeBy.toShort())
            putShort(cd.versionNeeded.toShort())
            putShort(cd.gpFlag.toShort())
            putShort(cd.method.toShort())
            putShort(cd.dosTime.toShort())
            putShort(cd.dosDate.toShort())
            putInt(cd.crc32.toInt())
            putInt(cd.compressedSize.toInt())
            putInt(cd.uncompressedSize.toInt())
            putShort(cd.nameBytes.size.toShort())
            putShort(cd.extra.size.toShort())
            putShort(cd.comment.size.toShort())
            putShort(0) // disk number start
            putShort(cd.internalAttr.toShort())
            putInt(cd.externalAttr.toInt())
            putInt(cd.localHeaderOffset.toInt())
        }.array()
        out.write(header)
        out.write(cd.nameBytes)
        if (cd.extra.isNotEmpty()) out.write(cd.extra)
        if (cd.comment.isNotEmpty()) out.write(cd.comment)
    }

    private fun writeEocd(out: OutputStream, entryCount: Int, cdSize: Long, cdOffset: Long) {
        val eocd = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(SIG_EOCD)
            putShort(0)
            putShort(0)
            putShort(entryCount.toShort())
            putShort(entryCount.toShort())
            putInt(cdSize.toInt())
            putInt(cdOffset.toInt())
            putShort(0)
        }.array()
        out.write(eocd)
    }

    internal fun deflateRaw(input: ByteArray, level: Int): ByteArray {
        val deflater = Deflater(level, true)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val baos = ByteArrayOutputStream(input.size.coerceAtLeast(64))
            val buf = ByteArray(8 * 1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n <= 0) break
                baos.write(buf, 0, n)
            }
            baos.toByteArray()
        } finally {
            deflater.end()
        }
    }

    internal fun inflateRaw(compressed: ByteArray, expectedSize: Int): ByteArray? {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(compressed)
            val baos = ByteArrayOutputStream(expectedSize.coerceAtLeast(256))
            val buf = ByteArray(8 * 1024)
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    baos.write(buf, 0, n)
                }
            }
            baos.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    private fun currentDosDateTime(): Pair<Int, Int> {
        val cal = Calendar.getInstance()
        val year = (cal.get(Calendar.YEAR) - 1980).coerceIn(0, 127)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val second = cal.get(Calendar.SECOND) / 2
        val dosTime = (hour shl 11) or (minute shl 5) or second
        val dosDate = (year shl 9) or (month shl 5) or day
        return dosTime to dosDate
    }

    private class CountingOutputStream(private val delegate: OutputStream) : OutputStream() {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            delegate.write(b)
            bytesWritten += 1L
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            delegate.write(b, off, len)
            bytesWritten += len.toLong()
        }

        override fun flush() {
            delegate.flush()
        }
    }
}
