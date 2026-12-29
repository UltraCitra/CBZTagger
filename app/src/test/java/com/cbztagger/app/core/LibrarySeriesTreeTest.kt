package com.cbztagger.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySeriesTreeTest {

    private data class DummyBook(
        val name: String,
        val series: String,
        val number: String = "",
        val volume: Int? = null,
    )

    private val bookCmp = LibrarySeriesTree.seriesBookComparator<DummyBook>(
        numberSelector = { it.number },
        volumeSelector = { it.volume },
        nameSelector = { it.name },
    )

    @Test
    fun hasAnySeriesIgnoresBlankValues() {
        assertFalse(LibrarySeriesTree.hasAnySeries(listOf(DummyBook("a.cbz", ""), DummyBook("b.cbz", "   "))) { it.series })
        assertTrue(LibrarySeriesTree.hasAnySeries(listOf(DummyBook("a.cbz", ""), DummyBook("b.cbz", "One Piece"))) { it.series })
    }

    @Test
    fun buildGroupsSortsSeriesNaturallyAndOrdersBooksByNumber() {
        val books = listOf(
            DummyBook("vol10.cbz", "시리즈 B", number = "10"),
            DummyBook("vol2.cbz", "시리즈 B", number = "2"),
            DummyBook("vol1.5.cbz", "시리즈 B", number = "1.5"),
            DummyBook("vol1.cbz", " 시리즈 B ", number = "1"),
            DummyBook("no_series.cbz", ""),
            DummyBook("alpha.cbz", "시리즈 A", number = "1"),
        )

        val groups = LibrarySeriesTree.buildGroups(books, { it.series }, bookCmp)
        assertEquals(listOf("시리즈 A", "시리즈 B"), groups.map { it.seriesName })
        assertEquals(1, groups[0].bookCount)
        assertEquals(listOf("1", "1.5", "2", "10"), groups[1].books.map { it.number })

        val withUnassigned = LibrarySeriesTree.buildGroups(
            items = books,
            seriesSelector = { it.series },
            bookComparator = bookCmp,
            includeUnassigned = true,
        )
        assertEquals(3, withUnassigned.size)
        assertTrue(withUnassigned[0].isUnassigned)
        assertEquals(LibrarySeriesTree.UNASSIGNED_SERIES_KEY, withUnassigned[0].seriesName)
        assertEquals(listOf("no_series.cbz"), withUnassigned[0].books.map { it.name })
        assertEquals(listOf("시리즈 A", "시리즈 B"), withUnassigned.drop(1).map { it.seriesName })
    }

    @Test
    fun computeSequentialNumbersHandlesHalfVolumesCleanly() {
        assertEquals(
            listOf("1", "2", "3"),
            LibrarySeriesTree.computeSequentialNumbers(listOf(false, false, false)),
        )
        assertEquals(
            listOf("1", "2", "2.5", "3"),
            LibrarySeriesTree.computeSequentialNumbers(listOf(false, false, true, false)),
        )
        assertEquals(
            listOf("0.5", "1", "2"),
            LibrarySeriesTree.computeSequentialNumbers(listOf(true, false, false)),
        )
        assertEquals(
            listOf("1", "1.1", "1.2", "2"),
            LibrarySeriesTree.computeSequentialNumbers(listOf(false, true, true, false)),
        )
        assertEquals(
            listOf("0.1", "0.2", "1"),
            LibrarySeriesTree.computeSequentialNumbers(listOf(true, true, false)),
        )
        assertEquals(
            listOf("30", "30.5", "31", "31.1", "31.2", "32"),
            LibrarySeriesTree.computeSequentialNumbers(listOf(false, true, false, true, true, false), startNumber = 30),
        )
        assertEquals(30, LibrarySeriesTree.detectInitialStartNumber(listOf("30", "31", "32")))
        assertEquals(30, LibrarySeriesTree.detectInitialStartNumber(listOf("29.5", "30", "31")))
        assertEquals(1, LibrarySeriesTree.detectInitialStartNumber(listOf("", "0.5")))

        val dups = LibrarySeriesTree.duplicateNumberCounts(
            listOf(
                DummyBook("a.cbz", "S", "1"),
                DummyBook("b.cbz", "S", "01"),
                DummyBook("c.cbz", "S", "2"),
                DummyBook("d.cbz", "S", "1.5"),
                DummyBook("e.cbz", "S", "1.5"),
                DummyBook("f.cbz", "S", ""),
            ),
        ) { it.number }
        assertEquals(mapOf("1" to 2, "1.5" to 2), dups)

        assertTrue(LibrarySeriesTree.isHalfVolumeNumber("2.5"))
        assertTrue(LibrarySeriesTree.isHalfVolumeNumber("1.1"))
        assertTrue(LibrarySeriesTree.isHalfVolumeNumber("0.2"))
        assertFalse(LibrarySeriesTree.isHalfVolumeNumber("2"))
        assertFalse(LibrarySeriesTree.isHalfVolumeNumber("2.0"))

        // 10+ consecutive half volumes: "1.01" and "1.10" remain distinct from "1.1"
        assertEquals("1.10", LibrarySeriesTree.canonicalNumberKey("1.10"))
        assertEquals("1.01", LibrarySeriesTree.canonicalNumberKey("1.01"))
        assertEquals("1.1", LibrarySeriesTree.canonicalNumberKey("1.1"))
        assertEquals(1, LibrarySeriesTree.detectInitialStartNumber(listOf("20250101")))
    }
}
