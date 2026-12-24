package com.cbztagger.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageBatchHelperTest {

    @Test
    fun applyTypeToSelectedPagesOnly() {
        val initial = listOf(
            PageInfo(image = 0, type = PageType.FRONT_COVER.xmlValue),
            PageInfo(image = 1, type = ""),
            PageInfo(image = 2, type = ""),
            PageInfo(image = 3, type = PageType.BACK_COVER.xmlValue),
        )
        val updated = PageBatchHelper.applyTypeToSelection(
            existing = initial,
            pageCount = 4,
            selectedIndices = setOf(1, 2),
            pageTypeXmlValue = PageType.STORY.xmlValue,
        )
        assertEquals("FrontCover", updated[0].type)
        assertEquals("Story", updated[1].type)
        assertEquals("Story", updated[2].type)
        assertEquals("BackCover", updated[3].type)
    }

    @Test
    fun fillEmptyTypesWithStoryPreservesExistingTypes() {
        val initial = listOf(
            PageInfo(image = 0, type = PageType.FRONT_COVER.xmlValue),
            PageInfo(image = 1, type = ""),
            PageInfo(image = 2, type = PageType.ADVERTISEMENT.xmlValue),
            PageInfo(image = 3, type = ""),
        )
        val (updated, changedCount) = PageBatchHelper.fillEmptyTypesWithStory(initial, 4)
        assertEquals(2, changedCount)
        assertEquals("FrontCover", updated[0].type)
        assertEquals("Story", updated[1].type)
        assertEquals("Advertisement", updated[2].type)
        assertEquals("Story", updated[3].type)
    }

    @Test
    fun parseRangeHandlesReversedAndClampedBounds() {
        val range = PageBatchHelper.parseRangeIndices(10, 2, pageCount = 5)
        assertEquals(setOf(1, 2, 3, 4), range)
    }

    @Test
    fun applyBulkBookmarksUpdatesAndClearsWhilePreservingTypes() {
        val initial = listOf(
            PageInfo(image = 0, type = PageType.FRONT_COVER.xmlValue, bookmark = "기존표지"),
            PageInfo(image = 1, type = PageType.STORY.xmlValue, bookmark = "삭제될북마크"),
            PageInfo(image = 2, type = PageType.STORY.xmlValue),
        )
        val updated = PageBatchHelper.applyBulkBookmarks(
            existing = initial,
            pageCount = 3,
            entries = listOf(1 to "새 표지", 3 to "1화 시작"),
        )
        assertEquals("FrontCover", updated[0].type)
        assertEquals("새 표지", updated[0].bookmark)
        assertEquals("Story", updated[1].type)
        assertEquals("", updated[1].bookmark)
        assertEquals("Story", updated[2].type)
        assertEquals("1화 시작", updated[2].bookmark)
    }

    @Test
    fun previewNavigationRespectsMangaDirectionToggle() {
        assertTrue(PagePreviewNavigation.isRtlDirection("YesAndRightToLeft", followMangaTag = true))
        assertTrue(PagePreviewNavigation.isRtlDirection("Yes", followMangaTag = true))
        assertFalse(PagePreviewNavigation.isRtlDirection("No", followMangaTag = true))
        assertFalse(PagePreviewNavigation.isRtlDirection("", followMangaTag = true))
        assertFalse(PagePreviewNavigation.isRtlDirection("YesAndRightToLeft", followMangaTag = false))

        // LTR: left = prev, right = next; swipe left (negative) = next, swipe right (positive) = prev
        assertEquals(0, PagePreviewNavigation.leftArrowTargetIndex(1, 5, isRtl = false))
        assertEquals(2, PagePreviewNavigation.rightArrowTargetIndex(1, 5, isRtl = false))
        assertNull(PagePreviewNavigation.leftArrowTargetIndex(0, 5, isRtl = false))
        assertEquals(2, PagePreviewNavigation.swipeTargetIndex(1, 5, dragDeltaX = -100f, isRtl = false))
        assertEquals(0, PagePreviewNavigation.swipeTargetIndex(1, 5, dragDeltaX = 100f, isRtl = false))

        // RTL (Manga): left = next, right = prev; swipe right (positive) = next, swipe left (negative) = prev
        assertEquals(2, PagePreviewNavigation.leftArrowTargetIndex(1, 5, isRtl = true))
        assertEquals(0, PagePreviewNavigation.rightArrowTargetIndex(1, 5, isRtl = true))
        assertNull(PagePreviewNavigation.rightArrowTargetIndex(0, 5, isRtl = true))
        assertEquals(2, PagePreviewNavigation.swipeTargetIndex(1, 5, dragDeltaX = 100f, isRtl = true))
        assertEquals(0, PagePreviewNavigation.swipeTargetIndex(1, 5, dragDeltaX = -100f, isRtl = true))
    }

    @Test
    fun findDuplicateBookmarkPagesDetectsOnlyValidDuplicates() {
        val rows = listOf(
            BookmarkRowDraft(0L, "10", "Ch 1"),
            BookmarkRowDraft(1L, "5", "Intro"),
            BookmarkRowDraft(2L, "10", "Ch 1 dup"),
            BookmarkRowDraft(3L, "99", "Out of range"),
            BookmarkRowDraft(4L, "99", "Out of range dup"),
            BookmarkRowDraft(5L, "", ""),
        )
        assertEquals(listOf(10), PageBatchHelper.findDuplicateBookmarkPages(rows, pageCount = 20))
    }

    @Test
    fun blankBookmarkNamesAutoNumberByOrderAndReopenAsBlankPlaceholder() {
        val rows = listOf(
            BookmarkRowDraft(0L, "25", ""),
            BookmarkRowDraft(1L, "10", ""),
            BookmarkRowDraft(2L, "40", "외전"),
            BookmarkRowDraft(3L, "55", ""),
        )
        val resolved = PageBatchHelper.resolveBulkBookmarkEntries(rows, pageCount = 60)
        assertEquals(
            listOf(
                10 to "#1",
                25 to "#2",
                40 to "외전",
                55 to "#4",
            ),
            resolved,
        )

        val savedPages = PageBatchHelper.applyBulkBookmarks(emptyList(), pageCount = 60, entries = resolved)
        val reopened = PageBatchHelper.buildInitialBookmarkDrafts(savedPages, pageCount = 60)
        assertEquals(4, reopened.size)
        assertEquals("10", reopened[0].pageText)
        assertEquals("", reopened[0].name)
        assertEquals("25", reopened[1].pageText)
        assertEquals("", reopened[1].name)
        assertEquals("40", reopened[2].pageText)
        assertEquals("외전", reopened[2].name)
        assertEquals("55", reopened[3].pageText)
        assertEquals("", reopened[3].name)
    }

    @Test
    fun reorderPagesMovesAttributesAndBookmarksWithImages() {
        val initial = listOf(
            PageInfo(image = 0, type = PageType.FRONT_COVER.xmlValue, bookmark = "표지"),
            PageInfo(image = 1, type = PageType.STORY.xmlValue, doublePage = true, bookmark = "1화"),
            PageInfo(image = 2, type = PageType.BACK_COVER.xmlValue),
        )
        // Move index 2 -> 0, index 0 -> 1, index 1 -> 2
        val reordered = PageBatchHelper.reorderPages(initial, pageCount = 3, newOrder = listOf(2, 0, 1))
        assertEquals(listOf(0, 1, 2), reordered.map { it.image })
        assertEquals("BackCover", reordered[0].type)
        assertEquals("", reordered[0].bookmark)
        assertEquals("FrontCover", reordered[1].type)
        assertEquals("표지", reordered[1].bookmark)
        assertEquals("Story", reordered[2].type)
        assertEquals(true, reordered[2].doublePage)
        assertEquals("1화", reordered[2].bookmark)
    }

    @Test
    fun composePageOrderTracksMultipleReordersAndReturnsNullOnIdentity() {
        val first = PageBatchHelper.composePageOrder(null, listOf(1, 2, 0), pageCount = 3)
        assertEquals(listOf(1, 2, 0), first)
        val second = PageBatchHelper.composePageOrder(first, listOf(2, 0, 1), pageCount = 3)
        assertNull(second)

        assertEquals(listOf(0, 2, 3, 1), PageBatchHelper.moveItemInOrder(listOf(0, 1, 2, 3), 1, 3))
        assertEquals(listOf(2, 0, 1, 3), PageBatchHelper.moveItemInOrder(listOf(0, 1, 2, 3), 2, 0))
    }

    @Test
    fun sequentialPageRenamesWithChapterPrefixesAndRoundTripParsing() {
        val names = listOf("a.jpg", "b.jpg", "c.jpg", "d.jpg", "e.jpg", "f.jpg", "g.jpg")
        val chapters = listOf(
            ChapterPageRange(chapterNumber = 1, startPage = 2, endPage = 3),
            ChapterPageRange(chapterNumber = 2, startPage = 5, endPage = 6),
        )
        val planned = CbzArchive.planSequentialPageRenames(names, chapters).map { it.second }
        assertEquals(
            listOf(
                "00_000.jpg",
                "01_001.jpg",
                "01_002.jpg",
                "01a_003.jpg",
                "02_004.jpg",
                "02_005.jpg",
                "02a_006.jpg",
            ),
            planned,
        )
        // Strictly ordered in both ASCII and Natural Order
        assertEquals(planned, planned.sorted())
        assertEquals(planned, planned.sortedWith(NaturalOrderComparator))
        // Round-trip parsing recovers only real chapter ranges (ignoring 00_ and 01a_/02a_)
        assertEquals(chapters, CbzArchive.parseExistingChapterRanges(planned))
        assertFalse(CbzArchive.needsSequentialPageRename(planned))
    }

    @Test
    fun remapPagesForSlotsHandlesAddRemoveAndReorder() {
        val pages = listOf(
            PageInfo(image = 0, type = "FrontCover", bookmark = "Cover"),
            PageInfo(image = 1, type = "Advertisement", bookmark = "Ad"),
            PageInfo(image = 2, type = "Story", doublePage = true, bookmark = "Ch1"),
        )
        // Remove page 1 (Ad), insert new cover at 0, move old page 2 before old page 0
        val remapped = PageBatchHelper.remapPagesForSlots(
            existing = pages,
            previousPageCount = 3,
            slotSourceIndices = listOf(null, 2, 0),
        )
        assertEquals(3, remapped.size)
        assertEquals(PageInfo(image = 0), remapped[0])
        assertEquals(PageInfo(image = 1, type = "Story", doublePage = true, bookmark = "Ch1"), remapped[1])
        assertEquals(PageInfo(image = 2, type = "FrontCover", bookmark = "Cover"), remapped[2])
    }
}
