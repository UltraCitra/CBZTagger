package com.cbztagger.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryCacheMatcherTest {

    @Test
    fun exactUriMatchReturnsExactKind() {
        val cached = mapOf(
            "uri://folderA/vol1.cbz" to CacheCandidateMeta("uri://folderA/vol1.cbz", "vol1.cbz", 1000L, 2000L),
        )
        val discovered = listOf(
            CacheCandidateMeta("uri://folderA/vol1.cbz", "vol1.cbz", 1000L, 2000L),
        )

        val result = LibraryCacheMatcher.match(cached, discovered)
        assertEquals(CacheReuseMatch("uri://folderA/vol1.cbz", CacheMatchKind.EXACT_URI), result["uri://folderA/vol1.cbz"])
    }

    @Test
    fun movedFileReusesCacheByUniqueFingerprint() {
        val cached = mapOf(
            "uri://folderA/vol1.cbz" to CacheCandidateMeta("uri://folderA/vol1.cbz", "vol1.cbz", 12345L, 99999L),
            "uri://folderA/vol2.cbz" to CacheCandidateMeta("uri://folderA/vol2.cbz", "vol2.cbz", 54321L, 88888L),
        )
        val discovered = listOf(
            CacheCandidateMeta("uri://folderB/vol1.cbz", "vol1.cbz", 12345L, 99999L),
            CacheCandidateMeta("uri://folderA/vol2.cbz", "vol2.cbz", 54321L, 88888L),
        )

        val result = LibraryCacheMatcher.match(cached, discovered)
        assertEquals(CacheReuseMatch("uri://folderA/vol1.cbz", CacheMatchKind.MOVED_FINGERPRINT), result["uri://folderB/vol1.cbz"])
        assertEquals(CacheReuseMatch("uri://folderA/vol2.cbz", CacheMatchKind.EXACT_URI), result["uri://folderA/vol2.cbz"])
    }

    @Test
    fun copiedFileDoesNotStealOriginalCache() {
        val cached = mapOf(
            "uri://folderA/vol1.cbz" to CacheCandidateMeta("uri://folderA/vol1.cbz", "vol1.cbz", 12345L, 99999L),
        )
        val discovered = listOf(
            CacheCandidateMeta("uri://folderA/vol1.cbz", "vol1.cbz", 12345L, 99999L),
            CacheCandidateMeta("uri://folderB/vol1.cbz", "vol1.cbz", 12345L, 99999L),
        )

        val result = LibraryCacheMatcher.match(cached, discovered)
        assertEquals(CacheMatchKind.EXACT_URI, result["uri://folderA/vol1.cbz"]?.kind)
        assertNull(result["uri://folderB/vol1.cbz"])
    }

    @Test
    fun ambiguousMovedFingerprintsAreNotReused() {
        val cached = mapOf(
            "uri://a/vol1.cbz" to CacheCandidateMeta("uri://a/vol1.cbz", "vol1.cbz", 1000L, 2000L),
            "uri://b/vol1.cbz" to CacheCandidateMeta("uri://b/vol1.cbz", "vol1.cbz", 1000L, 2000L),
        )
        val discovered = listOf(
            CacheCandidateMeta("uri://c/vol1.cbz", "vol1.cbz", 1000L, 2000L),
        )

        val result = LibraryCacheMatcher.match(cached, discovered)
        assertTrue(result.isEmpty())
    }

    @Test
    fun missingSizeOrTimestampSkipsFingerprintFallback() {
        val cached = mapOf(
            "uri://a/vol1.cbz" to CacheCandidateMeta("uri://a/vol1.cbz", "vol1.cbz", 1000L, 0L),
        )
        val discovered = listOf(
            CacheCandidateMeta("uri://b/vol1.cbz", "vol1.cbz", 1000L, 0L),
        )

        val result = LibraryCacheMatcher.match(cached, discovered)
        assertTrue(result.isEmpty())
    }
}
