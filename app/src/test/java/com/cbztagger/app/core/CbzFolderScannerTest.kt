package com.cbztagger.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CbzFolderScannerTest {

    @Test
    fun collectRecursively_findsNestedSubfoldersAndSkipsHiddenAndNonCbz() {
        val tree = mapOf(
            "root" to listOf(
                FolderEntry("f_root_2", "root_10.cbz", false),
                FolderEntry("f_root_1", "root_2.ZIP", false),
                FolderEntry("f_txt", "readme.txt", false),
                FolderEntry("f_hidden", ".secret.cbz", false),
                FolderEntry("d_hidden", ".thumbnails", true),
                FolderEntry("d_b", "SeriesB", true),
                FolderEntry("d_a", "SeriesA", true),
            ),
            "d_hidden" to listOf(
                FolderEntry("f_h1", "ignored.cbz", false),
            ),
            "d_a" to listOf(
                FolderEntry("f_a1", "vol1.cbz", false),
                FolderEntry("d_a_sub", "Extras", true),
            ),
            "d_a_sub" to listOf(
                FolderEntry("f_a_sub1", "extra.CBZ", false),
            ),
            "d_b" to listOf(
                FolderEntry("f_b1", "b1.cbz", false),
            ),
        )

        val result = CbzFolderScanner.collectRecursively("root") { tree[it].orEmpty() }

        assertEquals(
            listOf(
                DiscoveredCbzFile("f_root_1", "root_2.ZIP", "root", ""),
                DiscoveredCbzFile("f_root_2", "root_10.cbz", "root", ""),
                DiscoveredCbzFile("f_a1", "vol1.cbz", "d_a", "SeriesA"),
                DiscoveredCbzFile("f_b1", "b1.cbz", "d_b", "SeriesB"),
                DiscoveredCbzFile("f_a_sub1", "extra.CBZ", "d_a_sub", "SeriesA/Extras"),
            ),
            result,
        )
    }

    @Test
    fun collectRecursively_guardsAgainstCyclesAndUnreadableSubdirs() {
        val result = CbzFolderScanner.collectRecursively("root") { dirId ->
            when (dirId) {
                "root" -> listOf(
                    FolderEntry("d_cycle", "Loop", true),
                    FolderEntry("d_broken", "Broken", true),
                    FolderEntry("d_ok", "Valid", true),
                )
                "d_cycle" -> listOf(
                    FolderEntry("root", "BackToRoot", true),
                    FolderEntry("f_cycle", "loop_book.cbz", false),
                )
                "d_broken" -> throw SecurityException("Permission denied")
                "d_ok" -> listOf(
                    FolderEntry("f_ok", "valid_book.cbz", false),
                )
                else -> emptyList()
            }
        }

        assertEquals(
            listOf("loop_book.cbz", "valid_book.cbz"),
            result.map { it.name },
        )
    }
}
