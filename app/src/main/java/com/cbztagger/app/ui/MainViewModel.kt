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
import com.cbztagger.app.core.ChapterPageRange
import com.cbztagger.app.core.ComicInfo
import com.cbztagger.app.core.ExternalFolderImporter
import com.cbztagger.app.core.FileRenamer
import com.cbztagger.app.core.FilenameParser
import com.cbztagger.app.core.IntegrityCheckMode
import com.cbztagger.app.core.IntegrityCheckResult
import com.cbztagger.app.core.IntegrityFileReport
import com.cbztagger.app.core.LibraryFolderTree
import com.cbztagger.app.core.PageBatchHelper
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
import java.util.concurrent.atomic.AtomicBoolean

enum class ActiveScreen {
    LIBRARY,
    SERIES,
    EDITOR,
    SETTINGS,
}

data class ProgressState(
    val title: String,
    val detail: String = "",
    val current: Int = 0,
    val total: Int = 0,
    val canCancel: Boolean = false,
    val cancelRequested: Boolean = false,
)

data class BatchFailureItem(
    val name: String,
    val reason: String,
)

data class BatchFailureSummary(
    val title: String,
    val summary: String,
    val failures: List<BatchFailureItem>,
)

data class PendingAddedPage(
    val key: String,
    val uri: Uri,
    val displayName: String,
)

