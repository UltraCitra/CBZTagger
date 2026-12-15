package com.cbztagger.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.cbztagger.app.R
import com.cbztagger.app.core.BatchTagPatch
import com.cbztagger.app.core.FileRenamer
import com.cbztagger.app.core.ZipCompressionOption
import com.cbztagger.app.data.CbzDocumentItem
import com.cbztagger.app.ui.MainUiState
import com.cbztagger.app.ui.MainViewModel
import com.cbztagger.app.ui.components.AppAlertDialog
import com.cbztagger.app.ui.components.AuthorCreditInput
import com.cbztagger.app.ui.components.EInkDismissButton
import com.cbztagger.app.ui.components.EInkPagerBar
import com.cbztagger.app.ui.components.eInkPageSwipe
import com.cbztagger.app.ui.components.FastScrollIndicator
import com.cbztagger.app.ui.components.LazyListFastScrollbar
import com.cbztagger.app.ui.components.MangaSelectorRow
import com.cbztagger.app.ui.components.RenameOptionsSection
import com.cbztagger.app.ui.components.ZipCompressionControl
import com.cbztagger.app.ui.components.ZipCompressionSlider
import com.cbztagger.app.ui.components.eInkCardBorder
import com.cbztagger.app.ui.components.localizeCompressionSummary
import com.cbztagger.app.ui.components.localizedLabel
import com.cbztagger.app.ui.theme.LocalEInkMode
import kotlin.math.ceil
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: MainUiState,
    listState: LazyListState = rememberLazyListState(),
    eInkPage: Int = 0,
    onEInkPageChange: (Int) -> Unit = {},
    getCachedThumbnail: (Uri, String?) -> Bitmap?,
    onLoadThumbnail: suspend (Uri, String) -> Bitmap?,
    onPickFolder: () -> Unit,
    onPickFiles: () -> Unit,
    onImportExternal: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEditor: (CbzDocumentItem) -> Unit,
    onToggleSelect: (Uri) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onBatchDeleteFiles: () -> Unit,
    onBatchRecompress: (Int) -> Unit,
    onBatchApplyTags: (BatchTagPatch, Int) -> Unit,
    onBatchParseFilenames: (Boolean, Int) -> Unit,
    onBatchRename: (String, Int, Boolean, Boolean) -> Unit,
) {
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var showBatchCompress by remember { mutableStateOf(false) }
    var showBatchTags by remember { mutableStateOf(false) }
    var showBatchParse by remember { mutableStateOf(false) }
    var showBatchRename by remember { mutableStateOf(false) }
    var showEInkBatchActions by remember { mutableStateOf(false) }
    val isEInk = LocalEInkMode.current

    Scaffold(
        topBar = {
            if (state.isSelectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    title = { Text(stringResource(R.string.library_selected_count, state.selectedUris.size)) },
                    navigationIcon = {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_deselect_all))
                        }
                    },
                    actions = {
                        if (isEInk) {
                            OutlinedButton(
                                onClick = { showEInkBatchActions = true },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .height(34.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.library_batch_actions_btn),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                        if (!isEInk) {
                            IconButton(onClick = { showBatchDeleteConfirm = true }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.library_cd_delete_selected),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        IconButton(onClick = onSelectAll) {
                            Icon(Icons.Default.SelectAll, contentDescription = stringResource(R.string.action_select_all))
                        }
                    },
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = {
                        Column {
                            Text(
                                text = "CBZTagger",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(
                                    R.string.library_default_compression,
                                    ZipCompressionOption.fromLevel(state.settings.zipCompressionLevel).localizedLabel(),
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onPickFolder) {
                            Icon(Icons.Default.FolderOpen, contentDescription = stringResource(R.string.library_cd_open_folder))
                        }
                        IconButton(onClick = onPickFiles) {
                            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.library_cd_add_files))
                        }
                        IconButton(onClick = onImportExternal) {
                            Icon(Icons.Default.LibraryAdd, contentDescription = stringResource(R.string.library_cd_import_external))
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.library_cd_settings))
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (state.isSelectionMode && !isEInk) {
                NavigationBar {
                    NavigationBarItem(
                        selected = false,
                        onClick = { showBatchCompress = true },
                        icon = { Icon(Icons.Default.Compress, contentDescription = null) },
                        label = { Text(stringResource(R.string.library_nav_batch_compress)) },
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = { showBatchTags = true },
                        icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        label = { Text(stringResource(R.string.library_nav_batch_tags)) },
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = { showBatchParse = true },
                        icon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null) },
                        label = { Text(stringResource(R.string.library_nav_batch_parse)) },
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = { showBatchRename = true },
                        icon = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null) },
                        label = { Text(stringResource(R.string.library_nav_batch_rename)) },
                    )
                }
            }
        },
    ) { padding ->
        if (state.items.isEmpty()) {
            EmptyLibraryView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                onPickFolder = onPickFolder,
                onPickFiles = onPickFiles,
                onImportExternal = onImportExternal,
            )
        } else {
            val density = LocalDensity.current
            var fastScrollIndicator by remember { mutableStateOf<FastScrollIndicator?>(null) }
            var listContainerHeightPx by remember { mutableIntStateOf(0) }
            var measuredCardHeightPx by remember(state.settings.showLibraryThumbnails) { mutableIntStateOf(0) }
            val canScrollList by remember(listState, state.items.size) {
                derivedStateOf {
                    state.items.size > 1 && (listState.canScrollForward || listState.canScrollBackward)
                }
            }

            val verticalPaddingPx = with(density) { 24.dp.toPx() }
            val itemSpacingPx = with(density) { 8.dp.toPx() }
            val estimatedCardPx = with(density) {
                (if (state.settings.showLibraryThumbnails) 108f else 82f).dp.toPx()
            }
            val effectiveCardPx = if (measuredCardHeightPx > 0) {
                measuredCardHeightPx + itemSpacingPx
            } else {
                estimatedCardPx
            }
            val itemsPerPage = if (isEInk && listContainerHeightPx > 0) {
                val usablePx = (listContainerHeightPx - verticalPaddingPx + itemSpacingPx).coerceAtLeast(1f)
                (usablePx / effectiveCardPx).toInt().coerceAtLeast(3)
            } else {
                6
            }
            val totalPages = ((state.items.size + itemsPerPage - 1) / itemsPerPage).coerceAtLeast(1)
            val safeEInkPage = eInkPage.coerceIn(0, totalPages - 1)
            val visibleItems = if (isEInk) {
                val start = safeEInkPage * itemsPerPage
                val end = minOf(start + itemsPerPage, state.items.size)
                if (start < end) state.items.subList(start, end) else emptyList()
            } else {
                state.items
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .eInkPageSwipe(
                            enabled = isEInk && totalPages > 1,
                            onPrev = { onEInkPageChange((safeEInkPage - 1 + totalPages) % totalPages) },
                            onNext = { onEInkPageChange((safeEInkPage + 1) % totalPages) },
                        )
                        .onSizeChanged { listContainerHeightPx = it.height },
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = !isEInk,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                top = 12.dp,
                                end = if (!isEInk && canScrollList) 4.dp else 12.dp,
                                bottom = 12.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(visibleItems, key = { it.uri.toString() }) { item ->
                                Box(
                                    modifier = if (isEInk) {
                                        Modifier.onSizeChanged { size ->
                                            if (size.height > measuredCardHeightPx) {
                                                measuredCardHeightPx = size.height
                                            }
                                        }
                                    } else {
                                        Modifier
                                    },
                                ) {
                                    CbzItemCard(
                                        item = item,
                                        showThumbnail = state.settings.showLibraryThumbnails,
                                        getCachedThumbnail = getCachedThumbnail,
                                        onLoadThumbnail = onLoadThumbnail,
                                        selected = item.uri in state.selectedUris,
                                        onClick = {
                                            if (state.isSelectionMode) {
                                                onToggleSelect(item.uri)
                                            } else {
                                                onOpenEditor(item)
                                            }
                                        },
                                        onLongClick = { onToggleSelect(item.uri) },
                                    )
                                }
                            }
                        }
                        if (!isEInk) {
                            LazyListFastScrollbar(
                                listState = listState,
                                totalItems = state.items.size,
                                onIndicatorChange = { fastScrollIndicator = it },
                                modifier = Modifier.fillMaxHeight(),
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
                                text = "${indicator.pageNumber} / ${indicator.totalPages}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                if (isEInk) {
                    EInkPagerBar(
                        currentPage = safeEInkPage,
                        totalPages = totalPages,
                        onPrev = { onEInkPageChange((safeEInkPage - 1 + totalPages) % totalPages) },
                        onNext = { onEInkPageChange((safeEInkPage + 1) % totalPages) },
                        onSelectPage = { onEInkPageChange(it.coerceIn(0, totalPages - 1)) },
                    )
                }
            }
        }
    }

    if (showEInkBatchActions && state.isSelectionMode) {
        val selectedCount = state.selectedUris.size
        AppAlertDialog(
            onDismissRequest = { showEInkBatchActions = false },
            title = { Text(stringResource(R.string.library_batch_actions_title, selectedCount)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            showEInkBatchActions = false
                            showBatchCompress = true
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.library_nav_batch_compress))
                    }
                    OutlinedButton(
                        onClick = {
                            showEInkBatchActions = false
                            showBatchTags = true
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.library_nav_batch_tags))
                    }
                    OutlinedButton(
                        onClick = {
                            showEInkBatchActions = false
                            showBatchParse = true
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.library_nav_batch_parse))
                    }
                    OutlinedButton(
                        onClick = {
                            showEInkBatchActions = false
                            showBatchRename = true
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.library_nav_batch_rename))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    OutlinedButton(
                        onClick = {
                            showEInkBatchActions = false
                            showBatchDeleteConfirm = true
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.library_cd_delete_selected))
                    }
                }
            },
            confirmButton = {
                EInkDismissButton(
                    onClick = { showEInkBatchActions = false },
                    text = stringResource(R.string.action_close),
                )
            },
        )
    }

    if (showBatchDeleteConfirm && state.selectedItems.isNotEmpty()) {
        val selectedCount = state.selectedItems.size
        AppAlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text(stringResource(R.string.batch_delete_title, selectedCount)) },
            text = { Text(stringResource(R.string.batch_delete_message, selectedCount)) },
            confirmButton = {
                Button(
                    onClick = {
                        showBatchDeleteConfirm = false
                        onBatchDeleteFiles()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                EInkDismissButton(
                    onClick = { showBatchDeleteConfirm = false },
                    text = stringResource(R.string.action_cancel),
                )
            },
        )
    }

    if (showBatchCompress) {
        BatchCompressDialog(
            count = state.selectedItems.size,
            initialLevel = state.settings.lastBatchCompressLevel,
            onDismiss = { showBatchCompress = false },
            onConfirm = { level ->
                showBatchCompress = false
                onBatchRecompress(level)
            },
        )
    }

    if (showBatchTags) {
        BatchTagEditDialog(
            count = state.selectedItems.size,
            initialCompressionLevel = state.settings.zipCompressionLevel,
            initialSliderLevel = state.settings.lastCompressionSliderLevel,
            onDismiss = { showBatchTags = false },
            onConfirm = { patch, level ->
                showBatchTags = false
                onBatchApplyTags(patch, level)
            },
        )
    }

    if (showBatchParse) {
        BatchFilenameParseDialog(
            count = state.selectedItems.size,
            initialCompressionLevel = state.settings.zipCompressionLevel,
            initialSliderLevel = state.settings.lastCompressionSliderLevel,
            onDismiss = { showBatchParse = false },
            onConfirm = { overwrite, level ->
                showBatchParse = false
                onBatchParseFilenames(overwrite, level)
            },
        )
    }

    if (showBatchRename) {
        BatchRenameDialog(
            items = state.selectedItems,
            initialTemplate = state.settings.renameTemplate,
            initialPadding = state.settings.issuePadding,
            initialSmartCleanup = state.settings.smartCleanup,
            initialUseTitleForOneshot = state.settings.useTitleForOneshotRename,
            onDismiss = { showBatchRename = false },
            onConfirm = { tpl, pad, clean, oneshotTitle ->
                showBatchRename = false
                onBatchRename(tpl, pad, clean, oneshotTitle)
            },
        )
    }
}

