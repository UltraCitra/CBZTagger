package com.cbztagger.app.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class CbzArchiveTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createStoredCbz(name: String, pageBytes: ByteArray): File {
        val file = tempFolder.newFile(name)
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            listOf("001.jpg", "002.jpg", "010.jpg").forEach { entryName ->
                val entry = ZipEntry(entryName).apply {
                    method = ZipEntry.STORED
                    size = pageBytes.size.toLong()
                    compressedSize = pageBytes.size.toLong()
                    crc = CRC32().apply { update(pageBytes) }.value
                }
                zos.putNextEntry(entry)
                zos.write(pageBytes)
                zos.closeEntry()
            }
        }
        return file
    }

    @Test
    fun writeComicInfoWithCompressionLevels() {
        val compressiblePage = ByteArray(80_000) { (it % 4).toByte() }
        val cbz = createStoredCbz("test.cbz", compressiblePage)

        // 1. Keep original (-1): existing STORED pages stay STORED
        val info = ComicInfo(series = "Batman", number = "1", year = 2024)
        CbzArchive.writeComicInfo(cbz, info, compressionLevel = -1)
        ZipFile(cbz).use { zf ->
            assertEquals(ZipEntry.STORED, zf.getEntry("001.jpg").method)
            assertEquals(ZipEntry.DEFLATED, zf.getEntry(ComicInfoXml.FILENAME).method)
            assertArrayEquals(compressiblePage, zf.getInputStream(zf.getEntry("001.jpg")).readBytes())
        }

        // 2. Level 9 (Maximum): entire archive recompressed with DEFLATED
        val res9 = CbzArchive.writeComicInfo(cbz, info.copy(number = "2"), compressionLevel = 9)
        ZipFile(cbz).use { zf ->
            assertEquals(ZipEntry.DEFLATED, zf.getEntry("001.jpg").method)
            assertEquals(ZipEntry.DEFLATED, zf.getEntry("002.jpg").method)
            assertEquals(ZipEntry.DEFLATED, zf.getEntry(ComicInfoXml.FILENAME).method)
            assertArrayEquals(compressiblePage, zf.getInputStream(zf.getEntry("001.jpg")).readBytes())
        }

        // 3. Level 0 (Store): image entries stored uncompressed, ComicInfo.xml stays DEFLATED at level 9
        val res0 = CbzArchive.writeComicInfo(cbz, info.copy(number = "3"), compressionLevel = 0)
        ZipFile(cbz).use { zf ->
            assertEquals(ZipEntry.STORED, zf.getEntry("001.jpg").method)
            assertEquals(ZipEntry.STORED, zf.getEntry("002.jpg").method)
            val xmlEntry = zf.getEntry(ComicInfoXml.FILENAME)
            assertEquals(ZipEntry.DEFLATED, xmlEntry.method)
            val xmlBytes = zf.getInputStream(xmlEntry).readBytes()
            val expectedLevel9Size = RawZipRewriter.deflateRaw(xmlBytes, Deflater.BEST_COMPRESSION).size.toLong()
            assertEquals(expectedLevel9Size, xmlEntry.compressedSize)
            assertArrayEquals(compressiblePage, zf.getInputStream(zf.getEntry("001.jpg")).readBytes())
        }

        assertTrue("Expected level 9 (${res9.afterBytes}) < level 0 (${res0.afterBytes})", res9.afterBytes < res0.afterBytes)

        val summary = CbzArchive.inspect(cbz)
        assertTrue(summary.hasComicInfo)
        assertEquals("Batman", summary.comicInfo.series)
        assertEquals("3", summary.comicInfo.number)
        assertEquals(listOf("001.jpg", "002.jpg", "010.jpg"), summary.pageNames)
    }

    @Test
    fun removeComicInfoRemovesOnlyMetadata() {
        val page = ByteArray(1024) { 7 }
        val cbz = createStoredCbz("remove_test.cbz", page)
        CbzArchive.writeComicInfo(cbz, ComicInfo(series = "Test"), compressionLevel = 6)
        assertTrue(CbzArchive.inspect(cbz).hasComicInfo)

        CbzArchive.removeComicInfo(cbz, compressionLevel = -1)
        val after = CbzArchive.inspect(cbz)
        assertFalse(after.hasComicInfo)
        assertEquals(3, after.pageNames.size)
    }

    @Test
    fun recompressOnlyPreservesComicInfo() {
        val page = ByteArray(40_000) { (it % 3).toByte() }
        val cbz = createStoredCbz("recompress.cbz", page)
        CbzArchive.writeComicInfo(cbz, ComicInfo(series = "Preserved", number = "7"), compressionLevel = 0)
        val storedSize = cbz.length()

        val result = CbzArchive.recompressOnly(cbz, compressionLevel = 9)
        assertTrue(result.afterBytes < storedSize)
        val after = CbzArchive.inspect(cbz)
        assertTrue(after.hasComicInfo)
        assertEquals("Preserved", after.comicInfo.series)
        assertEquals("7", after.comicInfo.number)
    }

    @Test
    fun writeComicInfoWithSequentialPageRenamesFlattensAndRenumbersPreservingBytes() {
        val file = tempFolder.newFile("rename_pages.cbz")
        val p0 = "cover-bytes".toByteArray()
        val p1 = "page1-bytes".toByteArray()
        val p2 = "page10-bytes".toByteArray()
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("vol1/").apply {
                method = ZipEntry.STORED
                size = 0L
                compressedSize = 0L
                crc = 0L
            })
            zos.closeEntry()
            listOf(
                "vol1/page_10.png" to p2,
                "vol1/cover.jpg" to p0,
                "vol1/page_2.webp" to p1,
            ).forEach { (name, bytes) ->
                val e = ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = bytes.size.toLong()
                    compressedSize = bytes.size.toLong()
                    crc = CRC32().apply { update(bytes) }.value
                }
                zos.putNextEntry(e)
                zos.write(bytes)
                zos.closeEntry()
            }
        }

        val initial = CbzArchive.inspect(file)
        assertEquals(listOf("vol1/cover.jpg", "vol1/page_2.webp", "vol1/page_10.png"), initial.pageNames)
        assertTrue(CbzArchive.needsSequentialPageRename(initial.pageNames))

        val renameMap = CbzArchive.planSequentialPageRenames(initial.pageNames).toMap()
        CbzArchive.writeComicInfo(
            file = file,
            comicInfo = ComicInfo(series = "Renamed", number = "1"),
            compressionLevel = -1,
            entryRenames = renameMap,
        )

        val after = CbzArchive.inspect(file)
        assertEquals(listOf("000.jpg", "001.webp", "002.png"), after.pageNames)
        assertFalse(CbzArchive.needsSequentialPageRename(after.pageNames))
        assertEquals("Renamed", after.comicInfo.series)

        ZipFile(file).use { zf ->
            val names = zf.entries().toList().map { it.name }
            assertEquals(listOf("000.jpg", "001.webp", "002.png", ComicInfoXml.FILENAME), names)
            assertArrayEquals(p0, zf.getInputStream(zf.getEntry("000.jpg")).readBytes())
            assertArrayEquals(p1, zf.getInputStream(zf.getEntry("001.webp")).readBytes())
            assertArrayEquals(p2, zf.getInputStream(zf.getEntry("002.png")).readBytes())
            assertEquals(ZipEntry.STORED, zf.getEntry("000.jpg").method)
        }
    }

    @Test
    fun writeComicInfoWithPageRenamesRawCopiesDeflatedPayloadsWithoutRecompression() {
        val file = tempFolder.newFile("raw_copy_rename_deflated.cbz")
        val p0 = ByteArray(40_000) { ((it * 31 + 7) % 19).toByte() }
        val p1 = ByteArray(40_000) { ((it * 17 + 3) % 23).toByte() }
        val p2 = ByteArray(40_000) { ((it * 13 + 5) % 29).toByte() }
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.setLevel(Deflater.BEST_SPEED)
            zos.putNextEntry(ZipEntry("vol1/").apply {
                method = ZipEntry.STORED
                size = 0L
                compressedSize = 0L
                crc = 0L
            })
            zos.closeEntry()
            listOf(
                "vol1/page_10.jpg" to p2,
                "vol1/cover.jpg" to p0,
                "vol1/page_2.jpg" to p1,
            ).forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name).apply { method = ZipEntry.DEFLATED })
                zos.write(bytes)
                zos.closeEntry()
            }
        }

        val origSizes = ZipFile(file).use { zf ->
            mapOf(
                "vol1/cover.jpg" to zf.getEntry("vol1/cover.jpg").compressedSize,
                "vol1/page_2.jpg" to zf.getEntry("vol1/page_2.jpg").compressedSize,
                "vol1/page_10.jpg" to zf.getEntry("vol1/page_10.jpg").compressedSize,
            )
        }

        val initial = CbzArchive.inspect(file)
        val renameMap = CbzArchive.planSequentialPageRenames(initial.pageNames).toMap()
        CbzArchive.writeComicInfo(
            file = file,
            comicInfo = ComicInfo(series = "RawRenamed", number = "1"),
            compressionLevel = -1,
            entryRenames = renameMap,
        )

        ZipFile(file).use { zf ->
            val names = zf.entries().toList().map { it.name }
            assertEquals(listOf("000.jpg", "001.jpg", "002.jpg", ComicInfoXml.FILENAME), names)
            assertEquals(origSizes["vol1/cover.jpg"], zf.getEntry("000.jpg").compressedSize)
            assertEquals(origSizes["vol1/page_2.jpg"], zf.getEntry("001.jpg").compressedSize)
            assertEquals(origSizes["vol1/page_10.jpg"], zf.getEntry("002.jpg").compressedSize)
            assertArrayEquals(p0, zf.getInputStream(zf.getEntry("000.jpg")).readBytes())
            assertArrayEquals(p1, zf.getInputStream(zf.getEntry("001.jpg")).readBytes())
            assertArrayEquals(p2, zf.getInputStream(zf.getEntry("002.jpg")).readBytes())
        }
    }

    @Test
    fun writeComicInfoWithAddAndRemoveImagesUsesRawCopyAndUpdatesPageCount() {
        val file = tempFolder.newFile("add_remove_pages.cbz")
        val p0 = "keep-p0".toByteArray()
        val p1 = "remove-p1".toByteArray()
        val p2 = "keep-p2".toByteArray()
        val addedCover = "new-cover-png".toByteArray()
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            listOf("000.jpg" to p0, "001.jpg" to p1, "002.jpg" to p2).forEach { (name, bytes) ->
                val e = ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = bytes.size.toLong()
                    compressedSize = bytes.size.toLong()
                    crc = CRC32().apply { update(bytes) }.value
                }
                zos.putNextEntry(e)
                zos.write(bytes)
                zos.closeEntry()
            }
        }

        // Remove 001.jpg, insert addedCover at 000.png, shift 000.jpg -> 001.jpg and 002.jpg -> 002.jpg
        val res = CbzArchive.writeComicInfo(
            file = file,
            comicInfo = ComicInfo(series = "Edited", number = "1"),
            compressionLevel = -1,
            entryRenames = mapOf("000.jpg" to "001.jpg", "002.jpg" to "002.jpg"),
            removeEntryNames = setOf("001.jpg"),
            addEntries = mapOf("000.png" to addedCover),
        )
        assertEquals(3, res.pageCount)

        val summary = CbzArchive.inspect(file)
        assertEquals(listOf("000.png", "001.jpg", "002.jpg"), summary.pageNames)
        assertEquals(3, summary.comicInfo.pageCount)
        ZipFile(file).use { zf ->
            assertEquals(ZipEntry.STORED, zf.getEntry("000.png").method)
            assertArrayEquals(addedCover, zf.getInputStream(zf.getEntry("000.png")).readBytes())
            assertArrayEquals(p0, zf.getInputStream(zf.getEntry("001.jpg")).readBytes())
            assertArrayEquals(p2, zf.getInputStream(zf.getEntry("002.jpg")).readBytes())
        }
    }

    @Test
    fun compressionStoresWebpAndInefficientExtensionsWhileDeflatingJpgPngAndComicInfo() {
        val file = tempFolder.newFile("mixed_formats.cbz")
        val payload = ByteArray(2_048) { (it % 7).toByte() }
        val entries = listOf(
            "001.jpg",
            "002.JPEG",
            "003.png",
            "004.webp",
            "005.WEBP",
            "006.gif",
            "007.avif",
            "008.heic",
            "009.jxl",
            "010.bmp",
        )

        // Start with all entries DEFLATED to also verify recompressing converts inefficient ones back to STORED
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            entries.forEach { name ->
                zos.putNextEntry(ZipEntry(name).apply { method = ZipEntry.DEFLATED })
                zos.write(payload)
                zos.closeEntry()
            }
        }

        // 1. writeComicInfo with compression level 6
        CbzArchive.writeComicInfo(
            file = file,
            comicInfo = ComicInfo(series = "Mixed", number = "1"),
            compressionLevel = 6,
            skipInefficientCompression = true,
        )

        ZipFile(file).use { zf ->
            assertEquals(ZipEntry.DEFLATED, zf.getEntry("001.jpg").method)
            assertEquals(ZipEntry.DEFLATED, zf.getEntry("002.JPEG").method)
            assertEquals(ZipEntry.DEFLATED, zf.getEntry("003.png").method)
            assertEquals(ZipEntry.DEFLATED, zf.getEntry("010.bmp").method)
            assertEquals(ZipEntry.DEFLATED, zf.getEntry(ComicInfoXml.FILENAME).method)

            assertEquals(ZipEntry.STORED, zf.getEntry("004.webp").method)
            assertEquals(ZipEntry.STORED, zf.getEntry("005.WEBP").method)
            assertEquals(ZipEntry.STORED, zf.getEntry("006.gif").method)
            assertEquals(ZipEntry.STORED, zf.getEntry("007.avif").method)
            assertEquals(ZipEntry.STORED, zf.getEntry("008.heic").method)
            assertEquals(ZipEntry.STORED, zf.getEntry("009.jxl").method)

            entries.forEach { name ->
                assertArrayEquals("Mismatch for $name", payload, zf.getInputStream(zf.getEntry(name)).readBytes())
            }
        }

        // 2. Level 0 stores images while keeping ComicInfo.xml DEFLATED (level 9), then recompressOnly(6) compresses only efficient entries + ComicInfo.xml
        CbzArchive.recompressOnly(file, compressionLevel = 0)
        ZipFile(file).use { zf ->
            assertEquals(ZipEntry.STORED, zf.getEntry("001.jpg").method)
            assertEquals(ZipEntry.STORED, zf.getEntry("004.webp").method)
            assertEquals(ZipEntry.DEFLATED, zf.getEntry(ComicInfoXml.FILENAME).method)
        }

        CbzArchive.recompressOnly(file, compressionLevel = 6, skipInefficientCompression = true)
        ZipFile(file).use { zf ->
            assertEquals(ZipEntry.DEFLATED, zf.getEntry("001.jpg").method)
            assertEquals(ZipEntry.DEFLATED, zf.getEntry("003.png").method)
            assertEquals(ZipEntry.STORED, zf.getEntry("004.webp").method)
            assertEquals(ZipEntry.STORED, zf.getEntry("006.gif").method)
            assertEquals(ZipEntry.DEFLATED, zf.getEntry(ComicInfoXml.FILENAME).method)
        }
    }

    @Test
    fun webpOnlyArchiveCompressesOnlyComicInfoXml() {
        val file = tempFolder.newFile("webp_only.cbz")
        val payload = ByteArray(1_024) { (it % 5).toByte() }
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            listOf("000.webp", "001.webp").forEach { name ->
                zos.putNextEntry(ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = payload.size.toLong()
                    compressedSize = payload.size.toLong()
                    crc = CRC32().apply { update(payload) }.value
                })
                zos.write(payload)
                zos.closeEntry()
            }
        }

        CbzArchive.writeComicInfo(
            file = file,
            comicInfo = ComicInfo(series = "WebP Book", number = "1"),
            compressionLevel = 6,
            skipInefficientCompression = true,
        )

        ZipFile(file).use { zf ->
            assertEquals(ZipEntry.STORED, zf.getEntry("000.webp").method)
            assertEquals(ZipEntry.STORED, zf.getEntry("001.webp").method)
            assertEquals(ZipEntry.DEFLATED, zf.getEntry(ComicInfoXml.FILENAME).method)
        }
        assertEquals(CbzArchive.COMPRESSION_STORE, CbzArchive.inspect(file).compressionSummary)
    }

    @Test
    fun readEntryBytesFromStreamReadsTargetEntry() {
        val file = tempFolder.newFile("stream_cover.cbz")
        val coverBytes = "COVER_IMAGE_BYTES".toByteArray()
        val page2Bytes = ByteArray(4_096) { (it % 251).toByte() }
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("000.jpg"))
            zos.write(coverBytes)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("001.jpg"))
            zos.write(page2Bytes)
            zos.closeEntry()
        }

        val readCover = file.inputStream().use { CbzArchive.readEntryBytes(it, "000.jpg") }
        val readMissing = file.inputStream().use { CbzArchive.readEntryBytes(it, "999.jpg") }

        assertEquals(coverBytes.toList(), readCover?.toList())
        assertEquals(null, readMissing)
    }

    @Test
    fun keepOriginalRawCopiesDeflatedEntriesWithoutRecompressingAndCompressesXmlAtLevel9() {
        val file = tempFolder.newFile("keep_original_raw.cbz")
        val deflatedPayload = buildString {
            repeat(800) { idx ->
                append("PAGE_LINE_")
                append(idx % 37)
                append("_COMPRESSIBLE_PATTERN_")
            }
        }.toByteArray(Charsets.UTF_8)
        val storedPayload = ByteArray(4_096) { ((it * 31) and 0xFF).toByte() }
        val bakXmlPayload = ("<ComicInfo><Series>Backup</Series><Summary>" + "bak_text_".repeat(80) + "</Summary></ComicInfo>")
            .toByteArray(Charsets.UTF_8)

        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.setLevel(Deflater.BEST_SPEED)
            zos.putNextEntry(ZipEntry("001.jpg").apply { method = ZipEntry.DEFLATED })
            zos.write(deflatedPayload)
            zos.closeEntry()

            val storedEntry = ZipEntry("002.jpg").apply {
                method = ZipEntry.STORED
                size = storedPayload.size.toLong()
                compressedSize = storedPayload.size.toLong()
                crc = CRC32().apply { update(storedPayload) }.value
            }
            zos.putNextEntry(storedEntry)
            zos.write(storedPayload)
            zos.closeEntry()

            val bakEntry = ZipEntry("${ComicInfoXml.FILENAME}.bak").apply {
                method = ZipEntry.STORED
                size = bakXmlPayload.size.toLong()
                compressedSize = bakXmlPayload.size.toLong()
                crc = CRC32().apply { update(bakXmlPayload) }.value
            }
            zos.putNextEntry(bakEntry)
            zos.write(bakXmlPayload)
            zos.closeEntry()
        }

        val originalDeflatedCompressedSize = ZipFile(file).use { it.getEntry("001.jpg").compressedSize }
        val level9DeflatedSize = RawZipRewriter.deflateRaw(deflatedPayload, Deflater.BEST_COMPRESSION).size.toLong()
        assertTrue(
            "Level 1 ($originalDeflatedCompressedSize) should differ from level 9 ($level9DeflatedSize)",
            originalDeflatedCompressedSize != level9DeflatedSize,
        )

        val info = ComicInfo(
            series = "Raw Copy Series",
            number = "1",
            summary = "Repeated summary text ".repeat(40),
        )
        CbzArchive.writeComicInfo(file, info, compressionLevel = -1)

        val expectedBakLevel9 = RawZipRewriter.deflateRaw(bakXmlPayload, Deflater.BEST_COMPRESSION).size.toLong()
        ZipFile(file).use { zf ->
            val e1 = zf.getEntry("001.jpg")
            assertEquals(ZipEntry.DEFLATED, e1.method)
            assertEquals(originalDeflatedCompressedSize, e1.compressedSize)
            assertArrayEquals(deflatedPayload, zf.getInputStream(e1).readBytes())

            val e2 = zf.getEntry("002.jpg")
            assertEquals(ZipEntry.STORED, e2.method)
            assertArrayEquals(storedPayload, zf.getInputStream(e2).readBytes())

            val bakEntry = zf.getEntry("${ComicInfoXml.FILENAME}.bak")
            assertEquals(ZipEntry.DEFLATED, bakEntry.method)
            assertEquals(expectedBakLevel9, bakEntry.compressedSize)
            assertArrayEquals(bakXmlPayload, zf.getInputStream(bakEntry).readBytes())

            val xmlEntry = zf.getEntry(ComicInfoXml.FILENAME)
            assertEquals(ZipEntry.DEFLATED, xmlEntry.method)
            val xmlBytes = zf.getInputStream(xmlEntry).readBytes()
            val expectedXmlLevel9 = RawZipRewriter.deflateRaw(xmlBytes, Deflater.BEST_COMPRESSION).size.toLong()
            assertEquals(expectedXmlLevel9, xmlEntry.compressedSize)
        }

        // Level 0 (Store) must also keep ComicInfo.xml.bak compressed at level 9
        CbzArchive.recompressOnly(file, compressionLevel = 0)
        ZipFile(file).use { zf ->
            assertEquals(ZipEntry.STORED, zf.getEntry("001.jpg").method)
            val bakEntry = zf.getEntry("${ComicInfoXml.FILENAME}.bak")
            assertEquals(ZipEntry.DEFLATED, bakEntry.method)
            assertEquals(expectedBakLevel9, bakEntry.compressedSize)
            assertArrayEquals(bakXmlPayload, zf.getInputStream(bakEntry).readBytes())
        }
    }

    @Test
    fun smartCompareCompressesInefficientFormatsOnlyWhenSmallerAndRespectsSkipToggle() {
        val file = tempFolder.newFile("inefficient_smart_compare.cbz")
        val compressibleWebp = ByteArray(2_048) { (it % 7).toByte() }
        // High-entropy payload that Deflate cannot shrink (compressed size >= raw size)
        val rng = java.util.Random(42L)
        val incompressibleWebp = ByteArray(2_048).also { rng.nextBytes(it) }
        assertTrue(
            RawZipRewriter.deflateRaw(incompressibleWebp, 6).size >= incompressibleWebp.size,
        )
        assertTrue(
            RawZipRewriter.deflateRaw(compressibleWebp, 6).size < compressibleWebp.size,
        )

        ZipOutputStream(FileOutputStream(file)).use { zos ->
            listOf(
                "001_compressible.webp" to compressibleWebp,
                "002_incompressible.webp" to incompressibleWebp,
            ).forEach { (name, data) ->
                val entry = ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = data.size.toLong()
                    compressedSize = data.size.toLong()
                    crc = CRC32().apply { update(data) }.value
                }
                zos.putNextEntry(entry)
                zos.write(data)
                zos.closeEntry()
            }
        }

        // Default (skipInefficientCompression = false): pick smaller of DEFLATED vs STORED per entry
        CbzArchive.recompressOnly(file, compressionLevel = 6, skipInefficientCompression = false)
        ZipFile(file).use { zf ->
            val e1 = zf.getEntry("001_compressible.webp")
            assertEquals(ZipEntry.DEFLATED, e1.method)
            assertTrue(e1.compressedSize < compressibleWebp.size.toLong())
            assertArrayEquals(compressibleWebp, zf.getInputStream(e1).readBytes())

            val e2 = zf.getEntry("002_incompressible.webp")
            assertEquals(ZipEntry.STORED, e2.method)
            assertArrayEquals(incompressibleWebp, zf.getInputStream(e2).readBytes())
        }

        // Toggle ON (skipInefficientCompression = true): skip trial compression and store both immediately
        CbzArchive.recompressOnly(file, compressionLevel = 6, skipInefficientCompression = true)
        ZipFile(file).use { zf ->
            assertEquals(ZipEntry.STORED, zf.getEntry("001_compressible.webp").method)
            assertEquals(ZipEntry.STORED, zf.getEntry("002_incompressible.webp").method)
            assertArrayEquals(compressibleWebp, zf.getInputStream(zf.getEntry("001_compressible.webp")).readBytes())
            assertArrayEquals(incompressibleWebp, zf.getInputStream(zf.getEntry("002_incompressible.webp")).readBytes())
        }
    }

    @Test
    fun legacyCp949ZipEntryNamesAreInspectedAndUpdatedWithoutMalformedError() {
        val file = tempFolder.newFile("cp949_korean.cbz")
        val ms949 = java.nio.charset.Charset.forName("MS949")
        val imgBytes = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        ZipOutputStream(FileOutputStream(file), ms949).use { zos ->
            zos.putNextEntry(ZipEntry("표지_01권.jpg"))
            zos.write(imgBytes)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("본문_02쪽.png"))
            zos.write(imgBytes)
            zos.closeEntry()
        }

        val summary = CbzArchive.inspect(file)
        assertEquals(2, summary.pageNames.size)
        assertTrue(summary.pageNames.contains("표지_01권.jpg"))
        assertArrayEquals(imgBytes, CbzArchive.readEntryBytes(file, "표지_01권.jpg"))

        // Write ComicInfo.xml in keep-original mode and verify archive remains readable
        CbzArchive.writeComicInfo(file, ComicInfo(series = "한글 테스트", number = "1"), compressionLevel = -1)
        val after = CbzArchive.inspect(file)
        assertTrue(after.hasComicInfo)
        assertEquals("한글 테스트", after.comicInfo.series)
        assertEquals(2, after.pageNames.size)
    }

    @Test
    fun modernImageFormatsAreRecognizedInArchiveAndExternalImporter() {
        val file = tempFolder.newFile("modern_formats.cbz")
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            listOf("001.avif", "002.heic", "003.heif", "004.jxl", "005.jp2", "006.j2k").forEach { name ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(byteArrayOf(0x10, 0x20, 0x30))
                zos.closeEntry()
            }
        }

        val summary = CbzArchive.inspect(file)
        assertEquals(6, summary.pageNames.size)
        assertTrue(ExternalFolderImporter.isSupportedImageFilename("001.avif"))
        assertTrue(ExternalFolderImporter.isSupportedImageFilename("004.jxl"))
        assertTrue(ExternalFolderImporter.isSupportedImageFilename("006.j2k"))
    }

    @Test
    fun nestedComicInfoIsReadPromotedToRootWithoutDuplicatesAndRemovedCleanly() {
        val file = tempFolder.newFile("nested_xml.cbz")
        val nestedXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <ComicInfo>
              <Series>Nested Series</Series>
              <CustomTag>KeepMe</CustomTag>
            </ComicInfo>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("01권/001.jpg"))
            zos.write(byteArrayOf(1, 2, 3))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("01권/ComicInfo.xml"))
            zos.write(nestedXml)
            zos.closeEntry()
        }

        val inspected = CbzArchive.inspect(file)
        assertTrue(inspected.hasComicInfo)
        assertEquals("Nested Series", inspected.comicInfo.series)

        // Updating tags should promote ComicInfo.xml to root, preserve CustomTag, and remove nested duplicate
        CbzArchive.writeComicInfo(file, inspected.comicInfo.copy(number = "1"), compressionLevel = -1)
        ZipFile(file).use { zf ->
            val xmlEntries = java.util.Collections.list(zf.entries()).filter { CbzArchive.isAnyComicInfo(it.name) }
            assertEquals(1, xmlEntries.size)
            assertEquals("ComicInfo.xml", xmlEntries.single().name)
            val xmlText = zf.getInputStream(xmlEntries.single()).readBytes().toString(Charsets.UTF_8)
            assertTrue(xmlText.contains("<CustomTag>KeepMe</CustomTag>"))
            assertTrue(xmlText.contains("<Number>1</Number>"))
        }

        // Removing tags should delete ComicInfo.xml cleanly
        CbzArchive.removeComicInfo(file, compressionLevel = -1)
        val removed = CbzArchive.inspect(file)
        assertFalse(removed.hasComicInfo)
    }

    @Test
    fun keepOriginalWithAddEntriesCompressionCompressesOnlyAddedImagesAndRespectsSkipToggle() {
        val file = tempFolder.newFile("keep_original_add_compress.cbz")
        val existingStored = ByteArray(2_048) { (it % 11).toByte() }
        val existingDeflated = ("EXISTING_PAGE_DATA_".repeat(200)).toByteArray(Charsets.UTF_8)

        ZipOutputStream(FileOutputStream(file)).use { zos ->
            val storedEntry = ZipEntry("000.jpg").apply {
                method = ZipEntry.STORED
                size = existingStored.size.toLong()
                compressedSize = existingStored.size.toLong()
                crc = CRC32().apply { update(existingStored) }.value
            }
            zos.putNextEntry(storedEntry)
            zos.write(existingStored)
            zos.closeEntry()

            zos.setLevel(Deflater.BEST_SPEED)
            zos.putNextEntry(ZipEntry("001.jpg").apply { method = ZipEntry.DEFLATED })
            zos.write(existingDeflated)
            zos.closeEntry()
        }

        val originalDeflatedSize = ZipFile(file).use { it.getEntry("001.jpg").compressedSize }
        val addedJpg = ("NEW_ADDED_JPG_PAYLOAD_".repeat(120)).toByteArray(Charsets.UTF_8)
        val addedWebp = ByteArray(1_024) { (it % 5).toByte() }

        CbzArchive.writeComicInfo(
            file = file,
            comicInfo = ComicInfo(series = "Add Compress Test", number = "1"),
            compressionLevel = -1,
            addEntries = mapOf(
                "002.jpg" to addedJpg,
                "003.webp" to addedWebp,
            ),
            addEntriesCompressionLevel = 6,
            skipInefficientCompression = true,
        )

        ZipFile(file).use { zf ->
            assertEquals(ZipEntry.STORED, zf.getEntry("000.jpg").method)
            assertArrayEquals(existingStored, zf.getInputStream(zf.getEntry("000.jpg")).readBytes())

            val e1 = zf.getEntry("001.jpg")
            assertEquals(ZipEntry.DEFLATED, e1.method)
            assertEquals(originalDeflatedSize, e1.compressedSize)

            val e2 = zf.getEntry("002.jpg")
            assertEquals(ZipEntry.DEFLATED, e2.method)
            assertArrayEquals(addedJpg, zf.getInputStream(e2).readBytes())

            val e3 = zf.getEntry("003.webp")
            assertEquals(ZipEntry.STORED, e3.method)
            assertArrayEquals(addedWebp, zf.getInputStream(e3).readBytes())
        }

        val addedStoredJpg = ("STORED_WHEN_OFF_".repeat(80)).toByteArray(Charsets.UTF_8)
        CbzArchive.writeComicInfo(
            file = file,
            comicInfo = ComicInfo(series = "Add Compress Test", number = "1"),
            compressionLevel = -1,
            addEntries = mapOf("004.jpg" to addedStoredJpg),
            addEntriesCompressionLevel = 0,
        )
        ZipFile(file).use { zf ->
            val e4 = zf.getEntry("004.jpg")
            assertEquals(ZipEntry.STORED, e4.method)
            assertArrayEquals(addedStoredJpg, zf.getInputStream(e4).readBytes())
        }
    }

    @Test
    fun insertAddedImageAtFrontAndReorderPreservesAllExistingPagesInBothRawAndRecompressModes() {
        val file = tempFolder.newFile("insert_and_reorder.cbz")
        val p0 = "ORIG_PAGE_0".toByteArray(Charsets.UTF_8)
        val p1 = "ORIG_PAGE_1".toByteArray(Charsets.UTF_8)
        val p2 = "ORIG_PAGE_2".toByteArray(Charsets.UTF_8)
        val newCover = "NEW_COVER_IMAGE".toByteArray(Charsets.UTF_8)
        val newMiddle = "NEW_MIDDLE_IMAGE".toByteArray(Charsets.UTF_8)

        ZipOutputStream(FileOutputStream(file)).use { zos ->
            listOf("000.jpg" to p0, "001.jpg" to p1, "002.jpg" to p2).forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }

        // 1) RawZipRewriter (-1): insert newCover at index 0, shifting 000->001, 001->002, 002->003
        CbzArchive.writeComicInfo(
            file = file,
            comicInfo = ComicInfo(series = "Insert Test", number = "1"),
            compressionLevel = -1,
            entryRenames = mapOf(
                "000.jpg" to "001.jpg",
                "001.jpg" to "002.jpg",
                "002.jpg" to "003.jpg",
            ),
            addEntries = mapOf("000.jpg" to newCover),
        )

        val afterRaw = CbzArchive.inspect(file)
        assertEquals(listOf("000.jpg", "001.jpg", "002.jpg", "003.jpg"), afterRaw.pageNames)
        assertArrayEquals(newCover, CbzArchive.readEntryBytes(file, "000.jpg"))
        assertArrayEquals(p0, CbzArchive.readEntryBytes(file, "001.jpg"))
        assertArrayEquals(p1, CbzArchive.readEntryBytes(file, "002.jpg"))
        assertArrayEquals(p2, CbzArchive.readEntryBytes(file, "003.jpg"))

        // 2) ZipOutputStream (level 6): insert newMiddle at index 1, shifting 001->002, 002->003, 003->004
        CbzArchive.writeComicInfo(
            file = file,
            comicInfo = ComicInfo(series = "Insert Test", number = "1"),
            compressionLevel = 6,
            entryRenames = mapOf(
                "000.jpg" to "000.jpg",
                "001.jpg" to "002.jpg",
                "002.jpg" to "003.jpg",
                "003.jpg" to "004.jpg",
            ),
            addEntries = mapOf("001.jpg" to newMiddle),
        )

        val afterRecompress = CbzArchive.inspect(file)
        assertEquals(listOf("000.jpg", "001.jpg", "002.jpg", "003.jpg", "004.jpg"), afterRecompress.pageNames)
        assertArrayEquals(newCover, CbzArchive.readEntryBytes(file, "000.jpg"))
        assertArrayEquals(newMiddle, CbzArchive.readEntryBytes(file, "001.jpg"))
        assertArrayEquals(p0, CbzArchive.readEntryBytes(file, "002.jpg"))
        assertArrayEquals(p1, CbzArchive.readEntryBytes(file, "003.jpg"))
        assertArrayEquals(p2, CbzArchive.readEntryBytes(file, "004.jpg"))
    }
}
