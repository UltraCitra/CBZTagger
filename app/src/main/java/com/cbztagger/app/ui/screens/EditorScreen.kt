package com.cbztagger.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.cbztagger.app.R
import com.cbztagger.app.core.CbzArchive
import com.cbztagger.app.core.ComicInfo
import com.cbztagger.app.core.FileRenamer
import com.cbztagger.app.core.PageBatchHelper
import com.cbztagger.app.core.PageInfo
import com.cbztagger.app.core.PagePreviewNavigation
import com.cbztagger.app.core.PageType
import com.cbztagger.app.data.AppSettings
import com.cbztagger.app.ui.EditorState
import com.cbztagger.app.ui.MainViewModel
import com.cbztagger.app.ui.components.AppAlertDialog
import com.cbztagger.app.ui.components.AuthorCreditInput
import com.cbztagger.app.ui.components.DisableDialogWindowAnimationsIfEInk
import com.cbztagger.app.ui.components.EInkDismissButton
import com.cbztagger.app.ui.components.EInkPagerBar
import com.cbztagger.app.ui.components.EditorTextField
import com.cbztagger.app.ui.components.FastScrollIndicator
import com.cbztagger.app.ui.components.FastScrollbarMath
import com.cbztagger.app.ui.components.LazyListFastScrollbar
import com.cbztagger.app.ui.components.MangaSelectorRow
import com.cbztagger.app.ui.components.eInkCardBorder
import com.cbztagger.app.ui.components.eInkPrimaryButtonColors
import com.cbztagger.app.ui.components.localizeCompressionSummary
import com.cbztagger.app.ui.components.localizedLabel
import com.cbztagger.app.ui.components.shortLabel
import com.cbztagger.app.ui.dialogs.BatchBookmarkDialog
import com.cbztagger.app.ui.dialogs.PageRangeSelectDialog
import com.cbztagger.app.ui.theme.LocalEInkMode
import kotlin.math.roundToInt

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
) {
    val itemKey = editor.item.uri.toString()
    var tabIndex by rememberSaveable(itemKey) { mutableIntStateOf(0) }
    var pagesBatchMode by rememberSaveable(itemKey) { mutableStateOf(false) }
    var showBatchBookmarkDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var previewPageIndex by rememberSaveable(itemKey) { mutableStateOf<Int?>(null) }
    var coverThumbnail by remember(editor.item.uri, editor.item.coverEntryName) {
        mutableStateOf(initialCoverThumbnail)
    }
    LaunchedEffect(editor.item.uri, editor.item.coverEntryName) {
        val coverEntry = editor.item.coverEntryName
        if (coverThumbnail == null && coverEntry != null) {
            coverThumbnail = onLoadCoverThumbnail(editor.item.uri, coverEntry)
        }
    }

    BackHandler(enabled = tabIndex == 2 && pagesBatchMode) {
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
                            if (tabIndex == 2 && pagesBatchMode) {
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
                    IconButton(onClick = { showRenameDialog = true }) {
                        Icon(Icons.Default.DriveFileRenameOutline, contentDescription = stringResource(R.string.editor_cd_rename_file))
                    }
                    if (editor.item.hasComicInfo) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.editor_cd_delete_tags))
                        }
                    }
                },
            )
        },
        bottomBar = {
            val isEInk = LocalEInkMode.current
            val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            if (isEInk && isImeVisible) {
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
            if (isEInk) {
                val tabTitles = listOf(
                    stringResource(R.string.editor_tab_basic),
                    stringResource(R.string.editor_tab_details),
                    stringResource(R.string.editor_tab_pages, editor.pageNames.size),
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
                    Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text(stringResource(R.string.editor_tab_pages, editor.pageNames.size)) })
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
                    pageNames = editor.pageNames,
                    displayPageNames = editor.displayedPageNames,
                    pendingSequentialPageRename = editor.pendingSequentialPageRename,
                    batchMode = pagesBatchMode,
                    onBatchModeChange = { pagesBatchMode = it },
                    pages = editor.draft.pages,
                    showThumbnails = settings.showPageListThumbnails,
                    onLoadThumbnail = onLoadPageThumbnail,
                    onUpdatePage = { index, updated ->
                        onDraftChange { info ->
                            val current = PageBatchHelper.ensurePagesSize(info.pages, editor.pageNames.size).toMutableList()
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
                    onPreviewClick = { index -> previewPageIndex = index },
                )
            }
        }
    }

    if (showBatchBookmarkDialog && editor.pageNames.isNotEmpty()) {
        val pageCount = editor.pageNames.size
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
    if (indexToPreview != null && indexToPreview in editor.pageNames.indices) {
        val isRtlPreview = PagePreviewNavigation.isRtlDirection(
            mangaTag = editor.draft.manga,
            followMangaTag = settings.previewFollowMangaDirection,
        )
        PageImagePreviewDialog(
            uri = editor.item.uri,
            pageNames = editor.pageNames,
            displayPageNames = editor.displayedPageNames,
            pages = editor.draft.pages,
            initialIndex = indexToPreview,
            isRtl = isRtlPreview,
            onLoad = onLoadPagePreview,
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
        AppAlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(stringResource(R.string.editor_rename_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.editor_rename_current, editor.item.displayName), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(stringResource(R.string.editor_rename_new_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRenameDialog = false
                        val finalName = if (newName.endsWith(".cbz", true)) newName else "$newName.cbz"
                        onRenameFile(finalName)
                    },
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
                    Switch(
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PagesTab(
    itemUri: Uri,
    pageNames: List<String>,
    displayPageNames: List<String>,
    pendingSequentialPageRename: Boolean,
    batchMode: Boolean,
    onBatchModeChange: (Boolean) -> Unit,
    pages: List<PageInfo>,
    showThumbnails: Boolean,
    onLoadThumbnail: suspend (Uri, String) -> Bitmap?,
    onUpdatePage: (Int, PageInfo) -> Unit,
    onReplaceAllPages: (List<PageInfo>) -> Unit,
    onSetSequentialPageRename: (Boolean) -> Unit,
    onNotifyPagesAlreadySequential: () -> Unit,
    onOpenBatchBookmark: () -> Unit,
    onPreviewClick: (Int) -> Unit,
) {
    if (pageNames.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.pages_empty))
        }
        return
    }

    val pageCount = pageNames.size
    val normalizedPages = remember(pages, pageCount) { PageBatchHelper.ensurePagesSize(pages, pageCount) }
    val emptyTypeCount = remember(normalizedPages) { normalizedPages.count { it.type.isBlank() } }

    var selectedIndices by remember { mutableStateOf(emptySet<Int>()) }
    LaunchedEffect(batchMode) {
        if (!batchMode) {
            selectedIndices = emptySet()
        }
    }
    var showRangeDialog by remember { mutableStateOf(false) }
    var showBatchTypeDialog by remember { mutableStateOf(false) }
    var showBatchTypeMenu by remember { mutableStateOf(false) }
    var showEInkBatchControlsDialog by remember { mutableStateOf(false) }
    var attrDialogPageIndex by remember { mutableStateOf<Int?>(null) }
    var showSequentialRenameDialog by remember { mutableStateOf(false) }
    var bookmarkDialogPageIndex by remember { mutableStateOf<Int?>(null) }

    val isEInk = LocalEInkMode.current
    Column(modifier = Modifier.fillMaxSize()) {
        // Sticky top action bar for batch page attribute editing, bulk bookmarks & sequential filename renumbering
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = if (isEInk) 0.dp else 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedContent(
                    targetState = batchMode,
                    transitionSpec = {
                        if (isEInk) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        }
                    },
                    label = "pages_hint_banner",
                ) { inBatchMode ->
                    Text(
                        text = stringResource(
                            if (inBatchMode) R.string.pages_subtitle_batch_hint else R.string.pages_subtitle_hint,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp),
                    )
                }
                AnimatedContent(
                    targetState = batchMode,
                    transitionSpec = {
                        if (isEInk) {
                            (EnterTransition.None togetherWith ExitTransition.None).using(null)
                        } else {
                            (fadeIn(animationSpec = tween(220)) + expandVertically(animationSpec = tween(220), expandFrom = Alignment.Top))
                                .togetherWith(
                                    fadeOut(animationSpec = tween(160)) + shrinkVertically(animationSpec = tween(200), shrinkTowards = Alignment.Top),
                                )
                                .using(SizeTransform(clip = true))
                        }
                    },
                    label = "pages_batch_mode_bar",
                ) { inBatchMode ->
                    if (!inBatchMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isEInk) {
                                OutlinedButton(
                                    onClick = {
                                        onBatchModeChange(true)
                                        selectedIndices = emptySet()
                                    },
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Default.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.pages_btn_batch_edit), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = {
                                        onBatchModeChange(true)
                                        selectedIndices = emptySet()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Default.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.pages_btn_batch_edit), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    } else if (isEInk) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.pages_batch_header, selectedIndices.size, pageCount),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = { showEInkBatchControlsDialog = true },
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Text(stringResource(R.string.library_batch_actions_btn))
                                }
                                OutlinedButton(
                                    onClick = {
                                        onBatchModeChange(false)
                                        selectedIndices = emptySet()
                                    },
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Text(stringResource(R.string.action_done))
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.pages_batch_header, selectedIndices.size, pageCount),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            TextButton(
                                onClick = {
                                    onBatchModeChange(false)
                                    selectedIndices = emptySet()
                                },
                            ) {
                                Text(stringResource(R.string.action_done))
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AssistChip(
                                onClick = {
                                    selectedIndices = if (selectedIndices.size == pageCount) {
                                        emptySet()
                                    } else {
                                        (0 until pageCount).toSet()
                                    }
                                },
                                label = {
                                    Text(
                                        stringResource(
                                            if (selectedIndices.size == pageCount) R.string.action_deselect_all else R.string.action_select_all,
                                        ),
                                    )
                                },
                            )
                            AssistChip(
                                onClick = { showRangeDialog = true },
                                label = { Text(stringResource(R.string.pages_chip_range)) },
                            )
                            AssistChip(
                                onClick = {
                                    val (updated, _) = PageBatchHelper.fillEmptyTypesWithStory(normalizedPages, pageCount)
                                    onReplaceAllPages(updated)
                                },
                                enabled = emptyTypeCount > 0,
                                label = { Text(stringResource(R.string.pages_chip_fill_story, emptyTypeCount)) },
                            )
                            AssistChip(
                                onClick = onOpenBatchBookmark,
                                label = { Text(stringResource(R.string.pages_btn_bookmarks)) },
                            )
                            AssistChip(
                                onClick = {
                                    if (pendingSequentialPageRename) {
                                        onSetSequentialPageRename(false)
                                    } else {
                                        showSequentialRenameDialog = true
                                    }
                                },
                                label = {
                                    Text(
                                        stringResource(
                                            if (pendingSequentialPageRename) {
                                                R.string.pages_chip_renumber_files_pending
                                            } else {
                                                R.string.pages_chip_renumber_files
                                            },
                                        ),
                                    )
                                },
                            )
                        }

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    if (isEInk) {
                                        showBatchTypeDialog = true
                                    } else {
                                        showBatchTypeMenu = true
                                    }
                                },
                                enabled = selectedIndices.isNotEmpty(),
                                colors = eInkPrimaryButtonColors(isEInk),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.pages_btn_apply_type, selectedIndices.size))
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }
                            if (!isEInk) {
                                DropdownMenu(
                                    expanded = showBatchTypeMenu,
                                    onDismissRequest = { showBatchTypeMenu = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.pages_type_none)) },
                                        onClick = {
                                            showBatchTypeMenu = false
                                            onReplaceAllPages(
                                                PageBatchHelper.applyTypeToSelection(
                                                    normalizedPages,
                                                    pageCount,
                                                    selectedIndices,
                                                    "",
                                                ),
                                            )
                                            selectedIndices = emptySet()
                                        },
                                    )
                                    PageType.entries.forEach { pt ->
                                        DropdownMenuItem(
                                            text = { Text(pt.localizedLabel()) },
                                            onClick = {
                                                showBatchTypeMenu = false
                                                onReplaceAllPages(
                                                    PageBatchHelper.applyTypeToSelection(
                                                        normalizedPages,
                                                        pageCount,
                                                        selectedIndices,
                                                        pt.xmlValue,
                                                    ),
                                                )
                                                selectedIndices = emptySet()
                                            },
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.pages_double_set_batch)) },
                                        onClick = {
                                            showBatchTypeMenu = false
                                            onReplaceAllPages(
                                                PageBatchHelper.applyDoublePageToSelection(
                                                    normalizedPages,
                                                    pageCount,
                                                    selectedIndices,
                                                    true,
                                                ),
                                            )
                                            selectedIndices = emptySet()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.pages_double_clear_batch)) },
                                        onClick = {
                                            showBatchTypeMenu = false
                                            onReplaceAllPages(
                                                PageBatchHelper.applyDoublePageToSelection(
                                                    normalizedPages,
                                                    pageCount,
                                                    selectedIndices,
                                                    null,
                                                ),
                                            )
                                            selectedIndices = emptySet()
                                        },
                                    )
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
        HorizontalDivider()

        val density = LocalDensity.current
        val listState = rememberLazyListState()
        var fastScrollIndicator by remember { mutableStateOf<FastScrollIndicator?>(null) }
        var listContainerHeightPx by remember { mutableIntStateOf(0) }
        var measuredRowHeightPx by remember(showThumbnails) { mutableIntStateOf(0) }
        var eInkPagesPage by rememberSaveable(itemUri.toString()) { mutableIntStateOf(0) }

        val rowSpacingPx = with(density) { 4.dp.toPx() }
        val estimatedPageRowPx = with(density) { (if (showThumbnails) 85f else 72f).dp.toPx() }
        val effectiveRowHeightPx = if (measuredRowHeightPx > 0) {
            measuredRowHeightPx + rowSpacingPx
        } else {
            estimatedPageRowPx
        }
        val pagesPerScreen = if (isEInk && listContainerHeightPx > 0) {
            ((listContainerHeightPx + rowSpacingPx) / effectiveRowHeightPx).toInt().coerceAtLeast(3)
        } else {
            8
        }
        val totalEInkPages = ((pageCount + pagesPerScreen - 1) / pagesPerScreen).coerceAtLeast(1)
        val safeEInkPagesPage = eInkPagesPage.coerceIn(0, totalEInkPages - 1)
        val visibleStartIdx = if (isEInk) safeEInkPagesPage * pagesPerScreen else 0
        val visibleEndIdx = if (isEInk) minOf(visibleStartIdx + pagesPerScreen, pageCount) else pageCount
        val visibleCount = (visibleEndIdx - visibleStartIdx).coerceAtLeast(0)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { listContainerHeightPx = it.height },
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = !isEInk,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(count = visibleCount, key = { offset -> visibleStartIdx + offset }) { offset ->
                val idx = visibleStartIdx + offset
                val entryName = pageNames[idx]
                val pageInfo = normalizedPages[idx]
                val hasBookmark = pageInfo.bookmark.isNotBlank()
                val isSelected = idx in selectedIndices

                Column(
                    modifier = if (offset == 0 && isEInk) {
                        Modifier.onSizeChanged { size ->
                            if (size.height > 0 && size.height != measuredRowHeightPx) {
                                measuredRowHeightPx = size.height
                            }
                        }
                    } else {
                        Modifier
                    },
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (batchMode && isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                        )
                        .combinedClickable(
                            onClick = {
                                if (batchMode) {
                                    selectedIndices = if (isSelected) selectedIndices - idx else selectedIndices + idx
                                } else {
                                    onPreviewClick(idx)
                                }
                            },
                            onLongClick = { bookmarkDialogPageIndex = idx },
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showThumbnails) {
                        PageListThumbnail(
                            uri = itemUri,
                            entryName = entryName,
                            onLoad = onLoadThumbnail,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "· ${(displayPageNames.getOrNull(idx) ?: entryName).substringAfterLast('/')}",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (hasBookmark) {
                            val doublePageLabel = stringResource(R.string.pages_double_label)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bookmark,
                                    contentDescription = stringResource(R.string.pages_cd_bookmark),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = buildString {
                                        append(pageInfo.bookmark)
                                        if (pageInfo.doublePage == true) append(" · $doublePageLabel")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else if (pageInfo.doublePage == true) {
                            Text(
                                text = stringResource(R.string.pages_double_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            // Reserve the same second-line height so #index · filename aligns across all rows
                            Text(
                                text = "",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                            )
                        }
                    }
                    AnimatedContent(
                        targetState = batchMode,
                        transitionSpec = {
                            if (isEInk) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                            }
                        },
                        label = "page_row_trailing",
                    ) { inBatchMode ->
                        val normalLabel = stringResource(R.string.pages_type_normal)
                        if (inBatchMode) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (pageInfo.type.isNotBlank()) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                            ) {
                                Text(
                                    text = pageInfo.type.ifBlank { normalLabel },
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        } else if (isEInk) {
                            TextButton(onClick = { attrDialogPageIndex = idx }) {
                                Text(pageInfo.type.ifBlank { normalLabel })
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }
                        } else {
                            var typeExpanded by remember { mutableStateOf(false) }
                            Box {
                                TextButton(onClick = { typeExpanded = true }) {
                                    Text(pageInfo.type.ifBlank { normalLabel })
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                }
                                DropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.pages_type_none)) },
                                        onClick = {
                                            typeExpanded = false
                                            onUpdatePage(idx, pageInfo.copy(type = ""))
                                        },
                                    )
                                    PageType.entries.forEach { pt ->
                                        DropdownMenuItem(
                                            text = { Text(pt.localizedLabel()) },
                                            onClick = {
                                                typeExpanded = false
                                                onUpdatePage(idx, pageInfo.copy(type = pt.xmlValue))
                                            },
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (pageInfo.doublePage == true) R.string.pages_double_clear else R.string.pages_double_set,
                                                ),
                                            )
                                        },
                                        onClick = {
                                            typeExpanded = false
                                            val next = if (pageInfo.doublePage == true) null else true
                                            onUpdatePage(idx, pageInfo.copy(doublePage = next))
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                }
            }
                }
                val bookmarkMarkerFractions = remember(normalizedPages, pageCount) {
                    FastScrollbarMath.bookmarkIndicesToFractions(
                        bookmarkedIndices = normalizedPages.mapIndexedNotNull { idx, page ->
                            if (page.bookmark.isNotBlank()) idx else null
                        },
                        totalItems = pageCount,
                    )
                }
                if (!isEInk) {
                    LazyListFastScrollbar(
                        listState = listState,
                        totalItems = pageCount,
                        onIndicatorChange = { fastScrollIndicator = it },
                        modifier = Modifier.fillMaxHeight(),
                        markerFractions = bookmarkMarkerFractions,
                    )
                }
            }

            val indicator = if (isEInk) null else fastScrollIndicator
            if (indicator != null) {
                val pillHalfHeightPx = with(density) { 16.dp.toPx() }
                val topMarginPx = with(density) { 8.dp.toPx() }
                val maxY = (listContainerHeightPx - pillHalfHeightPx * 2f - topMarginPx)
                    .coerceAtLeast(topMarginPx)
                val offsetY = (indicator.centerYPx - pillHalfHeightPx).coerceIn(topMarginPx, maxY)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 32.dp)
                        .offset { IntOffset(0, offsetY.roundToInt()) },
                ) {
                    Text(
                        text = "#${indicator.pageNumber} / ${indicator.totalPages}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
        if (isEInk) {
            EInkPagerBar(
                currentPage = safeEInkPagesPage,
                totalPages = totalEInkPages,
                onPrev = { eInkPagesPage = (safeEInkPagesPage - 1 + totalEInkPages) % totalEInkPages },
                onNext = { eInkPagesPage = (safeEInkPagesPage + 1) % totalEInkPages },
            )
        }
    }

    val editingAttrIdx = attrDialogPageIndex
    if (editingAttrIdx != null && editingAttrIdx in 0 until pageCount) {
        val currentInfo = normalizedPages[editingAttrIdx]
        PageAttributePickerDialog(
            title = stringResource(R.string.pages_attr_dialog_title, editingAttrIdx + 1),
            currentType = currentInfo.type,
            currentDoublePage = currentInfo.doublePage == true,
            isBatchMode = false,
            onSelectType = { xmlValue ->
                attrDialogPageIndex = null
                onUpdatePage(editingAttrIdx, currentInfo.copy(type = xmlValue))
            },
            onSetDoublePage = { enabled ->
                attrDialogPageIndex = null
                onUpdatePage(editingAttrIdx, currentInfo.copy(doublePage = if (enabled) true else null))
            },
            onDismiss = { attrDialogPageIndex = null },
        )
    }

    if (showEInkBatchControlsDialog && batchMode) {
        val outlineColor = MaterialTheme.colorScheme.outline
        AppAlertDialog(
            onDismissRequest = { showEInkBatchControlsDialog = false },
            title = { Text(stringResource(R.string.pages_batch_header, selectedIndices.size, pageCount)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedIndices = if (selectedIndices.size == pageCount) {
                                    emptySet()
                                } else {
                                    (0 until pageCount).toSet()
                                }
                                showEInkBatchControlsDialog = false
                            },
                            border = BorderStroke(1.dp, outlineColor),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(
                                    if (selectedIndices.size == pageCount) R.string.action_deselect_all else R.string.action_select_all,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                showEInkBatchControlsDialog = false
                                showRangeDialog = true
                            },
                            border = BorderStroke(1.dp, outlineColor),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(R.string.pages_chip_range),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            showEInkBatchControlsDialog = false
                            val (updated, _) = PageBatchHelper.fillEmptyTypesWithStory(normalizedPages, pageCount)
                            onReplaceAllPages(updated)
                        },
                        enabled = emptyTypeCount > 0,
                        border = BorderStroke(1.dp, outlineColor),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.pages_chip_fill_story, emptyTypeCount),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            showEInkBatchControlsDialog = false
                            onOpenBatchBookmark()
                        },
                        border = BorderStroke(1.dp, outlineColor),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.pages_btn_bookmarks),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            showEInkBatchControlsDialog = false
                            if (pendingSequentialPageRename) {
                                onSetSequentialPageRename(false)
                            } else {
                                showSequentialRenameDialog = true
                            }
                        },
                        border = BorderStroke(1.dp, outlineColor),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(
                                if (pendingSequentialPageRename) {
                                    R.string.pages_chip_renumber_files_pending
                                } else {
                                    R.string.pages_chip_renumber_files
                                },
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    HorizontalDivider(color = outlineColor)
                    Button(
                        onClick = {
                            showEInkBatchControlsDialog = false
                            showBatchTypeDialog = true
                        },
                        enabled = selectedIndices.isNotEmpty(),
                        colors = eInkPrimaryButtonColors(isEInk),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.pages_btn_apply_type, selectedIndices.size),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            confirmButton = {
                EInkDismissButton(
                    onClick = { showEInkBatchControlsDialog = false },
                    text = stringResource(R.string.action_close),
                )
            },
        )
    }

    if (showBatchTypeDialog && selectedIndices.isNotEmpty()) {
        PageAttributePickerDialog(
            title = stringResource(R.string.pages_btn_apply_type, selectedIndices.size),
            currentType = null,
            currentDoublePage = null,
            isBatchMode = true,
            onSelectType = { xmlValue ->
                showBatchTypeDialog = false
                onReplaceAllPages(
                    PageBatchHelper.applyTypeToSelection(normalizedPages, pageCount, selectedIndices, xmlValue),
                )
                selectedIndices = emptySet()
            },
            onSetDoublePage = { enabled ->
                showBatchTypeDialog = false
                onReplaceAllPages(
                    PageBatchHelper.applyDoublePageToSelection(
                        normalizedPages,
                        pageCount,
                        selectedIndices,
                        if (enabled) true else null,
                    ),
                )
                selectedIndices = emptySet()
            },
            onDismiss = { showBatchTypeDialog = false },
        )
    }

    if (showRangeDialog) {
        PageRangeSelectDialog(
            pageCount = pageCount,
            onApplyRange = { indices ->
                selectedIndices = selectedIndices + indices
                showRangeDialog = false
            },
            onDismiss = { showRangeDialog = false },
        )
    }

    if (showSequentialRenameDialog) {
        val plannedPairs = remember(pageNames) { CbzArchive.planSequentialPageRenames(pageNames) }
        val needsRename = remember(plannedPairs) { plannedPairs.any { (old, new) -> old != new } }
        AppAlertDialog(
            onDismissRequest = { showSequentialRenameDialog = false },
            title = { Text(stringResource(R.string.pages_renumber_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.pages_renumber_dialog_desc, pageCount),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!needsRename) {
                        Text(
                            text = stringResource(R.string.pages_renumber_dialog_already),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                val previewRows = if (plannedPairs.size <= 6) {
                                    plannedPairs
                                } else {
                                    plannedPairs.take(5)
                                }
                                previewRows.forEach { (oldName, newName) ->
                                    Text(
                                        text = "${oldName.substringAfterLast('/')} → $newName",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (plannedPairs.size > 6) {
                                    Text(
                                        text = stringResource(R.string.pages_renumber_dialog_more, plannedPairs.size - 6),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val (lastOld, lastNew) = plannedPairs.last()
                                    Text(
                                        text = "${lastOld.substringAfterLast('/')} → $lastNew",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.pages_renumber_dialog_question),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            confirmButton = {
                if (needsRename) {
                    Button(
                        onClick = {
                            showSequentialRenameDialog = false
                            onSetSequentialPageRename(true)
                        },
                    ) {
                        Text(stringResource(R.string.action_proceed))
                    }
                } else {
                    Button(onClick = { showSequentialRenameDialog = false }) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            },
            dismissButton = {
                if (needsRename) {
                    EInkDismissButton(
                        onClick = { showSequentialRenameDialog = false },
                        text = stringResource(R.string.action_cancel),
                    )
                }
            },
        )
    }

    val targetIdx = bookmarkDialogPageIndex
    if (targetIdx != null) {
        val currentPageInfo = normalizedPages[targetIdx]
        PageBookmarkDialog(
            pageNumber = targetIdx + 1,
            existingBookmark = currentPageInfo.bookmark,
            onSave = { newBookmark ->
                bookmarkDialogPageIndex = null
                onUpdatePage(targetIdx, currentPageInfo.copy(bookmark = newBookmark.trim()))
            },
            onDelete = {
                bookmarkDialogPageIndex = null
                onUpdatePage(targetIdx, currentPageInfo.copy(bookmark = ""))
            },
            onDismiss = { bookmarkDialogPageIndex = null },
        )
    }
}

@Composable
private fun PageBookmarkDialog(
    pageNumber: Int,
    existingBookmark: String,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var bookmarkName by remember(pageNumber, existingBookmark) { mutableStateOf(existingBookmark) }
    val hasExisting = existingBookmark.isNotBlank()

    val isEInk = LocalEInkMode.current
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pages_bookmark_dialog_title, pageNumber)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = bookmarkName,
                    onValueChange = { bookmarkName = it },
                    label = { Text(stringResource(R.string.pages_bookmark_name_label)) },
                    placeholder = { Text(stringResource(R.string.pages_bookmark_name_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasExisting) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.pages_bookmark_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(bookmarkName) },
                enabled = bookmarkName.isNotBlank(),
                colors = eInkPrimaryButtonColors(isEInk),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            EInkDismissButton(
                onClick = onDismiss,
                text = stringResource(R.string.action_cancel),
            )
        },
    )
}

@Composable
private fun PageListThumbnail(
    uri: Uri,
    entryName: String,
    onLoad: suspend (Uri, String) -> Bitmap?,
) {
    // Loaded strictly on demand while row is visible; never cached in ViewModel or disk
    var bitmap by remember(uri, entryName) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(uri, entryName) {
        bitmap = null
        bitmap = onLoad(uri, entryName)
    }

    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 62.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = entryName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Default.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun PageImagePreviewDialog(
    uri: Uri,
    pageNames: List<String>,
    displayPageNames: List<String>,
    pages: List<PageInfo>,
    initialIndex: Int,
    isRtl: Boolean,
    onLoad: suspend (Uri, String) -> Bitmap?,
    onDismiss: () -> Unit,
) {
    val isEInk = LocalEInkMode.current
    var currentIndex by rememberSaveable(uri.toString(), initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, (pageNames.size - 1).coerceAtLeast(0)))
    }
    var shownIndex by remember(uri.toString(), initialIndex) {
        mutableIntStateOf(currentIndex)
    }
    val entryName = pageNames.getOrNull(currentIndex) ?: return
    val headerIndex = if (isEInk) shownIndex else currentIndex
    val headerEntryName = pageNames.getOrNull(headerIndex) ?: entryName
    val displayEntryName = displayPageNames.getOrNull(headerIndex) ?: headerEntryName
    val currentPageInfo = pages.firstOrNull { it.image == headerIndex }
    val doubleShortLabel = stringResource(R.string.pages_double_short)
    val bookmarkName = currentPageInfo?.bookmark?.trim().orEmpty()
    val pageAttrText = buildList {
        val typeVal = currentPageInfo?.type.orEmpty()
        if (typeVal.isNotBlank()) add(typeVal)
        if (currentPageInfo?.doublePage == true) add(doubleShortLabel)
    }.joinToString(" · ")

    // Keep previous bitmap visible during decode so turning pages never collapses/re-animates the dialog
    var displayedBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(uri) { mutableStateOf(true) }
    var loadFailed by remember(uri) { mutableStateOf(false) }

    val leftTarget = PagePreviewNavigation.leftArrowTargetIndex(currentIndex, pageNames.size, isRtl)
    val rightTarget = PagePreviewNavigation.rightArrowTargetIndex(currentIndex, pageNames.size, isRtl)

    LaunchedEffect(uri, entryName) {
        loading = true
        loadFailed = false
        val loaded = onLoad(uri, entryName)
        displayedBitmap = loaded
        shownIndex = currentIndex
        loadFailed = loaded == null
        loading = false
    }

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isEInk) MaterialTheme.colorScheme.surface else Color.Black.copy(alpha = 0.6f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .systemBarsPadding()
            .padding(horizontal = 12.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = if (isEInk) BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline) else null,
            tonalElevation = if (isEInk) 0.dp else 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .fillMaxHeight(0.86f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "#${headerIndex + 1} / ${pageNames.size} · ${displayEntryName.substringAfterLast('/')}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (pageAttrText.isNotBlank()) {
                                Text(
                                    text = pageAttrText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (bookmarkName.isNotBlank()) {
                                if (pageAttrText.isNotBlank()) {
                                    Text(
                                        text = "·",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bookmark,
                                        contentDescription = stringResource(R.string.pages_cd_bookmark),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = bookmarkName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Text(
                            text = stringResource(
                                if (isRtl) R.string.preview_direction_rtl else R.string.preview_direction_ltr,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
                HorizontalDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { leftTarget?.let { currentIndex = it } },
                        enabled = leftTarget != null,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = stringResource(if (isRtl) R.string.preview_cd_next else R.string.preview_cd_prev),
                            modifier = Modifier.size(30.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pointerInput(currentIndex, pageNames.size, isRtl) {
                                var totalDrag = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { totalDrag = 0f },
                                    onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
                                    onDragEnd = {
                                        PagePreviewNavigation.swipeTargetIndex(
                                            currentIndex = currentIndex,
                                            pageCount = pageNames.size,
                                            dragDeltaX = totalDrag,
                                            isRtl = isRtl,
                                        )?.let { target ->
                                            currentIndex = target
                                        }
                                        totalDrag = 0f
                                    },
                                    onDragCancel = { totalDrag = 0f },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = displayedBitmap
                        when {
                            bmp != null -> Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = entryName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                            loading -> if (isEInk) {
                                Text(
                                    text = stringResource(R.string.preview_loading),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            } else {
                                CircularProgressIndicator()
                            }
                            loadFailed -> Text(stringResource(R.string.preview_load_failed))
                        }
                    }

                    IconButton(
                        onClick = { rightTarget?.let { currentIndex = it } },
                        enabled = rightTarget != null,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = stringResource(if (isRtl) R.string.preview_cd_prev else R.string.preview_cd_next),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * KOReader-style 3x4 grid popup for selecting ComicInfo page attributes,
 * with a dedicated bottom row for DoublePage setting.
 */
@Composable
private fun PageAttributePickerDialog(
    title: String,
    currentType: String?,
    currentDoublePage: Boolean?,
    isBatchMode: Boolean,
    onSelectType: (String) -> Unit,
    onSetDoublePage: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val isEInk = LocalEInkMode.current
    val outlineColor = MaterialTheme.colorScheme.outline
    val typeCells: List<Pair<String, String>> = buildList {
        add("" to stringResource(R.string.pages_type_normal))
        PageType.entries.forEach { pt ->
            add(pt.xmlValue to pt.shortLabel())
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        DisableDialogWindowAnimationsIfEInk()
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = if (isEInk) BorderStroke(1.5.dp, outlineColor) else null,
            tonalElevation = if (isEInk) 0.dp else 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                HorizontalDivider(color = if (isEInk) outlineColor else MaterialTheme.colorScheme.outlineVariant)

                // 3x4 grid (4 rows x 3 columns = 12 page attributes)
                typeCells.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowItems.forEach { (xmlValue, label) ->
                            val isSelected = !isBatchMode && currentType != null && currentType.equals(xmlValue, ignoreCase = true)
                            if (isSelected) {
                                Button(
                                    onClick = { onSelectType(xmlValue) },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onSelectType(xmlValue) },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (isEInk) outlineColor else MaterialTheme.colorScheme.outlineVariant),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                HorizontalDivider(color = if (isEInk) outlineColor else MaterialTheme.colorScheme.outlineVariant)

                // Bottom single row: DoublePage control
                if (isBatchMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onSetDoublePage(true) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (isEInk) outlineColor else MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(R.string.pages_double_set),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = { onSetDoublePage(false) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (isEInk) outlineColor else MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(R.string.pages_double_clear),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    val isDouble = currentDoublePage == true
                    if (isDouble) {
                        Button(
                            onClick = { onSetDoublePage(false) },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.pages_double_clear),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onSetDoublePage(true) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (isEInk) outlineColor else MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.pages_double_set),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
