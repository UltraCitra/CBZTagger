package com.cbztagger.app.core

import java.io.File
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry

enum class IntegrityCheckMode {
    QUICK,
    DEEP,
}

enum class IntegrityIssueCode {
    CORRUPT_ARCHIVE,
    EMPTY_ARCHIVE,
    ZERO_BYTE_IMAGE,
    DUPLICATE_ENTRY,
    INVALID_COMIC_INFO_XML,
    NESTED_OR_DUPLICATE_COMIC_INFO,
    PAGE_COUNT_MISMATCH,
    CRC_OR_READ_ERROR,
    CORRUPT_IMAGE,
}

data class IntegrityIssue(
    val code: IntegrityIssueCode,
    val detail: String? = null,
)

data class IntegrityFileReport(
    val uriString: String,
    val displayName: String,
    val issues: List<IntegrityIssue>,
)

data class IntegrityCheckResult(
    val mode: IntegrityCheckMode,
    val totalChecked: Int,
    val cancelled: Boolean,
    val reports: List<IntegrityFileReport>,
)

object CbzIntegrityChecker {
    private const val MAX_IMAGE_DECODE_BYTES = 32 * 1024 * 1024

    /**
     * Inspects a local CBZ [file] and returns a list of detected [IntegrityIssue]s.
     *
     * - [IntegrityCheckMode.QUICK]: verifies ZIP readability, image presence, 0-byte images,
     *   duplicate entry names, and `ComicInfo.xml` validity/location/page-count consistency.
     * - [IntegrityCheckMode.DEEP]: additionally streams every entry to verify CRC32 checksums
     *   and invokes [imageValidator] (when provided) to verify image headers/bounds.
     */
    fun inspectFile(
        file: File,
        mode: IntegrityCheckMode,
        imageValidator: ((ByteArray) -> Boolean)? = null,
    ): List<IntegrityIssue> {
        if (!file.exists() || file.length() == 0L) {
            return listOf(IntegrityIssue(IntegrityIssueCode.CORRUPT_ARCHIVE))
        }

        val issues = mutableListOf<IntegrityIssue>()
        val openResult = runCatching { CbzArchive.openZipFile(file) }
        val zf = openResult.getOrNull() ?: return listOf(
            IntegrityIssue(
                code = IntegrityIssueCode.CORRUPT_ARCHIVE,
                detail = openResult.exceptionOrNull()?.message,
            ),
        )

        zf.use { zip ->
            val seenNamesLower = HashSet<String>()
            var duplicateEntryName: String? = null
            var imageCount = 0
            var zeroByteImageCount = 0
            var firstZeroByteImage: String? = null
            var rootXmlEntry: ZipEntry? = null
            var rootXmlCount = 0
            val nestedXmlEntries = mutableListOf<ZipEntry>()
            val crcErrorEntries = mutableListOf<String>()
            val corruptImageEntries = mutableListOf<String>()
            val buffer = if (mode == IntegrityCheckMode.DEEP) ByteArray(64 * 1024) else ByteArray(0)

            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue

                val lower = entry.name.lowercase(Locale.US)
                if (!seenNamesLower.add(lower) && duplicateEntryName == null) {
                    duplicateEntryName = entry.name
                }

                val isImage = CbzArchive.isImageEntry(entry.name)
                if (entry.name.equals(ComicInfoXml.FILENAME, ignoreCase = true)) {
                    rootXmlEntry = entry
                    rootXmlCount++
                } else if (CbzArchive.isAnyComicInfo(entry.name)) {
                    nestedXmlEntries += entry
                } else if (isImage) {
                    imageCount++
                    if (entry.size == 0L) {
                        zeroByteImageCount++
                        if (firstZeroByteImage == null) {
                            firstZeroByteImage = entry.name.substringAfterLast('/')
                        }
                    }
                }

                if (mode == IntegrityCheckMode.DEEP) {
                    val verifyResult = verifyEntryStream(
                        zip = zip,
                        entry = entry,
                        buffer = buffer,
                        shouldValidateImage = isImage && entry.size != 0L && imageValidator != null,
                        imageValidator = imageValidator,
                    )
                    when (verifyResult) {
                        StreamVerifyResult.OK -> Unit
                        StreamVerifyResult.CRC_OR_READ_ERROR -> crcErrorEntries += entry.name.substringAfterLast('/')
                        StreamVerifyResult.CORRUPT_IMAGE -> corruptImageEntries += entry.name.substringAfterLast('/')
                    }
                }
            }

            if (duplicateEntryName != null) {
                issues += IntegrityIssue(IntegrityIssueCode.DUPLICATE_ENTRY, duplicateEntryName)
            }
            if (imageCount == 0) {
                issues += IntegrityIssue(IntegrityIssueCode.EMPTY_ARCHIVE)
            }
            if (zeroByteImageCount > 0) {
                val detail = if (zeroByteImageCount == 1) {
                    firstZeroByteImage
                } else {
                    "$firstZeroByteImage (+${zeroByteImageCount - 1})"
                }
                issues += IntegrityIssue(IntegrityIssueCode.ZERO_BYTE_IMAGE, detail)
            }

            val totalXmlCount = rootXmlCount + nestedXmlEntries.size
            if (nestedXmlEntries.isNotEmpty() || totalXmlCount > 1) {
                issues += IntegrityIssue(
                    code = IntegrityIssueCode.NESTED_OR_DUPLICATE_COMIC_INFO,
                    detail = nestedXmlEntries.firstOrNull()?.name ?: rootXmlEntry?.name,
                )
            }

            val selectedXml = rootXmlEntry ?: nestedXmlEntries.firstOrNull()
            if (selectedXml != null) {
                val xmlBytes = runCatching { zip.getInputStream(selectedXml).use { it.readBytes() } }.getOrNull()
                val parsed = xmlBytes?.let { ComicInfoXml.parse(it) }
                if (parsed == null) {
                    issues += IntegrityIssue(IntegrityIssueCode.INVALID_COMIC_INFO_XML)
                } else if (imageCount > 0) {
                    val pageCountMismatch = parsed.pageCount != null && parsed.pageCount != imageCount
                    val outOfBoundsPage = parsed.pages.any { it.image < 0 || it.image >= imageCount }
                    if (pageCountMismatch || outOfBoundsPage) {
                        val detail = if (pageCountMismatch) {
                            "${parsed.pageCount} ≠ $imageCount"
                        } else {
                            val badIdx = parsed.pages.first { it.image < 0 || it.image >= imageCount }.image + 1
                            "#$badIdx / $imageCount"
                        }
                        issues += IntegrityIssue(IntegrityIssueCode.PAGE_COUNT_MISMATCH, detail)
                    }
                }
            }

            if (crcErrorEntries.isNotEmpty()) {
                val detail = if (crcErrorEntries.size == 1) {
                    crcErrorEntries.first()
                } else {
                    "${crcErrorEntries.first()} (+${crcErrorEntries.size - 1})"
                }
                issues += IntegrityIssue(IntegrityIssueCode.CRC_OR_READ_ERROR, detail)
            }
            if (corruptImageEntries.isNotEmpty()) {
                val detail = if (corruptImageEntries.size == 1) {
                    corruptImageEntries.first()
                } else {
                    "${corruptImageEntries.first()} (+${corruptImageEntries.size - 1})"
                }
                issues += IntegrityIssue(IntegrityIssueCode.CORRUPT_IMAGE, detail)
            }
        }

