package com.cbztagger.app.core

data class CacheCandidateMeta(
    val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModified: Long,
)

enum class CacheMatchKind {
    EXACT_URI,
    MOVED_FINGERPRINT,
}

data class CacheReuseMatch(
    val cachedUri: String,
    val kind: CacheMatchKind,
)

/**
 * Matches newly discovered CBZ files against previously cached entries.
 *
 * Pass 1 matches by exact URI with unchanged name/size/lastModified.
 * Pass 2 reuses metadata for moved files when a disappeared cache entry and an unmatched
 * discovered file share a unique `(displayName, sizeBytes, lastModified)` fingerprint.
 */
object LibraryCacheMatcher {
    private data class FileFingerprint(
        val displayName: String,
        val sizeBytes: Long,
        val lastModified: Long,
    )

    fun isValidMatch(cached: CacheCandidateMeta, current: CacheCandidateMeta): Boolean =
        cached.displayName == current.displayName &&
            (current.sizeBytes > 0L || current.lastModified > 0L) &&
            (current.sizeBytes <= 0L || cached.sizeBytes == current.sizeBytes) &&
            (current.lastModified <= 0L || cached.lastModified == current.lastModified)

    fun match(
        cachedByUri: Map<String, CacheCandidateMeta>,
        discovered: List<CacheCandidateMeta>,
    ): Map<String, CacheReuseMatch> {
        if (cachedByUri.isEmpty() || discovered.isEmpty()) return emptyMap()

        val matches = LinkedHashMap<String, CacheReuseMatch>(discovered.size)
        val usedCachedUris = HashSet<String>(discovered.size)
        val unmatchedDiscovered = ArrayList<CacheCandidateMeta>()

        for (current in discovered) {
            val cached = cachedByUri[current.uri]
            if (cached != null && isValidMatch(cached, current)) {
                matches[current.uri] = CacheReuseMatch(cached.uri, CacheMatchKind.EXACT_URI)
                usedCachedUris += cached.uri
            } else {
                unmatchedDiscovered += current
            }
        }

        if (unmatchedDiscovered.isEmpty()) return matches

        val disappearedByFp = HashMap<FileFingerprint, MutableList<CacheCandidateMeta>>()
        for (cached in cachedByUri.values) {
            if (cached.uri in usedCachedUris) continue
            if (cached.sizeBytes <= 0L || cached.lastModified <= 0L) continue
            val fp = FileFingerprint(cached.displayName, cached.sizeBytes, cached.lastModified)
            disappearedByFp.getOrPut(fp) { mutableListOf() }.add(cached)
        }

        val unmatchedByFp = HashMap<FileFingerprint, MutableList<CacheCandidateMeta>>()
        for (current in unmatchedDiscovered) {
            if (current.sizeBytes <= 0L || current.lastModified <= 0L) continue
            val fp = FileFingerprint(current.displayName, current.sizeBytes, current.lastModified)
            unmatchedByFp.getOrPut(fp) { mutableListOf() }.add(current)
        }

        for ((fp, currentList) in unmatchedByFp) {
            if (currentList.size != 1) continue
            val cachedList = disappearedByFp[fp] ?: continue
            if (cachedList.size != 1) continue
            val current = currentList.first()
            val cached = cachedList.first()
            matches[current.uri] = CacheReuseMatch(cached.uri, CacheMatchKind.MOVED_FINGERPRINT)
        }

        return matches
    }
}
