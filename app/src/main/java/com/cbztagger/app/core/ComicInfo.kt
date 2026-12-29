package com.cbztagger.app.core

enum class PageType(val xmlValue: String) {
    FRONT_COVER("FrontCover"),
    INNER_COVER("InnerCover"),
    ROUNDUP("Roundup"),
    STORY("Story"),
    ADVERTISEMENT("Advertisement"),
    EDITORIAL("Editorial"),
    LETTERS("Letters"),
    PREVIEW("Preview"),
    BACK_COVER("BackCover"),
    OTHER("Other"),
    DELETED("Deleted"),
    ;

    companion object {
        fun fromXml(value: String?): String {
            if (value.isNullOrBlank()) return ""
            return entries.firstOrNull { it.xmlValue.equals(value.trim(), ignoreCase = true) }?.xmlValue
                ?: value.trim()
        }
    }
}

data class PageInfo(
    val image: Int,
    val type: String = "",
    val doublePage: Boolean? = null,
    val imageSize: Long? = null,
    val imageWidth: Int? = null,
    val imageHeight: Int? = null,
    val bookmark: String = "",
)

data class ComicInfo(
    val series: String = "",
    val number: String = "",
    val count: Int? = null,
    val title: String = "",
    val volume: Int? = null,
    val alternateSeries: String = "",
    val alternateNumber: String = "",
    val alternateCount: Int? = null,
    val summary: String = "",
    val notes: String = "",
    val year: Int? = null,
    val month: Int? = null,
    val day: Int? = null,
    val writer: String = "",
    val penciller: String = "",
    val inker: String = "",
    val colorist: String = "",
    val letterer: String = "",
    val coverArtist: String = "",
    val editor: String = "",
    val publisher: String = "",
    val imprint: String = "",
    val genre: String = "",
    val web: String = "",
    val pageCount: Int? = null,
    val languageIso: String = "",
    val format: String = "",
    val blackAndWhite: Boolean? = null,
    val manga: String = "",
    val characters: String = "",
    val teams: String = "",
    val locations: String = "",
    val scanInformation: String = "",
    val storyArc: String = "",
    val seriesGroup: String = "",
    val ageRating: String = "",
    val communityRating: Float? = null,
    val pages: List<PageInfo> = emptyList(),
) {
    val isEmpty: Boolean
        get() =
            series.isBlank() &&
                number.isBlank() &&
                count == null &&
                title.isBlank() &&
                volume == null &&
                alternateSeries.isBlank() &&
                alternateNumber.isBlank() &&
                alternateCount == null &&
                summary.isBlank() &&
                notes.isBlank() &&
                year == null &&
                month == null &&
                day == null &&
                writer.isBlank() &&
                penciller.isBlank() &&
                inker.isBlank() &&
                colorist.isBlank() &&
                letterer.isBlank() &&
                coverArtist.isBlank() &&
                editor.isBlank() &&
                publisher.isBlank() &&
                imprint.isBlank() &&
                genre.isBlank() &&
                web.isBlank() &&
                languageIso.isBlank() &&
                format.isBlank() &&
                blackAndWhite == null &&
                manga.isBlank() &&
                characters.isBlank() &&
                teams.isBlank() &&
                locations.isBlank() &&
                scanInformation.isBlank() &&
                storyArc.isBlank() &&
                seriesGroup.isBlank() &&
                ageRating.isBlank() &&
                communityRating == null &&
                pages.isEmpty()

    /**
     * Formats author credits prioritizing Penciller (그림작가) over Writer (글작가).
     * - Same author for both: shown once.
     * - Different authors: "그림작가 | 글작가".
     */
    fun formatAuthorsDisplay(): String {
        val p = penciller.trim()
        val w = writer.trim()
        return when {
            p.isNotBlank() && w.isNotBlank() -> {
                if (p.equals(w, ignoreCase = true)) p else "$p | $w"
            }
            p.isNotBlank() -> p
            w.isNotBlank() -> w
            else -> ""
        }
    }

    /**
     * Returns true when metadata has enough identifying info to be shown above the filename
     * on the main library card: either (Series + Number) or Title.
     * Author-only or Series without Number (and without Title) does not qualify.
     */
    fun hasLibraryHeadlineMeta(): Boolean =
        (series.isNotBlank() && number.isNotBlank()) || title.isNotBlank()

    /**
     * Primary library metadata: "{series} #{number} ({year})", "{title} ({year})",
     * or "{series} ({year})" as fallback when neither number nor title is set.
     */
    fun formatLibraryPrimaryMeta(): String = buildString {
        when {
            series.isNotBlank() && number.isNotBlank() -> {
                append(series.trim())
                append(" #${number.trim()}")
                if (year != null) append(" ($year)")
            }
            title.isNotBlank() -> {
                append(title.trim())
                if (year != null) append(" ($year)")
            }
            series.isNotBlank() -> {
                append(series.trim())
                if (year != null) append(" ($year)")
            }
        }
    }

    /**
     * Single inline library metadata line with unified style:
     * "{series} #{issue} | {penciller}" (or "{title} | {penciller} | {writer}" when different).
     */
    fun formatLibraryMetaLine(emptyFallback: String = ""): String {
        val primary = formatLibraryPrimaryMeta()
        val authors = formatAuthorsDisplay()
        return when {
            primary.isNotBlank() && authors.isNotBlank() -> "$primary | $authors"
            primary.isNotBlank() -> primary
            authors.isNotBlank() -> authors
            else -> emptyFallback
        }
    }

    /**
     * Resolves the (headline, subline) pair for a library CBZ card:
     * - When sufficient metadata exists ((Series + Number) or Title):
     *   headline = metadata line, subline = [displayName]
     * - Otherwise (including author-only, series-without-number, or empty):
     *   headline = [displayName], subline = metadata line (or [emptyFallback])
     */
    fun formatLibraryCardLines(
        displayName: String,
        emptyFallback: String = "",
    ): Pair<String, String> {
        val metaLine = formatLibraryMetaLine(emptyFallback)
        return if (hasLibraryHeadlineMeta()) {
            metaLine to displayName
        } else {
            displayName to metaLine
        }
    }

    /**
     * Primary sort key matching the headline displayed on the main library card:
     * - When sufficient metadata exists ((Series + Number) or Title): metadata display headline
     * - Otherwise: [displayName] (filename)
     */
    fun librarySortKey(displayName: String): String =
        if (hasLibraryHeadlineMeta()) formatLibraryMetaLine(emptyFallback = "") else displayName

    fun applyBatchPatch(patch: BatchTagPatch): ComicInfo = copy(
        series = patch.series?.takeIf { it.isNotBlank() } ?: series,
        publisher = patch.publisher?.takeIf { it.isNotBlank() } ?: publisher,
        imprint = patch.imprint?.takeIf { it.isNotBlank() } ?: imprint,
        genre = patch.genre?.takeIf { it.isNotBlank() } ?: genre,
        writer = patch.writer?.takeIf { it.isNotBlank() } ?: writer,
        penciller = patch.penciller?.takeIf { it.isNotBlank() } ?: penciller,
        languageIso = patch.languageIso?.takeIf { it.isNotBlank() } ?: languageIso,
        manga = patch.manga?.takeIf { it.isNotBlank() } ?: manga,
        year = patch.year ?: year,
        volume = patch.volume ?: volume,
        count = patch.count ?: count,
        notes = patch.notes?.takeIf { it.isNotBlank() } ?: notes,
    )

    companion object {
        fun <T> librarySortComparator(
            comicInfoSelector: (T) -> ComicInfo,
            displayNameSelector: (T) -> String,
        ): Comparator<T> =
            compareBy(NaturalOrderComparator) { item: T ->
                comicInfoSelector(item).librarySortKey(displayNameSelector(item))
            }.thenBy(NaturalOrderComparator) { item: T ->
                displayNameSelector(item)
            }
    }
}

data class BatchTagPatch(
    val series: String? = null,
    val publisher: String? = null,
    val imprint: String? = null,
    val genre: String? = null,
    val writer: String? = null,
    val penciller: String? = null,
    val languageIso: String? = null,
    val manga: String? = null,
    val year: Int? = null,
    val volume: Int? = null,
    val count: Int? = null,
    val notes: String? = null,
) {
    val hasChanges: Boolean
        get() = listOf(
            series,
            publisher,
            imprint,
            genre,
            writer,
            penciller,
            languageIso,
            manga,
            notes,
        ).any { !it.isNullOrBlank() } || year != null || volume != null || count != null
}
