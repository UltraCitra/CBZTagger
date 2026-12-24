package com.cbztagger.app.core

data class BookmarkRowDraft(
    val id: Long,
    val pageText: String,
    val name: String,
)

/**
 * Pure-Kotlin helpers for batch page attribute editing and bulk bookmark management.
 */
object PageBatchHelper {

    fun ensurePagesSize(existing: List<PageInfo>, pageCount: Int): List<PageInfo> {
        if (pageCount <= 0) return emptyList()
        val byIndex = existing.associateBy { it.image }
        return (0 until pageCount).map { idx ->
            byIndex[idx] ?: PageInfo(image = idx)
        }
    }

    fun applyTypeToSelection(
        existing: List<PageInfo>,
        pageCount: Int,
        selectedIndices: Set<Int>,
        pageTypeXmlValue: String,
    ): List<PageInfo> {
        val normalized = ensurePagesSize(existing, pageCount)
        return normalized.mapIndexed { idx, page ->
            if (idx in selectedIndices) page.copy(type = pageTypeXmlValue) else page
        }
    }

    fun applyDoublePageToSelection(
        existing: List<PageInfo>,
        pageCount: Int,
        selectedIndices: Set<Int>,
        doublePage: Boolean?,
    ): List<PageInfo> {
        val normalized = ensurePagesSize(existing, pageCount)
        return normalized.mapIndexed { idx, page ->
            if (idx in selectedIndices) page.copy(doublePage = doublePage) else page
        }
    }

    /**
     * Sets all pages whose `type` is currently blank to "Story", keeping already-tagged pages untouched.
     */
    fun fillEmptyTypesWithStory(
        existing: List<PageInfo>,
        pageCount: Int,
    ): Pair<List<PageInfo>, Int> {
        val normalized = ensurePagesSize(existing, pageCount)
        var changedCount = 0
        val updated = normalized.map { page ->
            if (page.type.isBlank()) {
                changedCount++
                page.copy(type = PageType.STORY.xmlValue)
            } else {
                page
            }
        }
        return updated to changedCount
    }

    fun parseRangeIndices(startPage1Based: Int, endPage1Based: Int, pageCount: Int): Set<Int> {
        if (pageCount <= 0) return emptySet()
        val start = minOf(startPage1Based, endPage1Based).coerceIn(1, pageCount)
        val end = maxOf(startPage1Based, endPage1Based).coerceIn(1, pageCount)
        return ((start - 1)..(end - 1)).toSet()
    }

    fun autoBookmarkName(order1Based: Int): String = "#$order1Based"

    /**
     * Builds initial [BookmarkRowDraft] rows from existing [pages], hiding auto-numbered names
     * (`#1`, `#2`, ...) as blank strings so they display as faint placeholders when reopened.
     */
    fun buildInitialBookmarkDrafts(
        pages: List<PageInfo>,
        pageCount: Int,
    ): List<BookmarkRowDraft> {
        val existing = pages
            .filter { it.bookmark.isNotBlank() && it.image in 0 until pageCount }
            .sortedBy { it.image }
            .mapIndexed { idx, p ->
                val trimmed = p.bookmark.trim()
                val displayedName = if (trimmed == autoBookmarkName(idx + 1)) "" else p.bookmark
                BookmarkRowDraft(
                    id = idx.toLong(),
                    pageText = (p.image + 1).toString(),
                    name = displayedName,
                )
            }
        return existing.ifEmpty { listOf(BookmarkRowDraft(id = 0L, pageText = "", name = "")) }
    }

    /**
     * Resolves valid bookmark rows sorted by 1-based page number, filling blank names with
     * `#<order>` according to their 1-based bookmark order.
     */
    fun resolveBulkBookmarkEntries(
        rows: List<BookmarkRowDraft>,
        pageCount: Int,
    ): List<Pair<Int, String>> {
        val validRows = rows.mapNotNull { row ->
            val pageNum = row.pageText.toIntOrNull()
            if (pageNum != null && pageNum in 1..pageCount) {
                pageNum to row.name.trim()
            } else {
                null
            }
        }.sortedBy { it.first }
        return validRows.mapIndexed { idx, (pageNum, trimmedName) ->
            pageNum to trimmedName.ifEmpty { autoBookmarkName(idx + 1) }
        }
    }

