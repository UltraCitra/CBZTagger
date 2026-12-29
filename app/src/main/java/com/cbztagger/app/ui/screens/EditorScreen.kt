package com.cbztagger.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cbztagger.app.R
import com.cbztagger.app.core.CbzArchive
import com.cbztagger.app.core.ChapterPageRange
import com.cbztagger.app.core.ComicInfo
import com.cbztagger.app.core.FileRenamer
import com.cbztagger.app.core.PageBatchHelper
import com.cbztagger.app.core.PagePreviewNavigation
import com.cbztagger.app.data.AppSettings
import com.cbztagger.app.ui.EditorState
import com.cbztagger.app.ui.MainViewModel
import com.cbztagger.app.ui.PendingAddedPage
import kotlinx.coroutines.launch
import com.cbztagger.app.ui.components.AppAlertDialog
import com.cbztagger.app.ui.components.AppSwitch
import com.cbztagger.app.ui.components.AppTextField
import com.cbztagger.app.ui.components.AuthorCreditInput
import com.cbztagger.app.ui.components.EInkDismissButton
import com.cbztagger.app.ui.components.EInkPagerBar
import com.cbztagger.app.ui.components.eInkPageSwipe
import com.cbztagger.app.ui.components.EditorTextField
import com.cbztagger.app.ui.components.MangaSelectorRow
import com.cbztagger.app.ui.components.stripNewlines
import com.cbztagger.app.ui.components.eInkCardBorder
import com.cbztagger.app.ui.components.localizeCompressionSummary
import com.cbztagger.app.ui.dialogs.BatchBookmarkDialog
import com.cbztagger.app.ui.theme.LocalEInkMode

@OptIn(ExperimentalMaterial3Api::class)

