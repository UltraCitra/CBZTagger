package com.cbztagger.app.data

import android.content.Context
import android.net.Uri
import com.cbztagger.app.core.ComicInfo
import com.cbztagger.app.core.ComicInfoXml
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class LibraryScanCacheStats(
    val entryCount: Int = 0,
    val sizeBytes: Long = 0L,
)

/**
 * Persistent disk-backed cache for scanned CBZ library metadata (`CbzDocumentItem` lists),
 * keyed by SAF folder tree URI. Speeds up startup folder scanning by allowing unchanged files
 * (matching URI, name, size, and lastModified) to skip opening and parsing CBZ archives.
 */
class LibraryScanCache(private val context: Context) {
    private val cacheDir: File
        get() = File(context.cacheDir, CACHE_DIR_NAME)

    fun load(treeUri: Uri): List<CbzDocumentItem> {
        val file = cacheFileFor(treeUri)
        if (!file.exists() || !file.isFile) return emptyList()
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            if (root.optInt("version", 0) != CACHE_VERSION) return emptyList()
            val arr = root.optJSONArray("items") ?: return emptyList()
            val result = ArrayList<CbzDocumentItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val uriStr = obj.optString("uri").takeIf { it.isNotBlank() } ?: continue
                val displayName = obj.optString("displayName").takeIf { it.isNotBlank() } ?: continue
                val xml = obj.optString("comicInfoXml", "")
                val comicInfo = if (xml.isNotBlank()) {
                    runCatching { ComicInfoXml.parse(xml.toByteArray(Charsets.UTF_8)) }.getOrNull() ?: ComicInfo()
                } else {
                    ComicInfo()
                }
                result += CbzDocumentItem(
                    uri = Uri.parse(uriStr),
                    displayName = displayName,
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    lastModified = obj.optLong("lastModified", 0L),
                    pageCount = obj.optInt("pageCount", 0),
                    hasComicInfo = obj.optBoolean("hasComicInfo", false),
                    comicInfo = comicInfo,
                    compressionSummary = obj.optString("compressionSummary", ""),
                    coverEntryName = obj.optString("coverEntryName", "").takeIf { it.isNotBlank() },
                    parentDocId = obj.optString("parentDocId", "").takeIf { it.isNotBlank() },
                    relativeFolder = obj.optString("relativeFolder", ""),
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    fun save(treeUri: Uri, items: List<CbzDocumentItem>) {
        runCatching {
            val dir = cacheDir
            if (!dir.exists()) dir.mkdirs()
            val arr = JSONArray()
            for (item in items) {
                val obj = JSONObject().apply {
                    put("uri", item.uri.toString())
                    put("displayName", item.displayName)
                    put("sizeBytes", item.sizeBytes)
                    put("lastModified", item.lastModified)
                    put("pageCount", item.pageCount)
                    put("hasComicInfo", item.hasComicInfo)
                    if (item.hasComicInfo) {
                        put("comicInfoXml", ComicInfoXml.serialize(item.comicInfo).toString(Charsets.UTF_8))
                    }
                    put("compressionSummary", item.compressionSummary)
                    put("coverEntryName", item.coverEntryName.orEmpty())
                    put("parentDocId", item.parentDocId.orEmpty())
                    put("relativeFolder", item.relativeFolder)
                }
                arr.put(obj)
            }
            val root = JSONObject().apply {
                put("version", CACHE_VERSION)
                put("treeUri", treeUri.toString())
                put("entryCount", items.size)
                put("updatedAt", System.currentTimeMillis())
                put("items", arr)
            }
            val target = cacheFileFor(treeUri)
            val tmp = File(dir, "${target.name}.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                target.writeText(root.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    fun stats(): LibraryScanCacheStats {
        val dir = cacheDir
        if (!dir.exists() || !dir.isDirectory) return LibraryScanCacheStats()
        var totalEntries = 0
        var totalBytes = 0L
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".json")) {
                totalBytes += file.length().coerceAtLeast(0L)
                totalEntries += runCatching {
                    val root = JSONObject(file.readText(Charsets.UTF_8))
                    if (root.has("entryCount")) {
                        root.optInt("entryCount", 0)
                    } else {
                        root.optJSONArray("items")?.length() ?: 0
                    }
                }.getOrDefault(0)
            }
        }
        return LibraryScanCacheStats(entryCount = totalEntries, sizeBytes = totalBytes)
    }

    fun allCachedCoverKeys(): Set<String> {
        val dir = cacheDir
        if (!dir.exists() || !dir.isDirectory) return emptySet()
        val keys = HashSet<String>()
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".json")) {
                runCatching {
                    val root = JSONObject(file.readText(Charsets.UTF_8))
                    val arr = root.optJSONArray("items") ?: return@runCatching
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val uriStr = obj.optString("uri").takeIf { it.isNotBlank() } ?: continue
                        val cover = obj.optString("coverEntryName").takeIf { it.isNotBlank() } ?: continue
                        keys += "$uriStr|$cover"
                    }
                }
            }
        }
        return keys
    }

    fun clear() {
        runCatching {
            val dir = cacheDir
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
    }

    private fun cacheFileFor(treeUri: Uri): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(treeUri.toString().toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(24)
        return File(cacheDir, "folder_$hex.json")
    }

    companion object {
        private const val CACHE_DIR_NAME = "library_cache"
        private const val CACHE_VERSION = 1
    }
}
