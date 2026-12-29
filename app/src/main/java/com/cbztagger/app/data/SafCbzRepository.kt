package com.cbztagger.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import androidx.documentfile.provider.DocumentFile
import com.cbztagger.app.R
import com.cbztagger.app.core.CacheCandidateMeta
import com.cbztagger.app.core.CacheMatchKind
import com.cbztagger.app.core.CbzArchive
import com.cbztagger.app.core.CbzFolderScanner
import com.cbztagger.app.core.CbzIntegrityChecker
import com.cbztagger.app.core.CbzSummary
import com.cbztagger.app.core.CbzWriteResult
import com.cbztagger.app.core.ComicInfo
import com.cbztagger.app.core.ExternalFolderImporter
import com.cbztagger.app.core.IntegrityCheckMode
import com.cbztagger.app.core.IntegrityIssue
import com.cbztagger.app.core.IntegrityIssueCode
import com.cbztagger.app.core.FolderEntry
import com.cbztagger.app.core.LibraryCacheMatcher
import com.cbztagger.app.core.NaturalOrderComparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

data class CbzDocumentItem(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val hasComicInfo: Boolean,
    val comicInfo: ComicInfo,
    val compressionSummary: String,
    val coverEntryName: String?,
    val parentDocId: String? = null,
    val relativeFolder: String = "",
    val lastModified: Long = 0L,
) {
    val librarySortKey: String
        get() = comicInfo.librarySortKey(displayName)

    companion object {
        val LIBRARY_COMPARATOR: Comparator<CbzDocumentItem> =
            ComicInfo.librarySortComparator(CbzDocumentItem::comicInfo, CbzDocumentItem::displayName)
    }
}

data class ExternalFolderCandidate(
    val folderName: String,
    val folderUri: Uri,
    val folderDocId: String,
    val isRootFolderItself: Boolean,
    val imageCount: Int,
    val hasExistingXml: Boolean,
    val totalSizeBytes: Long,
)

private data class SafChildDoc(
    val docId: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModified: Long = 0L,
) {
    val isDirectory: Boolean get() = mimeType == DocumentsContract.Document.MIME_TYPE_DIR
}

class SafCbzRepository(private val context: Context) {
    private fun str(@StringRes resId: Int, vararg args: Any): String =
        AppLocaleHelper.wrapContext(context).getString(resId, *args)

    private val sessionMutex = Mutex()
    @Volatile
    private var editorSessionUri: Uri? = null
    @Volatile
    private var editorSessionFile: File? = null

    private suspend fun ensureEditorSessionFile(uri: Uri): File = sessionMutex.withLock {
        val currentFile = editorSessionFile
        if (editorSessionUri == uri && currentFile != null && currentFile.exists()) {
            return currentFile
        }
        currentFile?.delete()
        editorSessionUri = null
        editorSessionFile = null

        val tempFile = File.createTempFile("editor_session_", ".cbz", context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException(str(R.string.err_cannot_open_file, uri.toString()))
            input.use { src ->
                FileOutputStream(tempFile).use { dst ->
                    src.copyTo(dst, bufferSize = 64 * 1024)
                }
            }
            editorSessionUri = uri
            editorSessionFile = tempFile
            tempFile
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    suspend fun closeEditorSession() = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            editorSessionFile?.delete()
            editorSessionFile = null
            editorSessionUri = null
        }
    }

    fun closeEditorSessionImmediate() {
        if (sessionMutex.tryLock()) {
            try {
                editorSessionFile?.delete()
                editorSessionFile = null
                editorSessionUri = null
            } finally {
                sessionMutex.unlock()
            }
        } else {
            // An I/O coroutine currently holds the lock; defer deletion to JVM exit rather than racing
            editorSessionFile?.deleteOnExit()
        }
    }

