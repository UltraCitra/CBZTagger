package com.cbztagger.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cbztagger.app.R
import com.cbztagger.app.core.BatchTagPatch
import com.cbztagger.app.core.CbzArchive
import com.cbztagger.app.core.ComicInfo
import com.cbztagger.app.core.ExternalFolderImporter
import com.cbztagger.app.core.FileRenamer
import com.cbztagger.app.core.FilenameParser
import com.cbztagger.app.core.LibraryFolderTree
import com.cbztagger.app.data.AppLanguage
import com.cbztagger.app.data.AppLocaleHelper
import com.cbztagger.app.data.AppPreferences
import com.cbztagger.app.data.AppSettings
import com.cbztagger.app.data.CbzDocumentItem
import com.cbztagger.app.data.CoverThumbnailDiskCache
import com.cbztagger.app.data.ExternalFolderCandidate
import com.cbztagger.app.data.LibraryScanCache
import com.cbztagger.app.data.SafCbzRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class ActiveScreen {
    LIBRARY,
    EDITOR,
    SETTINGS,
}

data class ProgressState(
    val title: String,
    val detail: String = "",
    val current: Int = 0,
    val total: Int = 0,
)

data class EditorState(
    val item: CbzDocumentItem,
    val draft: ComicInfo,
    val pageNames: List<String> = emptyList(),
    val compressionLevel: Int = -1,
    val isDirty: Boolean = false,
    val pendingSequentialPageRename: Boolean = false,
) {
    val hasUnsavedChanges: Boolean
        get() = pendingSequentialPageRename || (isDirty && draft != item.comicInfo)

    val displayedPageNames: List<String>
        get() = if (pendingSequentialPageRename) {
            CbzArchive.planSequentialPageRenames(pageNames).map { it.second }
        } else {
            pageNames
        }
}

data class ExternalImportUiState(
    val sourceTreeUri: Uri,
    val sourceFolderName: String,
    val destTreeUri: Uri,
    val destFolderName: String,
    val isDestSameAsSource: Boolean,
    val candidates: List<ExternalFolderCandidate>,
    val alreadyImportedNames: Set<String>,
)

data class CacheStorageStats(
    val libraryEntryCount: Int = 0,
    val libraryBytes: Long = 0L,
    val coverCount: Int = 0,
    val coverBytes: Long = 0L,
    val tempBytes: Long = 0L,
) {
    val totalBytes: Long get() = libraryBytes + coverBytes + tempBytes
    val totalCount: Int get() = libraryEntryCount + coverCount
}