@Composable
fun EditorScreen(
    editor: EditorState,
    settings: AppSettings,
    initialCoverThumbnail: Bitmap?,
    onLoadCoverThumbnail: suspend (Uri, String) -> Bitmap?,
    onBack: () -> Unit,
    onDraftChange: ((ComicInfo) -> ComicInfo) -> Unit,
    onCompressionLevelChange: (Int) -> Unit,
    onParseFilename: () -> Unit,
    onSave: () -> Unit,
    onDeleteTags: () -> Unit,
    onRenameFile: (String) -> Unit,
    onSetSequentialPageRename: (Boolean) -> Unit,
    onNotifyPagesAlreadySequential: () -> Unit,
    onLoadPagePreview: suspend (Uri, String) -> Bitmap?,
    onLoadPageThumbnail: suspend (Uri, String) -> Bitmap?,
    onLoadExternalImageThumbnail: suspend (Uri) -> Bitmap?,
    onResolveAddedImages: suspend (List<Uri>, Int) -> List<PendingAddedPage>,
    onApplyPageStructure: (List<String>, Map<String, PendingAddedPage>) -> Unit,
    onApplyChapterRanges: (List<ChapterPageRange>) -> Unit,
    onBeforeLaunchExternalPicker: () -> Unit = {},
    onAfterExternalPickerResult: () -> Unit = {},
) {
    val itemKey = editor.item.uri.toString()
    val coroutineScope = rememberCoroutineScope()
    var tabIndex by rememberSaveable(itemKey) { mutableIntStateOf(0) }
    var pagesBatchMode by rememberSaveable(itemKey) { mutableStateOf(false) }
    var isPageReorderMode by remember(itemKey) { mutableStateOf(false) }
    var reorderPageKeys by remember(itemKey) { mutableStateOf<List<String>>(emptyList()) }
    var reorderAddedPages by remember(itemKey) { mutableStateOf<Map<String, PendingAddedPage>>(emptyMap()) }
    var nextAddedCounter by remember(itemKey) { mutableIntStateOf(0) }
    var isRemoveSelectMode by remember(itemKey) { mutableStateOf(false) }
    var selectedRemoveKeys by remember(itemKey) { mutableStateOf<Set<String>>(emptySet()) }
    var showMinPageWarning by remember { mutableStateOf(false) }
    var showChapterManagerDialog by remember { mutableStateOf(false) }
    var eInkReorderPage by remember(itemKey) { mutableIntStateOf(0) }
    var eInkReorderTotalPages by remember(itemKey) { mutableIntStateOf(1) }
    val hasReorderChanges = remember(reorderPageKeys, editor.effectivePageNames) {
        reorderPageKeys != editor.effectivePageNames
    }
    val reorderChangedCount = remember(reorderPageKeys, editor.effectivePageNames) {
        val base = editor.effectivePageNames
        val movedOrAdded = reorderPageKeys.indices.count { idx ->
            reorderPageKeys[idx] != base.getOrNull(idx)
        }
        val removed = (base.size - reorderPageKeys.count { it in base }).coerceAtLeast(0)
        maxOf(movedOrAdded, removed)
    }
    val addImagesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        onAfterExternalPickerResult()
        if (uris.isNotEmpty()) {
            val startIdx = nextAddedCounter
            nextAddedCounter += uris.size
            coroutineScope.launch {
                val resolved = onResolveAddedImages(uris, startIdx)
                if (resolved.isNotEmpty()) {
                    reorderAddedPages = reorderAddedPages + resolved.associateBy { it.key }
                    reorderPageKeys = reorderPageKeys + resolved.map { it.key }
                }
            }
        }
    }
    var showBatchBookmarkDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var previewPageIndex by rememberSaveable(itemKey) { mutableStateOf<Int?>(null) }
    var coverThumbnail by remember(editor.item.uri, editor.item.coverEntryName, editor.item.lastModified) {
        mutableStateOf(initialCoverThumbnail)
    }
    LaunchedEffect(editor.item.uri, editor.item.coverEntryName, editor.item.lastModified) {
        val coverEntry = editor.item.coverEntryName
        if (coverThumbnail == null && coverEntry != null) {
            coverThumbnail = onLoadCoverThumbnail(editor.item.uri, coverEntry)
        }
    }

    BackHandler(enabled = isPageReorderMode) {
        if (isRemoveSelectMode) {
            isRemoveSelectMode = false
            selectedRemoveKeys = emptySet()
        } else {
            isPageReorderMode = false
        }
    }

    BackHandler(enabled = !isPageReorderMode && tabIndex == 2 && pagesBatchMode) {
        pagesBatchMode = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                title = {
                    Column {
                        Text(
                            text = editor.item.displayName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "${editor.item.pageCount}p · ${MainViewModel.formatBytes(editor.item.sizeBytes)} · ${localizeCompressionSummary(editor.item.compressionSummary)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (isPageReorderMode && isRemoveSelectMode) {
                                isRemoveSelectMode = false
                                selectedRemoveKeys = emptySet()
                            } else if (isPageReorderMode) {
                                isPageReorderMode = false
                            } else if (tabIndex == 2 && pagesBatchMode) {
                                pagesBatchMode = false
                            } else {
                                onBack()
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (isPageReorderMode) {
                        IconButton(
                            onClick = {
                                isRemoveSelectMode = false
                                selectedRemoveKeys = emptySet()
                                onBeforeLaunchExternalPicker()
                                addImagesPicker.launch(arrayOf("image/*"))
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = stringResource(R.string.pages_reorder_cd_add_images),
                            )
                        }
                        IconButton(
                            onClick = {
                                isRemoveSelectMode = !isRemoveSelectMode
                                selectedRemoveKeys = emptySet()
                            },
                            enabled = reorderPageKeys.size > 1 || isRemoveSelectMode,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.pages_reorder_cd_remove_images),
                                tint = if (isRemoveSelectMode) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    } else {
                        IconButton(onClick = { showRenameDialog = true }) {
                            Icon(Icons.Default.DriveFileRenameOutline, contentDescription = stringResource(R.string.editor_cd_rename_file))
                        }
                        if (editor.item.hasComicInfo) {
                            IconButton(onClick = { showDeleteConfirm = true }) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.editor_cd_delete_tags))
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            val isEInk = LocalEInkMode.current
            val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            if (isPageReorderMode) {
                if (isEInk && eInkReorderTotalPages > 1) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding(),
                        ) {
                            val safePage = eInkReorderPage.coerceIn(0, eInkReorderTotalPages - 1)
                            EInkPagerBar(
                                currentPage = safePage,
                                totalPages = eInkReorderTotalPages,
                                onPrev = {
                                    eInkReorderPage = (safePage - 1 + eInkReorderTotalPages) % eInkReorderTotalPages
                                },
                                onNext = {
                                    eInkReorderPage = (safePage + 1) % eInkReorderTotalPages
                                },
                                onSelectPage = {
                                    eInkReorderPage = it.coerceIn(0, eInkReorderTotalPages - 1)
                                },
                            )
                        }
                    }
                }
            } else if (isEInk && isImeVisible) {
                Spacer(Modifier.imePadding())
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = if (isEInk) 0.dp else 4.dp,
                    shadowElevation = if (isEInk) 0.dp else 8.dp,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (isEInk) {
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Button(
                                onClick = onSave,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                val saveLabel = if (settings.zipCompressionLevel < 0) {
                                    stringResource(R.string.editor_save_keep)
                                } else {
                                    stringResource(R.string.editor_save_level, settings.zipCompressionLevel)
                                }
                                Text(saveLabel)
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            val isEInk = LocalEInkMode.current
            if (isPageReorderMode) {
                val previewDisplayNames = remember(reorderPageKeys, editor.effectiveChapterRanges) {
                    CbzArchive.planSequentialPageRenames(reorderPageKeys, editor.effectiveChapterRanges).map { it.second }
                }
                PageReorderActionBar(
                    changedCount = if (hasReorderChanges) reorderChangedCount.coerceAtLeast(1) else 0,
                    isRemoveMode = isRemoveSelectMode,
                    selectedRemoveCount = selectedRemoveKeys.size,
                    onCancel = {
                        if (isRemoveSelectMode) {
                            isRemoveSelectMode = false
                            selectedRemoveKeys = emptySet()
                        } else {
                            isPageReorderMode = false
                        }
                    },
                    onSave = {
                        if (isRemoveSelectMode) {
                            val remaining = reorderPageKeys.filterNot { it in selectedRemoveKeys }
                            if (remaining.isEmpty()) {
                                showMinPageWarning = true
                            } else {
                                reorderPageKeys = remaining
                                isRemoveSelectMode = false
                                selectedRemoveKeys = emptySet()
                            }
                        } else {
                            onApplyPageStructure(reorderPageKeys, reorderAddedPages)
                            isPageReorderMode = false
                            pagesBatchMode = false
                        }
                    },
                )
                PageReorderList(
                    itemUri = editor.item.uri,
                    pageKeys = reorderPageKeys,
                    initialPageKeys = editor.effectivePageNames,
                    addedPages = reorderAddedPages,
                    previewDisplayNames = previewDisplayNames,
                    showThumbnails = settings.showPageListThumbnails,
                    onLoadThumbnail = onLoadPageThumbnail,
                    onLoadExternalThumbnail = onLoadExternalImageThumbnail,
                    eInkPage = eInkReorderPage,
                    onEInkPageChange = { eInkReorderPage = it },
                    onEInkTotalPagesChange = { eInkReorderTotalPages = it },
                    isRemoveSelectMode = isRemoveSelectMode,
                    selectedRemoveKeys = selectedRemoveKeys,
                    onToggleRemoveKey = { key ->
                        selectedRemoveKeys = if (key in selectedRemoveKeys) {
                            selectedRemoveKeys - key
                        } else {
                            selectedRemoveKeys + key
                        }
                    },
                    onMoveItem = { fromIdx, toIdx ->
                        if (fromIdx in reorderPageKeys.indices && toIdx in reorderPageKeys.indices && fromIdx != toIdx) {
                            val mutable = reorderPageKeys.toMutableList()
                            val moved = mutable.removeAt(fromIdx)
                            mutable.add(toIdx, moved)
                            reorderPageKeys = mutable
                        }
                    },
                )
            } else {
            val effectiveCount = editor.effectivePageNames.size
            if (isEInk) {
                val tabTitles = listOf(
                    stringResource(R.string.editor_tab_basic),
                    stringResource(R.string.editor_tab_details),
                    stringResource(R.string.editor_tab_pages, effectiveCount),
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        tabTitles.forEachIndexed { idx, title ->
                            val selected = tabIndex == idx
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { tabIndex = idx },
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        ),
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            } else {
                TabRow(selectedTabIndex = tabIndex) {
                    Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text(stringResource(R.string.editor_tab_basic)) })
                    Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text(stringResource(R.string.editor_tab_details)) })
                    Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text(stringResource(R.string.editor_tab_pages, effectiveCount)) })
                }
            }

            when (tabIndex) {
                0 -> BasicInfoTab(
                    info = editor.draft,
                    coverThumbnail = coverThumbnail,
                    onDraftChange = onDraftChange,
                    onParseFilename = onParseFilename,
                )
                1 -> CreditsAndDetailsTab(
                    itemUri = editor.item.uri,
                    info = editor.draft,
                    onDraftChange = onDraftChange,
                )
                2 -> PagesTab(
                    itemUri = editor.item.uri,
                    pageNames = editor.effectivePageNames,
                    displayPageNames = editor.displayedPageNames,
                    pendingSequentialPageRename = editor.pendingSequentialPageRename,
                    batchMode = pagesBatchMode,
                    onBatchModeChange = { pagesBatchMode = it },
                    pages = editor.draft.pages,
                    showThumbnails = settings.showPageListThumbnails,
                    onLoadThumbnail = onLoadPageThumbnail,
                    onUpdatePage = { index, updated ->
                        onDraftChange { info ->
                            val current = PageBatchHelper.ensurePagesSize(info.pages, effectiveCount).toMutableList()
                            if (index in current.indices) {
                                current[index] = updated
                            }
                            info.copy(pages = current)
                        }
                    },
                    onReplaceAllPages = { updatedPages ->
                        onDraftChange { info -> info.copy(pages = updatedPages) }
                    },
                    onSetSequentialPageRename = onSetSequentialPageRename,
                    onNotifyPagesAlreadySequential = onNotifyPagesAlreadySequential,
                    onOpenBatchBookmark = { showBatchBookmarkDialog = true },
                    onEnterPageReorderMode = {
                        reorderPageKeys = editor.effectivePageNames
                        reorderAddedPages = editor.pendingAddedPages
                        val maxExistingAddedIdx = editor.pendingAddedPages.keys
                            .mapNotNull { key ->
                                Regex("""^__added__(\d+)_""").find(key)?.groupValues?.get(1)?.toIntOrNull()
                            }
                            .maxOrNull()
                            ?.plus(1)
                            ?: 0
                        nextAddedCounter = maxOf(nextAddedCounter, editor.pendingAddedPages.size, maxExistingAddedIdx)
                        isRemoveSelectMode = false
                        selectedRemoveKeys = emptySet()
                        eInkReorderPage = 0
                        eInkReorderTotalPages = 1
                        isPageReorderMode = true
                    },
                    onOpenChapterManager = { showChapterManagerDialog = true },
                    onPreviewClick = { index -> previewPageIndex = index },
                )
            }
            }
        }
    }

    if (showMinPageWarning) {
        AppAlertDialog(
            onDismissRequest = { showMinPageWarning = false },
            title = { Text(stringResource(R.string.pages_reorder_cd_remove_images)) },
            text = { Text(stringResource(R.string.pages_reorder_remove_min_one)) },
            confirmButton = {
                Button(onClick = { showMinPageWarning = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }

    if (showChapterManagerDialog && editor.effectivePageNames.isNotEmpty()) {
        PageChapterManagerDialog(
            pageCount = editor.effectivePageNames.size,
            initialChapters = editor.effectiveChapterRanges,
            onDismiss = { showChapterManagerDialog = false },
            onSave = { updatedChapters ->
                showChapterManagerDialog = false
                onApplyChapterRanges(updatedChapters)
            },
        )
    }

    if (showBatchBookmarkDialog && editor.effectivePageNames.isNotEmpty()) {
        val pageCount = editor.effectivePageNames.size
        val normalizedPages = remember(editor.draft.pages, pageCount) {
            PageBatchHelper.ensurePagesSize(editor.draft.pages, pageCount)
        }
        BatchBookmarkDialog(
            pageCount = pageCount,
            pages = normalizedPages,
            onSave = { entries ->
                showBatchBookmarkDialog = false
                onDraftChange { info ->
                    val current = PageBatchHelper.ensurePagesSize(info.pages, pageCount)
                    info.copy(pages = PageBatchHelper.applyBulkBookmarks(current, pageCount, entries))
                }
            },
            onDismiss = { showBatchBookmarkDialog = false },
        )
    }

    val indexToPreview = previewPageIndex
    if (indexToPreview != null && indexToPreview in editor.effectivePageNames.indices) {
        val isRtlPreview = PagePreviewNavigation.isRtlDirection(
            mangaTag = editor.draft.manga,
            followMangaTag = settings.previewFollowMangaDirection,
        )
        PageImagePreviewDialog(
            uri = editor.item.uri,
            pageNames = editor.effectivePageNames,
            displayPageNames = editor.displayedPageNames,
            pages = editor.draft.pages,
            initialIndex = indexToPreview,
            isRtl = isRtlPreview,
            onLoad = onLoadPagePreview,
            onUpdateBookmark = { index, bookmark ->
                onDraftChange { info ->
                    val current = PageBatchHelper.ensurePagesSize(info.pages, editor.effectivePageNames.size).toMutableList()
                    if (index in current.indices) {
                        current[index] = current[index].copy(bookmark = bookmark)
                    }
                    info.copy(pages = current)
                }
            },
            onDismiss = { previewPageIndex = null },
        )
    }
    }

    if (showDeleteConfirm) {
        AppAlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.editor_delete_confirm_title)) },
            text = { Text(stringResource(R.string.editor_delete_confirm_message)) },
            confirmButton = {
                Button(onClick = {
                    showDeleteConfirm = false
                    onDeleteTags()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                EInkDismissButton(
                    onClick = { showDeleteConfirm = false },
                    text = stringResource(R.string.action_cancel),
                )
            },
        )
    }

    if (showRenameDialog) {
        val suggested = FileRenamer.formatFilename(
            info = editor.draft,
            template = settings.renameTemplate,
            issuePadding = settings.issuePadding,
            smartCleanup = settings.smartCleanup,
            useTitleForOneshot = settings.useTitleForOneshotRename,
        )
        var newName by remember(suggested) { mutableStateOf(suggested) }
        val trimmedRename = newName.trim()
        val hasRenameStem = trimmedRename
            .let { if (it.endsWith(".cbz", ignoreCase = true)) it.dropLast(4) else it }
            .isNotBlank()
        AppAlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(stringResource(R.string.editor_rename_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.editor_rename_current, editor.item.displayName), style = MaterialTheme.typography.bodySmall)
                    AppTextField(
                        value = newName,
                        onValueChange = { newName = stripNewlines(it) },
                        label = stringResource(R.string.editor_rename_new_label),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRenameDialog = false
                        val finalName = if (trimmedRename.endsWith(".cbz", true)) trimmedRename else "$trimmedRename.cbz"
                        onRenameFile(finalName)
                    },
                    enabled = hasRenameStem,
                ) { Text(stringResource(R.string.action_change)) }
            },
            dismissButton = {
                EInkDismissButton(
                    onClick = { showRenameDialog = false },
                    text = stringResource(R.string.action_cancel),
                )
            },
        )
    }
}

