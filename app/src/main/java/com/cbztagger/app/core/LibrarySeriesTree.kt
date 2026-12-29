package com.cbztagger.app.core

data class SeriesGroup<T>(
    val seriesName: String,
    val books: List<T>,
) {
    val bookCount: Int get() = books.size
    val isUnassigned: Boolean get() = seriesName == LibrarySeriesTree.UNASSIGNED_SERIES_KEY
}

/**
 * Groups library items by their ComicInfo `<Series>` tag for the Series Management screen.
 */
object LibrarySeriesTree {
    const val UNASSIGNED_SERIES_KEY: String = ""

    fun <T> hasAnySeries(
        items: List<T>,
        seriesSelector: (T) -> String,
    ): Boolean = items.any { seriesSelector(it).trim().isNotEmpty() }

    fun <T> buildGroups(
        items: List<T>,
        seriesSelector: (T) -> String,
        bookComparator: Comparator<T>,
        includeUnassigned: Boolean = false,
    ): List<SeriesGroup<T>> {
        val grouped = LinkedHashMap<String, MutableList<T>>()
        val unassigned = mutableListOf<T>()
        for (item in items) {
            val series = seriesSelector(item).trim()
            if (series.isEmpty()) {
                unassigned.add(item)
            } else {
                grouped.getOrPut(series) { mutableListOf() }.add(item)
            }
        }
        val namedGroups = grouped.entries
            .sortedWith { a, b -> NaturalOrderComparator.compare(a.key, b.key) }
            .map { (seriesName, books) ->
                SeriesGroup(
                    seriesName = seriesName,
                    books = books.sortedWith(bookComparator),
                )
            }
        return if (includeUnassigned && unassigned.isNotEmpty()) {
            listOf(
                SeriesGroup(
                    seriesName = UNASSIGNED_SERIES_KEY,
                    books = unassigned.sortedWith(bookComparator),
                ),
            ) + namedGroups
        } else {
            namedGroups
        }
    }

    /**
     * Comparator for ordering books inside a series: numeric/natural `<Number>`, then `<Volume>`,
     * then filename natural order.
     */
    fun <T> seriesBookComparator(
        numberSelector: (T) -> String,
        volumeSelector: (T) -> Int?,
        nameSelector: (T) -> String,
    ): Comparator<T> = Comparator { a, b ->
        val numA = numberSelector(a).trim()
        val numB = numberSelector(b).trim()
        if (numA.isNotEmpty() || numB.isNotEmpty()) {
            if (numA.isEmpty()) return@Comparator 1
            if (numB.isEmpty()) return@Comparator -1
            val dA = numA.toDoubleOrNull()
            val dB = numB.toDoubleOrNull()
            val numCmp = if (dA != null && dB != null) {
                dA.compareTo(dB)
            } else {
                NaturalOrderComparator.compare(numA, numB)
            }
            if (numCmp != 0) return@Comparator numCmp
        }

        val volA = volumeSelector(a)
        val volB = volumeSelector(b)
        if (volA != null || volB != null) {
            if (volA == null) return@Comparator 1
            if (volB == null) return@Comparator -1
            val volCmp = volA.compareTo(volB)
            if (volCmp != 0) return@Comparator volCmp
        }

        NaturalOrderComparator.compare(nameSelector(a), nameSelector(b))
    }

    fun isHalfVolumeNumber(number: String): Boolean {
        val d = number.trim().toDoubleOrNull() ?: return false
        return d % 1.0 != 0.0
    }

    private val DECIMAL_PARTS_REGEX = Regex("""^(\d+)(?:\.(\d+))?$""")

    /**
     * Normalizes a `<Number>` string for duplicate detection (`"01"`, `"1"`, `"1.0"` → `"1"`).
     * Preserves 2+ digit zero-padded fractional suffixes (e.g. `"1.01"` vs `"1.10"`) so
     * 10+ consecutive side volumes stay distinct.
     * Returns `null` when blank.
     */
    fun canonicalNumberKey(number: String): String? {
        val trimmed = number.trim()
        if (trimmed.isEmpty()) return null
        val match = DECIMAL_PARTS_REGEX.matchEntire(trimmed)
        if (match != null) {
            val intPart = match.groupValues[1].trimStart('0').ifEmpty { "0" }
            val fracPart = match.groupValues[2]
            if (fracPart.isEmpty() || fracPart.all { it == '0' }) {
                return intPart
            }
            // Keep multi-digit fractional strings like "01", "10" verbatim so "1.10" != "1.1"
            return if (fracPart.length >= 2) {
                "$intPart.$fracPart"
            } else {
                "$intPart.${fracPart.trimEnd('0')}"
            }
        }
        val d = trimmed.toDoubleOrNull()
        return if (d != null) {
            if (d % 1.0 == 0.0) {
                d.toLong().toString()
            } else {
                d.toBigDecimal().stripTrailingZeros().toPlainString()
            }
        } else {
            trimmed.lowercase(java.util.Locale.US)
        }
    }

    /**
     * Returns a map of canonical number key → occurrence count for numbers that appear 2+ times.
     */
    fun <T> duplicateNumberCounts(
        books: List<T>,
        numberSelector: (T) -> String,
    ): Map<String, Int> {
        val counts = HashMap<String, Int>()
        for (book in books) {
            val key = canonicalNumberKey(numberSelector(book)) ?: continue
            counts[key] = (counts[key] ?: 0) + 1
        }
        return counts.filterValues { it >= 2 }
    }

    /**
     * Detects the starting integer volume number for a series (e.g. `30` if books start at vol. 30).
     * Falls back to `1` when no positive integer number is present.
     */
    fun detectInitialStartNumber(numbers: List<String>): Int {
        var minInt: Int? = null
        for (raw in numbers) {
            val d = raw.trim().toDoubleOrNull() ?: continue
            if (d in 1.0..99999.0 && d % 1.0 == 0.0) {
                val asInt = d.toInt()
                if (minInt == null || asInt < minInt) {
                    minInt = asInt
                }
            }
        }
        return minInt ?: 1
    }

    /**
     * Computes sequential `<Number>` strings for an ordered list of side/extra volume flags:
     * - normal item increments the integer counter starting at [startNumber] (`start`, `start+1`, ...)
     * - a single side item uses `<currentInt>.5` (`0.5`, `1.5`, `2.5`, ...)
     * - 2+ consecutive side items between two integers use `<currentInt>.1`, `<currentInt>.2`, ...
     *   (zero-padded to 2 digits if 10+ consecutive items appear so decimal sort order stays intact)
     *   without advancing the integer counter.
     */
    fun computeSequentialNumbers(
        isHalfFlags: List<Boolean>,
        startNumber: Int = 1,
    ): List<String> {
        val result = ArrayList<String>(isHalfFlags.size)
        var currentInt = (startNumber - 1).coerceAtLeast(0)
        var i = 0
        while (i < isHalfFlags.size) {
            if (!isHalfFlags[i]) {
                currentInt += 1
                result.add(currentInt.toString())
                i += 1
            } else {
                var runEnd = i
                while (runEnd < isHalfFlags.size && isHalfFlags[runEnd]) {
                    runEnd += 1
                }
                val runLength = runEnd - i
                if (runLength == 1) {
                    result.add("$currentInt.5")
                } else {
                    val padWidth = if (runLength >= 10) 2 else 1
                    for (offset in 1..runLength) {
                        val frac = if (padWidth > 1) {
                            offset.toString().padStart(padWidth, '0')
                        } else {
                            offset.toString()
                        }
                        result.add("$currentInt.$frac")
                    }
                }
                i = runEnd
            }
        }
        return result
    }
}
