package com.cbztagger.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

class ExternalFolderImporterTest {

    @Test
    fun planImageEntriesPreservesOriginalFilenamesInNaturalOrder() {
        val rawNames = listOf(
            "page_10.jpg",
            "page_2.jpg",
            "cover.png",
            "page_1.webp",
            "ComicInfo.xml",
            ".nomedia",
            "readme.txt",
        )

        val planned = ExternalFolderImporter.planImageEntries(rawNames) { it }
        assertEquals(
            listOf(
                "cover.png",
                "page_1.webp",
                "page_2.jpg",
                "page_10.jpg",
            ),
            planned.map { it.targetEntryName },
        )
        assertEquals(planned.map { it.originalName }, planned.map { it.targetEntryName })
    }

    @Test
    fun planImageEntriesSequentialRenameNumbersInNaturalOrderFromZero() {
        val rawNames = listOf(
            "page_10.jpg",
            "page_2.jpg",
            "cover.png",
            "page_1.webp",
            "ComicInfo.xml",
            ".nomedia",
            "readme.txt",
        )

        val planned = ExternalFolderImporter.planImageEntries(rawNames, sequentialRename = true) { it }
        assertEquals(
            listOf(
                "000.png",
                "001.webp",
                "002.jpg",
                "003.jpg",
            ),
            planned.map { it.targetEntryName },
        )
        assertEquals(
            listOf("cover.png", "page_1.webp", "page_2.jpg", "page_10.jpg"),
            planned.map { it.originalName },
        )
    }

    @Test
    fun planImageEntriesSequentialRenameExpandsPaddingOver1000Images() {
        val rawNames = (1..1005).map { "img_$it.jpg" }.reversed()
        val planned = ExternalFolderImporter.planImageEntries(rawNames, sequentialRename = true) { it }
        assertEquals(1005, planned.size)
        assertEquals("0000.jpg", planned.first().targetEntryName)
        assertEquals("img_1.jpg", planned.first().originalName)
        assertEquals("1004.jpg", planned.last().targetEntryName)
        assertEquals("img_1005.jpg", planned.last().originalName)
    }

    @Test
    fun cleanFilenameAndUniqueCbzReservation() {
        assertEquals("My Comic Vol 1", ExternalFolderImporter.cleanFilename("  My Comic Vol 1. "))
        assertEquals("volume1", ExternalFolderImporter.cleanFilename("volume:1/*?"))
        assertEquals("comic", ExternalFolderImporter.cleanFilename("..."))

        val existing = setOf("vol1.cbz", "vol1_1.cbz")
        assertEquals("vol1_2.cbz", ExternalFolderImporter.uniqueCbzFilename("vol1", existing))
        assertEquals("vol2.cbz", ExternalFolderImporter.uniqueCbzFilename("vol2", existing))
    }

