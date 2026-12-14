package com.cbztagger.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

data class CoverDiskCacheStats(
    val fileCount: Int = 0,
    val sizeBytes: Long = 0L,
)

/**
 * Persistent disk cache for downscaled cover thumbnails stored as low-size WebP files
 * (max 256px, quality 78) under `cacheDir/cover_cache/`.
 */
class CoverThumbnailDiskCache(private val context: Context) {
    private val cacheDir: File
        get() = File(context.cacheDir, CACHE_DIR_NAME)

    fun load(cacheKey: String): Bitmap? {
        val file = fileFor(cacheKey)
        if (!file.isFile || file.length() <= 0L) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    fun save(cacheKey: String, bitmap: Bitmap): Bitmap {
        val scaled = scaleDownIfNeeded(bitmap, MAX_DIMENSION_PX)
        runCatching {
            val dir = cacheDir
            if (!dir.exists()) dir.mkdirs()
            val bytes = encodeWebp(scaled, WEBP_QUALITY) ?: return@runCatching
            val target = fileFor(cacheKey)
            val tmp = File(dir, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
        }
        return scaled
    }

    fun move(oldKey: String, newKey: String) {
        if (oldKey == newKey) return
        runCatching {
            val oldFile = fileFor(oldKey)
            if (!oldFile.isFile) return@runCatching
            val newFile = fileFor(newKey)
            if (newFile.exists()) newFile.delete()
            if (!oldFile.renameTo(newFile)) {
                oldFile.copyTo(newFile, overwrite = true)
                oldFile.delete()
            }
        }
    }

    fun remove(cacheKey: String) {
        runCatching {
            val file = fileFor(cacheKey)
            if (file.exists()) file.delete()
        }
    }

    fun stats(): CoverDiskCacheStats {
        val dir = cacheDir
        if (!dir.exists() || !dir.isDirectory) return CoverDiskCacheStats()
        var count = 0
        var bytes = 0L
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".webp")) {
                count++
                bytes += file.length().coerceAtLeast(0L)
            }
        }
        return CoverDiskCacheStats(fileCount = count, sizeBytes = bytes)
    }

    fun pruneKeeping(validKeys: Set<String>): Int {
        val dir = cacheDir
        if (!dir.exists() || !dir.isDirectory) return 0
        val validNames = validKeys.mapTo(HashSet(validKeys.size)) { fileNameFor(it) }
        var removed = 0
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".webp") && file.name !in validNames) {
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    removed++
                }
            }
        }
        return removed
    }

    fun clear() {
        runCatching {
            val dir = cacheDir
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    private fun fileNameFor(cacheKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(cacheKey.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(24)
        return "cover_$hex.webp"
    }

    private fun fileFor(cacheKey: String): File = File(cacheDir, fileNameFor(cacheKey))

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimPx: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxDimPx || w <= 0 || h <= 0) return bitmap
        val scale = maxDimPx.toFloat() / longest.toFloat()
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        return runCatching {
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        }.getOrDefault(bitmap)
    }

    private fun encodeWebp(bitmap: Bitmap, quality: Int): ByteArray? {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        val out = ByteArrayOutputStream()
        if (!bitmap.compress(format, quality, out)) return null
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }

    companion object {
        const val CACHE_DIR_NAME = "cover_cache"
        const val MAX_DIMENSION_PX = 256
        const val WEBP_QUALITY = 78
    }
}