    /**
     * Returns sorted 1-based page numbers that appear more than once among valid [rows].
     */
    fun findDuplicateBookmarkPages(
        rows: List<BookmarkRowDraft>,
        pageCount: Int,
    ): List<Int> {
        val counts = LinkedHashMap<Int, Int>()
        for (row in rows) {
            val pageNum = row.pageText.toIntOrNull() ?: continue
            if (pageNum in 1..pageCount) {
                counts[pageNum] = (counts[pageNum] ?: 0) + 1
            }
        }
        return counts.filterValues { it > 1 }.keys.sorted()
    }

    /**
     * Applies bulk bookmark entries (1-based page number -> bookmark name) to the page list.
     * Pages not present in the valid entries have their bookmarks cleared; other page fields are preserved.
     */
    fun applyBulkBookmarks(
        existing: List<PageInfo>,
        pageCount: Int,
        entries: List<Pair<Int, String>>,
    ): List<PageInfo> {
        val normalized = ensurePagesSize(existing, pageCount)
        val bookmarkByZeroIndex = mutableMapOf<Int, String>()
        for ((page1Based, rawName) in entries) {
            val trimmed = rawName.trim()
            val zeroIdx = page1Based - 1
            if (zeroIdx in 0 until pageCount && trimmed.isNotEmpty()) {
                bookmarkByZeroIndex[zeroIdx] = trimmed
            }
        }
        return normalized.mapIndexed { idx, page ->
            page.copy(bookmark = bookmarkByZeroIndex[idx].orEmpty())
        }
    }

    /**
     * Reorders [PageInfo] metadata (attributes and bookmarks) along with moved page images,
     * updating each entry's 0-based `image` index to match its new position.
     */
    fun reorderPages(
        existing: List<PageInfo>,
        pageCount: Int,
        newOrder: List<Int>,
    ): List<PageInfo> {
        if (pageCount <= 0 || newOrder.size != pageCount) return existing
        val normalized = ensurePagesSize(existing, pageCount)
        return newOrder.mapIndexed { newIdx, oldIdx ->
            val src = normalized.getOrElse(oldIdx) { PageInfo(image = oldIdx) }
            src.copy(image = newIdx)
        }
    }

    /**
     * Composes a new relative permutation [deltaOrder] on top of an existing [baseOrder]
     * (each mapping `newPosition -> originalIndex`). Returns `null` when the result equals identity.
     */
    fun composePageOrder(
        baseOrder: List<Int>?,
        deltaOrder: List<Int>,
        pageCount: Int,
    ): List<Int>? {
        if (pageCount <= 0 || deltaOrder.size != pageCount) return baseOrder
        val base = if (baseOrder != null && baseOrder.size == pageCount) {
            baseOrder
        } else {
            (0 until pageCount).toList()
        }
        val composed = deltaOrder.map { base[it] }
        return if (composed.indices.all { composed[it] == it }) null else composed
    }

    /**
     * Remaps [PageInfo] metadata according to [slotSourceIndices], where each element is either
     * a 0-based index into the previous page list (kept/reordered) or `null` (newly added page).
     */
    fun remapPagesForSlots(
        existing: List<PageInfo>,
        previousPageCount: Int,
        slotSourceIndices: List<Int?>,
    ): List<PageInfo> {
        if (slotSourceIndices.isEmpty()) return emptyList()
        val normalized = if (previousPageCount > 0) ensurePagesSize(existing, previousPageCount) else emptyList()
        return slotSourceIndices.mapIndexed { newIdx, oldIdx ->
            if (oldIdx != null && oldIdx in normalized.indices) {
                normalized[oldIdx].copy(image = newIdx)
            } else {
                PageInfo(image = newIdx)
            }
        }
    }

    /**
     * Moves an element in [order] from [fromIndex] to [toIndex], shifting intermediate items.
     */
    fun moveItemInOrder(
        order: List<Int>,
        fromIndex: Int,
        toIndex: Int,
    ): List<Int> {
        if (order.isEmpty() || fromIndex !in order.indices) return order
        val clampedTarget = toIndex.coerceIn(0, order.lastIndex)
        if (fromIndex == clampedTarget) return order
        val mutable = order.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(clampedTarget, moved)
        return mutable
    }
}
