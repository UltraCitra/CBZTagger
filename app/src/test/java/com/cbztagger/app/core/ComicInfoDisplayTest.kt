package com.cbztagger.app.core

import com.cbztagger.app.ui.components.FastScrollbarMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ComicInfoDisplayTest {
    @Test
    fun formatAuthorsDisplay_sameAuthorShownOnce() {
        val info = ComicInfo(writer = "오다 에이치로", penciller = "오다 에이치로")
        assertEquals("오다 에이치로", info.formatAuthorsDisplay())
    }

    @Test
    fun formatAuthorsDisplay_differentAuthorsPrioritizesPenciller() {
        val info = ComicInfo(writer = "오바 츠구미", penciller = "오바타 타케시")
        assertEquals("오바타 타케시 | 오바 츠구미", info.formatAuthorsDisplay())
    }

    @Test
    fun formatAuthorsDisplay_singleFieldOnly() {
        assertEquals("그림작가A", ComicInfo(penciller = "그림작가A").formatAuthorsDisplay())
        assertEquals("글작가B", ComicInfo(writer = "글작가B").formatAuthorsDisplay())
        assertEquals("", ComicInfo().formatAuthorsDisplay())
        assertFalse(ComicInfo(penciller = "그림작가A").isEmpty)
    }

    @Test
    fun formatLibraryMetaLine_seriesTitleAndAuthorsInline() {
        assertEquals(
            "원피스 #001 (2024) | 오다 에이치로",
            ComicInfo(series = "원피스", number = "001", year = 2024, writer = "오다 에이치로", penciller = "오다 에이치로").formatLibraryMetaLine(),
        )
        assertEquals(
            "데스노트 #001 | 오바타 타케시 | 오바 츠구미",
            ComicInfo(series = "데스노트", number = "001", writer = "오바 츠구미", penciller = "오바타 타케시").formatLibraryMetaLine(),
        )
        assertEquals(
            "단편 제목 (2025) | 홍길동",
            ComicInfo(title = "단편 제목", year = 2025, penciller = "홍길동").formatLibraryMetaLine(),
        )
        assertEquals("홍길동", ComicInfo(penciller = "홍길동").formatLibraryMetaLine())
        assertEquals("", ComicInfo().formatLibraryMetaLine())
        assertEquals("No metadata", ComicInfo().formatLibraryMetaLine(emptyFallback = "No metadata"))
    }

    @Test
    fun formatLibraryCardLines_promotesMetadataOnlyWhenTitleOrSeriesAndNumberPresent() {
        // Series + Number present -> metadata on top, filename underneath
        assertEquals(
            "원피스 #001 (2024) | 오다 에이치로" to "onepiece_001.cbz",
            ComicInfo(series = "원피스", number = "001", year = 2024, penciller = "오다 에이치로")
                .formatLibraryCardLines("onepiece_001.cbz"),
        )
        // Title present (one-shot) -> metadata on top, filename underneath
        assertEquals(
            "단편 제목 (2025) | 홍길동" to "oneshot.cbz",
            ComicInfo(title = "단편 제목", year = 2025, penciller = "홍길동")
                .formatLibraryCardLines("oneshot.cbz"),
        )
        // Series without Number and without Title -> insufficient, keep filename on top
        assertEquals(
            "raw_01.cbz" to "원피스 | 오다 에이치로",
            ComicInfo(series = "원피스", penciller = "오다 에이치로")
                .formatLibraryCardLines("raw_01.cbz"),
        )
        // Author only -> insufficient, keep filename on top
        assertEquals(
            "raw_02.cbz" to "홍길동",
            ComicInfo(penciller = "홍길동")
                .formatLibraryCardLines("raw_02.cbz"),
        )
        // Empty metadata -> filename on top, fallback underneath
        assertEquals(
            "raw_03.cbz" to "No metadata",
            ComicInfo().formatLibraryCardLines("raw_03.cbz", emptyFallback = "No metadata"),
        )
    }

    @Test
    fun librarySortComparator_sortsSufficientMetaByHeadlineAndInsufficientByFilename() {
        data class Entry(val filename: String, val info: ComicInfo)

        val items = listOf(
            // Sufficient metadata (Series + Number), numeric filename would sort first if sorted by filename
            Entry("0001.cbz", ComicInfo(series = "나 혼자만 레벨업", number = "10", penciller = "장성락")),
            Entry("9999.cbz", ComicInfo(series = "나 혼자만 레벨업", number = "2", penciller = "장성락")),
            Entry("5000.cbz", ComicInfo(series = "나 혼자만 레벨업", number = "1", penciller = "장성락")),
            // Sufficient metadata (Title only / one-shot)
            Entry("zzzz.cbz", ComicInfo(title = "다람쥐 단편집", penciller = "홍길동")),
            // Insufficient metadata (empty) -> sorted by filename
            Entry("가나다.cbz", ComicInfo()),
            // Insufficient metadata (series without number) -> sorted by filename
            Entry("라디오.cbz", ComicInfo(series = "가나다 시리즈")),
            // Insufficient metadata (author only) -> sorted by filename
            Entry("마법사.cbz", ComicInfo(penciller = "김작가")),
        )

        val sorted = items.sortedWith(
            ComicInfo.librarySortComparator(Entry::info, Entry::filename),
        )

        assertEquals(
            listOf(
                "가나다.cbz", // filename headline: 가나다.cbz
                "5000.cbz",  // metadata headline: 나 혼자만 레벨업 #1 | 장성락
                "9999.cbz",  // metadata headline: 나 혼자만 레벨업 #2 | 장성락
                "0001.cbz",  // metadata headline: 나 혼자만 레벨업 #10 | 장성락
                "zzzz.cbz",  // metadata headline: 다람쥐 단편집 | 홍길동
                "라디오.cbz", // filename headline: 라디오.cbz
                "마법사.cbz", // filename headline: 마법사.cbz
            ),
            sorted.map { it.filename },
        )
    }

    @Test
    fun librarySortComparator_usesFilenameAsTieBreaker() {
        data class Entry(val filename: String, val info: ComicInfo)

        val sameMeta = ComicInfo(series = "원피스", number = "1", penciller = "오다 에이치로")
        val sorted = listOf(
            Entry("book_10.cbz", sameMeta),
            Entry("book_2.cbz", sameMeta),
            Entry("book_1.cbz", sameMeta),
        ).sortedWith(ComicInfo.librarySortComparator(Entry::info, Entry::filename))

        assertEquals(
            listOf("book_1.cbz", "book_2.cbz", "book_10.cbz"),
            sorted.map { it.filename },
        )
    }

    @Test
    fun fastScrollbarMath_handlesZeroAndNormalTrackHeights() {
        val zeroThumb = FastScrollbarMath.computeThumbHeight(0f, 24f, 132f, 0.1f)
        assertEquals(1f, zeroThumb, 0.001f)

        val thumb = FastScrollbarMath.computeThumbHeight(1048f, 24f, 132f, 0.1f)
        assertEquals(132f, thumb, 0.001f)

        assertEquals(0f, FastScrollbarMath.pointerYToFraction(24f, 1048f, 24f, thumb), 0.001f)
        assertEquals(0.5f, FastScrollbarMath.pointerYToFraction(524f, 1048f, 24f, thumb), 0.001f)
        assertEquals(1f, FastScrollbarMath.pointerYToFraction(1024f, 1048f, 24f, thumb), 0.001f)
    }

    @Test
    fun fastScrollbarMath_mapsBookmarkIndicesToTrackMarkerPositions() {
        assertEquals(emptyList<Float>(), FastScrollbarMath.bookmarkIndicesToFractions(listOf(0), totalItems = 1))
        assertEquals(
            listOf(0f, 0.5f, 1f),
            FastScrollbarMath.bookmarkIndicesToFractions(listOf(10, 0, 5, 5, -1, 11), totalItems = 11),
        )
        assertEquals(12f, FastScrollbarMath.fractionToMarkerCenterY(0f, trackHeightPx = 200f, verticalPaddingPx = 8f, markerRadiusPx = 4f), 0.001f)
        assertEquals(100f, FastScrollbarMath.fractionToMarkerCenterY(0.5f, trackHeightPx = 200f, verticalPaddingPx = 8f, markerRadiusPx = 4f), 0.001f)
        assertEquals(188f, FastScrollbarMath.fractionToMarkerCenterY(1f, trackHeightPx = 200f, verticalPaddingPx = 8f, markerRadiusPx = 4f), 0.001f)
    }
}