    suspend fun listFolder(
        treeUri: Uri,
        cachedByUri: Map<String, CbzDocumentItem> = emptyMap(),
        onMovedCacheReused: (oldUri: Uri, newUri: Uri, coverEntryName: String) -> Unit = { _, _, _ -> },
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
    ): List<CbzDocumentItem> = withContext(Dispatchers.IO) {
        val cachedMetaByUri = cachedByUri.mapValues { (uriKey, item) ->
            CacheCandidateMeta(
                uri = uriKey,
                displayName = item.displayName,
                sizeBytes = item.sizeBytes,
                lastModified = item.lastModified,
            )
        }
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (rootDocId != null) {
            val discovered = CbzFolderScanner.collectRecursively(rootDocId) { dirId ->
                queryChildren(treeUri, dirId).map { child ->
                    FolderEntry(
                        id = child.docId,
                        name = child.name,
                        isDirectory = child.isDirectory,
                        sizeBytes = child.sizeBytes,
                        lastModified = child.lastModified,
                    )
                }
            }
            val discoveredWithUris = discovered.map { file ->
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, file.id)
                file to docUri
            }
            val cacheMatches = LibraryCacheMatcher.match(
                cachedByUri = cachedMetaByUri,
                discovered = discoveredWithUris.map { (file, docUri) ->
                    CacheCandidateMeta(
                        uri = docUri.toString(),
                        displayName = file.name,
                        sizeBytes = file.sizeBytes,
                        lastModified = file.lastModified,
                    )
                },
            )
            val total = discoveredWithUris.size
            return@withContext discoveredWithUris.mapIndexedNotNull { idx, (file, docUri) ->
                onProgress(idx + 1, total)
                val match = cacheMatches[docUri.toString()]
                val cached = match?.let { cachedByUri[it.cachedUri] }
                if (cached != null) {
                    if (match.kind == CacheMatchKind.MOVED_FINGERPRINT && cached.coverEntryName != null) {
                        onMovedCacheReused(cached.uri, docUri, cached.coverEntryName)
                    }
                    cached.copy(
                        uri = docUri,
                        parentDocId = file.parentId,
                        relativeFolder = file.relativeFolder,
                    )
                } else {
                    runCatching {
                        inspectUri(
                            uri = docUri,
                            knownName = file.name,
                            parentDocId = file.parentId,
                            relativeFolder = file.relativeFolder,
                            knownLastModified = file.lastModified,
                        )
                    }.getOrNull()
                }
            }.sortedWith(CbzDocumentItem.LIBRARY_COMPARATOR)
        }

        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
        val cbzDocs = mutableListOf<Pair<DocumentFile, String>>()
        val visitedDirs = HashSet<String>()
        val maxDepth = 32
        val queue = ArrayDeque<Triple<DocumentFile, String, Int>>().apply {
            visitedDirs.add(root.uri.toString())
            addLast(Triple(root, "", 0))
        }
        while (queue.isNotEmpty()) {
            val (dir, rel, depth) = queue.removeFirst()
            for (child in dir.listFiles()) {
                val name = child.name.orEmpty()
                if (name.isBlank() || name.startsWith(".")) continue
                if (child.isDirectory) {
                    if (depth < maxDepth && visitedDirs.add(child.uri.toString())) {
                        val nextRel = if (rel.isEmpty()) name else "$rel/$name"
                        queue.addLast(Triple(child, nextRel, depth + 1))
                    }
                } else if (child.isFile && CbzFolderScanner.isCbzFilename(name)) {
                    cbzDocs += child to rel
                }
            }
        }
        val docEntries = cbzDocs.map { (doc, rel) ->
            val docName = doc.name ?: resolveDisplayName(doc.uri)
            Triple(doc, rel, CacheCandidateMeta(doc.uri.toString(), docName, doc.length(), doc.lastModified()))
        }
        val cacheMatches = LibraryCacheMatcher.match(
            cachedByUri = cachedMetaByUri,
            discovered = docEntries.map { it.third },
        )
        val total = docEntries.size
        docEntries.mapIndexedNotNull { idx, (doc, rel, meta) ->
            onProgress(idx + 1, total)
            val match = cacheMatches[meta.uri]
            val cached = match?.let { cachedByUri[it.cachedUri] }
            if (cached != null) {
                if (match.kind == CacheMatchKind.MOVED_FINGERPRINT && cached.coverEntryName != null) {
                    onMovedCacheReused(cached.uri, doc.uri, cached.coverEntryName)
                }
                cached.copy(
                    uri = doc.uri,
                    relativeFolder = rel,
                )
            } else {
                runCatching {
                    inspectUri(
                        uri = doc.uri,
                        knownName = meta.displayName,
                        relativeFolder = rel,
                        knownLastModified = meta.lastModified,
                    )
                }.getOrNull()
            }
        }.sortedWith(CbzDocumentItem.LIBRARY_COMPARATOR)
    }

    suspend fun resolveFolderDisplayName(treeUri: Uri): String = withContext(Dispatchers.IO) {
        val doc = DocumentFile.fromTreeUri(context, treeUri)
        val name = doc?.name?.takeIf { it.isNotBlank() }
        if (name != null) return@withContext name

        runCatching {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            treeDocId.substringAfter(':').ifBlank { treeDocId }
        }.getOrElse {
            treeUri.lastPathSegment?.substringAfterLast('/') ?: str(R.string.selected_folder_fallback)
        }
    }

    private data class RelativeChildDoc(
        val doc: SafChildDoc,
        val relativePath: String,
    )

    private fun collectFilesRecursively(
        treeUri: Uri,
        dirDocId: String,
        prefix: String = "",
        depth: Int = 0,
        visitedDocIds: MutableSet<String> = mutableSetOf(),
    ): List<RelativeChildDoc> {
        if (depth > 16 || !visitedDocIds.add(dirDocId)) return emptyList()
        val result = mutableListOf<RelativeChildDoc>()
        val children = queryChildren(treeUri, dirDocId)
        for (child in children) {
            if (child.name.startsWith(".")) continue
            if (child.isDirectory) {
                val nextPrefix = if (prefix.isEmpty()) "${child.name}/" else "$prefix${child.name}/"
                result += collectFilesRecursively(treeUri, child.docId, nextPrefix, depth + 1, visitedDocIds)
            } else {
                result += RelativeChildDoc(child, "$prefix${child.name}")
            }
        }
        return result
    }

    /**
     * Scans `<configured_path>/<folder_name>/.../<image_files>` via fast `DocumentsContract` queries,
     * preserving any nested chapter subfolders inside each `<folder_name>.cbz`.
     * Falls back to treating `<configured_path>` itself as a single folder if it directly
     * contains images and has no image-bearing child directories.
     */
    suspend fun scanExternalImportFolder(treeUri: Uri): List<ExternalFolderCandidate> = withContext(Dispatchers.IO) {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootChildren = queryChildren(treeUri, rootDocId)

        val candidates = mutableListOf<ExternalFolderCandidate>()
        for (child in rootChildren) {
            if (!child.isDirectory || child.name.startsWith(".")) continue
            val subFiles = collectFilesRecursively(treeUri, child.docId)
            var imgCount = 0
            var totalBytes = 0L
            var hasXml = false
            for (rel in subFiles) {
                val f = rel.doc
                when {
                    ExternalFolderImporter.isSupportedImageFilename(f.name) -> {
                        imgCount++
                        if (f.sizeBytes > 0) totalBytes += f.sizeBytes
                    }
                    ExternalFolderImporter.isComicInfoFilename(f.name) -> {
                        hasXml = true
                    }
                }
            }
            if (imgCount > 0) {
                candidates += ExternalFolderCandidate(
                    folderName = child.name.trim(),
                    folderUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, child.docId),
                    folderDocId = child.docId,
                    isRootFolderItself = false,
                    imageCount = imgCount,
                    hasExistingXml = hasXml,
                    totalSizeBytes = totalBytes,
                )
            }
        }

        if (candidates.isEmpty()) {
            var imgCount = 0
            var totalBytes = 0L
            var hasXml = false
            for (f in rootChildren) {
                if (f.isDirectory) continue
                when {
                    ExternalFolderImporter.isSupportedImageFilename(f.name) -> {
                        imgCount++
                        if (f.sizeBytes > 0) totalBytes += f.sizeBytes
                    }
                    ExternalFolderImporter.isComicInfoFilename(f.name) -> {
                        hasXml = true
                    }
                }
            }
            if (imgCount > 0) {
                val rootName = resolveFolderDisplayName(treeUri).substringAfterLast('/').trim()
                candidates += ExternalFolderCandidate(
                    folderName = rootName.ifBlank { "comic" },
                    folderUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId),
                    folderDocId = rootDocId,
                    isRootFolderItself = true,
                    imageCount = imgCount,
                    hasExistingXml = hasXml,
                    totalSizeBytes = totalBytes,
                )
            }
        }

        candidates.sortWith(compareBy(NaturalOrderComparator) { it.folderName })
        candidates
    }

    suspend fun listExistingFileNamesLower(
        treeUri: Uri,
        parentDocId: String? = null,
    ): MutableSet<String> = withContext(Dispatchers.IO) {
        val targetDocId = parentDocId ?: DocumentsContract.getTreeDocumentId(treeUri)
        queryChildren(treeUri, targetDocId)
            .filterNot { it.isDirectory }
            .mapTo(mutableSetOf()) { it.name.lowercase(Locale.US) }
    }

    /**
     * Imports a single `<folder_name>` directory into `<destTreeUri>/<folder_name>.cbz` using ZIP_STORED (보관).
     */
    suspend fun importExternalFolderToTree(
        candidate: ExternalFolderCandidate,
        sourceTreeUri: Uri,
        destTreeUri: Uri,
        existingNamesLower: MutableSet<String>,
        deleteSourceAfterImport: Boolean,
        sequentialRename: Boolean = false,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): CbzDocumentItem = withContext(Dispatchers.IO) {
        val allFiles = collectFilesRecursively(sourceTreeUri, candidate.folderDocId)
        val plannedImages = ExternalFolderImporter.planImageEntries(allFiles, sequentialRename) { it.relativePath }
        if (plannedImages.isEmpty()) {
            throw IllegalStateException(str(R.string.err_no_images_in_folder, candidate.folderName))
        }

        val xmlSelection = ExternalFolderImporter.planComicInfoEntries(
            items = allFiles,
            pathSelector = { it.relativePath },
            lastModifiedSelector = { it.doc.lastModified },
        )
        val existingXmlBytes = xmlSelection.primaryXml?.let { xmlRel ->
            val xmlUri = DocumentsContract.buildDocumentUriUsingTree(sourceTreeUri, xmlRel.doc.docId)
            runCatching {
                context.contentResolver.openInputStream(xmlUri)?.use { it.readBytes() }
            }.getOrNull()
        }

        val targetFileName = ExternalFolderImporter.uniqueCbzFilename(candidate.folderName, existingNamesLower)
        existingNamesLower += targetFileName.lowercase(Locale.US)

        val tempCbz = File.createTempFile("import_folder_", ".cbz", context.cacheDir)
        try {
            ExternalFolderImporter.packEntriesToStoredCbz(
                entries = plannedImages,
                comicInfoXmlBytes = existingXmlBytes,
                outputFile = tempCbz,
                scratchDir = context.cacheDir,
                openStream = { relDoc ->
                    val fileUri = DocumentsContract.buildDocumentUriUsingTree(sourceTreeUri, relDoc.doc.docId)
                    context.contentResolver.openInputStream(fileUri)
                        ?: throw IllegalStateException(str(R.string.err_cannot_read_image, relDoc.relativePath))
                },
                onProgress = onProgress,
                extraEntries = xmlSelection.backupEntries,
            )

            val createdUri = createCbzDocument(destTreeUri, targetFileName)
            writeBackToUri(tempCbz, createdUri)
            val actualName = resolveDisplayName(createdUri)

            val destRootDocId = runCatching { DocumentsContract.getTreeDocumentId(destTreeUri) }.getOrNull()
            val summary = CbzArchive.inspect(tempCbz)
            val item = CbzDocumentItem(
                uri = createdUri,
                displayName = actualName,
                sizeBytes = tempCbz.length(),
                pageCount = summary.pageNames.size,
                hasComicInfo = summary.hasComicInfo,
                comicInfo = summary.comicInfo,
                compressionSummary = summary.compressionSummary,
                coverEntryName = summary.pageNames.firstOrNull(),
                parentDocId = destRootDocId,
                lastModified = resolveLastModified(createdUri),
            )

            if (deleteSourceAfterImport && !candidate.isRootFolderItself) {
                deleteFolderSafely(sourceTreeUri, candidate.folderDocId, candidate.folderUri)
            }

            item
        } finally {
            tempCbz.delete()
        }
    }

    suspend fun inspectUri(
        uri: Uri,
        knownName: String? = null,
        parentDocId: String? = null,
        relativeFolder: String = "",
        knownLastModified: Long? = null,
    ): CbzDocumentItem = withContext(Dispatchers.IO) {
        val displayName = knownName ?: resolveDisplayName(uri)
        val lastMod = knownLastModified ?: resolveLastModified(uri)
        withTempCopy(uri) { tempFile ->
            val summary: CbzSummary = CbzArchive.inspect(tempFile)
            CbzDocumentItem(
                uri = uri,
                displayName = displayName,
                sizeBytes = tempFile.length(),
                pageCount = summary.pageNames.size,
                hasComicInfo = summary.hasComicInfo,
                comicInfo = summary.comicInfo,
                compressionSummary = summary.compressionSummary,
                coverEntryName = summary.pageNames.firstOrNull(),
                parentDocId = parentDocId,
                relativeFolder = relativeFolder,
                lastModified = lastMod,
            )
        }
    }

    suspend fun checkArchiveIntegrity(
        uri: Uri,
        mode: IntegrityCheckMode,
    ): List<IntegrityIssue> = withContext(Dispatchers.IO) {
        runCatching {
            withTempCopy(uri) { tempFile ->
                val validator: ((ByteArray) -> Boolean)? = if (mode == IntegrityCheckMode.DEEP) {
                    { bytes ->
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        opts.outWidth > 0 && opts.outHeight > 0
                    }
                } else {
                    null
                }
                CbzIntegrityChecker.inspectFile(tempFile, mode, validator)
            }
        }.getOrElse { err ->
            listOf(IntegrityIssue(IntegrityIssueCode.CORRUPT_ARCHIVE, err.localizedMessage ?: err.message))
        }
    }

    suspend fun resolveLastModified(uri: Uri): Long = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED),
                null,
                null,
                null,
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                if (idx >= 0 && cursor.moveToFirst() && !cursor.isNull(idx)) {
                    cursor.getLong(idx)
                } else {
                    0L
                }
            } ?: 0L
        }.getOrDefault(0L)
    }

    suspend fun loadPageNames(uri: Uri): List<String> = withContext(Dispatchers.IO) {
        val sessionFile = ensureEditorSessionFile(uri)
        CbzArchive.inspect(sessionFile).pageNames
    }

    /**
     * Reads and decodes a single page bitmap on demand without caching bitmaps in memory or on disk.
     * Uses the active editor archive session so scrolling/swiping avoids re-copying the entire CBZ over SAF.
     */
    suspend fun loadPageBitmapUncached(uri: Uri, entryName: String, maxDimension: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val sessionFile = ensureEditorSessionFile(uri)
                val bytes = CbzArchive.readEntryBytes(sessionFile, entryName) ?: return@withContext null
                decodeSampledBitmap(bytes, maxDimension, maxDimension)
            }.getOrNull()
        }

    suspend fun loadThumbnail(uri: Uri, entryName: String, maxDimension: Int = 360): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val activeFile = if (editorSessionUri == uri) editorSessionFile?.takeIf { it.exists() } else null
                if (activeFile != null) {
                    val bytes = CbzArchive.readEntryBytes(activeFile, entryName) ?: return@withContext null
                    return@withContext decodeSampledBitmap(bytes, maxDimension, maxDimension)
                }

                // Fast path: stream only up to the target entry (usually the first entry) without copying the whole CBZ
                val streamedBytes = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        CbzArchive.readEntryBytes(input, entryName)
                    }
                }.getOrNull()
                if (streamedBytes != null) {
                    return@withContext decodeSampledBitmap(streamedBytes, maxDimension, maxDimension)
                }

                // Fallback for archives with headers ZipInputStream cannot parse cleanly
                withTempCopy(uri) { tempFile ->
                    val bytes = CbzArchive.readEntryBytes(tempFile, entryName) ?: return@withTempCopy null
                    decodeSampledBitmap(bytes, maxDimension, maxDimension)
                }
            }.getOrNull()
        }

    suspend fun loadExternalImageBitmapUncached(uri: Uri, maxDimension: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext null
                decodeSampledBitmap(bytes, maxDimension, maxDimension)
            }.getOrNull()
        }

    suspend fun resolveImageNameAndExtension(uri: Uri): Pair<String, String> =
        withContext(Dispatchers.IO) {
            val rawName = resolveDisplayName(uri).ifBlank { "image.jpg" }
            val dotIdx = rawName.lastIndexOf('.')
            val rawExt = if (dotIdx >= 0 && dotIdx < rawName.lastIndex) {
                rawName.substring(dotIdx).lowercase()
            } else {
                ""
            }
            val ext = if (rawExt.isNotEmpty() && CbzArchive.isImageEntry("img$rawExt")) {
                rawExt
            } else {
                when (context.contentResolver.getType(uri)?.lowercase()) {
                    "image/png" -> ".png"
                    "image/webp" -> ".webp"
                    "image/gif" -> ".gif"
                    "image/bmp" -> ".bmp"
                    "image/avif" -> ".avif"
                    "image/heic" -> ".heic"
                    "image/heif" -> ".heif"
                    "image/jxl" -> ".jxl"
                    "image/jp2" -> ".jp2"
                    else -> ".jpg"
                }
            }
            rawName to ext
        }

    suspend fun saveComicInfo(
        uri: Uri,
        comicInfo: ComicInfo,
        compressionLevel: Int,
        entryRenames: Map<String, String> = emptyMap(),
        removeEntryNames: Set<String> = emptySet(),
        addEntryUris: Map<String, Uri> = emptyMap(),
        addEntriesCompressionLevel: Int = 0,
        skipInefficientCompression: Boolean = false,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): CbzWriteResult = withContext(Dispatchers.IO) {
        val addEntryFiles = LinkedHashMap<String, File>(addEntryUris.size)
        try {
            for ((entryName, srcUri) in addEntryUris) {
                val staged = File.createTempFile("addimg_", ".tmp", context.cacheDir)
                try {
                    val input = context.contentResolver.openInputStream(srcUri)
                        ?: throw IllegalStateException(str(R.string.err_cannot_read_image, entryName))
                    input.use { src ->
                        FileOutputStream(staged).use { dst ->
                            src.copyTo(dst, bufferSize = 64 * 1024)
                        }
                    }
                    addEntryFiles[entryName] = staged
                } catch (e: Exception) {
                    staged.delete()
                    throw e
                }
            }
            withTempCopy(uri) { tempFile ->
                val result = CbzArchive.writeComicInfo(
                    file = tempFile,
                    comicInfo = comicInfo,
                    compressionLevel = compressionLevel,
                    entryRenames = entryRenames,
                    removeEntryNames = removeEntryNames,
                    addEntryFiles = addEntryFiles,
                    addEntriesCompressionLevel = addEntriesCompressionLevel,
                    skipInefficientCompression = skipInefficientCompression,
                    onProgress = onProgress,
                )
                writeBackToUri(tempFile, uri)
                val summary = runCatching { CbzArchive.inspect(tempFile) }.getOrNull()
                result.copy(summary = summary)
            }
        } finally {
            addEntryFiles.values.forEach { it.delete() }
        }
    }

    suspend fun removeComicInfo(
        uri: Uri,
        compressionLevel: Int = -1,
        skipInefficientCompression: Boolean = false,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): CbzWriteResult = withContext(Dispatchers.IO) {
        withTempCopy(uri) { tempFile ->
            val result = CbzArchive.removeComicInfo(
                file = tempFile,
                compressionLevel = compressionLevel,
                skipInefficientCompression = skipInefficientCompression,
                onProgress = onProgress,
            )
            writeBackToUri(tempFile, uri)
            val summary = runCatching { CbzArchive.inspect(tempFile) }.getOrNull()
            result.copy(summary = summary)
        }
    }

    suspend fun recompressOnly(
        uri: Uri,
        compressionLevel: Int,
        skipInefficientCompression: Boolean = false,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): CbzWriteResult = withContext(Dispatchers.IO) {
        withTempCopy(uri) { tempFile ->
            val result = CbzArchive.recompressOnly(
                file = tempFile,
                compressionLevel = compressionLevel,
                skipInefficientCompression = skipInefficientCompression,
                onProgress = onProgress,
            )
            writeBackToUri(tempFile, uri)
            val summary = runCatching { CbzArchive.inspect(tempFile) }.getOrNull()
            result.copy(summary = summary)
        }
    }

    suspend fun queryLastModified(uri: Uri): Long = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    /**
     * Renames a SAF document URI using `DocumentsContract.renameDocument` directly.
     * Note: `DocumentFile.fromSingleUri(...).renameTo(...)` throws `UnsupportedOperationException`
     * in AndroidX `SingleDocumentFile`, so `DocumentsContract.renameDocument` must be used.
     */
    suspend fun renameDocument(uri: Uri, newDisplayName: String): Pair<Uri, String>? = withContext(Dispatchers.IO) {
        val currentName = resolveDisplayName(uri)
        if (currentName == newDisplayName) return@withContext (uri to currentName)

        // Android's ExternalStorageProvider (FAT/FUSE/sdcardfs) is case-insensitive:
        // directly renaming "title.cbz" -> "Title.cbz" causes the provider to detect a self-collision
        // and append " (1)". Perform a two-step rename via a temporary filename for case-only changes.
        if (currentName.equals(newDisplayName, ignoreCase = true)) {
            val tempName = "__cbztag_case_${System.nanoTime() and 0xFFFFFL}.cbz"
            val tempUri = runCatching {
                DocumentsContract.renameDocument(context.contentResolver, uri, tempName)
            }.getOrNull() ?: return@withContext null

            val finalUri = runCatching {
                DocumentsContract.renameDocument(context.contentResolver, tempUri, newDisplayName)
            }.getOrNull()
            if (finalUri != null) {
                val actualName = resolveDisplayName(finalUri)
                return@withContext (finalUri to actualName)
            }
            // Roll back to original name if the second rename step failed
            runCatching {
                DocumentsContract.renameDocument(context.contentResolver, tempUri, currentName)
            }
            return@withContext null
        }

        val renamedUri = runCatching {
            DocumentsContract.renameDocument(context.contentResolver, uri, newDisplayName)
        }.getOrNull() ?: return@withContext null

        val actualName = resolveDisplayName(renamedUri)
        renamedUri to actualName
    }

    suspend fun deleteDocument(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (editorSessionUri == uri) {
            closeEditorSession()
        }
        val direct = runCatching {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        }.getOrDefault(false)
        if (direct) return@withContext true

        runCatching {
            DocumentFile.fromSingleUri(context, uri)?.delete() == true
        }.getOrDefault(false)
    }

    private fun deleteFolderSafely(treeUri: Uri, folderDocId: String, folderUri: Uri) {
        val directOk = runCatching {
            DocumentsContract.deleteDocument(context.contentResolver, folderUri)
        }.getOrDefault(false)
        if (directOk) return

        // Fallback for providers that require deleting children before deleting the directory
        runCatching {
            val children = queryChildren(treeUri, folderDocId)
            for (child in children) {
                val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, child.docId)
                if (child.isDirectory) {
                    deleteFolderSafely(treeUri, child.docId, childUri)
                } else {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, childUri) }
                }
            }
            DocumentsContract.deleteDocument(context.contentResolver, folderUri)
        }
    }

    private fun queryChildren(treeUri: Uri, parentDocId: String): List<SafChildDoc> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val result = mutableListOf<SafChildDoc>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (cursor.moveToNext()) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else ""
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                val lastMod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                if (!docId.isNullOrBlank() && !name.isNullOrBlank()) {
                    result += SafChildDoc(docId, name, mime.orEmpty(), size, lastMod)
                }
            }
        }
        return result
    }

    private fun createCbzDocument(destTreeUri: Uri, targetFileName: String): Uri {
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
            destTreeUri,
            DocumentsContract.getTreeDocumentId(destTreeUri),
        )
        val created = runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                "application/vnd.comicbook+zip",
                targetFileName,
            )
        }.getOrNull()
            ?: DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                "application/octet-stream",
                targetFileName,
            )
            ?: throw IllegalStateException(str(R.string.err_cannot_create_cbz, targetFileName))

        val actualName = resolveDisplayName(created)
        if (!actualName.equals(targetFileName, ignoreCase = true) && !actualName.lowercase(Locale.US).endsWith(".cbz")) {
            val renamed = runCatching {
                DocumentsContract.renameDocument(context.contentResolver, created, targetFileName)
            }.getOrNull()
            if (renamed != null) return renamed
        }
        return created
    }

    private fun resolveDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        return DocumentFile.fromSingleUri(context, uri)?.name
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "comic.cbz"
    }

    private inline fun <T> withTempCopy(uri: Uri, block: (File) -> T): T {
        val tempFile = File.createTempFile("saf_work_", ".cbz", context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException(str(R.string.err_cannot_open_file, uri.toString()))
            input.use { src ->
                FileOutputStream(tempFile).use { dst ->
                    src.copyTo(dst, bufferSize = 64 * 1024)
                }
            }
            return block(tempFile)
        } finally {
            tempFile.delete()
        }
    }

    private fun writeBackToUri(sourceFile: File, targetUri: Uri) {
        val output = context.contentResolver.openOutputStream(targetUri, "wt")
            ?: context.contentResolver.openOutputStream(targetUri, "w")
            ?: throw IllegalStateException(str(R.string.err_no_write_permission, targetUri.toString()))
        output.use { dst ->
            FileInputStream(sourceFile).use { src ->
                src.copyTo(dst, bufferSize = 64 * 1024)
            }
            dst.flush()
        }
    }

    private fun decodeSampledBitmap(bytes: ByteArray, reqWidth: Int, reqHeight: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        val halfH = bounds.outHeight / 2
        val halfW = bounds.outWidth / 2
        while (halfH / sampleSize >= reqHeight && halfW / sampleSize >= reqWidth) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }
}