@Composable
private fun EmptyLibraryView(
    modifier: Modifier,
    onPickFolder: () -> Unit,
    onPickFiles: () -> Unit,
    onImportExternal: () -> Unit,
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.library_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        val emptyDescText = stringResource(R.string.library_empty_desc)
        var emptyDescWidestLinePx by remember(emptyDescText) { mutableIntStateOf(0) }
        Text(
            text = emptyDescText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            onTextLayout = { result ->
                val widest = (0 until result.lineCount).maxOfOrNull { line ->
                    ceil(result.getLineRight(line) - result.getLineLeft(line)).toInt()
                } ?: 0
                if (widest > 0 && widest != emptyDescWidestLinePx) {
                    emptyDescWidestLinePx = widest
                }
            },
            modifier = Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val tightWidth = if (emptyDescWidestLinePx in 1..placeable.width) {
                    emptyDescWidestLinePx
                } else {
                    placeable.width
                }
                layout(tightWidth, placeable.height) {
                    placeable.placeRelative(0, 0)
                }
            },
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onPickFolder, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.FolderOpen, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.library_btn_open_folder))
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onPickFiles, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.library_btn_pick_files))
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onImportExternal, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.LibraryAdd, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.library_btn_import_external))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CbzItemCard(
    item: CbzDocumentItem,
    showThumbnail: Boolean,
    getCachedThumbnail: (Uri, String?) -> Bitmap?,
    onLoadThumbnail: suspend (Uri, String) -> Bitmap?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val isEInk = LocalEInkMode.current
    val containerColor = when {
        isEInk -> MaterialTheme.colorScheme.surface
        selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = eInkCardBorder(isEInk, selected = selected),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showThumbnail) {
                var thumbnail by remember(item.uri, item.coverEntryName) {
                    mutableStateOf(getCachedThumbnail(item.uri, item.coverEntryName))
                }
                LaunchedEffect(item.uri, item.coverEntryName) {
                    val coverEntry = item.coverEntryName
                    if (thumbnail == null && coverEntry != null) {
                        thumbnail = onLoadThumbnail(item.uri, coverEntry)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(width = 56.dp, height = 78.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = thumbnail
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
            }
            val (headlineText, sublineText) = item.comicInfo.formatLibraryCardLines(
                displayName = item.displayName,
                emptyFallback = stringResource(R.string.no_metadata),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = headlineText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = sublineText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!item.hasComicInfo) {
                        SmallBadge(text = stringResource(R.string.library_no_tags))
                    }
                    SmallBadge(text = "${item.pageCount}p")
                    SmallBadge(text = MainViewModel.formatBytes(item.sizeBytes))
                    SmallBadge(text = localizeCompressionSummary(item.compressionSummary))
                }
            }
        }
    }
}