data class MainUiState(
    val screen: ActiveScreen = ActiveScreen.LIBRARY,
    val settings: AppSettings = AppSettings(),
    val cacheStats: CacheStorageStats = CacheStorageStats(),
    val currentFolderName: String? = null,
    val currentLibraryFolder: String = "",
    val items: List<CbzDocumentItem> = emptyList(),
    val selectedUris: Set<Uri> = emptySet(),
    val editor: EditorState? = null,
    val externalImport: ExternalImportUiState? = null,
    val progress: ProgressState? = null,
    val statusMessage: String? = null,
) {
    val isSelectionMode: Boolean get() = selectedUris.isNotEmpty()
    val selectedItems: List<CbzDocumentItem> get() = items.filter { it.uri in selectedUris }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = AppPreferences(application)
    private val repo = SafCbzRepository(application)
    private val libraryScanCache = LibraryScanCache(application)
    private val coverDiskCache = CoverThumbnailDiskCache(application)
    @Volatile
    private var currentTreeUri: Uri? = null

    private val coverThumbnailCache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(
        ((Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt()).coerceIn(4 * 1024, 24 * 1024),
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val coverDecodeSemaphore = Semaphore(2)

    private fun coverCacheKey(uri: Uri, entryName: String): String = "${uri}|${entryName}"

    fun getCachedCoverThumbnail(uri: Uri, entryName: String?): Bitmap? {
        if (!_uiState.value.settings.allowLibraryCache || entryName.isNullOrBlank()) return null
        return coverThumbnailCache.get(coverCacheKey(uri, entryName))
    }

    suspend fun loadCoverThumbnail(uri: Uri, entryName: String): Bitmap? {
        val useCache = _uiState.value.settings.allowLibraryCache
        val key = coverCacheKey(uri, entryName)
        if (useCache) {
            coverThumbnailCache.get(key)?.let { return it }
            val fromDisk = withContext(Dispatchers.IO) { coverDiskCache.load(key) }
            if (fromDisk != null) {
                if (_uiState.value.settings.allowLibraryCache) {
                    coverThumbnailCache.put(key, fromDisk)
                }
                return fromDisk
            }
        }
        val decoded = coverDecodeSemaphore.withPermit {
            if (useCache) {
                coverThumbnailCache.get(key)?.let { return@withPermit it }
                val fromDisk = withContext(Dispatchers.IO) { coverDiskCache.load(key) }
                if (fromDisk != null) {
                    if (_uiState.value.settings.allowLibraryCache) {
                        coverThumbnailCache.put(key, fromDisk)
                    }
                    return@withPermit fromDisk
                }
            }
            val raw = repo.loadThumbnail(uri, entryName, maxDimension = CoverThumbnailDiskCache.MAX_DIMENSION_PX)
                ?: return@withPermit null
            if (_uiState.value.settings.allowLibraryCache) {
                withContext(Dispatchers.IO) { coverDiskCache.save(key, raw) }
            } else {
                raw
            }
        }
        if (decoded != null && _uiState.value.settings.allowLibraryCache) {
            coverThumbnailCache.put(key, decoded)
        }
        return decoded
    }

    private fun moveCachedCoverThumbnail(oldUri: Uri, newUri: Uri, entryName: String?) {
        if (entryName.isNullOrBlank() || oldUri == newUri) return
        val oldKey = coverCacheKey(oldUri, entryName)
        val newKey = coverCacheKey(newUri, entryName)
        val existing = coverThumbnailCache.remove(oldKey)
        if (existing != null) {
            coverThumbnailCache.put(newKey, existing)
        }
        viewModelScope.launch(Dispatchers.IO) {
            coverDiskCache.move(oldKey, newKey)
        }
    }

    private fun evictCachedCoverThumbnail(uri: Uri, entryName: String?) {
        if (entryName.isNullOrBlank()) return
        val key = coverCacheKey(uri, entryName)
        coverThumbnailCache.remove(key)
        viewModelScope.launch(Dispatchers.IO) {
            coverDiskCache.remove(key)
        }
    }

    private fun str(@StringRes resId: Int, vararg args: Any): String =
        AppLocaleHelper.wrapContext(getApplication()).getString(resId, *args)

    private fun sortLibraryItems(items: Collection<CbzDocumentItem>): List<CbzDocumentItem> =
        items.sortedWith(CbzDocumentItem.LIBRARY_COMPARATOR)

    private val _uiState = MutableStateFlow(
        MainUiState(
            settings = prefs.load().let { loaded ->
                val effective = AppLocaleHelper.resolveEffectiveLanguage(application, loaded.appLanguage)
                if (effective != loaded.appLanguage) loaded.copy(appLanguage = effective) else loaded
            },
        ),
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        val lastFolder = _uiState.value.settings.lastFolderUri
        if (!lastFolder.isNullOrBlank()) {
            openFolder(Uri.parse(lastFolder), persist = false)
        }
    }

    fun updateAppLanguage(languageCode: String) {
        val normalized = AppLanguage.normalize(languageCode)
        val updated = _uiState.value.settings.copy(appLanguage = normalized)
        prefs.save(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun navigateTo(screen: ActiveScreen) {
        val leavingEditor = _uiState.value.screen == ActiveScreen.EDITOR && screen != ActiveScreen.EDITOR
        _uiState.update { it.copy(screen = screen) }
        if (leavingEditor) {
            viewModelScope.launch { repo.closeEditorSession() }
        }
        if (screen == ActiveScreen.SETTINGS) {
            refreshCacheStats()
        }
    }

    fun refreshCacheStats() {
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) {
                computeCacheStats()
            }
            _uiState.update { it.copy(cacheStats = stats) }
        }
    }

    fun clearAllCaches() {
        viewModelScope.launch {
            coverThumbnailCache.evictAll()
            val stats = withContext(Dispatchers.IO) {
                libraryScanCache.clear()
                coverDiskCache.clear()
                clearCacheDirectory(getApplication<Application>().cacheDir)
                computeCacheStats()
            }
            _uiState.update {
                it.copy(
                    cacheStats = stats,
                    statusMessage = str(R.string.msg_cache_cleared),
                )
            }
        }
    }

    private fun persistLibraryCacheIfEnabled(items: List<CbzDocumentItem>, pruneOrphanCovers: Boolean = false) {
        if (!_uiState.value.settings.allowLibraryCache) return
        val treeUri = currentTreeUri ?: return
        viewModelScope.launch(Dispatchers.IO) {
            libraryScanCache.save(treeUri, items)
            if (pruneOrphanCovers) {
                coverDiskCache.pruneKeeping(libraryScanCache.allCachedCoverKeys())
            }
        }
    }

    private fun computeCacheStats(): CacheStorageStats {
        val scanStats = libraryScanCache.stats()
        val coverStats = coverDiskCache.stats()
        val (_, tempBytes) = computeDirectoryStats(
            getApplication<Application>().cacheDir,
            excludeDirNames = setOf("library_cache", CoverThumbnailDiskCache.CACHE_DIR_NAME),
        )
        return CacheStorageStats(
            libraryEntryCount = scanStats.entryCount,
            libraryBytes = scanStats.sizeBytes,
            coverCount = coverStats.fileCount,
            coverBytes = coverStats.sizeBytes,
            tempBytes = tempBytes,
        )
    }

    private fun computeDirectoryStats(dir: File?, excludeDirNames: Set<String> = emptySet()): Pair<Int, Long> {
        if (dir == null || !dir.exists()) return 0 to 0L
        var count = 0
        var bytes = 0L
        val stack = ArrayDeque<File>()
        stack.add(dir)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (current == dir && child.name in excludeDirNames) continue
                if (child.isDirectory) {
                    stack.add(child)
                } else if (child.isFile) {
                    count++
                    bytes += child.length().coerceAtLeast(0L)
                }
            }
        }
        return count to bytes
    }

    private fun clearCacheDirectory(dir: File?) {
        if (dir == null || !dir.exists()) return
        dir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
    }

    override fun onCleared() {
        super.onCleared()
        repo.closeEditorSessionImmediate()
    }

    fun updateSettings(newSettings: AppSettings) {
        val normalized = newSettings.copy(
            zipCompressionLevel = newSettings.zipCompressionLevel.coerceIn(-1, 9),
            lastCompressionSliderLevel = if (newSettings.zipCompressionLevel in 0..9) {
                newSettings.zipCompressionLevel
            } else {
                newSettings.lastCompressionSliderLevel.coerceIn(0, 9)
            },
        )
        val prevAllowCache = _uiState.value.settings.allowLibraryCache
        prefs.save(normalized)
        _uiState.update { state ->
            state.copy(
                settings = normalized,
                currentLibraryFolder = if (normalized.flattenLibraryList) "" else state.currentLibraryFolder,
                editor = state.editor?.copy(compressionLevel = normalized.zipCompressionLevel),
            )
        }
        if (!normalized.allowLibraryCache) {
            coverThumbnailCache.evictAll()
            viewModelScope.launch {
                val stats = withContext(Dispatchers.IO) {
                    libraryScanCache.clear()
                    coverDiskCache.clear()
                    computeCacheStats()
                }
                _uiState.update { it.copy(cacheStats = stats) }
            }
        } else if (!prevAllowCache) {
            val treeUri = currentTreeUri
            val currentItems = _uiState.value.items
            if (treeUri != null && currentItems.isNotEmpty()) {
                viewModelScope.launch {
                    val stats = withContext(Dispatchers.IO) {
                        libraryScanCache.save(treeUri, currentItems)
                        computeCacheStats()
                    }
                    _uiState.update { it.copy(cacheStats = stats) }
                }
            }
        }
    }

    fun openFolder(treeUri: Uri, persist: Boolean = true) {
        currentTreeUri = treeUri
        if (persist) {
            val updated = _uiState.value.settings.copy(lastFolderUri = treeUri.toString())
            prefs.save(updated)
            _uiState.update { it.copy(settings = updated) }
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    progress = ProgressState(str(R.string.progress_scanning_folder)),
                    currentLibraryFolder = "",
                    selectedUris = emptySet(),
                )
            }
            runCatching {
                val useCache = _uiState.value.settings.allowLibraryCache
                val cachedByUri = if (useCache) {
                    withContext(Dispatchers.IO) {
                        libraryScanCache.load(treeUri).associateBy { it.uri.toString() }
                    }
                } else {
                    emptyMap()
                }
                val folderName = repo.resolveFolderDisplayName(treeUri)
                val loaded = repo.listFolder(treeUri, cachedByUri) { processed, total ->
                    _uiState.update {
                        it.copy(
                            progress = ProgressState(
                                title = str(R.string.progress_scanning_folder),
                                detail = "$processed / $total",
                                current = processed,
                                total = total,
                            ),
                        )
                    }
                }
                folderName to loaded
            }
                .onSuccess { (folderName, loaded) ->
                    coverThumbnailCache.evictAll()
                    val sortedLoaded = sortLibraryItems(loaded)
                    persistLibraryCacheIfEnabled(sortedLoaded, pruneOrphanCovers = true)
                    _uiState.update {
                        it.copy(
                            currentFolderName = folderName,
                            items = sortedLoaded,
                            progress = null,
                            statusMessage = str(R.string.msg_folder_loaded, sortedLoaded.size),
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            progress = null,
                            statusMessage = str(R.string.msg_folder_open_failed, err.localizedMessage ?: err.message ?: ""),
                        )
                    }
                }
        }
    }

    fun addIndividualFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(progress = ProgressState(str(R.string.progress_reading_files), total = uris.size)) }
            val existing = _uiState.value.items.associateBy { it.uri }.toMutableMap()
            var added = 0
            uris.forEachIndexed { index, uri ->
                _uiState.update {
                    it.copy(progress = ProgressState(str(R.string.progress_reading_files), current = index + 1, total = uris.size))
                }
                runCatching { repo.inspectUri(uri) }
                    .onSuccess { item ->
                        existing[item.uri] = item
                        added++
                    }
            }
            val list = sortLibraryItems(existing.values)
            _uiState.update {
                it.copy(
                    items = list,
                    progress = null,
                    statusMessage = str(R.string.msg_files_added, added),
                )
            }
        }
    }

    fun openSingleFromIntent(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(progress = ProgressState(str(R.string.progress_opening_file))) }
            runCatching { repo.inspectUri(uri) }
                .onSuccess { item ->
                    val merged = sortLibraryItems((_uiState.value.items.filterNot { it.uri == uri }) + item)
                    _uiState.update { it.copy(items = merged, progress = null) }
                    openEditor(item)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            progress = null,
                            statusMessage = str(R.string.msg_file_open_failed, err.localizedMessage ?: err.message ?: ""),
                        )
                    }
                }
        }
    }

    fun toggleSelection(uri: Uri) {
        _uiState.update { state ->
            val next = if (uri in state.selectedUris) state.selectedUris - uri else state.selectedUris + uri
            state.copy(selectedUris = next)
        }
    }

    fun openLibrarySubfolder(path: String) {
        val normalized = LibraryFolderTree.normalizePath(path)
        _uiState.update { state ->
            state.copy(
                currentLibraryFolder = normalized,
                selectedUris = emptySet(),
            )
        }
    }

    fun navigateLibraryUp(): Boolean {
        val current = _uiState.value.currentLibraryFolder
        if (_uiState.value.settings.flattenLibraryList || current.isEmpty()) return false
        val parent = LibraryFolderTree.parentPath(current)
        _uiState.update { state ->
            state.copy(
                currentLibraryFolder = parent,
                selectedUris = emptySet(),
            )
        }
        return true
    }

    fun selectAll(uris: Collection<Uri>? = null) {
        _uiState.update { state ->
            val target = uris?.toSet() ?: state.items.map { it.uri }.toSet()
            state.copy(selectedUris = target)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedUris = emptySet()) }
    }

    fun openEditor(item: CbzDocumentItem) {
        val defaultLevel = _uiState.value.settings.zipCompressionLevel
        _uiState.update {
            it.copy(
                screen = ActiveScreen.EDITOR,
                editor = EditorState(
                    item = item,
                    draft = item.comicInfo,
                    compressionLevel = defaultLevel,
                    isDirty = false,
                ),
            )
        }
        viewModelScope.launch {
            val pages = runCatching { repo.loadPageNames(item.uri) }.getOrDefault(emptyList())
            _uiState.update { state ->
                val ed = state.editor ?: return@update state
                if (ed.item.uri != item.uri) return@update state
                state.copy(editor = ed.copy(pageNames = pages))
            }
        }
    }

    fun updateEditorDraft(transform: (ComicInfo) -> ComicInfo) {
        _uiState.update { state ->
            val ed = state.editor ?: return@update state
            state.copy(editor = ed.copy(draft = transform(ed.draft), isDirty = true))
        }
    }

    fun setEditorCompressionLevel(level: Int) {
        _uiState.update { state ->
            val ed = state.editor ?: return@update state
            state.copy(editor = ed.copy(compressionLevel = level.coerceIn(-1, 9)))
        }
    }

    fun parseCurrentFilenameIntoEditor(overwriteExisting: Boolean = true) {
        val ed = _uiState.value.editor ?: return
        val updated = FilenameParser.applyToComicInfo(ed.draft, ed.item.displayName, overwriteExisting)
        _uiState.update {
            it.copy(
                editor = ed.copy(draft = updated, isDirty = true),
                statusMessage = str(R.string.msg_filename_parsed),
            )
        }
    }

    fun setEditorSequentialPageRename(enabled: Boolean) {
        val ed = _uiState.value.editor ?: return
        _uiState.update { state ->
            state.copy(
                editor = ed.copy(pendingSequentialPageRename = enabled),
                statusMessage = str(
                    if (enabled) R.string.msg_pages_rename_queued else R.string.msg_pages_rename_cancelled,
                ),
            )
        }
    }

    fun notifyPagesAlreadySequential() {
        _uiState.update { it.copy(statusMessage = str(R.string.msg_pages_already_sequential)) }
    }

    fun saveEditorComicInfo(navigateBackAfterSave: Boolean = false) {
        val ed = _uiState.value.editor ?: return
        val renameMap = if (ed.pendingSequentialPageRename) {
            CbzArchive.planSequentialPageRenames(ed.pageNames).toMap()
        } else {
            emptyMap()
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(progress = ProgressState(str(R.string.progress_saving_compressing), detail = ed.item.displayName))
            }
            runCatching {
                val res = repo.saveComicInfo(
                    uri = ed.item.uri,
                    comicInfo = ed.draft,
                    compressionLevel = _uiState.value.settings.zipCompressionLevel,
                    entryRenames = renameMap,
                    skipInefficientCompression = _uiState.value.settings.skipInefficientCompression,
                ) { done, total ->
                    _uiState.update { s ->
                        s.copy(
                            progress = ProgressState(
                                title = str(R.string.progress_saving_tags),
                                detail = "${ed.item.displayName} ($done/$total)",
                                current = done,
                                total = total,
                            ),
                        )
                    }
                }
                if (renameMap.isNotEmpty() || navigateBackAfterSave) {
                    repo.closeEditorSession()
                }
                val refreshed = repo.inspectUri(
                    uri = ed.item.uri,
                    knownName = ed.item.displayName,
                    parentDocId = ed.item.parentDocId,
                    relativeFolder = ed.item.relativeFolder,
                )
                val updatedPageNames = if (renameMap.isNotEmpty() && !navigateBackAfterSave) {
                    runCatching { repo.loadPageNames(ed.item.uri) }.getOrElse { ed.displayedPageNames }
                } else if (renameMap.isNotEmpty()) {
                    ed.displayedPageNames
                } else {
                    ed.pageNames
                }
                Triple(res, refreshed, updatedPageNames)
            }.onSuccess { (res, refreshed, updatedPageNames) ->
                _uiState.update { state ->
                    state.copy(
                        screen = if (navigateBackAfterSave) ActiveScreen.LIBRARY else state.screen,
                        items = sortLibraryItems(state.items.map { if (it.uri == refreshed.uri) refreshed else it }),
                        editor = ed.copy(
                            item = refreshed,
                            draft = refreshed.comicInfo,
                            pageNames = updatedPageNames,
                            pendingSequentialPageRename = false,
                            isDirty = false,
                        ),
                        progress = null,
                        statusMessage = str(R.string.msg_save_complete, formatBytes(res.beforeBytes), formatBytes(res.afterBytes)),
                    )
                }
                persistLibraryCacheIfEnabled(_uiState.value.items)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        progress = null,
                        statusMessage = str(R.string.msg_save_failed, err.localizedMessage ?: err.message ?: ""),
                    )
                }
            }
        }
    }

    fun deleteEditorComicInfo() {
        val ed = _uiState.value.editor ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(progress = ProgressState(str(R.string.progress_deleting_xml), detail = ed.item.displayName)) }
            runCatching {
                repo.removeComicInfo(ed.item.uri, compressionLevel = -1)
                repo.inspectUri(
                    uri = ed.item.uri,
                    knownName = ed.item.displayName,
                    parentDocId = ed.item.parentDocId,
                    relativeFolder = ed.item.relativeFolder,
                )
            }.onSuccess { refreshed ->
                _uiState.update { state ->
                    state.copy(
                        items = sortLibraryItems(state.items.map { if (it.uri == refreshed.uri) refreshed else it }),
                        editor = ed.copy(item = refreshed, draft = refreshed.comicInfo, isDirty = false),
                        progress = null,
                        statusMessage = str(R.string.msg_xml_deleted),
                    )
                }
                persistLibraryCacheIfEnabled(_uiState.value.items)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        progress = null,
                        statusMessage = str(R.string.msg_xml_delete_failed, err.localizedMessage ?: err.message ?: ""),
                    )
                }
            }
        }
    }

    fun renameEditorFile(newName: String) {
        val ed = _uiState.value.editor ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(progress = ProgressState(str(R.string.progress_renaming_file), detail = newName)) }
            val renamed = repo.renameDocument(ed.item.uri, newName)
            if (renamed != null) {
                val (renamedUri, actualName) = renamed
                val refreshed = runCatching {
                    repo.inspectUri(
                        uri = renamedUri,
                        knownName = actualName,
                        parentDocId = ed.item.parentDocId,
                        relativeFolder = ed.item.relativeFolder,
                    )
                }.getOrElse {
                    ed.item.copy(uri = renamedUri, displayName = actualName)
                }
                moveCachedCoverThumbnail(ed.item.uri, renamedUri, refreshed.coverEntryName ?: ed.item.coverEntryName)
                _uiState.update { state ->
                    state.copy(
                        items = sortLibraryItems(state.items.map { if (it.uri == ed.item.uri) refreshed else it }),
                        editor = ed.copy(item = refreshed),
                        progress = null,
                        statusMessage = str(R.string.msg_rename_complete, actualName),
                    )
                }
                persistLibraryCacheIfEnabled(_uiState.value.items)
            } else {
                _uiState.update {
                    it.copy(
                        progress = null,
                        statusMessage = str(R.string.msg_rename_failed),
                    )
                }
            }
        }
    }

    suspend fun loadPagePreview(uri: Uri, entryName: String): Bitmap? =
        repo.loadPageBitmapUncached(uri, entryName, maxDimension = 1280)

    suspend fun loadPageListThumbnail(uri: Uri, entryName: String): Bitmap? =
        repo.loadPageBitmapUncached(uri, entryName, maxDimension = 160)

    // --- External Folder Import (<path>/<folder_name>/<images> -> <folder_name>.cbz) ---

    fun setExternalImportFolder(treeUri: Uri, openImportDialogAfter: Boolean = false) {
        viewModelScope.launch {
            val folderName = runCatching { repo.resolveFolderDisplayName(treeUri) }
                .getOrElse { str(R.string.external_folder_fallback) }
            val updated = _uiState.value.settings.copy(
                externalImportFolderUri = treeUri.toString(),
                externalImportFolderName = folderName,
            )
            prefs.save(updated)
            _uiState.update {
                it.copy(
                    settings = updated,
                    statusMessage = if (openImportDialogAfter) null else str(R.string.msg_external_path_set, folderName),
                )
            }
            if (openImportDialogAfter) {
                openExternalImportDialog()
            }
        }
    }

    fun openExternalImportDialog() {
        val extUriStr = _uiState.value.settings.externalImportFolderUri
        if (extUriStr.isNullOrBlank()) {
            _uiState.update { it.copy(statusMessage = str(R.string.msg_external_path_required)) }
            return
        }
        val sourceUri = Uri.parse(extUriStr)
        val destUri = _uiState.value.settings.lastFolderUri
            ?.takeIf { it.isNotBlank() }
            ?.let { Uri.parse(it) }
            ?: sourceUri

        viewModelScope.launch {
            _uiState.update { it.copy(progress = ProgressState(str(R.string.progress_scanning_external))) }
            runCatching {
                val sourceName = _uiState.value.settings.externalImportFolderName
                    ?: repo.resolveFolderDisplayName(sourceUri)
                val destName = if (destUri == sourceUri) {
                    sourceName
                } else {
                    _uiState.value.currentFolderName ?: repo.resolveFolderDisplayName(destUri)
                }
                val candidates = repo.scanExternalImportFolder(sourceUri)
                val existingDestFiles = runCatching { repo.listExistingFileNamesLower(destUri) }
                    .getOrDefault(mutableSetOf())

                val alreadyImported = candidates.mapNotNull { cand ->
                    val expectedCbz = "${ExternalFolderImporter.cleanFilename(cand.folderName)}.cbz".lowercase(Locale.US)
                    if (expectedCbz in existingDestFiles) cand.folderName else null
                }.toSet()

                ExternalImportUiState(
                    sourceTreeUri = sourceUri,
                    sourceFolderName = sourceName,
                    destTreeUri = destUri,
                    destFolderName = destName,
                    isDestSameAsSource = destUri == sourceUri,
                    candidates = candidates,
                    alreadyImportedNames = alreadyImported,
                )
            }.onSuccess { importUi ->
                if (importUi.candidates.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            progress = null,
                            externalImport = null,
                            statusMessage = str(R.string.msg_external_none_found, importUi.sourceFolderName),
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            progress = null,
                            externalImport = importUi,
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        progress = null,
                        externalImport = null,
                        statusMessage = str(R.string.msg_external_scan_failed, err.localizedMessage ?: err.message ?: ""),
                    )
                }
            }
        }
    }

    fun setExternalImportDestination(destTreeUri: Uri) {
        val current = _uiState.value.externalImport ?: return
        viewModelScope.launch {
            runCatching {
                val destName = repo.resolveFolderDisplayName(destTreeUri)
                val existingDestFiles = runCatching { repo.listExistingFileNamesLower(destTreeUri) }
                    .getOrDefault(mutableSetOf())
                val alreadyImported = current.candidates.mapNotNull { cand ->
                    val expectedCbz = "${ExternalFolderImporter.cleanFilename(cand.folderName)}.cbz".lowercase(Locale.US)
                    if (expectedCbz in existingDestFiles) cand.folderName else null
                }.toSet()
                current.copy(
                    destTreeUri = destTreeUri,
                    destFolderName = destName,
                    isDestSameAsSource = destTreeUri == current.sourceTreeUri,
                    alreadyImportedNames = alreadyImported,
                )
            }.onSuccess { updated ->
                _uiState.update { it.copy(externalImport = updated) }
            }
        }
    }

    fun dismissExternalImportDialog() {
        _uiState.update { it.copy(externalImport = null) }
    }

    fun runExternalImport(
        selectedCandidates: List<ExternalFolderCandidate>,
        deleteSourceAfterImport: Boolean,
        sequentialRename: Boolean = false,
    ) {
        val importState = _uiState.value.externalImport ?: return
        if (selectedCandidates.isEmpty()) return

        _uiState.update { it.copy(externalImport = null) }

        viewModelScope.launch {
            val existingNamesLower = runCatching {
                repo.listExistingFileNamesLower(importState.destTreeUri)
            }.getOrDefault(mutableSetOf())

            val importedItems = mutableListOf<CbzDocumentItem>()
            var lastError: String? = null

            selectedCandidates.forEachIndexed { idx, candidate ->
                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_importing_external, idx + 1, selectedCandidates.size),
                            detail = str(R.string.progress_preparing_cbz, candidate.folderName),
                            current = idx,
                            total = selectedCandidates.size,
                        ),
                    )
                }
                runCatching {
                    repo.importExternalFolderToTree(
                        candidate = candidate,
                        sourceTreeUri = importState.sourceTreeUri,
                        destTreeUri = importState.destTreeUri,
                        existingNamesLower = existingNamesLower,
                        deleteSourceAfterImport = deleteSourceAfterImport,
                        sequentialRename = sequentialRename,
                    ) { done, total ->
                        _uiState.update { s ->
                            s.copy(
                                progress = ProgressState(
                                    title = str(R.string.progress_importing_external, idx + 1, selectedCandidates.size),
                                    detail = "${candidate.folderName}.cbz ($done/$total)",
                                    current = done,
                                    total = total,
                                ),
                            )
                        }
                    }
                }.onSuccess { createdItem ->
                    importedItems += createdItem
                }.onFailure { err ->
                    lastError = err.localizedMessage ?: err.message
                }
            }

            val prevSettings = _uiState.value.settings
            val shouldAdoptDestAsLibrary = prevSettings.lastFolderUri.isNullOrBlank() && importedItems.isNotEmpty()
            val updatedSettings = if (shouldAdoptDestAsLibrary) {
                prevSettings.copy(lastFolderUri = importState.destTreeUri.toString()).also { prefs.save(it) }
            } else {
                prevSettings
            }

            val shouldMergeIntoList = shouldAdoptDestAsLibrary ||
                prevSettings.lastFolderUri == importState.destTreeUri.toString()

            val mergedItems = if (shouldMergeIntoList && importedItems.isNotEmpty()) {
                val byUri = _uiState.value.items.associateBy { it.uri }.toMutableMap()
                importedItems.forEach { byUri[it.uri] = it }
                sortLibraryItems(byUri.values)
            } else {
                _uiState.value.items
            }

            val summaryMsg = buildString {
                append(str(R.string.msg_import_complete, importedItems.size, selectedCandidates.size))
                if (lastError != null && importedItems.size < selectedCandidates.size) {
                    append(str(R.string.msg_import_partial_error, lastError ?: ""))
                }
            }

            if (shouldAdoptDestAsLibrary) {
                currentTreeUri = importState.destTreeUri
            }
            _uiState.update {
                it.copy(
                    settings = updatedSettings,
                    currentFolderName = if (shouldAdoptDestAsLibrary) importState.destFolderName else it.currentFolderName,
                    items = mergedItems,
                    progress = null,
                    statusMessage = summaryMsg,
                )
            }
            persistLibraryCacheIfEnabled(_uiState.value.items)
        }
    }

    // --- Batch Operations ---

    fun batchDeleteSelectedFiles() {
        val targets = _uiState.value.selectedItems
        if (targets.isEmpty()) return
        viewModelScope.launch {
            val deletedUris = mutableSetOf<Uri>()
            var failedCount = 0

            targets.forEachIndexed { idx, item ->
                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_batch_deleting, idx + 1, targets.size),
                            detail = item.displayName,
                            current = idx + 1,
                            total = targets.size,
                        ),
                    )
                }
                if (repo.deleteDocument(item.uri)) {
                    deletedUris += item.uri
                    evictCachedCoverThumbnail(item.uri, item.coverEntryName)
                } else {
                    failedCount++
                }
            }

            val summaryMsg = buildString {
                append(str(R.string.msg_batch_delete_done, deletedUris.size, targets.size))
                if (failedCount > 0) {
                    append(" (${str(R.string.msg_batch_rename_failed, failedCount)})")
                }
            }

            _uiState.update { state ->
                state.copy(
                    items = state.items.filterNot { it.uri in deletedUris },
                    selectedUris = emptySet(),
                    progress = null,
                    statusMessage = summaryMsg,
                )
            }
            persistLibraryCacheIfEnabled(_uiState.value.items)
        }
    }

    fun batchRecompress(
        targetLevel: Int,
        skipInefficientCompression: Boolean = _uiState.value.settings.skipInefficientCompression,
    ) {
        val targets = _uiState.value.selectedItems
        if (targets.isEmpty()) return
        val clampedLevel = targetLevel.coerceIn(0, 9)
        val updatedSettings = _uiState.value.settings.copy(
            lastBatchCompressLevel = clampedLevel,
            skipInefficientCompression = skipInefficientCompression,
        )
        prefs.save(updatedSettings)
        _uiState.update { it.copy(settings = updatedSettings) }
        viewModelScope.launch {
            var beforeTotal = 0L
            var afterTotal = 0L
            var successCount = 0
            val updatedMap = _uiState.value.items.associateBy { it.uri }.toMutableMap()

            targets.forEachIndexed { idx, item ->
                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_batch_compressing, idx + 1, targets.size),
                            detail = item.displayName,
                            current = idx + 1,
                            total = targets.size,
                        ),
                    )
                }
                runCatching {
                    val res = repo.recompressOnly(
                        uri = item.uri,
                        compressionLevel = clampedLevel,
                        skipInefficientCompression = skipInefficientCompression,
                    )
                    beforeTotal += res.beforeBytes
                    afterTotal += res.afterBytes
                    updatedMap[item.uri] = repo.inspectUri(
                        uri = item.uri,
                        knownName = item.displayName,
                        parentDocId = item.parentDocId,
                        relativeFolder = item.relativeFolder,
                    )
                    successCount++
                }
            }

            _uiState.update {
                it.copy(
                    items = sortLibraryItems(it.items.map { item -> updatedMap[item.uri] ?: item }),
                    selectedUris = emptySet(),
                    progress = null,
                    statusMessage = str(
                        R.string.msg_batch_compress_done,
                        successCount,
                        targets.size,
                        formatBytes(beforeTotal),
                        formatBytes(afterTotal),
                    ),
                )
            }
            persistLibraryCacheIfEnabled(_uiState.value.items)
        }
    }

    fun batchApplyTags(
        patch: BatchTagPatch,
        compressionLevel: Int,
        skipInefficientCompression: Boolean = _uiState.value.settings.skipInefficientCompression,
    ) {
        val targets = _uiState.value.selectedItems
        if (targets.isEmpty() || !patch.hasChanges) return
        if (compressionLevel in 0..9 && skipInefficientCompression != _uiState.value.settings.skipInefficientCompression) {
            val updatedSettings = _uiState.value.settings.copy(skipInefficientCompression = skipInefficientCompression)
            prefs.save(updatedSettings)
            _uiState.update { it.copy(settings = updatedSettings) }
        }
        viewModelScope.launch {
            var successCount = 0
            val updatedMap = _uiState.value.items.associateBy { it.uri }.toMutableMap()

            targets.forEachIndexed { idx, item ->
                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_batch_saving_tags, idx + 1, targets.size),
                            detail = item.displayName,
                            current = idx + 1,
                            total = targets.size,
                        ),
                    )
                }
                runCatching {
                    val merged = item.comicInfo.applyBatchPatch(patch)
                    repo.saveComicInfo(
                        uri = item.uri,
                        comicInfo = merged,
                        compressionLevel = compressionLevel,
                        skipInefficientCompression = skipInefficientCompression,
                    )
                    updatedMap[item.uri] = repo.inspectUri(
                        uri = item.uri,
                        knownName = item.displayName,
                        parentDocId = item.parentDocId,
                        relativeFolder = item.relativeFolder,
                    )
                    successCount++
                }
            }

            _uiState.update {
                it.copy(
                    items = sortLibraryItems(it.items.map { item -> updatedMap[item.uri] ?: item }),
                    selectedUris = emptySet(),
                    progress = null,
                    statusMessage = str(R.string.msg_batch_tags_done, successCount, targets.size),
                )
            }
            persistLibraryCacheIfEnabled(_uiState.value.items)
        }
    }

    fun batchParseFilenamesAndSave(
        overwriteExisting: Boolean,
        compressionLevel: Int,
        skipInefficientCompression: Boolean = _uiState.value.settings.skipInefficientCompression,
    ) {
        val targets = _uiState.value.selectedItems
        if (targets.isEmpty()) return
        if (compressionLevel in 0..9 && skipInefficientCompression != _uiState.value.settings.skipInefficientCompression) {
            val updatedSettings = _uiState.value.settings.copy(skipInefficientCompression = skipInefficientCompression)
            prefs.save(updatedSettings)
            _uiState.update { it.copy(settings = updatedSettings) }
        }
        viewModelScope.launch {
            var successCount = 0
            val updatedMap = _uiState.value.items.associateBy { it.uri }.toMutableMap()

            targets.forEachIndexed { idx, item ->
                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_batch_parsing, idx + 1, targets.size),
                            detail = item.displayName,
                            current = idx + 1,
                            total = targets.size,
                        ),
                    )
                }
                runCatching {
                    val parsed = FilenameParser.applyToComicInfo(item.comicInfo, item.displayName, overwriteExisting)
                    repo.saveComicInfo(
                        uri = item.uri,
                        comicInfo = parsed,
                        compressionLevel = compressionLevel,
                        skipInefficientCompression = skipInefficientCompression,
                    )
                    updatedMap[item.uri] = repo.inspectUri(
                        uri = item.uri,
                        knownName = item.displayName,
                        parentDocId = item.parentDocId,
                        relativeFolder = item.relativeFolder,
                    )
                    successCount++
                }
            }

            _uiState.update {
                it.copy(
                    items = sortLibraryItems(it.items.map { item -> updatedMap[item.uri] ?: item }),
                    selectedUris = emptySet(),
                    progress = null,
                    statusMessage = str(R.string.msg_batch_parse_done, successCount, targets.size),
                )
            }
            persistLibraryCacheIfEnabled(_uiState.value.items)
        }
    }

    fun batchRename(
        template: String,
        issuePadding: Int,
        smartCleanup: Boolean,
        useTitleForOneshot: Boolean,
    ) {
        val targets = _uiState.value.selectedItems
        if (targets.isEmpty()) return
        val updatedSettings = _uiState.value.settings.copy(
            renameTemplate = template,
            issuePadding = issuePadding.coerceIn(0, 5),
            smartCleanup = smartCleanup,
            useTitleForOneshotRename = useTitleForOneshot,
        )
        prefs.save(updatedSettings)
        _uiState.update { it.copy(settings = updatedSettings) }
        viewModelScope.launch {
            var renamedCount = 0
            var skippedCount = 0
            var failedCount = 0
            val currentItems = _uiState.value.items.toMutableList()

            val rootTreeUri = _uiState.value.settings.lastFolderUri
                ?.takeIf { it.isNotBlank() }
                ?.let { Uri.parse(it) }
            val existingNamesByParent = mutableMapOf<String, MutableSet<String>>()

            suspend fun existingNamesFor(item: CbzDocumentItem): MutableSet<String> {
                val key = item.parentDocId ?: ""
                return existingNamesByParent.getOrPut(key) {
                    val queried = rootTreeUri?.let { tree ->
                        runCatching { repo.listExistingFileNamesLower(tree, item.parentDocId) }.getOrNull()
                    }
                    queried ?: currentItems
                        .filter { (it.parentDocId ?: "") == key }
                        .mapTo(mutableSetOf()) { it.displayName.lowercase(Locale.US) }
                }
            }

            targets.forEachIndexed { idx, item ->
                if (!FileRenamer.hasMetadataForTemplate(item.comicInfo, template, useTitleForOneshot)) {
                    skippedCount++
                    return@forEachIndexed
                }

                val desiredName = FileRenamer.formatFilename(
                    info = item.comicInfo,
                    template = template,
                    issuePadding = issuePadding,
                    smartCleanup = smartCleanup,
                    useTitleForOneshot = useTitleForOneshot,
                )
                if (desiredName == item.displayName) {
                    skippedCount++
                    return@forEachIndexed
                }

                val existingNamesLower = existingNamesFor(item)
                val oldLower = item.displayName.lowercase(Locale.US)
                existingNamesLower.remove(oldLower)
                val targetName = FileRenamer.uniqueTargetFilename(desiredName, existingNamesLower)

                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_batch_renaming, idx + 1, targets.size),
                            detail = "${item.displayName} → $targetName",
                            current = idx + 1,
                            total = targets.size,
                        ),
                    )
                }

                val renamed = repo.renameDocument(item.uri, targetName)
                if (renamed != null) {
                    val (newUri, actualName) = renamed
                    existingNamesLower.add(actualName.lowercase(Locale.US))
                    val pos = currentItems.indexOfFirst { it.uri == item.uri }
                    if (pos >= 0) {
                        currentItems[pos] = item.copy(uri = newUri, displayName = actualName)
                    }
                    moveCachedCoverThumbnail(item.uri, newUri, item.coverEntryName)
                    renamedCount++
                } else {
                    existingNamesLower.add(oldLower)
                    failedCount++
                }
            }

            currentItems.sortWith(CbzDocumentItem.LIBRARY_COMPARATOR)

            val summaryMsg = buildString {
                append(str(R.string.msg_batch_rename_done, renamedCount, targets.size))
                val extras = buildList {
                    if (skippedCount > 0) add(str(R.string.msg_batch_rename_skipped, skippedCount))
                    if (failedCount > 0) add(str(R.string.msg_batch_rename_failed, failedCount))
                }
                if (extras.isNotEmpty()) {
                    append(" (${extras.joinToString(", ")})")
                }
            }

            _uiState.update {
                it.copy(
                    items = currentItems,
                    selectedUris = emptySet(),
                    progress = null,
                    statusMessage = summaryMsg,
                )
            }
            persistLibraryCacheIfEnabled(_uiState.value.items)
        }
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "${bytes}B"
            val kb = bytes / 1024.0
            if (kb < 1024) return String.format("%.1fKB", kb)
            val mb = kb / 1024.0
            if (mb < 1024) return String.format("%.2fMB", mb)
            return String.format("%.2fGB", mb / 1024.0)
        }
    }
}
