package com.cbztagger.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.cbztagger.app.R
import com.cbztagger.app.core.ChapterPageRange
import com.cbztagger.app.ui.PendingAddedPage
import com.cbztagger.app.ui.components.AppAlertDialog
import com.cbztagger.app.ui.components.AppCheckbox
import com.cbztagger.app.ui.components.AppTextField
import com.cbztagger.app.ui.components.EInkDismissButton
import com.cbztagger.app.ui.components.EInkHardwarePageTurnHandler
import com.cbztagger.app.ui.components.LazyListFastScrollbar
import com.cbztagger.app.ui.components.eInkCardBorder
import com.cbztagger.app.ui.components.eInkPageSwipe
import com.cbztagger.app.ui.components.eInkPrimaryButtonColors
import com.cbztagger.app.ui.theme.LocalEInkMode
import kotlin.math.ceil

@Composable
internal fun PageReorderActionBar(
    changedCount: Int,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    isRemoveMode: Boolean = false,
    selectedRemoveCount: Int = 0,
) {
    val isEInk = LocalEInkMode.current
    val outlineBorder = BorderStroke(
        1.dp,
        if (isEInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
    )
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (isEInk) 0.dp else 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    border = outlineBorder,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = onSave,
                    enabled = if (isRemoveMode) selectedRemoveCount > 0 else changedCount > 0,
                    colors = if (isRemoveMode && !isEInk) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        )
                    } else {
                        eInkPrimaryButtonColors(isEInk)
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = when {
                            isRemoveMode && selectedRemoveCount > 0 ->
                                stringResource(R.string.pages_reorder_remove_count, selectedRemoveCount)
                            isRemoveMode ->
                                stringResource(R.string.action_delete)
                            changedCount > 0 ->
                                stringResource(R.string.pages_reorder_save_count, changedCount)
                            else ->
                                stringResource(R.string.action_save)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(
                color = if (isEInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

private fun formatReorderFilenameLabel(
    pageKey: String,
    added: PendingAddedPage?,
    newDisplayName: String,
): String {
    val oldDisplayName = added?.displayName ?: pageKey.substringAfterLast('/')
    return if (oldDisplayName != newDisplayName) {
        "$oldDisplayName → $newDisplayName"
    } else {
        newDisplayName
    }
}

@Composable
internal fun PageReorderList(
    itemUri: Uri,
    pageKeys: List<String>,
    initialPageKeys: List<String>,
    addedPages: Map<String, PendingAddedPage>,
    previewDisplayNames: List<String>,
    showThumbnails: Boolean,
    onLoadThumbnail: suspend (Uri, String) -> Bitmap?,
    onLoadExternalThumbnail: suspend (Uri) -> Bitmap?,
    eInkPage: Int,
    onEInkPageChange: (Int) -> Unit,
    onEInkTotalPagesChange: (Int) -> Unit,
    isRemoveSelectMode: Boolean,
    selectedRemoveKeys: Set<String>,
    onToggleRemoveKey: (String) -> Unit,
    onMoveItem: (fromIndex: Int, toIndex: Int) -> Unit,
) {
    val isEInk = LocalEInkMode.current
    val pageCount = pageKeys.size
    val initialIndexByKey = remember(initialPageKeys) {
        initialPageKeys.withIndex().associate { (idx, key) -> key to idx }
    }
    var movingFromIndex by remember { mutableStateOf<Int?>(null) }

    val loadSlotThumbnail: suspend (Uri, String) -> Bitmap? = remember(addedPages, onLoadThumbnail, onLoadExternalThumbnail) {
        { cbzUri, key ->
            val added = addedPages[key]
            if (added != null) {
                onLoadExternalThumbnail(added.uri)
            } else {
                onLoadThumbnail(cbzUri, key)
            }
        }
    }

    if (isEInk) {
        var viewportHeightPx by remember { mutableIntStateOf(0) }
        val density = LocalDensity.current
        val rowHeightDp = if (showThumbnails) 80f else if (isRemoveSelectMode) 58f else 76f
        val perPage = remember(viewportHeightPx, density, rowHeightDp) {
            if (viewportHeightPx <= 0) {
                if (showThumbnails) 7 else 10
            } else {
                val availableDp = with(density) { viewportHeightPx.toDp().value }
                (availableDp / rowHeightDp).toInt().coerceIn(3, 18)
            }
        }
        val totalPages = ceil(pageCount / perPage.toFloat()).toInt().coerceAtLeast(1)
        val safePage = eInkPage.coerceIn(0, totalPages - 1)
        val startIndex = safePage * perPage
        val pageEntries = pageKeys.drop(startIndex).take(perPage)

        LaunchedEffect(totalPages) {
            onEInkTotalPagesChange(totalPages)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewportHeightPx = it.height }
                .eInkPageSwipe(
                    enabled = totalPages > 1,
                    onPrev = { onEInkPageChange((safePage - 1 + totalPages) % totalPages) },
                    onNext = { onEInkPageChange((safePage + 1) % totalPages) },
                ),
        ) {
            pageEntries.forEachIndexed { localIdx, pageKey ->
                val globalIdx = startIndex + localIdx
                val added = addedPages[pageKey]
                val initialIdx = initialIndexByKey[pageKey]
                val newDisplayName = previewDisplayNames.getOrElse(globalIdx) { pageKey }
                val displayName = formatReorderFilenameLabel(pageKey, added, newDisplayName)
                val isMoved = initialIdx != null && initialIdx != globalIdx
                val isSelectedForRemove = pageKey in selectedRemoveKeys

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable {
                            if (isRemoveSelectMode) {
                                onToggleRemoveKey(pageKey)
                            } else {
                                movingFromIndex = globalIdx
                            }
                        }
                        .padding(horizontal = if (isRemoveSelectMode) 12.dp else 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!isRemoveSelectMode) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = {
                                    if (globalIdx > 0) onMoveItem(globalIdx, globalIdx - 1)
                                },
                                enabled = globalIdx > 0,
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.pages_reorder_cd_move_up),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (globalIdx < pageCount - 1) onMoveItem(globalIdx, globalIdx + 1)
                                },
                                enabled = globalIdx < pageCount - 1,
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.pages_reorder_cd_move_down),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    if (showThumbnails) {
                        PageListThumbnail(
                            uri = itemUri,
                            entryName = pageKey,
                            onLoad = loadSlotThumbnail,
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
                        Text(
                            text = "#${globalIdx + 1} · $displayName",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isMoved || added != null) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = when {
                                added != null -> stringResource(R.string.pages_reorder_added_label, added.displayName)
                                isMoved -> stringResource(R.string.pages_reorder_origin_label, initialIdx + 1)
                                else -> ""
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isRemoveSelectMode) {
                        AppCheckbox(
                            checked = isSelectedForRemove,
                            onCheckedChange = { onToggleRemoveKey(pageKey) },
                        )
                    } else {
                        OutlinedButton(
                            onClick = { movingFromIndex = globalIdx },
                            border = BorderStroke(
                                width = if (isMoved || added != null) 1.5.dp else 1.dp,
                                color = if (isMoved || added != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "#${globalIdx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isMoved || added != null) FontWeight.Bold else FontWeight.Medium,
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = stringResource(R.string.pages_reorder_cd_select_target),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    } else {
        val listState = rememberLazyListState()
        val currentKeys by rememberUpdatedState(pageKeys)
        val currentOnMoveItem by rememberUpdatedState(onMoveItem)
        var draggedIndex by remember { mutableStateOf<Int?>(null) }
        var dragOffsetY by remember { mutableFloatStateOf(0f) }

        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(
                    items = pageKeys,
                    key = { _, pageKey -> pageKey },
                ) { index, pageKey ->
                    val isDragged = !isRemoveSelectMode && draggedIndex == index
                    val added = addedPages[pageKey]
                    val initialIdx = initialIndexByKey[pageKey]
                    val newDisplayName = previewDisplayNames.getOrElse(index) { pageKey }
                    val displayName = formatReorderFilenameLabel(pageKey, added, newDisplayName)
                    val isMoved = initialIdx != null && initialIdx != index
                    val isSelectedForRemove = pageKey in selectedRemoveKeys

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragged) dragOffsetY else 0f
                            }
                            .background(
                                when {
                                    isRemoveSelectMode && isSelectedForRemove ->
                                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                                    isDragged -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    isMoved || added != null -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
                                    else -> MaterialTheme.colorScheme.surface
                                },
                            )
                            .then(
                                if (isRemoveSelectMode) {
                                    Modifier.clickable { onToggleRemoveKey(pageKey) }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!isRemoveSelectMode) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .pointerInput(pageKey) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    val cur = currentKeys.indexOf(pageKey)
                                                    if (cur >= 0) {
                                                        draggedIndex = cur
                                                        dragOffsetY = 0f
                                                    }
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount.y
                                                    val curIdx = draggedIndex ?: return@detectDragGestures
                                                    val visible = listState.layoutInfo.visibleItemsInfo
                                                    val curInfo = visible.firstOrNull { it.index == curIdx }
                                                        ?: return@detectDragGestures
                                                    val curCenter = curInfo.offset + dragOffsetY + curInfo.size / 2f
                                                    if (dragOffsetY > 0f && curIdx < currentKeys.lastIndex) {
                                                        val nextInfo = visible.firstOrNull { it.index == curIdx + 1 }
                                                        if (nextInfo != null && curCenter > nextInfo.offset + nextInfo.size / 2f) {
                                                            val anchorIdx = listState.firstVisibleItemIndex
                                                            val anchorOffset = listState.firstVisibleItemScrollOffset
                                                            currentOnMoveItem(curIdx, curIdx + 1)
                                                            listState.requestScrollToItem(anchorIdx, anchorOffset)
                                                            dragOffsetY -= (nextInfo.offset - curInfo.offset)
                                                            draggedIndex = curIdx + 1
                                                        }
                                                    } else if (dragOffsetY < 0f && curIdx > 0) {
                                                        val prevInfo = visible.firstOrNull { it.index == curIdx - 1 }
                                                        if (prevInfo != null && curCenter < prevInfo.offset + prevInfo.size / 2f) {
                                                            val anchorIdx = listState.firstVisibleItemIndex
                                                            val anchorOffset = listState.firstVisibleItemScrollOffset
                                                            currentOnMoveItem(curIdx, curIdx - 1)
                                                            listState.requestScrollToItem(anchorIdx, anchorOffset)
                                                            dragOffsetY += (curInfo.offset - prevInfo.offset)
                                                            draggedIndex = curIdx - 1
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    draggedIndex = null
                                                    dragOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    draggedIndex = null
                                                    dragOffsetY = 0f
                                                },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DragHandle,
                                        contentDescription = stringResource(R.string.pages_reorder_cd_drag),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                            }
                            if (showThumbnails) {
                                PageListThumbnail(
                                    uri = itemUri,
                                    entryName = pageKey,
                                    onLoad = loadSlotThumbnail,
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
                                Text(
                                    text = "#${index + 1} · $displayName",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = when {
                                        added != null -> stringResource(R.string.pages_reorder_added_label, added.displayName)
                                        isMoved -> stringResource(R.string.pages_reorder_origin_label, initialIdx + 1)
                                        else -> ""
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isRemoveSelectMode) {
                                AppCheckbox(
                                    checked = isSelectedForRemove,
                                    onCheckedChange = { onToggleRemoveKey(pageKey) },
                                )
                            } else {
                                TextButton(onClick = { movingFromIndex = index }) {
                                    Text(
                                        text = "#${index + 1}",
                                        fontWeight = if (isMoved || added != null) FontWeight.Bold else FontWeight.Medium,
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = stringResource(R.string.pages_reorder_cd_select_target),
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
            LazyListFastScrollbar(
                listState = listState,
                totalItems = pageCount,
                onIndicatorChange = {},
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }

    val fromIdx = movingFromIndex
    if (fromIdx != null && fromIdx in 0 until pageCount) {
        PageNumberPickerDialog(
            title = stringResource(R.string.pages_reorder_move_title, fromIdx + 1),
            pageCount = pageCount,
            minPage = 1,
            currentPage1Based = fromIdx + 1,
            disallowCurrentPage = true,
            confirmLabel = stringResource(R.string.pages_reorder_move_confirm),
            onSelectPage1Based = { targetPage1Based ->
                movingFromIndex = null
                onMoveItem(fromIdx, targetPage1Based - 1)
            },
            onDismiss = { movingFromIndex = null },
        )
    }
}

private data class ChapterRowDraft(
    val id: Long,
    val startPage: Int?,
    val endPage: Int?,
)

private data class ChapterPickerTarget(
    val rowId: Long,
    val chapterOrder1Based: Int,
    val isEnd: Boolean,
    val minPage: Int,
    val currentPage1Based: Int?,
)

@Composable
internal fun PageChapterManagerDialog(
    pageCount: Int,
    initialChapters: List<ChapterPageRange>,
    onDismiss: () -> Unit,
    onSave: (List<ChapterPageRange>) -> Unit,
) {
    val isEInk = LocalEInkMode.current
    var nextId by remember { mutableLongStateOf(1000L) }
    val rows = remember(initialChapters) {
        mutableStateListOf<ChapterRowDraft>().apply {
            initialChapters.forEachIndexed { idx, range ->
                add(
                    ChapterRowDraft(
                        id = idx.toLong(),
                        startPage = range.startPage.coerceIn(1, pageCount),
                        endPage = range.endPage.coerceIn(1, pageCount),
                    ),
                )
            }
        }
    }
    var pickerTarget by remember { mutableStateOf<ChapterPickerTarget?>(null) }
    var eInkPage by remember { mutableIntStateOf(0) }

    val nonEmptyRows = rows.filter { it.startPage != null || it.endPage != null }
    val hasIncomplete = nonEmptyRows.any { r ->
        r.startPage == null || r.endPage == null || r.endPage <= r.startPage
    }
    val hasOverlap = remember(nonEmptyRows.map { it.startPage to it.endPage }) {
        val valid = nonEmptyRows.mapNotNull { r ->
            val s = r.startPage ?: return@mapNotNull null
            val e = r.endPage ?: return@mapNotNull null
            if (e > s) s..e else null
        }.sortedBy { it.first }
        valid.zipWithNext().any { (a, b) -> b.first <= a.last }
    }
    val canSave = !hasIncomplete && !hasOverlap

    val addChapterRow: () -> Unit = {
        val lastEnd = rows.lastOrNull()?.endPage
        val suggestedStart = if (lastEnd != null && lastEnd < pageCount) lastEnd + 1 else null
        rows.add(ChapterRowDraft(id = nextId++, startPage = suggestedStart, endPage = null))
        if (isEInk) {
            val perPage = 4
            val totalPages = ceil(rows.size / perPage.toFloat()).toInt().coerceAtLeast(1)
            eInkPage = totalPages - 1
        }
    }

    val renderChapterRow: @Composable (Int, ChapterRowDraft) -> Unit = { rowIdx, row ->
        val chapterNum = rowIdx + 1
        val startVal = row.startPage
        val endVal = row.endPage
        val canPickEnd = startVal != null && startVal < pageCount
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.pages_chapters_label, chapterNum),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(42.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            OutlinedButton(
                onClick = {
                    pickerTarget = ChapterPickerTarget(
                        rowId = row.id,
                        chapterOrder1Based = chapterNum,
                        isEnd = false,
                        minPage = 1,
                        currentPage1Based = startVal,
                    )
                },
                border = BorderStroke(
                    1.dp,
                    if (isEInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = startVal?.toString() ?: stringResource(R.string.pages_chapters_start_placeholder),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "~",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = {
                    if (startVal != null && startVal < pageCount) {
                        pickerTarget = ChapterPickerTarget(
                            rowId = row.id,
                            chapterOrder1Based = chapterNum,
                            isEnd = true,
                            minPage = startVal + 1,
                            currentPage1Based = endVal,
                        )
                    }
                },
                enabled = canPickEnd,
                border = BorderStroke(
                    1.dp,
                    if (isEInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = endVal?.toString() ?: stringResource(R.string.pages_chapters_end_placeholder),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = { rows.removeAll { it.id == row.id } },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = stringResource(R.string.pages_chapters_cd_remove),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pages_chapters_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.pages_chapters_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (rows.isEmpty()) {
                    Text(
                        text = stringResource(R.string.pages_chapters_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else if (isEInk) {
                    val perPage = 4
                    val totalPages = ceil(rows.size / perPage.toFloat()).toInt().coerceAtLeast(1)
                    val safePage = eInkPage.coerceIn(0, totalPages - 1)
                    val startIdx = safePage * perPage
                    val pageRows = rows.drop(startIdx).take(perPage)
                    EInkHardwarePageTurnHandler(
                        enabled = totalPages > 1 && pickerTarget == null,
                        onPrev = { eInkPage = (safePage - 1 + totalPages) % totalPages },
                        onNext = { eInkPage = (safePage + 1) % totalPages },
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (totalPages > 1) {
                                    Modifier.height((perPage * 44 + (perPage - 1) * 6).dp)
                                } else {
                                    Modifier
                                },
                            )
                            .eInkPageSwipe(
                                enabled = totalPages > 1,
                                onPrev = { eInkPage = (safePage - 1 + totalPages) % totalPages },
                                onNext = { eInkPage = (safePage + 1) % totalPages },
                            ),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        pageRows.forEachIndexed { localIdx, row ->
                            renderChapterRow(startIdx + localIdx, row)
                        }
                    }
                    if (totalPages > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            IconButton(
                                onClick = { eInkPage = (safePage - 1 + totalPages) % totalPages },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.preview_cd_prev),
                                )
                            }
                            Text(
                                text = "${safePage + 1} / $totalPages",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            IconButton(
                                onClick = { eInkPage = (safePage + 1) % totalPages },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.preview_cd_next),
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rows.forEachIndexed { idx, row ->
                            renderChapterRow(idx, row)
                        }
                    }
                }

                if (hasIncomplete) {
                    Text(
                        text = stringResource(R.string.pages_chapters_error_incomplete),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (hasOverlap) {
                    Text(
                        text = stringResource(R.string.pages_chapters_error_overlap),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                OutlinedButton(
                    onClick = addChapterRow,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_add))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val result = nonEmptyRows.mapIndexedNotNull { idx, row ->
                        val s = row.startPage ?: return@mapIndexedNotNull null
                        val e = row.endPage ?: return@mapIndexedNotNull null
                        if (e > s) ChapterPageRange(idx + 1, s, e) else null
                    }
                    onSave(result)
                },
                enabled = canSave,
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

    val activePicker = pickerTarget
    if (activePicker != null) {
        PageNumberPickerDialog(
            title = stringResource(
                if (activePicker.isEnd) R.string.pages_chapters_pick_end_title else R.string.pages_chapters_pick_start_title,
                activePicker.chapterOrder1Based,
            ),
            pageCount = pageCount,
            minPage = activePicker.minPage,
            currentPage1Based = activePicker.currentPage1Based,
            disallowCurrentPage = false,
            confirmLabel = stringResource(R.string.action_select),
            onSelectPage1Based = { chosen ->
                val idx = rows.indexOfFirst { it.id == activePicker.rowId }
                if (idx >= 0) {
                    val existing = rows[idx]
                    rows[idx] = if (activePicker.isEnd) {
                        existing.copy(endPage = chosen)
                    } else {
                        val nextEnd = existing.endPage?.takeIf { it > chosen }
                        existing.copy(startPage = chosen, endPage = nextEnd)
                    }
                }
                pickerTarget = null
            },
            onDismiss = { pickerTarget = null },
        )
    }
}

@Composable
private fun PageNumberPickerDialog(
    title: String,
    pageCount: Int,
    minPage: Int,
    currentPage1Based: Int?,
    disallowCurrentPage: Boolean,
    confirmLabel: String,
    onSelectPage1Based: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val isEInk = LocalEInkMode.current
    val safeMin = minPage.coerceIn(1, pageCount)
    var inputText by remember(title, currentPage1Based) { mutableStateOf("") }
    val parsedTarget = inputText.toIntOrNull()
    val isInputValid = parsedTarget != null &&
        parsedTarget in safeMin..pageCount &&
        (!disallowCurrentPage || parsedTarget != currentPage1Based)

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val inputPlaceholder = if (safeMin > 1) {
                    stringResource(R.string.pages_chapters_input_range_label, safeMin, pageCount)
                } else {
                    stringResource(R.string.pages_reorder_move_input_label, pageCount)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppTextField(
                        value = inputText,
                        onValueChange = { inputText = it.filter(Char::isDigit).take(5) },
                        label = if (isEInk) null else inputPlaceholder,
                        placeholder = if (isEInk) inputPlaceholder else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            if (isInputValid && parsedTarget != null) {
                                onSelectPage1Based(parsedTarget)
                            }
                        },
                        enabled = isInputValid,
                        colors = eInkPrimaryButtonColors(isEInk),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(confirmLabel)
                    }
                }

                if (isEInk) {
                    val columns = 3
                    val rowsPerPage = 4
                    val perPage = columns * rowsPerPage
                    val totalPages = ceil(pageCount / perPage.toFloat()).toInt().coerceAtLeast(1)
                    val initialFocusPage = ((currentPage1Based ?: safeMin) - 1).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                    var gridPage by remember(title, currentPage1Based, safeMin) {
                        mutableIntStateOf(initialFocusPage / perPage)
                    }
                    val safeGridPage = gridPage.coerceIn(0, totalPages - 1)
                    val startPageNum = safeGridPage * perPage + 1
                    val endPageNum = minOf(pageCount, startPageNum + perPage - 1)
                    val pageNums = (startPageNum..endPageNum).toList()
                    EInkHardwarePageTurnHandler(
                        enabled = totalPages > 1,
                        onPrev = { gridPage = (safeGridPage - 1 + totalPages) % totalPages },
                        onNext = { gridPage = (safeGridPage + 1) % totalPages },
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (totalPages > 1) {
                                    Modifier.height((rowsPerPage * 40 + (rowsPerPage - 1) * 6).dp)
                                } else {
                                    Modifier
                                },
                            )
                            .eInkPageSwipe(
                                enabled = totalPages > 1,
                                onPrev = { gridPage = (safeGridPage - 1 + totalPages) % totalPages },
                                onNext = { gridPage = (safeGridPage + 1) % totalPages },
                            ),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        pageNums.chunked(columns).forEach { rowNums ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                rowNums.forEach { num ->
                                    val isCurrent = currentPage1Based == num
                                    val isAllowed = num >= safeMin && (!disallowCurrentPage || !isCurrent)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isCurrent) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        border = eInkCardBorder(true, selected = isCurrent),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .clickable(enabled = isAllowed) { onSelectPage1Based(num) },
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = num.toString(),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                color = when {
                                                    isCurrent -> MaterialTheme.colorScheme.surface
                                                    !isAllowed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                },
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                }
                                repeat(columns - rowNums.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    if (totalPages > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            IconButton(
                                onClick = { gridPage = (safeGridPage - 1 + totalPages) % totalPages },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.preview_cd_prev),
                                )
                            }
                            Text(
                                text = "${safeGridPage + 1} / $totalPages",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            IconButton(
                                onClick = { gridPage = (safeGridPage + 1) % totalPages },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.preview_cd_next),
                                )
                            }
                        }
                    }
                } else {
                    val columns = 4
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        (1..pageCount).toList().chunked(columns).forEach { rowNums ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                rowNums.forEach { num ->
                                    val isCurrent = currentPage1Based == num
                                    val isAllowed = num >= safeMin && (!disallowCurrentPage || !isCurrent)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = when {
                                            isCurrent -> MaterialTheme.colorScheme.primaryContainer
                                            !isAllowed -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clickable(enabled = isAllowed) { onSelectPage1Based(num) },
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = num.toString(),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                color = when {
                                                    isCurrent -> MaterialTheme.colorScheme.onPrimaryContainer
                                                    !isAllowed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                },
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                }
                                repeat(columns - rowNums.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            EInkDismissButton(
                onClick = onDismiss,
                text = stringResource(R.string.action_close),
            )
        },
    )
}