@Composable
private fun SmallBadge(text: String) {
    val isEInk = LocalEInkMode.current
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = eInkCardBorder(isEInk),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BatchCompressDialog(
    count: Int,
    initialLevel: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var selectedLevel by remember { mutableIntStateOf(initialLevel.coerceIn(0, 9)) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.batch_compress_title, count)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.batch_compress_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ZipCompressionSlider(
                    level = selectedLevel,
                    onLevelChange = { selectedLevel = it },
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedLevel) }) { Text(stringResource(R.string.batch_compress_confirm)) }
        },
        dismissButton = {
            EInkDismissButton(onClick = onDismiss, text = stringResource(R.string.action_cancel))
        },
    )
}

@Composable
private fun BatchTagEditDialog(
    count: Int,
    initialCompressionLevel: Int,
    initialSliderLevel: Int,
    onDismiss: () -> Unit,
    onConfirm: (BatchTagPatch, Int) -> Unit,
) {
    var series by remember { mutableStateOf("") }
    var publisher by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var writer by remember { mutableStateOf("") }
    var penciller by remember { mutableStateOf("") }
    var yearText by remember { mutableStateOf("") }
    var languageIso by remember { mutableStateOf("") }
    var manga by remember { mutableStateOf("") }
    var compressionLevel by remember { mutableIntStateOf(initialCompressionLevel) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.batch_tags_title, count)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.batch_tags_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(value = series, onValueChange = { series = it }, label = { Text(stringResource(R.string.editor_field_series)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = publisher, onValueChange = { publisher = it }, label = { Text(stringResource(R.string.editor_field_publisher)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text(stringResource(R.string.editor_field_genre_short)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                AuthorCreditInput(
                    writer = writer,
                    penciller = penciller,
                    resetKey = "batch_tag_dialog",
                    onChange = { w, p ->
                        writer = w
                        penciller = p
                    },
                )
                OutlinedTextField(value = yearText, onValueChange = { yearText = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.batch_tags_year_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = languageIso, onValueChange = { languageIso = it }, label = { Text(stringResource(R.string.batch_tags_lang_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                MangaSelectorRow(
                    manga = manga,
                    onMangaChange = { manga = it },
                    emptyLabel = stringResource(R.string.batch_tags_keep_unchanged),
                )
                HorizontalDivider()
                ZipCompressionControl(
                    level = compressionLevel,
                    initialSliderLevel = initialSliderLevel,
                    onLevelChange = { compressionLevel = it },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val patch = BatchTagPatch(
                        series = series.ifBlank { null },
                        publisher = publisher.ifBlank { null },
                        genre = genre.ifBlank { null },
                        writer = writer.ifBlank { null },
                        penciller = penciller.ifBlank { null },
                        year = yearText.toIntOrNull(),
                        languageIso = languageIso.ifBlank { null },
                        manga = manga.ifBlank { null },
                    )
                    onConfirm(patch, compressionLevel)
                },
            ) { Text(stringResource(R.string.batch_tags_confirm)) }
        },
        dismissButton = {
            EInkDismissButton(onClick = onDismiss, text = stringResource(R.string.action_cancel))
        },
    )
}

@Composable
private fun BatchFilenameParseDialog(
    count: Int,
    initialCompressionLevel: Int,
    initialSliderLevel: Int,
    onDismiss: () -> Unit,
    onConfirm: (Boolean, Int) -> Unit,
) {
    var overwriteExisting by remember { mutableStateOf(false) }
    var compressionLevel by remember { mutableIntStateOf(initialCompressionLevel) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.batch_parse_title, count)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.batch_parse_desc),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.batch_parse_overwrite), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = overwriteExisting, onCheckedChange = { overwriteExisting = it })
                }
                ZipCompressionControl(
                    level = compressionLevel,
                    initialSliderLevel = initialSliderLevel,
                    onLevelChange = { compressionLevel = it },
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(overwriteExisting, compressionLevel) }) { Text(stringResource(R.string.batch_parse_confirm)) }
        },
        dismissButton = {
            EInkDismissButton(onClick = onDismiss, text = stringResource(R.string.action_cancel))
        },
    )
}

@Composable
private fun BatchRenameDialog(
    items: List<CbzDocumentItem>,
    initialTemplate: String,
    initialPadding: Int,
    initialSmartCleanup: Boolean,
    initialUseTitleForOneshot: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, Int, Boolean, Boolean) -> Unit,
) {
    var template by remember { mutableStateOf(initialTemplate) }
    var paddingVal by remember { mutableIntStateOf(initialPadding.coerceIn(0, 5)) }
    var smartCleanup by remember { mutableStateOf(initialSmartCleanup) }
    var useTitleForOneshot by remember { mutableStateOf(initialUseTitleForOneshot) }
    var previewExpanded by remember { mutableStateOf(false) }
    val skippedNoTagsText = stringResource(R.string.batch_rename_skipped_no_tags)

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.batch_rename_title, items.size)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RenameOptionsSection(
                    template = template,
                    onTemplateChange = { template = it },
                    templateLabel = stringResource(R.string.batch_rename_template_label),
                    issuePadding = paddingVal,
                    onIssuePaddingChange = { paddingVal = it },
                    smartCleanup = smartCleanup,
                    onSmartCleanupChange = { smartCleanup = it },
                    useTitleForOneshot = useTitleForOneshot,
                    onUseTitleForOneshotChange = { useTitleForOneshot = it },
                    useLocalizedPresetLabels = false,
                )
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { previewExpanded = !previewExpanded }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.batch_rename_preview_header),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Icon(
                        imageVector = if (previewExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(
                            if (previewExpanded) R.string.batch_rename_preview_collapse else R.string.batch_rename_preview_expand,
                        ),
                    )
                }
                val isEInk = LocalEInkMode.current
                val previewContent: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items.take(5).forEach { item ->
                            val nextName = if (!FileRenamer.hasMetadataForTemplate(item.comicInfo, template, useTitleForOneshot)) {
                                skippedNoTagsText
                            } else {
                                FileRenamer.formatFilename(
                                    info = item.comicInfo,
                                    template = template,
                                    issuePadding = paddingVal,
                                    smartCleanup = smartCleanup,
                                    useTitleForOneshot = useTitleForOneshot,
                                )
                            }
                            Text(
                                text = "${item.displayName}\n  → $nextName",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (isEInk) {
                    if (previewExpanded) previewContent()
                } else {
                    AnimatedVisibility(visible = previewExpanded) {
                        previewContent()
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(template, paddingVal, smartCleanup, useTitleForOneshot) }) {
                Text(stringResource(R.string.action_rename))
            }
        },
        dismissButton = {
            EInkDismissButton(onClick = onDismiss, text = stringResource(R.string.action_cancel))
        },
    )
}
