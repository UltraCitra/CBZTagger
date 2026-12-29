package com.cbztagger.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CbzIntegrityCheckerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun healthyArchivePassesQuickAndDeepChecks() {
        val file = tempFolder.newFile("healthy.cbz")
        val imgBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        val xmlBytes = ComicInfoXml.serialize(
            ComicInfo(series = "Healthy", number = "1", pageCount = 2),
        )
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("000.jpg"))
            zos.write(imgBytes)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("001.jpg"))
            zos.write(imgBytes)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry(ComicInfoXml.FILENAME))
            zos.write(xmlBytes)
            zos.closeEntry()
        }

        assertTrue(CbzIntegrityChecker.inspectFile(file, IntegrityCheckMode.QUICK).isEmpty())
        assertTrue(
            CbzIntegrityChecker.inspectFile(file, IntegrityCheckMode.DEEP) { bytes ->
                bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
            }.isEmpty(),
        )
    }

    @Test
    fun nonZipFileReportsCorruptArchive() {
        val file = tempFolder.newFile("fake_rar.cbz")
        file.writeBytes("Rar!\u001A\u0007\u0000not_a_zip".toByteArray(Charsets.UTF_8))

        val issues = CbzIntegrityChecker.inspectFile(file, IntegrityCheckMode.QUICK)
        assertEquals(listOf(IntegrityIssueCode.CORRUPT_ARCHIVE), issues.map { it.code })
    }

    @Test
    fun emptyArchiveAndZeroByteImagesAreDetected() {
        val emptyFile = tempFolder.newFile("no_images.cbz")
        ZipOutputStream(FileOutputStream(emptyFile)).use { zos ->
            zos.putNextEntry(ZipEntry("readme.txt"))
            zos.write("hello".toByteArray())
            zos.closeEntry()
        }
        val emptyIssues = CbzIntegrityChecker.inspectFile(emptyFile, IntegrityCheckMode.QUICK)
        assertTrue(emptyIssues.any { it.code == IntegrityIssueCode.EMPTY_ARCHIVE })

        val zeroImgFile = tempFolder.newFile("zero_img.cbz")
        ZipOutputStream(FileOutputStream(zeroImgFile)).use { zos ->
            zos.putNextEntry(ZipEntry("000.jpg"))
            zos.write(byteArrayOf(1, 2, 3))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("001.jpg"))
            zos.closeEntry()
        }
        val zeroIssues = CbzIntegrityChecker.inspectFile(zeroImgFile, IntegrityCheckMode.QUICK)
        assertTrue(zeroIssues.any { it.code == IntegrityIssueCode.ZERO_BYTE_IMAGE && it.detail == "001.jpg" })
    }

    @Test
    fun invalidXmlNestedXmlAndPageCountMismatchAreDetected() {
        val brokenXmlFile = tempFolder.newFile("broken_xml.cbz")
        ZipOutputStream(FileOutputStream(brokenXmlFile)).use { zos ->
            zos.putNextEntry(ZipEntry("000.jpg"))
            zos.write(byteArrayOf(1, 2, 3))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry(ComicInfoXml.FILENAME))
            zos.write("<ComicInfo><Series>Unclosed".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        val brokenIssues = CbzIntegrityChecker.inspectFile(brokenXmlFile, IntegrityCheckMode.QUICK)
        assertTrue(brokenIssues.any { it.code == IntegrityIssueCode.INVALID_COMIC_INFO_XML })

        val nestedMismatchFile = tempFolder.newFile("nested_mismatch.cbz")
        val xmlBytes = ComicInfoXml.serialize(
            ComicInfo(series = "Nested", number = "1", pageCount = 10),
        )
        ZipOutputStream(FileOutputStream(nestedMismatchFile)).use { zos ->
            zos.putNextEntry(ZipEntry("vol1/000.jpg"))
            zos.write(byteArrayOf(1, 2, 3))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("vol1/ComicInfo.xml"))
            zos.write(xmlBytes)
            zos.closeEntry()
        }
        val nestedIssues = CbzIntegrityChecker.inspectFile(nestedMismatchFile, IntegrityCheckMode.QUICK)
        assertTrue(nestedIssues.any { it.code == IntegrityIssueCode.NESTED_OR_DUPLICATE_COMIC_INFO })
        assertTrue(nestedIssues.any { it.code == IntegrityIssueCode.PAGE_COUNT_MISMATCH })
    }

    @Test
    fun deepCheckDetectsCorruptImages() {
        val file = tempFolder.newFile("corrupt_img.cbz")
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("000.jpg"))
            zos.write("<html>404 Not Found</html>".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        // Quick check does not decode images
        assertTrue(CbzIntegrityChecker.inspectFile(file, IntegrityCheckMode.QUICK).isEmpty())

        // Deep check flags invalid image bytes via validator
        val deepIssues = CbzIntegrityChecker.inspectFile(file, IntegrityCheckMode.DEEP) { bytes ->
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
        }
        assertEquals(listOf(IntegrityIssueCode.CORRUPT_IMAGE), deepIssues.map { it.code })
    }

    @Test
    fun detectsCaseInsensitiveDuplicateRootComicInfo() {
        val file = tempFolder.newFile("dup_root_xml.cbz")
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("000.jpg"))
            zos.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("ComicInfo.xml"))
            zos.write("<ComicInfo><Series>A</Series></ComicInfo>".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("comicinfo.xml"))
            zos.write("<ComicInfo><Series>B</Series></ComicInfo>".toByteArray())
            zos.closeEntry()
        }
        val issues = CbzIntegrityChecker.inspectFile(file, IntegrityCheckMode.QUICK)
        assertTrue(issues.any { it.code == IntegrityIssueCode.DUPLICATE_ENTRY })
        assertTrue(issues.any { it.code == IntegrityIssueCode.NESTED_OR_DUPLICATE_COMIC_INFO })
    }
}