data class EditorState(
    val item: CbzDocumentItem,
    val draft: ComicInfo,
    val pageNames: List<String> = emptyList(),
    val compressionLevel: Int = -1,
    val isDirty: Boolean = false,
    val pendingSequentialPageRename: Boolean = false,
    val pendingPageKeys: List<String>? = null,
    val pendingAddedPages: Map<String, PendingAddedPage> = emptyMap(),
    val pendingChapterRanges: List<ChapterPageRange>? = null,
) {
    val effectivePageNames: List<String>
        get() = pendingPageKeys ?: pageNames

    val hasPendingPageStructureChange: Boolean
        get() = pendingPageKeys != null && pendingPageKeys != pageNames

    val effectiveChapterRanges: List<ChapterPageRange>
        get() = pendingChapterRanges ?: CbzArchive.parseExistingChapterRanges(pageNames)

    val hasUnsavedChanges: Boolean
        get() = pendingSequentialPageRename ||
            hasPendingPageStructureChange ||
            pendingChapterRanges != null ||
            (isDirty && draft != item.comicInfo)

    val displayedPageNames: List<String>
        get() = if (pendingSequentialPageRename || hasPendingPageStructureChange || pendingChapterRanges != null) {
            CbzArchive.planSequentialPageRenames(effectivePageNames, effectiveChapterRanges).map { it.second }
        } else {
            effectivePageNames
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
    val currentSeriesName: String? = null,
    val editorReturnScreen: ActiveScreen = ActiveScreen.LIBRARY,
    val items: List<CbzDocumentItem> = emptyList(),
    val selectedUris: Set<Uri> = emptySet(),
    val editor: EditorState? = null,
    val externalImport: ExternalImportUiState? = null,
    val progress: ProgressState? = null,
    val batchFailureSummary: BatchFailureSummary? = null,
    val integrityCheckResult: IntegrityCheckResult? = null,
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
    private val batchCancelRequested = AtomicBoolean(false)

    fun requestCancelBatchOperation() {
        batchCancelRequested.set(true)
        _uiState.update { state ->
            val p = state.progress ?: return@update state
            if (!p.canCancel || p.cancelRequested) {
                state
            } else {
                state.copy(progress = p.copy(cancelRequested = true))
            }
        }
    }

    fun dismissBatchFailureSummary() {
        _uiState.update { it.copy(batchFailureSummary = null) }
    }

    fun dismissIntegrityCheckResult() {
        _uiState.update { it.copy(integrityCheckResult = null) }
    }

    fun openEditorFromIntegrityReport(uriString: String) {
        val target = _uiState.value.items.firstOrNull { it.uri.toString() == uriString }
        _uiState.update { it.copy(integrityCheckResult = null) }
        if (target != null) {
            openEditor(target)
        }
    }

    fun runLibraryIntegrityCheck(
        mode: IntegrityCheckMode,
        targetItems: List<CbzDocumentItem>? = null,
    ) {
        if (isBusy()) return
        val targets = targetItems ?: _uiState.value.items
        if (targets.isEmpty()) return

        viewModelScope.launch {
            batchCancelRequested.set(false)
            val reports = mutableListOf<IntegrityFileReport>()
            var checkedCount = 0
            var cancelled = false

            for ((idx, item) in targets.withIndex()) {
                if (batchCancelRequested.get()) {
                    cancelled = true
                    break
                }
                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_integrity_check, idx + 1, targets.size),
                            detail = item.displayName,
                            current = idx,
                            total = targets.size,
                            canCancel = true,
                            cancelRequested = batchCancelRequested.get(),
                        ),
                    )
                }
                val issues = repo.checkArchiveIntegrity(item.uri, mode)
                checkedCount++
                if (issues.isNotEmpty()) {
                    reports += IntegrityFileReport(
                        uriString = item.uri.toString(),
                        displayName = item.displayName,
                        issues = issues,
                    )
                }
            }

            _uiState.update {
                it.copy(
                    progress = null,
                    integrityCheckResult = IntegrityCheckResult(
                        mode = mode,
                        totalChecked = checkedCount,
                        cancelled = cancelled,
                        reports = reports,
                    ),
                )
            }
        }
    }

    private fun formatErrorReason(err: Throwable): String {
        val msg = (err.localizedMessage ?: err.message)?.trim()
        return if (!msg.isNullOrEmpty()) msg else err.javaClass.simpleName.ifBlank { str(R.string.batch_fail_reason_unknown) }
    }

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

    fun showStatusMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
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
                val loaded = repo.listFolder(
                    treeUri = treeUri,
                    cachedByUri = cachedByUri,
                    onMovedCacheReused = { oldUri, newUri, coverEntry ->
                        moveCachedCoverThumbnail(oldUri, newUri, coverEntry)
                    },
                ) { processed, total ->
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

    private fun isBusy(): Boolean = _uiState.value.progress != null

    private suspend fun buildUpdatedItemFromWrite(
        item: CbzDocumentItem,
        writeResult: com.cbztagger.app.core.CbzWriteResult,
    ): CbzDocumentItem {
        val summary = writeResult.summary
        if (summary != null) {
            val lastMod = repo.queryLastModified(item.uri).takeIf { it > 0L } ?: System.currentTimeMillis()
            return item.copy(
                sizeBytes = writeResult.afterBytes,
                lastModified = lastMod,
                pageCount = summary.pageNames.size,
                hasComicInfo = summary.hasComicInfo,
                comicInfo = summary.comicInfo,
                compressionSummary = summary.compressionSummary,
                coverEntryName = summary.pageNames.firstOrNull(),
            )
        }
        return repo.inspectUri(
            uri = item.uri,
            knownName = item.displayName,
            parentDocId = item.parentDocId,
            relativeFolder = item.relativeFolder,
        )
    }

    fun openSingleFile(uri: Uri) {
        if (isBusy()) return
        viewModelScope.launch {
            _uiState.update { it.copy(progress = ProgressState(str(R.string.progress_opening_file))) }
            runCatching { repo.inspectUri(uri) }
                .onSuccess { item ->
                    _uiState.update {
                        it.copy(
                            progress = null,
                            statusMessage = if (item.pageCount == 0) str(R.string.pages_empty) else it.statusMessage,
                        )
                    }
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

    fun openSingleFromIntent(uri: Uri) {
        openSingleFile(uri)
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

    fun openSeriesManagement() {
        _uiState.update {
            it.copy(
                screen = ActiveScreen.SERIES,
                currentSeriesName = null,
                selectedUris = emptySet(),
            )
        }
    }

    fun openSeriesDetail(seriesName: String) {
        _uiState.update { it.copy(currentSeriesName = seriesName) }
    }

    fun closeSeriesDetail() {
        _uiState.update { it.copy(currentSeriesName = null) }
    }

    fun openEditor(item: CbzDocumentItem) {
        val defaultLevel = _uiState.value.settings.zipCompressionLevel
        val returnScreen = if (_uiState.value.screen == ActiveScreen.SERIES) {
            ActiveScreen.SERIES
        } else {
            ActiveScreen.LIBRARY
        }
        _uiState.update {
            it.copy(
                screen = ActiveScreen.EDITOR,
                editorReturnScreen = returnScreen,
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
        if (!enabled && (ed.hasPendingPageStructureChange || ed.pendingChapterRanges != null)) {
            _uiState.update { state ->
                state.copy(statusMessage = str(R.string.msg_pages_rename_locked_by_reorder))
            }
            return
        }
        _uiState.update { state ->
            state.copy(
                editor = ed.copy(pendingSequentialPageRename = enabled),
                statusMessage = str(
                    if (enabled) R.string.msg_pages_rename_queued else R.string.msg_pages_rename_cancelled,
                ),
            )
        }
    }

    suspend fun resolveAddedImages(uris: List<Uri>, startCounter: Int): List<PendingAddedPage> {
        var counter = startCounter
        return uris.map { uri ->
            val (displayName, ext) = repo.resolveImageNameAndExtension(uri)
            val key = "__added__${counter++}$ext"
            PendingAddedPage(key = key, uri = uri, displayName = displayName)
        }
    }

    fun applyEditorPageStructure(
        nextPageKeys: List<String>,
        newlyAddedPages: Map<String, PendingAddedPage>,
    ) {
        val ed = _uiState.value.editor ?: return
        if (nextPageKeys.isEmpty()) return
        val prevKeys = ed.effectivePageNames
        val prevIndexByKey = prevKeys.withIndex().associate { (idx, key) -> key to idx }
        val slotSourceIndices = nextPageKeys.map { prevIndexByKey[it] }
        val remappedPages = PageBatchHelper.remapPagesForSlots(
            existing = ed.draft.pages,
            previousPageCount = prevKeys.size,
            slotSourceIndices = slotSourceIndices,
        )
        val mergedAdded = (ed.pendingAddedPages + newlyAddedPages).filterKeys { it in nextPageKeys }
        val effectivePendingKeys = if (nextPageKeys == ed.pageNames && mergedAdded.isEmpty()) {
            null
        } else {
            nextPageKeys
        }
        val nextDraft = ed.draft.copy(
            pageCount = nextPageKeys.size,
            pages = remappedPages,
        )
        _uiState.update { state ->
            state.copy(
                editor = ed.copy(
                    draft = nextDraft,
                    pendingPageKeys = effectivePendingKeys,
                    pendingAddedPages = mergedAdded,
                    pendingSequentialPageRename = ed.pendingSequentialPageRename || effectivePendingKeys != null,
                    isDirty = true,
                ),
                statusMessage = str(R.string.msg_pages_reorder_queued),
            )
        }
    }

    fun applyEditorChapterRanges(chapterRanges: List<ChapterPageRange>) {
        val ed = _uiState.value.editor ?: return
        val originalChapters = CbzArchive.parseExistingChapterRanges(ed.pageNames)
        val nextChapters = if (chapterRanges == originalChapters) null else chapterRanges
        _uiState.update { state ->
            state.copy(
                editor = ed.copy(
                    pendingChapterRanges = nextChapters,
                    pendingSequentialPageRename = ed.pendingSequentialPageRename || nextChapters != null,
                    isDirty = ed.isDirty || nextChapters != null,
                ),
                statusMessage = str(R.string.msg_pages_chapters_queued),
            )
        }
    }

    fun notifyPagesAlreadySequential() {
        _uiState.update { it.copy(statusMessage = str(R.string.msg_pages_already_sequential)) }
    }

    fun saveEditorComicInfo(navigateBackAfterSave: Boolean = false) {
        if (isBusy()) return
        val ed = _uiState.value.editor ?: return
        val hasStructureOrRename = ed.pendingSequentialPageRename ||
            ed.hasPendingPageStructureChange ||
            ed.pendingChapterRanges != null
        val plannedPairs = if (hasStructureOrRename) {
            CbzArchive.planSequentialPageRenames(ed.effectivePageNames, ed.effectiveChapterRanges)
        } else {
            emptyList()
        }
        val keptOriginalKeys = ed.effectivePageNames.filterNot { it in ed.pendingAddedPages }.toSet()
        val removeEntryNames = if (ed.hasPendingPageStructureChange) {
            ed.pageNames.filterNot { it in keptOriginalKeys }.toSet()
        } else {
            emptySet()
        }
        val renameMap = plannedPairs
            .filter { (src, _) -> src !in ed.pendingAddedPages }
            .toMap()
        val addEntryUris = plannedPairs
            .mapNotNull { (src, dst) -> ed.pendingAddedPages[src]?.let { dst to it.uri } }
            .toMap()
        val archiveStructureChanged = renameMap.isNotEmpty() || removeEntryNames.isNotEmpty() || addEntryUris.isNotEmpty()
        viewModelScope.launch {
            _uiState.update {
                it.copy(progress = ProgressState(str(R.string.progress_saving_compressing), detail = ed.item.displayName))
            }
            runCatching {
                val settings = _uiState.value.settings
                val addEntriesLevel = if (settings.zipCompressionLevel >= 0) {
                    settings.zipCompressionLevel
                } else if (settings.compressAddedImages) {
                    settings.lastCompressionSliderLevel.coerceIn(0, 9)
                } else {
                    0
                }
                val res = repo.saveComicInfo(
                    uri = ed.item.uri,
                    comicInfo = ed.draft,
                    compressionLevel = settings.zipCompressionLevel,
                    entryRenames = renameMap,
                    removeEntryNames = removeEntryNames,
                    addEntryUris = addEntryUris,
                    addEntriesCompressionLevel = addEntriesLevel,
                    skipInefficientCompression = settings.skipInefficientCompression,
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
                if (archiveStructureChanged) {
                    evictCachedCoverThumbnail(ed.item.uri, ed.item.coverEntryName)
                }
                if (archiveStructureChanged || navigateBackAfterSave) {
                    repo.closeEditorSession()
                }
                val refreshed = buildUpdatedItemFromWrite(ed.item, res)
                val updatedPageNames = res.summary?.pageNames ?: if (archiveStructureChanged && !navigateBackAfterSave) {
                    runCatching { repo.loadPageNames(ed.item.uri) }.getOrElse { ed.displayedPageNames }
                } else if (archiveStructureChanged) {
                    ed.displayedPageNames
                } else {
                    ed.pageNames
                }
                Triple(res, refreshed, updatedPageNames)
            }.onSuccess { (res, refreshed, updatedPageNames) ->
                _uiState.update { state ->
                    val latestEd = state.editor ?: ed
                    val finalPageNames = updatedPageNames.ifEmpty { latestEd.pageNames }
                    state.copy(
                        screen = if (navigateBackAfterSave) state.editorReturnScreen else state.screen,
                        items = sortLibraryItems(state.items.map { if (it.uri == refreshed.uri) refreshed else it }),
                        editor = latestEd.copy(
                            item = refreshed,
                            draft = refreshed.comicInfo,
                            pageNames = finalPageNames,
                            pendingSequentialPageRename = false,
                            pendingPageKeys = null,
                            pendingAddedPages = emptyMap(),
                            pendingChapterRanges = null,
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
        if (isBusy()) return
        val ed = _uiState.value.editor ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(progress = ProgressState(str(R.string.progress_deleting_xml), detail = ed.item.displayName)) }
            runCatching {
                val res = repo.removeComicInfo(ed.item.uri, compressionLevel = -1)
                buildUpdatedItemFromWrite(ed.item, res)
            }.onSuccess { refreshed ->
                _uiState.update { state ->
                    val latestEd = state.editor ?: ed
                    state.copy(
                        items = sortLibraryItems(state.items.map { if (it.uri == refreshed.uri) refreshed else it }),
                        editor = latestEd.copy(item = refreshed, draft = refreshed.comicInfo, isDirty = false),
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
        if (isBusy()) return
        val ed = _uiState.value.editor ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(progress = ProgressState(str(R.string.progress_renaming_file), detail = newName)) }
            val renamed = repo.renameDocument(ed.item.uri, newName)
            if (renamed != null) {
                val (renamedUri, actualName) = renamed
                repo.closeEditorSession()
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
                    val latestEd = state.editor ?: ed
                    state.copy(
                        items = sortLibraryItems(state.items.map { if (it.uri == ed.item.uri) refreshed else it }),
                        editor = latestEd.copy(item = refreshed),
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

    suspend fun loadPagePreview(uri: Uri, entryName: String): Bitmap? {
        val addedUri = _uiState.value.editor?.pendingAddedPages?.get(entryName)?.uri
        return if (addedUri != null) {
            repo.loadExternalImageBitmapUncached(addedUri, maxDimension = 1280)
        } else {
            repo.loadPageBitmapUncached(uri, entryName, maxDimension = 1280)
        }
    }

    suspend fun loadPageListThumbnail(uri: Uri, entryName: String): Bitmap? {
        val addedUri = _uiState.value.editor?.pendingAddedPages?.get(entryName)?.uri
        return if (addedUri != null) {
            repo.loadExternalImageBitmapUncached(addedUri, maxDimension = 160)
        } else {
            repo.loadPageBitmapUncached(uri, entryName, maxDimension = 160)
        }
    }

    suspend fun loadExternalImageThumbnail(uri: Uri): Bitmap? =
        repo.loadExternalImageBitmapUncached(uri, maxDimension = 160)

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
        if (isBusy()) return
        val importState = _uiState.value.externalImport ?: return
        if (selectedCandidates.isEmpty()) return

        _uiState.update { it.copy(externalImport = null) }

        viewModelScope.launch {
            batchCancelRequested.set(false)
            val existingNamesLower = runCatching {
                repo.listExistingFileNamesLower(importState.destTreeUri)
            }.getOrDefault(mutableSetOf())

            val importedItems = mutableListOf<CbzDocumentItem>()
            val failures = mutableListOf<BatchFailureItem>()
            var cancelled = false

            for ((idx, candidate) in selectedCandidates.withIndex()) {
                if (batchCancelRequested.get()) {
                    cancelled = true
                    break
                }
                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_importing_external, idx + 1, selectedCandidates.size),
                            detail = str(R.string.progress_preparing_cbz, candidate.folderName),
                            current = idx,
                            total = selectedCandidates.size,
                            canCancel = true,
                            cancelRequested = batchCancelRequested.get(),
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
                                    canCancel = true,
                                    cancelRequested = batchCancelRequested.get(),
                                ),
                            )
                        }
                    }
                }.onSuccess { createdItem ->
                    importedItems += createdItem
                }.onFailure { err ->
                    failures += BatchFailureItem(candidate.folderName, formatErrorReason(err))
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
                if (failures.isNotEmpty()) {
                    append(" (${str(R.string.msg_batch_rename_failed, failures.size)})")
                }
                if (cancelled) {
                    append(str(R.string.msg_batch_cancelled_suffix))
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
                    batchFailureSummary = failures.takeIf { list -> list.isNotEmpty() }?.let { list ->
                        BatchFailureSummary(
                            title = str(R.string.batch_failures_title, str(R.string.batch_op_import), list.size),
                            summary = summaryMsg,
                            failures = list,
                        )
                    },
                    statusMessage = summaryMsg,
                )
            }
            persistLibraryCacheIfEnabled(_uiState.value.items)
        }
    }

    // --- Batch Operations ---

    fun batchDeleteSelectedFiles() {
        if (isBusy()) return
        val targets = _uiState.value.selectedItems
        if (targets.isEmpty()) return
        viewModelScope.launch {
            batchCancelRequested.set(false)
            val deletedUris = mutableSetOf<Uri>()
            val failures = mutableListOf<BatchFailureItem>()
            var cancelled = false

            for ((idx, item) in targets.withIndex()) {
                if (batchCancelRequested.get()) {
                    cancelled = true
                    break
                }
                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_batch_deleting, idx + 1, targets.size),
                            detail = item.displayName,
                            current = idx + 1,
                            total = targets.size,
                            canCancel = true,
                            cancelRequested = batchCancelRequested.get(),
                        ),
                    )
                }
                runCatching { repo.deleteDocument(item.uri) }
                    .onSuccess { deleted ->
                        if (deleted) {
                            deletedUris += item.uri
                            evictCachedCoverThumbnail(item.uri, item.coverEntryName)
                        } else {
                            failures += BatchFailureItem(item.displayName, str(R.string.batch_fail_reason_delete))
                        }
                    }
                    .onFailure { err ->
                        failures += BatchFailureItem(item.displayName, formatErrorReason(err))
                    }
            }

            val summaryMsg = buildString {
                append(str(R.string.msg_batch_delete_done, deletedUris.size, targets.size))
                if (failures.isNotEmpty()) {
                    append(" (${str(R.string.msg_batch_rename_failed, failures.size)})")
                }
                if (cancelled) {
                    append(str(R.string.msg_batch_cancelled_suffix))
                }
            }

            _uiState.update { state ->
                state.copy(
                    items = state.items.filterNot { it.uri in deletedUris },
                    selectedUris = emptySet(),
                    progress = null,
                    batchFailureSummary = failures.takeIf { it.isNotEmpty() }?.let { list ->
                        BatchFailureSummary(
                            title = str(R.string.batch_failures_title, str(R.string.batch_op_delete), list.size),
                            summary = summaryMsg,
                            failures = list,
                        )
                    },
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
        batchRecompressItems(
            targets = _uiState.value.selectedItems,
            targetLevel = targetLevel,
            skipInefficientCompression = skipInefficientCompression,
        )
    }

    fun batchRecompressItems(
        targets: List<CbzDocumentItem>,
        targetLevel: Int,
        skipInefficientCompression: Boolean = _uiState.value.settings.skipInefficientCompression,
    ) {
        if (isBusy() || targets.isEmpty()) return
        val clampedLevel = targetLevel.coerceIn(0, 9)
        val updatedSettings = _uiState.value.settings.copy(
            lastBatchCompressLevel = clampedLevel,
            skipInefficientCompression = skipInefficientCompression,
        )
        prefs.save(updatedSettings)
        _uiState.update { it.copy(settings = updatedSettings) }
        viewModelScope.launch {
            batchCancelRequested.set(false)
            var beforeTotal = 0L
            var afterTotal = 0L
            var successCount = 0
            val failures = mutableListOf<BatchFailureItem>()
            var cancelled = false
            val updatedMap = _uiState.value.items.associateBy { it.uri }.toMutableMap()

            for ((idx, item) in targets.withIndex()) {
                if (batchCancelRequested.get()) {
                    cancelled = true
                    break
                }
                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_batch_compressing, idx + 1, targets.size),
                            detail = item.displayName,
                            current = idx + 1,
                            total = targets.size,
                            canCancel = true,
                            cancelRequested = batchCancelRequested.get(),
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
                    updatedMap[item.uri] = buildUpdatedItemFromWrite(item, res)
                    successCount++
                }.onFailure { err ->
                    failures += BatchFailureItem(item.displayName, formatErrorReason(err))
                }
            }

            val summaryMsg = buildString {
                append(
                    str(
                        R.string.msg_batch_compress_done,
                        successCount,
                        targets.size,
                        formatBytes(beforeTotal),
                        formatBytes(afterTotal),
                    ),
                )
                if (failures.isNotEmpty()) {
                    append(" (${str(R.string.msg_batch_rename_failed, failures.size)})")
                }
                if (cancelled) {
                    append(str(R.string.msg_batch_cancelled_suffix))
                }
            }

            _uiState.update {
                it.copy(
                    items = sortLibraryItems(it.items.map { item -> updatedMap[item.uri] ?: item }),
                    selectedUris = emptySet(),
                    progress = null,
                    batchFailureSummary = failures.takeIf { list -> list.isNotEmpty() }?.let { list ->
                        BatchFailureSummary(
                            title = str(R.string.batch_failures_title, str(R.string.batch_op_compress), list.size),
                            summary = summaryMsg,
                            failures = list,
                        )
                    },
                    statusMessage = summaryMsg,
                )
            }
            persistLibraryCacheIfEnabled(_uiState.value.items)
        }
    }

    fun batchSaveSeriesEdits(
        edits: List<Pair<CbzDocumentItem, ComicInfo>>,
        nextSeriesName: String? = null,
        openEditorAfterSaveUri: Uri? = null,
    ) {
        if (isBusy()) return
        val targets = edits.filter { (item, updated) -> updated != item.comicInfo }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            batchCancelRequested.set(false)
            var successCount = 0
            val failures = mutableListOf<BatchFailureItem>()
            var cancelled = false
            val updatedMap = _uiState.value.items.associateBy { it.uri }.toMutableMap()

            for ((idx, pair) in targets.withIndex()) {
                if (batchCancelRequested.get()) {
                    cancelled = true
                    break
                }
                val (item, updatedInfo) = pair
                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_series_saving, idx + 1, targets.size),
                            detail = item.displayName,
                            current = idx + 1,
                            total = targets.size,
                            canCancel = true,
                            cancelRequested = batchCancelRequested.get(),
                        ),
                    )
                }
                runCatching {
                    val res = repo.saveComicInfo(
                        uri = item.uri,
                        comicInfo = updatedInfo,
                        compressionLevel = -1,
                    )
                    updatedMap[item.uri] = buildUpdatedItemFromWrite(item, res)
                    successCount++
                }.onFailure { err ->
                    failures += BatchFailureItem(item.displayName, formatErrorReason(err))
                }
            }

            val summaryMsg = buildString {
                append(str(R.string.msg_series_save_done, successCount, targets.size))
                if (failures.isNotEmpty()) {
                    append(" (${str(R.string.msg_batch_rename_failed, failures.size)})")
                }
                if (cancelled) {
                    append(str(R.string.msg_batch_cancelled_suffix))
                }
            }

            _uiState.update {
                val updatedItems = sortLibraryItems(it.items.map { item -> updatedMap[item.uri] ?: item })
                val resolvedSeriesName = if (nextSeriesName != null && successCount > 0) {
                    nextSeriesName
                } else {
                    it.currentSeriesName
                }
                it.copy(
                    items = updatedItems,
                    currentSeriesName = resolvedSeriesName,
                    progress = null,
                    batchFailureSummary = failures.takeIf { list -> list.isNotEmpty() }?.let { list ->
                        BatchFailureSummary(
                            title = str(R.string.batch_failures_title, str(R.string.batch_op_series_save), list.size),
                            summary = summaryMsg,
                            failures = list,
                        )
                    },
                    statusMessage = summaryMsg,
                )
            }
            persistLibraryCacheIfEnabled(_uiState.value.items)
            if (openEditorAfterSaveUri != null && failures.isEmpty() && !cancelled) {
                val targetItem = _uiState.value.items.firstOrNull { it.uri == openEditorAfterSaveUri }
                if (targetItem != null) {
                    openEditor(targetItem)
                }
            }
        }
    }

    fun batchApplyTags(
        patch: BatchTagPatch,
        compressionLevel: Int,
        skipInefficientCompression: Boolean = _uiState.value.settings.skipInefficientCompression,
    ) {
        if (isBusy()) return
        val targets = _uiState.value.selectedItems
        if (targets.isEmpty() || !patch.hasChanges) return
        if (compressionLevel in 0..9 && skipInefficientCompression != _uiState.value.settings.skipInefficientCompression) {
            val updatedSettings = _uiState.value.settings.copy(skipInefficientCompression = skipInefficientCompression)
            prefs.save(updatedSettings)
            _uiState.update { it.copy(settings = updatedSettings) }
        }
        viewModelScope.launch {
            batchCancelRequested.set(false)
            var successCount = 0
            val failures = mutableListOf<BatchFailureItem>()
            var cancelled = false
            val updatedMap = _uiState.value.items.associateBy { it.uri }.toMutableMap()

            for ((idx, item) in targets.withIndex()) {
                if (batchCancelRequested.get()) {
                    cancelled = true
                    break
                }
                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_batch_saving_tags, idx + 1, targets.size),
                            detail = item.displayName,
                            current = idx + 1,
                            total = targets.size,
                            canCancel = true,
                            cancelRequested = batchCancelRequested.get(),
                        ),
                    )
                }
                runCatching {
                    val merged = item.comicInfo.applyBatchPatch(patch)
                    val res = repo.saveComicInfo(
                        uri = item.uri,
                        comicInfo = merged,
                        compressionLevel = compressionLevel,
                        skipInefficientCompression = skipInefficientCompression,
                    )
                    updatedMap[item.uri] = buildUpdatedItemFromWrite(item, res)
                    successCount++
                }.onFailure { err ->
                    failures += BatchFailureItem(item.displayName, formatErrorReason(err))
                }
            }

            val summaryMsg = buildString {
                append(str(R.string.msg_batch_tags_done, successCount, targets.size))
                if (failures.isNotEmpty()) {
                    append(" (${str(R.string.msg_batch_rename_failed, failures.size)})")
                }
                if (cancelled) {
                    append(str(R.string.msg_batch_cancelled_suffix))
                }
            }

            _uiState.update {
                it.copy(
                    items = sortLibraryItems(it.items.map { item -> updatedMap[item.uri] ?: item }),
                    selectedUris = emptySet(),
                    progress = null,
                    batchFailureSummary = failures.takeIf { list -> list.isNotEmpty() }?.let { list ->
                        BatchFailureSummary(
                            title = str(R.string.batch_failures_title, str(R.string.batch_op_tags), list.size),
                            summary = summaryMsg,
                            failures = list,
                        )
                    },
                    statusMessage = summaryMsg,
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
        if (isBusy()) return
        val targets = _uiState.value.selectedItems
        if (targets.isEmpty()) return
        if (compressionLevel in 0..9 && skipInefficientCompression != _uiState.value.settings.skipInefficientCompression) {
            val updatedSettings = _uiState.value.settings.copy(skipInefficientCompression = skipInefficientCompression)
            prefs.save(updatedSettings)
            _uiState.update { it.copy(settings = updatedSettings) }
        }
        viewModelScope.launch {
            batchCancelRequested.set(false)
            var successCount = 0
            val failures = mutableListOf<BatchFailureItem>()
            var cancelled = false
            val updatedMap = _uiState.value.items.associateBy { it.uri }.toMutableMap()

            for ((idx, item) in targets.withIndex()) {
                if (batchCancelRequested.get()) {
                    cancelled = true
                    break
                }
                _uiState.update {
                    it.copy(
                        progress = ProgressState(
                            title = str(R.string.progress_batch_parsing, idx + 1, targets.size),
                            detail = item.displayName,
                            current = idx + 1,
                            total = targets.size,
                            canCancel = true,
                            cancelRequested = batchCancelRequested.get(),
                        ),
                    )
                }
                runCatching {
                    val parsed = FilenameParser.applyToComicInfo(item.comicInfo, item.displayName, overwriteExisting)
                    val res = repo.saveComicInfo(
                        uri = item.uri,
                        comicInfo = parsed,
                        compressionLevel = compressionLevel,
                        skipInefficientCompression = skipInefficientCompression,
                    )
                    updatedMap[item.uri] = buildUpdatedItemFromWrite(item, res)
                    successCount++
                }.onFailure { err ->
                    failures += BatchFailureItem(item.displayName, formatErrorReason(err))
                }
            }

            val summaryMsg = buildString {
                append(str(R.string.msg_batch_parse_done, successCount, targets.size))
                if (failures.isNotEmpty()) {
                    append(" (${str(R.string.msg_batch_rename_failed, failures.size)})")
                }
                if (cancelled) {
                    append(str(R.string.msg_batch_cancelled_suffix))
                }
            }

            _uiState.update {
                it.copy(
                    items = sortLibraryItems(it.items.map { item -> updatedMap[item.uri] ?: item }),
                    selectedUris = emptySet(),
                    progress = null,
                    batchFailureSummary = failures.takeIf { list -> list.isNotEmpty() }?.let { list ->
                        BatchFailureSummary(
                            title = str(R.string.batch_failures_title, str(R.string.batch_op_parse), list.size),
                            summary = summaryMsg,
                            failures = list,
                        )
                    },
                    statusMessage = summaryMsg,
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
        batchRenameItems(
            targets = _uiState.value.selectedItems,
            template = template,
            issuePadding = issuePadding,
            smartCleanup = smartCleanup,
            useTitleForOneshot = useTitleForOneshot,
        )
    }

    fun batchRenameItems(
        targets: List<CbzDocumentItem>,
        template: String,
        issuePadding: Int,
        smartCleanup: Boolean,
        useTitleForOneshot: Boolean,
    ) {
        if (isBusy() || targets.isEmpty()) return
        val updatedSettings = _uiState.value.settings.copy(
            renameTemplate = template,
            issuePadding = issuePadding.coerceIn(0, 5),
            smartCleanup = smartCleanup,
            useTitleForOneshotRename = useTitleForOneshot,
        )
        prefs.save(updatedSettings)
        _uiState.update { it.copy(settings = updatedSettings) }
        viewModelScope.launch {
            batchCancelRequested.set(false)
            var renamedCount = 0
            var skippedCount = 0
            val failures = mutableListOf<BatchFailureItem>()
            var cancelled = false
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

            for ((idx, item) in targets.withIndex()) {
                if (batchCancelRequested.get()) {
                    cancelled = true
                    break
                }
                if (!FileRenamer.hasMetadataForTemplate(item.comicInfo, template, useTitleForOneshot)) {
                    skippedCount++
                    continue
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
                    continue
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
                            canCancel = true,
                            cancelRequested = batchCancelRequested.get(),
                        ),
                    )
                }

                var renameFailed = false
                val renamed = runCatching { repo.renameDocument(item.uri, targetName) }
                    .onFailure { err ->
                        renameFailed = true
                        existingNamesLower.add(oldLower)
                        failures += BatchFailureItem(item.displayName, formatErrorReason(err))
                    }
                    .getOrNull()
                if (renamed != null) {
                    val (newUri, actualName) = renamed
                    existingNamesLower.add(actualName.lowercase(Locale.US))
                    val pos = currentItems.indexOfFirst { it.uri == item.uri }
                    if (pos >= 0) {
                        currentItems[pos] = item.copy(uri = newUri, displayName = actualName)
                    }
                    moveCachedCoverThumbnail(item.uri, newUri, item.coverEntryName)
                    renamedCount++
                } else if (!renameFailed) {
                    existingNamesLower.add(oldLower)
                    failures += BatchFailureItem(item.displayName, str(R.string.batch_fail_reason_rename))
                }
            }

            currentItems.sortWith(CbzDocumentItem.LIBRARY_COMPARATOR)

            val summaryMsg = buildString {
                append(str(R.string.msg_batch_rename_done, renamedCount, targets.size))
                val extras = buildList {
                    if (skippedCount > 0) add(str(R.string.msg_batch_rename_skipped, skippedCount))
                    if (failures.isNotEmpty()) add(str(R.string.msg_batch_rename_failed, failures.size))
                }
                if (extras.isNotEmpty()) {
                    append(" (${extras.joinToString(", ")})")
                }
                if (cancelled) {
                    append(str(R.string.msg_batch_cancelled_suffix))
                }
            }

            _uiState.update {
                it.copy(
                    items = currentItems,
                    selectedUris = emptySet(),
                    progress = null,
                    batchFailureSummary = failures.takeIf { list -> list.isNotEmpty() }?.let { list ->
                        BatchFailureSummary(
                            title = str(R.string.batch_failures_title, str(R.string.batch_op_rename), list.size),
                            summary = summaryMsg,
                            failures = list,
                        )
                    },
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
            if (kb < 1024) return String.format(Locale.US, "%.1fKB", kb)
            val mb = kb / 1024.0
            if (mb < 1024) return String.format(Locale.US, "%.2fMB", mb)
            return String.format(Locale.US, "%.2fGB", mb / 1024.0)
        }
    }
}