@Composable
private fun BasicInfoTab(
    info: ComicInfo,
    coverThumbnail: Bitmap?,
    onDraftChange: ((ComicInfo) -> ComicInfo) -> Unit,
    onParseFilename: () -> Unit,
) {
    val isEInk = LocalEInkMode.current
    val cardBorder = eInkCardBorder(isEInk)
    var eInkPage by rememberSaveable { mutableIntStateOf(0) }

    val basicCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.editor_section_basic),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 72.dp, height = 104.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (coverThumbnail != null) {
                            Image(
                                bitmap = coverThumbnail.asImageBitmap(),
                                contentDescription = stringResource(R.string.editor_cd_cover),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(32.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorTextField(
                            value = info.series,
                            onValueChange = { v -> onDraftChange { it.copy(series = v) } },
                            label = stringResource(R.string.editor_field_series),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(
                            onClick = onParseFilename,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.editor_btn_auto_fill),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    EditorTextField(
                        value = info.number,
                        onValueChange = { v -> onDraftChange { it.copy(number = v) } },
                        label = stringResource(R.string.editor_field_number),
                        modifier = Modifier.weight(1f),
                    )
                    EditorTextField(
                        value = info.count?.toString().orEmpty(),
                        onValueChange = { v -> onDraftChange { it.copy(count = v.filter(Char::isDigit).toIntOrNull()) } },
                        label = stringResource(R.string.editor_field_count),
                        modifier = Modifier.weight(1f),
                    )
                    EditorTextField(
                        value = info.volume?.toString().orEmpty(),
                        onValueChange = { v -> onDraftChange { it.copy(volume = v.filter(Char::isDigit).toIntOrNull()) } },
                        label = stringResource(R.string.editor_field_volume),
                        modifier = Modifier.weight(1f),
                    )
                }

                val canGenerateTitle = info.series.isNotBlank() && info.number.isNotBlank()
                EditorTextField(
                    value = info.title,
                    onValueChange = { v -> onDraftChange { it.copy(title = v) } },
                    label = stringResource(R.string.editor_field_title),
                    trailingIcon = {
                        TextButton(
                            onClick = {
                                val generated = "${info.series.trim()} ${info.number.trim()}"
                                onDraftChange { it.copy(title = generated) }
                            },
                            enabled = canGenerateTitle,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.editor_btn_series_number),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    val publicationCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.editor_section_publication),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    EditorTextField(
                        value = info.publisher,
                        onValueChange = { v -> onDraftChange { it.copy(publisher = v) } },
                        label = stringResource(R.string.editor_field_publisher),
                        modifier = Modifier.weight(1f),
                    )
                    EditorTextField(
                        value = info.imprint,
                        onValueChange = { v -> onDraftChange { it.copy(imprint = v) } },
                        label = stringResource(R.string.editor_field_imprint),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    EditorTextField(
                        value = info.year?.toString().orEmpty(),
                        onValueChange = { v -> onDraftChange { it.copy(year = v.filter(Char::isDigit).take(4).toIntOrNull()) } },
                        label = stringResource(R.string.editor_field_year),
                        modifier = Modifier.weight(1f),
                    )
                    EditorTextField(
                        value = info.month?.toString().orEmpty(),
                        onValueChange = { v -> onDraftChange { it.copy(month = v.filter(Char::isDigit).take(2).toIntOrNull()) } },
                        label = stringResource(R.string.editor_field_month),
                        modifier = Modifier.weight(1f),
                    )
                    EditorTextField(
                        value = info.day?.toString().orEmpty(),
                        onValueChange = { v -> onDraftChange { it.copy(day = v.filter(Char::isDigit).take(2).toIntOrNull()) } },
                        label = stringResource(R.string.editor_field_day),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    EditorTextField(
                        value = info.genre,
                        onValueChange = { v -> onDraftChange { it.copy(genre = v) } },
                        label = stringResource(R.string.editor_field_genre),
                        placeholder = stringResource(R.string.editor_placeholder_genre),
                        modifier = Modifier.weight(2f),
                    )
                    EditorTextField(
                        value = info.languageIso,
                        onValueChange = { v -> onDraftChange { it.copy(languageIso = v) } },
                        label = stringResource(R.string.editor_field_language),
                        placeholder = stringResource(R.string.editor_placeholder_language),
                        modifier = Modifier.weight(1f),
                    )
                }

                MangaSelectorRow(
                    manga = info.manga,
                    onMangaChange = { v -> onDraftChange { it.copy(manga = v) } },
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            val next = info.blackAndWhite != true
                            onDraftChange { it.copy(blackAndWhite = if (next) true else null) }
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.editor_field_bw), style = MaterialTheme.typography.bodyMedium)
                    AppSwitch(
                        checked = info.blackAndWhite == true,
                        onCheckedChange = { checked -> onDraftChange { it.copy(blackAndWhite = if (checked) true else null) } },
                    )
                }
            }
        }
    }

    val summaryNotesCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.editor_section_summary_notes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                EditorTextField(
                    value = info.summary,
                    onValueChange = { v -> onDraftChange { it.copy(summary = v) } },
                    label = stringResource(R.string.editor_field_summary),
                    singleLine = false,
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
                EditorTextField(
                    value = info.notes,
                    onValueChange = { v -> onDraftChange { it.copy(notes = v) } },
                    label = stringResource(R.string.editor_field_notes),
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (isEInk) {
        val safePage = eInkPage.coerceIn(0, 2)
        val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val eInkScrollState = rememberScrollState()
        LaunchedEffect(isImeVisible, safePage) {
            if (!isImeVisible) eInkScrollState.scrollTo(0)
        }
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .eInkPageSwipe(
                        enabled = !isImeVisible,
                        onPrev = { eInkPage = (safePage + 2) % 3 },
                        onNext = { eInkPage = (safePage + 1) % 3 },
                    )
                    .verticalScroll(eInkScrollState, enabled = isImeVisible)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (safePage) {
                    0 -> basicCard()
                    1 -> publicationCard()
                    else -> summaryNotesCard()
                }
            }
            if (!isImeVisible) {
                EInkPagerBar(
                    currentPage = safePage,
                    totalPages = 3,
                    onPrev = { eInkPage = (safePage + 2) % 3 },
                    onNext = { eInkPage = (safePage + 1) % 3 },
                    onSelectPage = { eInkPage = it.coerceIn(0, 2) },
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            basicCard()
            publicationCard()
            summaryNotesCard()
        }
    }
}

@Composable
private fun CollapsibleSectionHeader(
    title: String,
    filledCount: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    isSubHeader: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (!expanded && filledCount > 0) "$title ($filledCount)" else title,
            style = if (isSubHeader) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
            fontWeight = if (isSubHeader) FontWeight.SemiBold else FontWeight.Bold,
            color = if (isSubHeader) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = stringResource(
                if (expanded) R.string.editor_section_collapse else R.string.editor_section_expand,
            ),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun CreditsAndDetailsTab(
    itemUri: Uri,
    info: ComicInfo,
    onDraftChange: ((ComicInfo) -> ComicInfo) -> Unit,
) {
    val isEInk = LocalEInkMode.current
    val cardBorder = eInkCardBorder(isEInk)
    var eInkPage by rememberSaveable(itemUri.toString()) { mutableIntStateOf(0) }

    val otherCreditsFilledCount = listOf(
        info.inker,
        info.colorist,
        info.letterer,
        info.coverArtist,
        info.editor,
    ).count { it.isNotBlank() }
    val storyTagsFilledCount = listOf(
        info.storyArc,
        info.seriesGroup,
        info.ageRating,
        info.format,
        info.characters,
        info.teams,
        info.locations,
    ).count { it.isNotBlank() }
    val otherInfoFilledCount = listOf(
        info.scanInformation,
        info.web,
    ).count { it.isNotBlank() }

    var otherCreditsExpanded by rememberSaveable(itemUri.toString()) { mutableStateOf(otherCreditsFilledCount > 0) }
    var storyTagsExpanded by rememberSaveable(itemUri.toString()) { mutableStateOf(storyTagsFilledCount > 0) }
    var otherInfoExpanded by rememberSaveable(itemUri.toString()) { mutableStateOf(otherInfoFilledCount > 0) }

    val creditsCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.editor_section_credits),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                AuthorCreditInput(
                    writer = info.writer,
                    penciller = info.penciller,
                    resetKey = itemUri,
                    onChange = { w, p -> onDraftChange { it.copy(writer = w, penciller = p) } },
                )
                if (!isEInk) {
                    HorizontalDivider()
                    CollapsibleSectionHeader(
                        title = stringResource(R.string.editor_section_other_credits),
                        filledCount = otherCreditsFilledCount,
                        expanded = otherCreditsExpanded,
                        onToggle = { otherCreditsExpanded = !otherCreditsExpanded },
                        isSubHeader = true,
                    )
                    if (otherCreditsExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                EditorTextField(
                                    value = info.inker,
                                    onValueChange = { v -> onDraftChange { it.copy(inker = v) } },
                                    label = stringResource(R.string.editor_field_inker),
                                    modifier = Modifier.weight(1f),
                                )
                                EditorTextField(
                                    value = info.colorist,
                                    onValueChange = { v -> onDraftChange { it.copy(colorist = v) } },
                                    label = stringResource(R.string.editor_field_colorist),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                EditorTextField(
                                    value = info.letterer,
                                    onValueChange = { v -> onDraftChange { it.copy(letterer = v) } },
                                    label = stringResource(R.string.editor_field_letterer),
                                    modifier = Modifier.weight(1f),
                                )
                                EditorTextField(
                                    value = info.coverArtist,
                                    onValueChange = { v -> onDraftChange { it.copy(coverArtist = v) } },
                                    label = stringResource(R.string.editor_field_cover_artist),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            EditorTextField(
                                value = info.editor,
                                onValueChange = { v -> onDraftChange { it.copy(editor = v) } },
                                label = stringResource(R.string.editor_field_editor),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }

    val otherCreditsCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.editor_section_other_credits),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    EditorTextField(
                        value = info.inker,
                        onValueChange = { v -> onDraftChange { it.copy(inker = v) } },
                        label = stringResource(R.string.editor_field_inker),
                        modifier = Modifier.weight(1f),
                    )
                    EditorTextField(
                        value = info.colorist,
                        onValueChange = { v -> onDraftChange { it.copy(colorist = v) } },
                        label = stringResource(R.string.editor_field_colorist),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    EditorTextField(
                        value = info.letterer,
                        onValueChange = { v -> onDraftChange { it.copy(letterer = v) } },
                        label = stringResource(R.string.editor_field_letterer),
                        modifier = Modifier.weight(1f),
                    )
                    EditorTextField(
                        value = info.coverArtist,
                        onValueChange = { v -> onDraftChange { it.copy(coverArtist = v) } },
                        label = stringResource(R.string.editor_field_cover_artist),
                        modifier = Modifier.weight(1f),
                    )
                }
                EditorTextField(
                    value = info.editor,
                    onValueChange = { v -> onDraftChange { it.copy(editor = v) } },
                    label = stringResource(R.string.editor_field_editor),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    val storyTagsCard: @Composable () -> Unit = {
        val showStoryBody = isEInk || storyTagsExpanded
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isEInk) {
                    Text(
                        text = stringResource(R.string.editor_section_extra),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    CollapsibleSectionHeader(
                        title = stringResource(R.string.editor_section_extra),
                        filledCount = storyTagsFilledCount,
                        expanded = storyTagsExpanded,
                        onToggle = { storyTagsExpanded = !storyTagsExpanded },
                    )
                }
                if (showStoryBody) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            EditorTextField(
                                value = info.storyArc,
                                onValueChange = { v -> onDraftChange { it.copy(storyArc = v) } },
                                label = stringResource(R.string.editor_field_story_arc),
                                modifier = Modifier.weight(1f),
                            )
                            EditorTextField(
                                value = info.seriesGroup,
                                onValueChange = { v -> onDraftChange { it.copy(seriesGroup = v) } },
                                label = stringResource(R.string.editor_field_series_group),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            EditorTextField(
                                value = info.ageRating,
                                onValueChange = { v -> onDraftChange { it.copy(ageRating = v) } },
                                label = stringResource(R.string.editor_field_age_rating),
                                modifier = Modifier.weight(1f),
                            )
                            EditorTextField(
                                value = info.format,
                                onValueChange = { v -> onDraftChange { it.copy(format = v) } },
                                label = stringResource(R.string.editor_field_format),
                                placeholder = stringResource(R.string.editor_placeholder_format),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        EditorTextField(
                            value = info.characters,
                            onValueChange = { v -> onDraftChange { it.copy(characters = v) } },
                            label = stringResource(R.string.editor_field_characters),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            EditorTextField(
                                value = info.teams,
                                onValueChange = { v -> onDraftChange { it.copy(teams = v) } },
                                label = stringResource(R.string.editor_field_teams),
                                modifier = Modifier.weight(1f),
                            )
                            EditorTextField(
                                value = info.locations,
                                onValueChange = { v -> onDraftChange { it.copy(locations = v) } },
                                label = stringResource(R.string.editor_field_locations),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    val otherInfoCard: @Composable () -> Unit = {
        val showOtherBody = isEInk || otherInfoExpanded
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isEInk) {
                    Text(
                        text = stringResource(R.string.editor_section_other_info),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    CollapsibleSectionHeader(
                        title = stringResource(R.string.editor_section_other_info),
                        filledCount = otherInfoFilledCount,
                        expanded = otherInfoExpanded,
                        onToggle = { otherInfoExpanded = !otherInfoExpanded },
                    )
                }
                if (showOtherBody) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorTextField(
                            value = info.scanInformation,
                            onValueChange = { v -> onDraftChange { it.copy(scanInformation = v) } },
                            label = stringResource(R.string.editor_field_scan_info),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        EditorTextField(
                            value = info.web,
                            onValueChange = { v -> onDraftChange { it.copy(web = v) } },
                            label = stringResource(R.string.editor_field_web),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    if (isEInk) {
        val totalDetailsPages = 4
        val safePage = eInkPage.coerceIn(0, totalDetailsPages - 1)
        val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val eInkScrollState = rememberScrollState()
        LaunchedEffect(isImeVisible, safePage) {
            if (!isImeVisible) eInkScrollState.scrollTo(0)
        }
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .eInkPageSwipe(
                        enabled = !isImeVisible,
                        onPrev = { eInkPage = (safePage - 1 + totalDetailsPages) % totalDetailsPages },
                        onNext = { eInkPage = (safePage + 1) % totalDetailsPages },
                    )
                    .verticalScroll(eInkScrollState, enabled = isImeVisible)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (safePage) {
                    0 -> creditsCard()
                    1 -> otherCreditsCard()
                    2 -> storyTagsCard()
                    else -> otherInfoCard()
                }
            }
            if (!isImeVisible) {
                EInkPagerBar(
                    currentPage = safePage,
                    totalPages = totalDetailsPages,
                    onPrev = { eInkPage = (safePage - 1 + totalDetailsPages) % totalDetailsPages },
                    onNext = { eInkPage = (safePage + 1) % totalDetailsPages },
                    onSelectPage = { eInkPage = it.coerceIn(0, totalDetailsPages - 1) },
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            creditsCard()
            storyTagsCard()
            otherInfoCard()
        }
    }
}
