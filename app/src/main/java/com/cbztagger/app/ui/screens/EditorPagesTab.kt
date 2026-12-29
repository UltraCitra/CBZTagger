package com.cbztagger.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.cbztagger.app.R
import com.cbztagger.app.core.CbzArchive
import com.cbztagger.app.core.PageBatchHelper
import com.cbztagger.app.core.PageInfo
import com.cbztagger.app.core.PageType
import com.cbztagger.app.ui.components.AppAlertDialog
import com.cbztagger.app.ui.components.EInkDismissButton
import com.cbztagger.app.ui.components.EInkPagerBar
import com.cbztagger.app.ui.components.eInkPageSwipe
import com.cbztagger.app.ui.components.FastScrollIndicator
import com.cbztagger.app.ui.components.FastScrollbarMath
import com.cbztagger.app.ui.components.LazyListFastScrollbar
import com.cbztagger.app.ui.components.eInkPrimaryButtonColors
import com.cbztagger.app.ui.components.localizedLabel
import com.cbztagger.app.ui.dialogs.PageRangeSelectDialog
import com.cbztagger.app.ui.theme.LocalEInkMode
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PagesTab(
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
    onEnterPageReorderMode: () -> Unit,
    onOpenChapterManager: () -> Unit,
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
    var pendingRenumberAction by remember { mutableStateOf<String?>(null) }
    var bookmarkDialogPageIndex by remember { mutableStateOf<Int?>(null) }

    val tryEnterPageReorder: () -> Unit = {
        if (!pendingSequentialPageRename && CbzArchive.needsSequentialPageRename(pageNames)) {
            pendingRenumberAction = "reorder"
        } else {
            onEnterPageReorderMode()
        }
    }
    val tryOpenChapterManager: () -> Unit = {
        if (!pendingSequentialPageRename && CbzArchive.needsSequentialPageRename(pageNames)) {
            pendingRenumberAction = "chapters"
        } else {
            onOpenChapterManager()
        }
    }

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
                            (EnterTransition.None togetherWith ExitTransition.None).using(null)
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
                            AssistChip(
                                onClick = tryEnterPageReorder,
                                enabled = pageCount >= 2,
                                label = { Text(stringResource(R.string.pages_chip_reorder_pages)) },
                            )
                            AssistChip(
                                onClick = tryOpenChapterManager,
                                enabled = pageCount >= 2,
                                label = { Text(stringResource(R.string.pages_chip_chapters)) },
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
                .eInkPageSwipe(
                    enabled = isEInk && totalEInkPages > 1,
                    onPrev = { eInkPagesPage = (safeEInkPagesPage - 1 + totalEInkPages) % totalEInkPages },
                    onNext = { eInkPagesPage = (safeEInkPagesPage + 1) % totalEInkPages },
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
                        .then(
                            if (isEInk) {
                                Modifier
                                    .background(MaterialTheme.colorScheme.surface)
                                    .then(
                                        if (batchMode && isSelected) {
                                            Modifier.border(
                                                BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
                                                RoundedCornerShape(6.dp),
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                            } else {
                                Modifier.background(
                                    if (batchMode && isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                )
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
                    if (isEInk) {
                        val normalLabel = stringResource(R.string.pages_type_normal)
                        if (batchMode) {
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
                        } else {
                            TextButton(onClick = { attrDialogPageIndex = idx }) {
                                Text(pageInfo.type.ifBlank { normalLabel })
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }
                        }
                    } else {
                        AnimatedContent(
                            targetState = batchMode,
                            transitionSpec = {
                                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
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
                onSelectPage = { eInkPagesPage = it.coerceIn(0, totalEInkPages - 1) },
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                showEInkBatchControlsDialog = false
                                tryEnterPageReorder()
                            },
                            enabled = pageCount >= 2,
                            border = BorderStroke(1.dp, outlineColor),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(R.string.pages_chip_reorder_pages),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                showEInkBatchControlsDialog = false
                                tryOpenChapterManager()
                            },
                            enabled = pageCount >= 2,
                            border = BorderStroke(1.dp, outlineColor),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(R.string.pages_chip_chapters),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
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

    val activeRenumberAction = pendingRenumberAction
    if (activeRenumberAction != null) {
        val isChaptersAction = activeRenumberAction == "chapters"
        AppAlertDialog(
            onDismissRequest = { pendingRenumberAction = null },
            title = {
                Text(
                    stringResource(
                        if (isChaptersAction) R.string.pages_chapters_title else R.string.pages_reorder_require_renumber_title,
                    ),
                )
            },
            text = {
                Text(
                    text = stringResource(
                        if (isChaptersAction) {
                            R.string.pages_chapters_require_renumber_desc
                        } else {
                            R.string.pages_reorder_require_renumber_desc
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRenumberAction = null
                        onSetSequentialPageRename(true)
                        if (isChaptersAction) {
                            onOpenChapterManager()
                        } else {
                            onEnterPageReorderMode()
                        }
                    },
                    colors = eInkPrimaryButtonColors(isEInk),
                ) {
                    Text(stringResource(R.string.action_yes))
                }
            },
            dismissButton = {
                EInkDismissButton(
                    onClick = { pendingRenumberAction = null },
                    text = stringResource(R.string.action_no),
                )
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
internal fun PageListThumbnail(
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