    @Test
    fun packEntriesToStoredCbzWithoutXmlCreatesPureStoredArchive() {
        val tempDir = Files.createTempDirectory("external_folder_import_test").toFile()
        try {
            val srcDir = File(tempDir, "Sample Comic").apply { mkdirs() }
            val img1 = File(srcDir, "001.jpg").apply { writeBytes("page-1-bytes".repeat(50).toByteArray()) }
            val img2 = File(srcDir, "002.webp").apply { writeBytes("page-2-bytes".repeat(50).toByteArray()) }
            val img10 = File(srcDir, "010.png").apply { writeBytes("page-10-bytes".repeat(50).toByteArray()) }

            val planned = ExternalFolderImporter.planImageEntries(listOf(img10, img1, img2)) { it.name }
            val cbzFile = File(tempDir, "Sample Comic.cbz")

            ExternalFolderImporter.packEntriesToStoredCbz(
                entries = planned,
                comicInfoXmlBytes = null,
                outputFile = cbzFile,
                scratchDir = tempDir,
                openStream = { it.inputStream() },
            )

            ZipFile(cbzFile).use { zf ->
                val entries = zf.entries().toList()
                assertEquals(listOf("001.jpg", "002.webp", "010.png"), entries.map { it.name })
                assertTrue(entries.all { it.method == ZipEntry.STORED })
            }

            val summary = CbzArchive.inspect(cbzFile)
            assertFalse(summary.hasComicInfo)
            assertEquals(3, summary.pageNames.size)
            assertEquals(CbzArchive.COMPRESSION_STORE, summary.compressionSummary)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun packEntriesToStoredCbzPreservesExistingComicInfoXml() {
        val tempDir = Files.createTempDirectory("external_folder_xml_test").toFile()
        try {
            val srcDir = File(tempDir, "ExistingXmlBook").apply { mkdirs() }
            val img1 = File(srcDir, "p1.jpg").apply { writeBytes("img-bytes".repeat(40).toByteArray()) }
            val xmlBytes = ComicInfoXml.serialize(ComicInfo(series = "테스트 시리즈", number = "1"))

            val planned = ExternalFolderImporter.planImageEntries(listOf(img1)) { it.name }
            val cbzFile = File(tempDir, "ExistingXmlBook.cbz")

            ExternalFolderImporter.packEntriesToStoredCbz(
                entries = planned,
                comicInfoXmlBytes = xmlBytes,
                outputFile = cbzFile,
                scratchDir = tempDir,
                openStream = { it.inputStream() },
            )

            val summary = CbzArchive.inspect(cbzFile)
            assertTrue(summary.hasComicInfo)
            assertEquals("테스트 시리즈", summary.comicInfo.series)
            assertEquals("1", summary.comicInfo.number)
            assertEquals("", summary.comicInfo.notes)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun planImageEntriesPreservesNestedChapterSubfolderStructure() {
        val rawPaths = listOf(
            "2장/002.jpg",
            "1장/010.jpg",
            "1장/001.jpg",
            "2장/001.jpg",
            "10장/001.png",
            "1장/ComicInfo.xml",
        )

        val preserved = ExternalFolderImporter.planImageEntries(rawPaths, sequentialRename = false) { it }
        assertEquals(
            listOf(
                "1장/001.jpg",
                "1장/010.jpg",
                "2장/001.jpg",
                "2장/002.jpg",
                "10장/001.png",
            ),
            preserved.map { it.targetEntryName },
        )

        val sequential = ExternalFolderImporter.planImageEntries(rawPaths, sequentialRename = true) { it }
        assertEquals(
            listOf(
                "1장/000.jpg",
                "1장/001.jpg",
                "2장/000.jpg",
                "2장/001.jpg",
                "10장/000.png",
            ),
            sequential.map { it.targetEntryName },
        )
    }

    @Test
    fun planComicInfoEntriesPromotesLatestAndBacksUpOthers() {
        data class FakeXml(val path: String, val mtime: Long, val bytes: ByteArray)

        val tempDir = Files.createTempDirectory("external_multi_xml_test").toFile()
        try {
            val ch1Xml = FakeXml("1장/ComicInfo.xml", 1000L, ComicInfoXml.serialize(ComicInfo(series = "구버전1")))
            val rootXml = FakeXml("ComicInfo.xml", 2000L, ComicInfoXml.serialize(ComicInfo(series = "루트구버전")))
            val ch2Xml = FakeXml("2장/ComicInfo.xml", 3000L, ComicInfoXml.serialize(ComicInfo(series = "최신버전")))
            val img = FakeXml("1장/001.jpg", 1500L, "img-data".repeat(20).toByteArray())

            val all = listOf(ch1Xml, rootXml, ch2Xml, img)
            val xmlSelection = ExternalFolderImporter.planComicInfoEntries(
                items = all,
                pathSelector = { it.path },
                lastModifiedSelector = { it.mtime },
            )

            assertEquals(ch2Xml, xmlSelection.primaryXml)
            assertEquals(
                listOf("1장/ComicInfo.xml.bak", "ComicInfo.xml.bak"),
                xmlSelection.backupEntries.map { it.targetEntryName },
            )

            val plannedImages = ExternalFolderImporter.planImageEntries(all) { it.path }
            val cbzFile = File(tempDir, "MultiXmlComic.cbz")
            ExternalFolderImporter.packEntriesToStoredCbz(
                entries = plannedImages,
                comicInfoXmlBytes = xmlSelection.primaryXml!!.bytes,
                outputFile = cbzFile,
                scratchDir = tempDir,
                openStream = { it.bytes.inputStream() },
                extraEntries = xmlSelection.backupEntries,
            )

            ZipFile(cbzFile).use { zf ->
                val names = zf.entries().toList().map { it.name }
                assertEquals(
                    listOf("1장/001.jpg", "1장/ComicInfo.xml.bak", "ComicInfo.xml.bak", "ComicInfo.xml"),
                    names,
                )
                assertEquals(ZipEntry.STORED, zf.getEntry("1장/001.jpg").method)

                for (xmlName in listOf("1장/ComicInfo.xml.bak", "ComicInfo.xml.bak", "ComicInfo.xml")) {
                    val entry = zf.getEntry(xmlName)
                    assertEquals(ZipEntry.DEFLATED, entry.method)
                    val rawBytes = zf.getInputStream(entry).readBytes()
                    val expectedLevel9 = RawZipRewriter.deflateRaw(rawBytes, Deflater.BEST_COMPRESSION).size.toLong()
                    assertEquals(expectedLevel9, entry.compressedSize)
                }
            }

            val summary = CbzArchive.inspect(cbzFile)
            assertTrue(summary.hasComicInfo)
            assertEquals("최신버전", summary.comicInfo.series)
            assertEquals(listOf("1장/001.jpg"), summary.pageNames)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