        return issues
    }

    private enum class StreamVerifyResult {
        OK,
        CRC_OR_READ_ERROR,
        CORRUPT_IMAGE,
    }

    private fun verifyEntryStream(
        zip: java.util.zip.ZipFile,
        entry: ZipEntry,
        buffer: ByteArray,
        shouldValidateImage: Boolean,
        imageValidator: ((ByteArray) -> Boolean)?,
    ): StreamVerifyResult {
        return try {
            val crc = CRC32()
            val canCollectBytes = shouldValidateImage &&
                (entry.size == -1L || entry.size in 1L..MAX_IMAGE_DECODE_BYTES.toLong())
            val initialCap = if (entry.size in 1L..MAX_IMAGE_DECODE_BYTES.toLong()) {
                entry.size.toInt()
            } else {
                16 * 1024
            }
            var baos: java.io.ByteArrayOutputStream? = if (canCollectBytes) {
                java.io.ByteArrayOutputStream(initialCap)
            } else {
                null
            }
            var totalBytesRead = 0L
            zip.getInputStream(entry).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    crc.update(buffer, 0, read)
                    totalBytesRead += read
                    if (baos != null) {
                        if (totalBytesRead <= MAX_IMAGE_DECODE_BYTES.toLong()) {
                            baos.write(buffer, 0, read)
                        } else {
                            // Exceeded decode cap; stop buffering but keep verifying CRC
                            baos = null
                        }
                    }
                }
            }
            if (entry.crc >= 0L && crc.value != entry.crc) {
                return StreamVerifyResult.CRC_OR_READ_ERROR
            }
            val collected = baos
            if (collected != null && imageValidator != null) {
                val bytes = collected.toByteArray()
                if (bytes.isEmpty() || !imageValidator(bytes)) {
                    return StreamVerifyResult.CORRUPT_IMAGE
                }
            }
            StreamVerifyResult.OK
        } catch (_: Exception) {
            StreamVerifyResult.CRC_OR_READ_ERROR
        }
    }
}
