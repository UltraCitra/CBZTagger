package com.cbztagger.app.data

import android.content.Context
import android.content.SharedPreferences
import com.cbztagger.app.core.FileRenamer
import java.util.Locale

object AppTheme {
    const val SYSTEM = "system"
    const val LIGHT = "light"
    const val DARK = "dark"

    fun normalize(raw: String?): String = when (raw?.lowercase(Locale.US)) {
        LIGHT -> LIGHT
        DARK -> DARK
        else -> SYSTEM
    }
}

data class AppSettings(
    val zipCompressionLevel: Int = -1,
    val lastCompressionSliderLevel: Int = 9,
    val lastBatchCompressLevel: Int = 6,
    val skipInefficientCompression: Boolean = false,
    val compressAddedImages: Boolean = false,
    val renameTemplate: String = FileRenamer.DEFAULT_TEMPLATE,
    val issuePadding: Int = 0,
    val smartCleanup: Boolean = true,
    val useTitleForOneshotRename: Boolean = true,
    val lastFolderUri: String? = null,
    val externalImportFolderUri: String? = null,
    val externalImportFolderName: String? = null,
    val sequentialRenameOnExternalImport: Boolean = false,
    val deleteExternalSourceAfterImport: Boolean = false,
    val showLibraryThumbnails: Boolean = true,
    val flattenLibraryList: Boolean = false,
    val allowLibraryCache: Boolean = true,
    val showPageListThumbnails: Boolean = true,
    val previewFollowMangaDirection: Boolean = false,
    val appLanguage: String = AppLanguage.SYSTEM,
    val appTheme: String = AppTheme.SYSTEM,
    val eInkMode: Boolean = false,
)

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val zipLevel = prefs.getInt(KEY_ZIP_LEVEL, -1).coerceIn(-1, 9)
        val defaultSlider = if (zipLevel in 0..9) zipLevel else 9
        val defaultBatchCompress = if (zipLevel in 0..9) zipLevel else 6
        return AppSettings(
            zipCompressionLevel = zipLevel,
            lastCompressionSliderLevel = prefs.getInt(KEY_LAST_SLIDER_LEVEL, defaultSlider).coerceIn(0, 9),
            lastBatchCompressLevel = prefs.getInt(KEY_LAST_BATCH_COMPRESS_LEVEL, defaultBatchCompress).coerceIn(0, 9),
            skipInefficientCompression = prefs.getBoolean(KEY_SKIP_INEFFICIENT_COMPRESSION, false),
            compressAddedImages = prefs.getBoolean(KEY_COMPRESS_ADDED_IMAGES, false),
            renameTemplate = prefs.getString(KEY_RENAME_TEMPLATE, FileRenamer.DEFAULT_TEMPLATE)
                ?: FileRenamer.DEFAULT_TEMPLATE,
            issuePadding = prefs.getInt(KEY_ISSUE_PADDING, 0).coerceIn(0, 5),
            smartCleanup = prefs.getBoolean(KEY_SMART_CLEANUP, true),
            useTitleForOneshotRename = prefs.getBoolean(KEY_USE_TITLE_FOR_ONESHOT, true),
            lastFolderUri = prefs.getString(KEY_LAST_FOLDER_URI, null),
            externalImportFolderUri = prefs.getString(KEY_EXTERNAL_IMPORT_URI, null),
            externalImportFolderName = prefs.getString(KEY_EXTERNAL_IMPORT_NAME, null),
            sequentialRenameOnExternalImport = prefs.getBoolean(KEY_SEQUENTIAL_RENAME_EXTERNAL_IMPORT, false),
            deleteExternalSourceAfterImport = prefs.getBoolean(KEY_DELETE_EXTERNAL_SOURCE, false),
            showLibraryThumbnails = prefs.getBoolean(KEY_SHOW_LIBRARY_THUMBNAILS, true),
            flattenLibraryList = prefs.getBoolean(KEY_FLATTEN_LIBRARY_LIST, false),
            allowLibraryCache = prefs.getBoolean(KEY_ALLOW_LIBRARY_CACHE, true),
            showPageListThumbnails = prefs.getBoolean(KEY_SHOW_PAGE_LIST_THUMBNAILS, true),
            previewFollowMangaDirection = prefs.getBoolean(KEY_PREVIEW_FOLLOW_MANGA_DIR, false),
            appLanguage = AppLanguage.normalize(prefs.getString(KEY_APP_LANGUAGE, AppLanguage.SYSTEM)),
            appTheme = AppTheme.normalize(prefs.getString(KEY_APP_THEME, AppTheme.SYSTEM)),
            eInkMode = prefs.getBoolean(KEY_EINK_MODE, false),
        )
    }

    fun save(settings: AppSettings) {
        val clampedZip = settings.zipCompressionLevel.coerceIn(-1, 9)
        val clampedSlider = if (clampedZip in 0..9) {
            clampedZip
        } else {
            settings.lastCompressionSliderLevel.coerceIn(0, 9)
        }
        // Use commit() so settings are flushed synchronously to disk before process kill
        prefs.edit()
            .putInt(KEY_ZIP_LEVEL, clampedZip)
            .putInt(KEY_LAST_SLIDER_LEVEL, clampedSlider)
            .putInt(KEY_LAST_BATCH_COMPRESS_LEVEL, settings.lastBatchCompressLevel.coerceIn(0, 9))
            .putBoolean(KEY_SKIP_INEFFICIENT_COMPRESSION, settings.skipInefficientCompression)
            .putBoolean(KEY_COMPRESS_ADDED_IMAGES, settings.compressAddedImages)
            .putString(KEY_RENAME_TEMPLATE, settings.renameTemplate)
            .putInt(KEY_ISSUE_PADDING, settings.issuePadding.coerceIn(0, 5))
            .putBoolean(KEY_SMART_CLEANUP, settings.smartCleanup)
            .putBoolean(KEY_USE_TITLE_FOR_ONESHOT, settings.useTitleForOneshotRename)
            .putString(KEY_LAST_FOLDER_URI, settings.lastFolderUri)
            .putString(KEY_EXTERNAL_IMPORT_URI, settings.externalImportFolderUri)
            .putString(KEY_EXTERNAL_IMPORT_NAME, settings.externalImportFolderName)
            .putBoolean(KEY_SEQUENTIAL_RENAME_EXTERNAL_IMPORT, settings.sequentialRenameOnExternalImport)
            .putBoolean(KEY_DELETE_EXTERNAL_SOURCE, settings.deleteExternalSourceAfterImport)
            .putBoolean(KEY_SHOW_LIBRARY_THUMBNAILS, settings.showLibraryThumbnails)
            .putBoolean(KEY_FLATTEN_LIBRARY_LIST, settings.flattenLibraryList)
            .putBoolean(KEY_ALLOW_LIBRARY_CACHE, settings.allowLibraryCache)
            .putBoolean(KEY_SHOW_PAGE_LIST_THUMBNAILS, settings.showPageListThumbnails)
            .putBoolean(KEY_PREVIEW_FOLLOW_MANGA_DIR, settings.previewFollowMangaDirection)
            .putString(KEY_APP_LANGUAGE, AppLanguage.normalize(settings.appLanguage))
            .putString(KEY_APP_THEME, AppTheme.normalize(settings.appTheme))
            .putBoolean(KEY_EINK_MODE, settings.eInkMode)
            .commit()
    }

    companion object {
        const val PREFS_NAME = "comictag_mobile_prefs"
        const val KEY_APP_LANGUAGE = "app_language"
        const val KEY_APP_THEME = "app_theme"
        private const val KEY_ZIP_LEVEL = "zip_compression_level"
        private const val KEY_LAST_SLIDER_LEVEL = "last_compression_slider_level"
        private const val KEY_LAST_BATCH_COMPRESS_LEVEL = "last_batch_compress_level"
        private const val KEY_SKIP_INEFFICIENT_COMPRESSION = "skip_inefficient_compression"
        private const val KEY_COMPRESS_ADDED_IMAGES = "compress_added_images"
        private const val KEY_RENAME_TEMPLATE = "rename_template"
        private const val KEY_ISSUE_PADDING = "issue_padding"
        private const val KEY_SMART_CLEANUP = "smart_cleanup"
        private const val KEY_USE_TITLE_FOR_ONESHOT = "use_title_for_oneshot_rename"
        private const val KEY_LAST_FOLDER_URI = "last_folder_uri"
        private const val KEY_EXTERNAL_IMPORT_URI = "external_import_folder_uri"
        private const val KEY_EXTERNAL_IMPORT_NAME = "external_import_folder_name"
        private const val KEY_SEQUENTIAL_RENAME_EXTERNAL_IMPORT = "sequential_rename_external_import"
        private const val KEY_DELETE_EXTERNAL_SOURCE = "delete_external_source_after_import"
        private const val KEY_SHOW_LIBRARY_THUMBNAILS = "show_library_thumbnails"
        private const val KEY_FLATTEN_LIBRARY_LIST = "flatten_library_list"
        private const val KEY_ALLOW_LIBRARY_CACHE = "allow_library_cache"
        private const val KEY_SHOW_PAGE_LIST_THUMBNAILS = "show_page_list_thumbnails"
        private const val KEY_PREVIEW_FOLLOW_MANGA_DIR = "preview_follow_manga_direction"
        private const val KEY_EINK_MODE = "eink_mode"
    }
}
