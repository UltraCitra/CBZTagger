package com.cbztagger.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.cbztagger.app.R
import com.cbztagger.app.core.ComicInfo
import com.cbztagger.app.core.LibrarySeriesTree
import com.cbztagger.app.core.NaturalOrderComparator
import com.cbztagger.app.core.SeriesGroup
import com.cbztagger.app.data.CbzDocumentItem
import com.cbztagger.app.ui.MainUiState
import com.cbztagger.app.ui.components.AppAlertDialog
import com.cbztagger.app.ui.components.AppCheckbox
import com.cbztagger.app.ui.components.AppSwitch
import com.cbztagger.app.ui.components.AppTextField
import com.cbztagger.app.ui.components.AuthorCreditInput
import com.cbztagger.app.ui.components.EInkDismissButton
import com.cbztagger.app.ui.components.EInkHardwarePageTurnHandler
import com.cbztagger.app.ui.components.EInkPagerBar
import com.cbztagger.app.ui.components.LazyListFastScrollbar
import com.cbztagger.app.ui.components.MangaSelectorRow
import com.cbztagger.app.ui.components.eInkCardBorder
import com.cbztagger.app.ui.components.eInkPageSwipe
import com.cbztagger.app.ui.components.eInkPrimaryButtonColors
import com.cbztagger.app.ui.components.stripNewlines
import com.cbztagger.app.ui.theme.LocalEInkMode
import kotlin.math.ceil

private data class SeriesReorderRow(
    val item: CbzDocumentItem,
    val isHalf: Boolean,
)

private data class SeriesCommonEdit(
    val newSeries: String? = null,
    val countChanged: Boolean = false,
    val count: Int? = null,
    val writerChanged: Boolean = false,
    val writer: String = "",
    val pencillerChanged: Boolean = false,
    val penciller: String = "",
    val publisherChanged: Boolean = false,
    val publisher: String = "",
    val genreChanged: Boolean = false,
    val genre: String = "",
    val languageChanged: Boolean = false,
    val languageIso: String = "",
    val mangaChanged: Boolean = false,
    val manga: String = "",
    val fillTitles: Boolean = false,
    val overwriteTitles: Boolean = true,
) {
    val hasChanges: Boolean
        get() = newSeries != null ||
            countChanged ||
            writerChanged ||
            pencillerChanged ||
            publisherChanged ||
            genreChanged ||
            languageChanged ||
            mangaChanged ||
            fillTitles

    fun applyTo(info: ComicInfo): ComicInfo {
        val updated = info.copy(
            series = newSeries ?: info.series,
            count = if (countChanged) count else info.count,
            writer = if (writerChanged) writer else info.writer,
            penciller = if (pencillerChanged) penciller else info.penciller,
            publisher = if (publisherChanged) publisher else info.publisher,
            genre = if (genreChanged) genre else info.genre,
            languageIso = if (languageChanged) languageIso else info.languageIso,
            manga = if (mangaChanged) manga else info.manga,
        )
        if (!fillTitles) return updated
        val effectiveSeries = updated.series.trim()
        val number = updated.number.trim()
        if (effectiveSeries.isEmpty() || number.isEmpty()) return updated
        if (!overwriteTitles && updated.title.isNotBlank()) return updated
        return updated.copy(title = "$effectiveSeries $number")
    }
}

private sealed interface PendingLeaveTarget {
    data object CloseSeries : PendingLeaveTarget
    data class OpenEditor(val item: CbzDocumentItem) : PendingLeaveTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesScreen(
    state: MainUiState,
    getCachedThumbnail: (Uri, String?) -> Bitmap?,
    onLoadThumbnail: suspend (Uri, String) -> Bitmap?,
    onOpenSeries: (String) -> Unit,
    onCloseSeries: () -> Unit,
    onSaveSeriesEdits: (List<Pair<CbzDocumentItem, ComicInfo>>, String?, Uri?) -> Unit,
    onBatchRenameSeries: (List<CbzDocumentItem>, String, Int, Boolean, Boolean) -> Unit,
    onBatchCompressSeries: (List<CbzDocumentItem>, Int, Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenEditor: (CbzDocumentItem) -> Unit,
    onBack: () -> Unit,
) {
    val isEInk = LocalEInkMode.current
    val renameSaveFirstMsg = stringResource(R.string.series_rename_save_first)
    val compressSaveFirstMsg = stringResource(R.string.series_compress_save_first)
    val sortedByFilenameMsg = stringResource(R.string.series_reorder_sorted_by_filename)
    val bookComparator = remember {
        LibrarySeriesTree.seriesBookComparator<CbzDocumentItem>(
            numberSelector = { it.comicInfo.number },
            volumeSelector = { it.comicInfo.volume },
            nameSelector = { it.displayName },
        )
    }
    val seriesGroups = remember(state.items) {
        LibrarySeriesTree.buildGroups(
            items = state.items,
            seriesSelector = { it.comicInfo.series },
            bookComparator = bookComparator,
            includeUnassigned = true,
        )
    }
    val namedSeriesNames = remember(seriesGroups) {
        seriesGroups.filterNot { it.isUnassigned }.map { it.seriesName }
    }
    val unassignedBookCount = remember(seriesGroups) {
        seriesGroups.firstOrNull { it.isUnassigned }?.bookCount ?: 0
    }
    val selectedSeries = remember(seriesGroups, state.currentSeriesName) {
        val target = state.currentSeriesName ?: return@remember null
        seriesGroups.firstOrNull { it.seriesName == target }
    }

    var eInkListPage by rememberSaveable { mutableIntStateOf(0) }
    var eInkDetailPage by rememberSaveable(state.currentSeriesName) { mutableIntStateOf(0) }
    var eInkReorderPage by rememberSaveable(state.currentSeriesName) { mutableIntStateOf(0) }
    var showToolboxDialog by remember { mutableStateOf(false) }
    var showCommonEditDialog by remember { mutableStateOf(false) }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var showBatchCompressDialog by remember { mutableStateOf(false) }
    var showAssignAllDialog by remember { mutableStateOf(false) }
    var showBatchMoveDialog by remember { mutableStateOf(false) }
    var movingBook by remember { mutableStateOf<CbzDocumentItem?>(null) }
    var selectedBookUris by remember(state.currentSeriesName) { mutableStateOf<Set<Uri>>(emptySet()) }
    var pendingLeaveTarget by remember { mutableStateOf<PendingLeaveTarget?>(null) }
    var isReorderMode by remember(state.currentSeriesName) { mutableStateOf(false) }
    var reorderStartNumberText by remember(state.currentSeriesName) { mutableStateOf("1") }
    var pendingEdits by remember(state.currentSeriesName) { mutableStateOf<Map<Uri, ComicInfo>>(emptyMap()) }
    val pendingNewSeriesNames = remember(pendingEdits, namedSeriesNames) {
        val existingSet = namedSeriesNames.toSet()
        pendingEdits.values
            .map { it.series.trim() }
            .filter { it.isNotEmpty() && it !in existingSet }
            .distinct()
            .sortedWith(NaturalOrderComparator)
    }
    val selectableSeriesNames = remember(pendingNewSeriesNames, namedSeriesNames) {
        pendingNewSeriesNames + namedSeriesNames
    }
    val pendingNewSeriesSet = remember(pendingNewSeriesNames) { pendingNewSeriesNames.toSet() }
    val isBookSelectionMode = selectedSeries != null && selectedBookUris.isNotEmpty()

    val toggleBookSelection: (Uri) -> Unit = { uri ->
        selectedBookUris = if (uri in selectedBookUris) {
            selectedBookUris - uri
        } else {
            selectedBookUris + uri
        }
    }

    val previewBooks = remember(selectedSeries, pendingEdits) {
        val raw = selectedSeries?.books.orEmpty()
        if (pendingEdits.isEmpty()) {
            raw
        } else {
            raw.map { book ->
                val staged = pendingEdits[book.uri]
                if (staged != null) book.copy(comicInfo = staged) else book
            }.sortedWith(bookComparator)
        }
    }
    val duplicateNumbers = remember(selectedSeries, previewBooks) {
        if (selectedSeries == null || selectedSeries.isUnassigned) {
            emptyMap()
        } else {
            LibrarySeriesTree.duplicateNumberCounts(previewBooks) { it.comicInfo.number }
        }
    }
    val pendingChangedCount = remember(selectedSeries, pendingEdits) {
        selectedSeries?.books.orEmpty().count { book ->
            val staged = pendingEdits[book.uri]
            staged != null && staged != book.comicInfo
        }
    }
    val stagedUniformSeriesName = remember(selectedSeries, previewBooks) {
        if (selectedSeries == null || selectedSeries.isUnassigned) return@remember null
        val distinct = previewBooks.map { it.comicInfo.series.trim() }.distinct()
        if (distinct.size == 1 && distinct[0].isNotEmpty() && distinct[0] != selectedSeries.seriesName) {
            distinct[0]
        } else {
            null
        }
    }

    val savePendingEdits: (followRename: Boolean, openEditorUri: Uri?) -> Unit = { followRename, openEditorUri ->
        val series = selectedSeries
        if (series != null) {
            val edits = series.books.mapNotNull { orig ->
                val staged = pendingEdits[orig.uri] ?: return@mapNotNull null
                if (staged != orig.comicInfo) orig to staged else null
            }
            val nextName = if (followRename) stagedUniformSeriesName else null
            pendingEdits = emptyMap()
            onSaveSeriesEdits(edits, nextName, openEditorUri)
        }
    }

    val stageBookInfo: (CbzDocumentItem, ComicInfo) -> Unit = { book, updated ->
        val series = selectedSeries
        if (series != null) {
            val orig = series.books.firstOrNull { it.uri == book.uri }?.comicInfo
            val nextMap = pendingEdits.toMutableMap()
            if (orig != null && updated == orig) {
                nextMap.remove(book.uri)
            } else {
                nextMap[book.uri] = updated
            }
            pendingEdits = nextMap
        }
    }

    val reorderRows = remember { mutableStateListOf<SeriesReorderRow>() }
    val parsedStartNumber = reorderStartNumberText.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val computedNumbers = LibrarySeriesTree.computeSequentialNumbers(
        isHalfFlags = reorderRows.map { it.isHalf },
        startNumber = parsedStartNumber,
    )
    val reorderChangedCount = reorderRows.indices.count { idx ->
        reorderRows[idx].item.comicInfo.number.trim() != computedNumbers[idx]
    }

    val listState = rememberLazyListState()
    val detailListState = rememberLazyListState()
    val reorderListState = rememberLazyListState()

    LaunchedEffect(state.currentSeriesName, seriesGroups) {
        if (state.currentSeriesName != null && selectedSeries == null) {
            isReorderMode = false
            pendingLeaveTarget = null
            onCloseSeries()
        }
    }

    BackHandler(enabled = isReorderMode) {
        isReorderMode = false
    }

    BackHandler(enabled = !isReorderMode && isBookSelectionMode) {
        selectedBookUris = emptySet()
    }

    BackHandler(enabled = !isReorderMode && !isBookSelectionMode && selectedSeries != null && pendingChangedCount > 0) {
        pendingLeaveTarget = PendingLeaveTarget.CloseSeries
    }

    Scaffold(
        topBar = {
            if (isReorderMode && selectedSeries != null) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    navigationIcon = {
                        IconButton(onClick = { isReorderMode = false }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_cancel),
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.series_reorder_title),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.series_reorder_subtitle, reorderChangedCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val sorted = reorderRows.sortedWith { a, b ->
                                    NaturalOrderComparator.compare(a.item.displayName, b.item.displayName)
                                }
                                reorderRows.clear()
                                reorderRows.addAll(sorted)
                                eInkReorderPage = 0
                                onShowMessage(sortedByFilenameMsg)
                            },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.SortByAlpha,
                                contentDescription = stringResource(R.string.series_reorder_cd_sort_filename),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isEInk) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            ),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .width(62.dp)
                                .height(34.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "#",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(2.dp))
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (reorderStartNumberText.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.series_reorder_start_hint),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            maxLines = 1,
                                        )
                                    }
                                    BasicTextField(
                                        value = reorderStartNumberText,
                                        onValueChange = { next ->
                                            reorderStartNumberText = next.filter(Char::isDigit).take(4)
                                        },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = {
                                val nextMap = pendingEdits.toMutableMap()
                                val originalByUri = selectedSeries.books.associateBy { it.uri }
                                reorderRows.forEachIndexed { idx, row ->
                                    val newNum = computedNumbers[idx]
                                    val baseInfo = nextMap[row.item.uri] ?: row.item.comicInfo
                                    val updated = baseInfo.copy(number = newNum)
                                    val orig = originalByUri[row.item.uri]?.comicInfo
                                    if (orig != null && updated == orig) {
                                        nextMap.remove(row.item.uri)
                                    } else {
                                        nextMap[row.item.uri] = updated
                                    }
                                }
                                pendingEdits = nextMap
                                isReorderMode = false
                            },
                            enabled = reorderChangedCount > 0,
                            colors = eInkPrimaryButtonColors(isEInk),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.padding(end = 8.dp),
                        ) {
                            Text(stringResource(R.string.series_fill_titles_confirm))
                        }
                    },
                )
            } else if (isBookSelectionMode && selectedSeries != null) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    navigationIcon = {
                        IconButton(onClick = { selectedBookUris = emptySet() }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_deselect_all),
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.library_selected_count, selectedBookUris.size),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val allUris = previewBooks.map { it.uri }.toSet()
                                selectedBookUris = if (selectedBookUris.size == allUris.size) {
                                    emptySet()
                                } else {
                                    allUris
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.SelectAll,
                                contentDescription = stringResource(R.string.action_select_all),
                            )
                        }
                        Button(
                            onClick = { showBatchMoveDialog = true },
                            colors = eInkPrimaryButtonColors(isEInk),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.padding(end = 8.dp),
                        ) {
                            Text(
                                stringResource(
                                    if (selectedSeries.isUnassigned) {
                                        R.string.series_batch_assign_btn
                                    } else {
                                        R.string.series_batch_move_btn
                                    },
                                ),
                            )
                        }
                    },
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (selectedSeries != null) {
                                    if (pendingChangedCount > 0) {
                                        pendingLeaveTarget = PendingLeaveTarget.CloseSeries
                                    } else {
                                        onCloseSeries()
                                    }
                                } else {
                                    onBack()
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = when {
                                    selectedSeries == null -> stringResource(R.string.series_title)
                                    selectedSeries.isUnassigned -> stringResource(R.string.series_unassigned_title)
                                    stagedUniformSeriesName != null -> stagedUniformSeriesName
                                    else -> selectedSeries.seriesName
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    selectedSeries != null && pendingChangedCount > 0 ->
                                        stringResource(
                                            R.string.series_pending_changes_subtitle,
                                            selectedSeries.bookCount,
                                            pendingChangedCount,
                                        )
                                    selectedSeries != null ->
                                        stringResource(R.string.library_folder_book_count, selectedSeries.bookCount)
                                    unassignedBookCount > 0 && namedSeriesNames.isNotEmpty() ->
                                        stringResource(
                                            R.string.series_count_subtitle_with_unassigned,
                                            namedSeriesNames.size,
                                            unassignedBookCount,
                                        )
                                    unassignedBookCount > 0 ->
                                        stringResource(R.string.series_unassigned_count_subtitle, unassignedBookCount)
                                    else ->
                                        stringResource(R.string.series_count_subtitle, namedSeriesNames.size)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pendingChangedCount > 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    },
                    actions = {
                        if (selectedSeries != null) {
                            val openTools: () -> Unit = {
                                if (selectedSeries.isUnassigned) {
                                    showAssignAllDialog = true
                                } else {
                                    showToolboxDialog = true
                                }
                            }
                            if (pendingChangedCount > 0) {
                                IconButton(onClick = openTools) {
                                    Icon(
                                        imageVector = Icons.Default.AutoFixHigh,
                                        contentDescription = stringResource(R.string.series_cd_toolbox),
                                    )
                                }
                                IconButton(onClick = { pendingEdits = emptyMap() }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.action_cancel),
                                    )
                                }
                                IconButton(
                                    onClick = { savePendingEdits(true, null) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = stringResource(R.string.action_save),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            } else {
                                IconButton(onClick = openTools) {
                                    Icon(
                                        imageVector = Icons.Default.AutoFixHigh,
                                        contentDescription = stringResource(R.string.series_cd_toolbox),
                                    )
                                }
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        if (selectedSeries == null) {
            if (seriesGroups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.series_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (isEInk) {
                var viewportHeightPx by remember { mutableIntStateOf(0) }
                val density = LocalDensity.current
                val rowHeightDp = if (state.settings.showLibraryThumbnails) 88f else 76f
                val perPage = remember(viewportHeightPx, density, rowHeightDp) {
                    if (viewportHeightPx <= 0) {
                        7
                    } else {
                        val availableDp = with(density) { viewportHeightPx.toDp().value } - 16f
                        (availableDp / rowHeightDp).toInt().coerceIn(3, 14)
                    }
                }
                val totalPages = ceil(seriesGroups.size / perPage.toFloat()).toInt().coerceAtLeast(1)
                val safePage = eInkListPage.coerceIn(0, totalPages - 1)
                val pageItems = seriesGroups.drop(safePage * perPage).take(perPage)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onSizeChanged { viewportHeightPx = it.height }
                            .eInkPageSwipe(
                                enabled = totalPages > 1,
                                onPrev = { eInkListPage = (safePage - 1 + totalPages) % totalPages },
                                onNext = { eInkListPage = (safePage + 1) % totalPages },
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pageItems.forEach { group ->
                            SeriesItemCard(
                                group = group,
                                showThumbnail = state.settings.showLibraryThumbnails,
                                getCachedThumbnail = getCachedThumbnail,
                                onLoadThumbnail = onLoadThumbnail,
                                onClick = {
                                    eInkDetailPage = 0
                                    onOpenSeries(group.seriesName)
                                },
                            )
                        }
                    }
                    if (totalPages > 1) {
                        EInkPagerBar(
                            currentPage = safePage,
                            totalPages = totalPages,
                            onPrev = { eInkListPage = (safePage - 1 + totalPages) % totalPages },
                            onNext = { eInkListPage = (safePage + 1) % totalPages },
                            onSelectPage = { eInkListPage = it.coerceIn(0, totalPages - 1) },
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(seriesGroups, key = { it.seriesName }) { group ->
                            SeriesItemCard(
                                group = group,
                                showThumbnail = state.settings.showLibraryThumbnails,
                                getCachedThumbnail = getCachedThumbnail,
                                onLoadThumbnail = onLoadThumbnail,
                                onClick = { onOpenSeries(group.seriesName) },
                            )
                        }
                    }
                    LazyListFastScrollbar(
                        listState = listState,
                        totalItems = seriesGroups.size,
                        onIndicatorChange = {},
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        } else if (isReorderMode) {
            if (isEInk) {
                var viewportHeightPx by remember { mutableIntStateOf(0) }
                val density = LocalDensity.current
                val perPage = remember(viewportHeightPx, density) {
                    if (viewportHeightPx <= 0) {
                        6
                    } else {
                        val availableDp = with(density) { viewportHeightPx.toDp().value } - 16f
                        (availableDp / 82f).toInt().coerceIn(3, 12)
                    }
                }
                val totalPages = ceil(reorderRows.size / perPage.toFloat()).toInt().coerceAtLeast(1)
                val safePage = eInkReorderPage.coerceIn(0, totalPages - 1)
                val startIndex = safePage * perPage
                val pageRows = reorderRows.drop(startIndex).take(perPage)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onSizeChanged { viewportHeightPx = it.height }
                            .eInkPageSwipe(
                                enabled = totalPages > 1,
                                onPrev = { eInkReorderPage = (safePage - 1 + totalPages) % totalPages },
                                onNext = { eInkReorderPage = (safePage + 1) % totalPages },
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pageRows.forEachIndexed { localIdx, row ->
                            val globalIndex = startIndex + localIdx
                            val assignedNum = computedNumbers.getOrElse(globalIndex) { (globalIndex + 1).toString() }
                            val isChanged = row.item.comicInfo.number.trim() != assignedNum

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = eInkCardBorder(true),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        IconButton(
                                            onClick = {
                                                if (globalIndex > 0 && globalIndex in reorderRows.indices) {
                                                    val moved = reorderRows.removeAt(globalIndex)
                                                    reorderRows.add(globalIndex - 1, moved)
                                                }
                                            },
                                            enabled = globalIndex > 0,
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowUp,
                                                contentDescription = stringResource(R.string.series_reorder_cd_move_up),
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                if (globalIndex < reorderRows.lastIndex && globalIndex in reorderRows.indices) {
                                                    val moved = reorderRows.removeAt(globalIndex)
                                                    reorderRows.add(globalIndex + 1, moved)
                                                }
                                            },
                                            enabled = globalIndex < reorderRows.lastIndex,
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = stringResource(R.string.series_reorder_cd_move_down),
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }

                                    Spacer(Modifier.width(6.dp))

                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = eInkCardBorder(true, selected = isChanged),
                                    ) {
                                        Text(
                                            text = "#$assignedNum",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isChanged) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }

                                    Spacer(Modifier.width(10.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = row.item.comicInfo.title.ifBlank { row.item.displayName },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = row.item.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    Spacer(Modifier.width(4.dp))

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                if (globalIndex in reorderRows.indices && reorderRows[globalIndex].item.uri == row.item.uri) {
                                                    reorderRows[globalIndex] = row.copy(isHalf = !row.isHalf)
                                                }
                                            }
                                            .padding(end = 4.dp),
                                    ) {
                                        AppCheckbox(
                                            checked = row.isHalf,
                                            onCheckedChange = { checked ->
                                                if (globalIndex in reorderRows.indices && reorderRows[globalIndex].item.uri == row.item.uri) {
                                                    reorderRows[globalIndex] = row.copy(isHalf = checked)
                                                }
                                            },
                                        )
                                        Text(
                                            text = stringResource(R.string.series_reorder_half_label),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (totalPages > 1) {
                        EInkPagerBar(
                            currentPage = safePage,
                            totalPages = totalPages,
                            onPrev = { eInkReorderPage = (safePage - 1 + totalPages) % totalPages },
                            onNext = { eInkReorderPage = (safePage + 1) % totalPages },
                            onSelectPage = { eInkReorderPage = it.coerceIn(0, totalPages - 1) },
                        )
                    }
                }
            } else {
                var draggedIndex by remember { mutableStateOf<Int?>(null) }
                var dragOffsetY by remember { mutableFloatStateOf(0f) }

                LazyColumn(
                    state = reorderListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items = reorderRows,
                        key = { _, row -> row.item.uri.toString() },
                    ) { index, row ->
                        val isDragged = draggedIndex == index
                        val assignedNum = computedNumbers.getOrElse(index) { (index + 1).toString() }
                        val isChanged = row.item.comicInfo.number.trim() != assignedNum
                        val containerColor = if (isDragged) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(if (isDragged) 1f else 0f)
                                .graphicsLayer {
                                    translationY = if (isDragged) dragOffsetY else 0f
                                },
                            colors = CardDefaults.cardColors(containerColor = containerColor),
                            border = if (isDragged) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                null
                            },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .pointerInput(row.item.uri) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    val cur = reorderRows.indexOfFirst { it.item.uri == row.item.uri }
                                                    if (cur >= 0) {
                                                        draggedIndex = cur
                                                        dragOffsetY = 0f
                                                    }
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount.y
                                                    val curIdx = draggedIndex ?: return@detectDragGestures
                                                    val visible = reorderListState.layoutInfo.visibleItemsInfo
                                                    val curInfo = visible.firstOrNull { it.index == curIdx }
                                                        ?: return@detectDragGestures
                                                    val curCenter = curInfo.offset + dragOffsetY + curInfo.size / 2f
                                                    if (dragOffsetY > 0f && curIdx < reorderRows.lastIndex) {
                                                        val nextInfo = visible.firstOrNull { it.index == curIdx + 1 }
                                                        if (nextInfo != null && curCenter > nextInfo.offset + nextInfo.size / 2f) {
                                                            val anchorIdx = reorderListState.firstVisibleItemIndex
                                                            val anchorOffset = reorderListState.firstVisibleItemScrollOffset
                                                            val moved = reorderRows.removeAt(curIdx)
                                                            reorderRows.add(curIdx + 1, moved)
                                                            reorderListState.requestScrollToItem(anchorIdx, anchorOffset)
                                                            dragOffsetY -= (nextInfo.offset - curInfo.offset)
                                                            draggedIndex = curIdx + 1
                                                        }
                                                    } else if (dragOffsetY < 0f && curIdx > 0) {
                                                        val prevInfo = visible.firstOrNull { it.index == curIdx - 1 }
                                                        if (prevInfo != null && curCenter < prevInfo.offset + prevInfo.size / 2f) {
                                                            val anchorIdx = reorderListState.firstVisibleItemIndex
                                                            val anchorOffset = reorderListState.firstVisibleItemScrollOffset
                                                            val moved = reorderRows.removeAt(curIdx)
                                                            reorderRows.add(curIdx - 1, moved)
                                                            reorderListState.requestScrollToItem(anchorIdx, anchorOffset)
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
                                        contentDescription = stringResource(R.string.series_reorder_cd_drag),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Spacer(Modifier.width(6.dp))

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isChanged) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                ) {
                                    Text(
                                        text = "#$assignedNum",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isChanged) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }

                                Spacer(Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = row.item.comicInfo.title.ifBlank { row.item.displayName },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = row.item.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                Spacer(Modifier.width(4.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            if (index in reorderRows.indices && reorderRows[index].item.uri == row.item.uri) {
                                                reorderRows[index] = row.copy(isHalf = !row.isHalf)
                                            }
                                        }
                                        .padding(end = 4.dp),
                                ) {
                                    AppCheckbox(
                                        checked = row.isHalf,
                                        onCheckedChange = { checked ->
                                            if (index in reorderRows.indices && reorderRows[index].item.uri == row.item.uri) {
                                                reorderRows[index] = row.copy(isHalf = checked)
                                            }
                                        },
                                    )
                                    Text(
                                        text = stringResource(R.string.series_reorder_half_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val books = previewBooks
            if (isEInk) {
                var viewportHeightPx by remember { mutableIntStateOf(0) }
                val density = LocalDensity.current
                val rowHeightDp = if (state.settings.showLibraryThumbnails) 96f else 84f
                val perPage = remember(viewportHeightPx, density, rowHeightDp) {
                    if (viewportHeightPx <= 0) {
                        6
                    } else {
                        val availableDp = with(density) { viewportHeightPx.toDp().value } - 16f
                        (availableDp / rowHeightDp).toInt().coerceIn(3, 12)
                    }
                }
                val totalPages = ceil(books.size / perPage.toFloat()).toInt().coerceAtLeast(1)
                val safePage = eInkDetailPage.coerceIn(0, totalPages - 1)
                val pageBooks = books.drop(safePage * perPage).take(perPage)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onSizeChanged { viewportHeightPx = it.height }
                            .eInkPageSwipe(
                                enabled = totalPages > 1,
                                onPrev = { eInkDetailPage = (safePage - 1 + totalPages) % totalPages },
                                onNext = { eInkDetailPage = (safePage + 1) % totalPages },
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pageBooks.forEach { item ->
                            val isModified = pendingEdits[item.uri] != null
                            val isBookSelected = item.uri in selectedBookUris
                            val stagedSeries = item.comicInfo.series.trim()
                            val dupCount = LibrarySeriesTree.canonicalNumberKey(item.comicInfo.number)
                                ?.let { duplicateNumbers[it] }
                            val duplicateBadge = dupCount?.let {
                                stringResource(R.string.series_badge_duplicate_number, it)
                            }
                            val moveBadge = when {
                                !isModified -> null
                                stagedSeries == selectedSeries.seriesName -> null
                                stagedSeries.isEmpty() -> stringResource(R.string.series_badge_excluded)
                                else -> stringResource(R.string.series_badge_moved_to, stagedSeries)
                            }
                            CbzItemCard(
                                item = item,
                                showThumbnail = state.settings.showLibraryThumbnails,
                                getCachedThumbnail = getCachedThumbnail,
                                onLoadThumbnail = onLoadThumbnail,
                                selected = if (isBookSelectionMode) isBookSelected else isModified,
                                onClick = {
                                    if (isBookSelectionMode) {
                                        toggleBookSelection(item.uri)
                                    } else if (pendingChangedCount > 0) {
                                        pendingLeaveTarget = PendingLeaveTarget.OpenEditor(item)
                                    } else {
                                        onOpenEditor(item)
                                    }
                                },
                                onLongClick = { toggleBookSelection(item.uri) },
                                showSizeAndCompression = false,
                                warningBadge = duplicateBadge,
                                extraBadge = moveBadge,
                                trailingContent = {
                                    if (isBookSelectionMode) {
                                        AppCheckbox(
                                            checked = isBookSelected,
                                            onCheckedChange = { toggleBookSelection(item.uri) },
                                        )
                                    } else {
                                        IconButton(
                                            onClick = { movingBook = item },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.SwapHoriz,
                                                contentDescription = stringResource(R.string.series_cd_move_book),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                    if (totalPages > 1) {
                        EInkPagerBar(
                            currentPage = safePage,
                            totalPages = totalPages,
                            onPrev = { eInkDetailPage = (safePage - 1 + totalPages) % totalPages },
                            onNext = { eInkDetailPage = (safePage + 1) % totalPages },
                            onSelectPage = { eInkDetailPage = it.coerceIn(0, totalPages - 1) },
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    LazyColumn(
                        state = detailListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(books, key = { it.uri.toString() }) { item ->
                            val isModified = pendingEdits[item.uri] != null
                            val isBookSelected = item.uri in selectedBookUris
                            val stagedSeries = item.comicInfo.series.trim()
                            val dupCount = LibrarySeriesTree.canonicalNumberKey(item.comicInfo.number)
                                ?.let { duplicateNumbers[it] }
                            val duplicateBadge = dupCount?.let {
                                stringResource(R.string.series_badge_duplicate_number, it)
                            }
                            val moveBadge = when {
                                !isModified -> null
                                stagedSeries == selectedSeries.seriesName -> null
                                stagedSeries.isEmpty() -> stringResource(R.string.series_badge_excluded)
                                else -> stringResource(R.string.series_badge_moved_to, stagedSeries)
                            }
                            CbzItemCard(
                                item = item,
                                showThumbnail = state.settings.showLibraryThumbnails,
                                getCachedThumbnail = getCachedThumbnail,
                                onLoadThumbnail = onLoadThumbnail,
                                selected = if (isBookSelectionMode) isBookSelected else isModified,
                                onClick = {
                                    if (isBookSelectionMode) {
                                        toggleBookSelection(item.uri)
                                    } else if (pendingChangedCount > 0) {
                                        pendingLeaveTarget = PendingLeaveTarget.OpenEditor(item)
                                    } else {
                                        onOpenEditor(item)
                                    }
                                },
                                onLongClick = { toggleBookSelection(item.uri) },
                                showSizeAndCompression = false,
                                warningBadge = duplicateBadge,
                                extraBadge = moveBadge,
                                trailingContent = {
                                    if (isBookSelectionMode) {
                                        AppCheckbox(
                                            checked = isBookSelected,
                                            onCheckedChange = { toggleBookSelection(item.uri) },
                                        )
                                    } else {
                                        IconButton(
                                            onClick = { movingBook = item },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.SwapHoriz,
                                                contentDescription = stringResource(R.string.series_cd_move_book),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                    LazyListFastScrollbar(
                        listState = detailListState,
                        totalItems = books.size,
                        onIndicatorChange = {},
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        }
    }

    if (showToolboxDialog && selectedSeries != null && !selectedSeries.isUnassigned) {
        SeriesToolboxDialog(
            onDismiss = { showToolboxDialog = false },
            onSelectEditCommon = {
                showToolboxDialog = false
                showCommonEditDialog = true
            },
            onSelectAssignNumbers = {
                showToolboxDialog = false
                eInkReorderPage = 0
                reorderStartNumberText = LibrarySeriesTree
                    .detectInitialStartNumber(previewBooks.map { it.comicInfo.number })
                    .toString()
                reorderRows.clear()
                reorderRows.addAll(
                    previewBooks.map { book ->
                        SeriesReorderRow(
                            item = book,
                            isHalf = LibrarySeriesTree.isHalfVolumeNumber(book.comicInfo.number),
                        )
                    },
                )
                isReorderMode = true
            },
            onSelectBatchRename = {
                showToolboxDialog = false
                if (pendingChangedCount > 0) {
                    onShowMessage(renameSaveFirstMsg)
                } else {
                    showBatchRenameDialog = true
                }
            },
            onSelectBatchCompress = {
                showToolboxDialog = false
                if (pendingChangedCount > 0) {
                    onShowMessage(compressSaveFirstMsg)
                } else {
                    showBatchCompressDialog = true
                }
            },
        )
    }

    if (showBatchCompressDialog && selectedSeries != null) {
        BatchCompressDialog(
            count = selectedSeries.books.size,
            initialLevel = state.settings.lastBatchCompressLevel,
            initialSkipInefficient = state.settings.skipInefficientCompression,
            onDismiss = { showBatchCompressDialog = false },
            onConfirm = { level, skipInefficient ->
                showBatchCompressDialog = false
                onBatchCompressSeries(selectedSeries.books, level, skipInefficient)
            },
        )
    }

    if (showBatchRenameDialog && selectedSeries != null) {
        BatchRenameDialog(
            items = selectedSeries.books,
            initialTemplate = state.settings.renameTemplate,
            initialPadding = state.settings.issuePadding,
            initialSmartCleanup = state.settings.smartCleanup,
            initialUseTitleForOneshot = state.settings.useTitleForOneshotRename,
            onDismiss = { showBatchRenameDialog = false },
            onConfirm = { tpl, pad, clean, oneshotTitle ->
                showBatchRenameDialog = false
                onBatchRenameSeries(selectedSeries.books, tpl, pad, clean, oneshotTitle)
            },
        )
    }

    if (showCommonEditDialog && selectedSeries != null && !selectedSeries.isUnassigned) {
        SeriesCommonMetadataDialog(
            currentSeriesName = selectedSeries.seriesName,
            books = previewBooks,
            existingSeriesNames = namedSeriesNames,
            onDismiss = { showCommonEditDialog = false },
            onConfirm = { commonEdit ->
                showCommonEditDialog = false
                if (!commonEdit.hasChanges) return@SeriesCommonMetadataDialog
                val nextMap = pendingEdits.toMutableMap()
                val originalByUri = selectedSeries.books.associateBy { it.uri }
                previewBooks.forEach { book ->
                    val updated = commonEdit.applyTo(book.comicInfo)
                    val orig = originalByUri[book.uri]?.comicInfo
                    if (orig != null && updated == orig) {
                        nextMap.remove(book.uri)
                    } else {
                        nextMap[book.uri] = updated
                    }
                }
                pendingEdits = nextMap
            },
        )
    }

    val targetMoveBook = movingBook
    if (targetMoveBook != null && selectedSeries != null) {
        SeriesMoveBookDialog(
            book = targetMoveBook,
            isUnassigned = selectedSeries.isUnassigned,
            currentSeriesName = selectedSeries.seriesName,
            existingSeriesNames = selectableSeriesNames,
            pendingSeriesNames = pendingNewSeriesSet,
            onDismiss = { movingBook = null },
            onMoveToSeries = { targetSeries ->
                movingBook = null
                stageBookInfo(targetMoveBook, targetMoveBook.comicInfo.copy(series = targetSeries.trim()))
            },
            onExcludeFromSeries = {
                movingBook = null
                stageBookInfo(targetMoveBook, targetMoveBook.comicInfo.copy(series = ""))
            },
        )
    }

    if (showAssignAllDialog && selectedSeries != null && selectedSeries.isUnassigned) {
        SeriesAssignAllDialog(
            bookCount = previewBooks.size,
            existingSeriesNames = selectableSeriesNames,
            pendingSeriesNames = pendingNewSeriesSet,
            onDismiss = { showAssignAllDialog = false },
            onConfirm = { targetSeries ->
                showAssignAllDialog = false
                val trimmed = targetSeries.trim()
                if (trimmed.isEmpty()) return@SeriesAssignAllDialog
                val nextMap = pendingEdits.toMutableMap()
                val originalByUri = selectedSeries.books.associateBy { it.uri }
                previewBooks.forEach { book ->
                    val updated = book.comicInfo.copy(series = trimmed)
                    val orig = originalByUri[book.uri]?.comicInfo
                    if (orig != null && updated == orig) {
                        nextMap.remove(book.uri)
                    } else {
                        nextMap[book.uri] = updated
                    }
                }
                pendingEdits = nextMap
            },
        )
    }

    if (showBatchMoveDialog && selectedSeries != null && selectedBookUris.isNotEmpty()) {
        val selectedBooks = previewBooks.filter { it.uri in selectedBookUris }
        SeriesBatchMoveBooksDialog(
            bookCount = selectedBooks.size,
            isUnassigned = selectedSeries.isUnassigned,
            currentSeriesName = selectedSeries.seriesName,
            existingSeriesNames = selectableSeriesNames,
            pendingSeriesNames = pendingNewSeriesSet,
            onDismiss = { showBatchMoveDialog = false },
            onMoveToSeries = { targetSeries ->
                showBatchMoveDialog = false
                val trimmed = targetSeries.trim()
                if (trimmed.isEmpty()) return@SeriesBatchMoveBooksDialog
                val nextMap = pendingEdits.toMutableMap()
                val originalByUri = selectedSeries.books.associateBy { it.uri }
                selectedBooks.forEach { book ->
                    val updated = book.comicInfo.copy(series = trimmed)
                    val orig = originalByUri[book.uri]?.comicInfo
                    if (orig != null && updated == orig) {
                        nextMap.remove(book.uri)
                    } else {
                        nextMap[book.uri] = updated
                    }
                }
                pendingEdits = nextMap
                selectedBookUris = emptySet()
            },
            onExcludeFromSeries = {
                showBatchMoveDialog = false
                val nextMap = pendingEdits.toMutableMap()
                val originalByUri = selectedSeries.books.associateBy { it.uri }
                selectedBooks.forEach { book ->
                    val updated = book.comicInfo.copy(series = "")
                    val orig = originalByUri[book.uri]?.comicInfo
                    if (orig != null && updated == orig) {
                        nextMap.remove(book.uri)
                    } else {
                        nextMap[book.uri] = updated
                    }
                }
                pendingEdits = nextMap
                selectedBookUris = emptySet()
            },
        )
    }

    val leaveTarget = pendingLeaveTarget
    if (leaveTarget != null && selectedSeries != null) {
        val isClosingSeries = leaveTarget is PendingLeaveTarget.CloseSeries
        SeriesUnsavedChangesDialog(
            changedCount = pendingChangedCount,
            isClosingSeries = isClosingSeries,
            onDismiss = { pendingLeaveTarget = null },
            onSave = {
                pendingLeaveTarget = null
                val openUri = (leaveTarget as? PendingLeaveTarget.OpenEditor)?.item?.uri
                savePendingEdits(!isClosingSeries, openUri)
                if (isClosingSeries) {
                    onCloseSeries()
                }
            },
            onDiscard = {
                pendingLeaveTarget = null
                pendingEdits = emptyMap()
                when (leaveTarget) {
                    PendingLeaveTarget.CloseSeries -> onCloseSeries()
                    is PendingLeaveTarget.OpenEditor -> onOpenEditor(leaveTarget.item)
                }
            },
        )
    }
}

@Composable
private fun SeriesToolboxDialog(
    onDismiss: () -> Unit,
    onSelectEditCommon: () -> Unit,
    onSelectAssignNumbers: () -> Unit,
    onSelectBatchRename: () -> Unit,
    onSelectBatchCompress: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.series_toolbox_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onSelectEditCommon,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.series_tool_edit_common),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                OutlinedButton(
                    onClick = onSelectAssignNumbers,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.FormatListNumbered,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.series_tool_assign_numbers),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                OutlinedButton(
                    onClick = onSelectBatchRename,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.DriveFileRenameOutline,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.series_tool_batch_rename),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                OutlinedButton(
                    onClick = onSelectBatchCompress,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Compress,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.series_tool_batch_compress),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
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

@Composable
private fun SeriesItemCard(
    group: SeriesGroup<CbzDocumentItem>,
    showThumbnail: Boolean,
    getCachedThumbnail: (Uri, String?) -> Bitmap?,
    onLoadThumbnail: suspend (Uri, String) -> Bitmap?,
    onClick: () -> Unit,
) {
    val isEInk = LocalEInkMode.current
    val containerColor = if (isEInk) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val coverBook = if (showThumbnail && !group.isUnassigned) group.books.firstOrNull() else null
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = eInkCardBorder(isEInk),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = if (coverBook != null) 10.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (coverBook != null) {
                var thumbnail by remember(coverBook.uri, coverBook.coverEntryName, coverBook.lastModified) {
                    mutableStateOf(getCachedThumbnail(coverBook.uri, coverBook.coverEntryName))
                }
                LaunchedEffect(coverBook.uri, coverBook.coverEntryName, coverBook.lastModified) {
                    val coverEntry = coverBook.coverEntryName
                    if (thumbnail == null && coverEntry != null) {
                        thumbnail = onLoadThumbnail(coverBook.uri, coverEntry)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 60.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isEInk) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = thumbnail
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = group.seriesName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.CollectionsBookmark,
                            contentDescription = null,
                            tint = if (isEInk) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isEInk) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (group.isUnassigned) {
                            Icons.Default.Inbox
                        } else {
                            Icons.Default.CollectionsBookmark
                        },
                        contentDescription = null,
                        tint = if (isEInk) {
                            MaterialTheme.colorScheme.onSurface
                        } else if (group.isUnassigned) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (group.isUnassigned) {
                        stringResource(R.string.series_unassigned_title)
                    } else {
                        group.seriesName
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.library_folder_book_count, group.bookCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun commonTextValue(values: List<String>): Pair<String, Boolean> {
    val distinct = values.map { it.trim() }.distinct()
    return if (distinct.size == 1) distinct[0] to false else "" to true
}

private fun commonIntValue(values: List<Int?>): Pair<String, Boolean> {
    val distinct = values.distinct()
    return if (distinct.size == 1) (distinct[0]?.toString() ?: "") to false else "" to true
}

@Composable
private fun SeriesCommonMetadataDialog(
    currentSeriesName: String,
    books: List<CbzDocumentItem>,
    existingSeriesNames: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (SeriesCommonEdit) -> Unit,
) {
    val (initSeries, _) = remember(books) { commonTextValue(books.map { it.comicInfo.series }) }
    val resolvedInitSeries = initSeries.ifBlank { currentSeriesName }
    val (initCount, countMixed) = remember(books) { commonIntValue(books.map { it.comicInfo.count }) }
    val (initWriter, writerMixed) = remember(books) { commonTextValue(books.map { it.comicInfo.writer }) }
    val (initPenciller, pencillerMixed) = remember(books) { commonTextValue(books.map { it.comicInfo.penciller }) }
    val (initPublisher, publisherMixed) = remember(books) { commonTextValue(books.map { it.comicInfo.publisher }) }
    val (initGenre, genreMixed) = remember(books) { commonTextValue(books.map { it.comicInfo.genre }) }
    val (initLanguage, languageMixed) = remember(books) { commonTextValue(books.map { it.comicInfo.languageIso }) }
    val (initManga, mangaMixed) = remember(books) { commonTextValue(books.map { it.comicInfo.manga }) }

    var series by remember { mutableStateOf(resolvedInitSeries) }
    var countText by remember { mutableStateOf(initCount) }
    var writer by remember { mutableStateOf(initWriter) }
    var penciller by remember { mutableStateOf(initPenciller) }
    var publisher by remember { mutableStateOf(initPublisher) }
    var genre by remember { mutableStateOf(initGenre) }
    var languageIso by remember { mutableStateOf(initLanguage) }
    var manga by remember { mutableStateOf(initManga) }
    var fillTitles by remember { mutableStateOf(false) }
    var overwriteTitles by remember { mutableStateOf(true) }

    val trimmedSeries = series.trim()
    val isMerging = trimmedSeries.isNotEmpty() &&
        trimmedSeries != currentSeriesName &&
        existingSeriesNames.any { it == trimmedSeries }
    val mixedPlaceholder = stringResource(R.string.series_common_mixed_placeholder)
    val fillTitlePreviewTargets = remember(books, trimmedSeries, fillTitles, overwriteTitles) {
        if (!fillTitles || trimmedSeries.isEmpty()) {
            emptyList()
        } else {
            books.mapNotNull { item ->
                val number = item.comicInfo.number.trim()
                if (number.isEmpty()) return@mapNotNull null
                if (!overwriteTitles && item.comicInfo.title.isNotBlank()) return@mapNotNull null
                val generated = "$trimmedSeries $number"
                if (item.comicInfo.title == generated) null else generated
            }
        }
    }

    val pendingEdit = SeriesCommonEdit(
        newSeries = trimmedSeries.takeIf { it.isNotEmpty() && it != resolvedInitSeries },
        countChanged = countText != initCount,
        count = countText.toIntOrNull(),
        writerChanged = writer != initWriter,
        writer = writer.trim(),
        pencillerChanged = penciller != initPenciller,
        penciller = penciller.trim(),
        publisherChanged = publisher != initPublisher,
        publisher = publisher.trim(),
        genreChanged = genre != initGenre,
        genre = genre.trim(),
        languageChanged = languageIso != initLanguage,
        languageIso = languageIso.trim(),
        mangaChanged = manga != initManga,
        manga = manga,
        fillTitles = fillTitles && fillTitlePreviewTargets.isNotEmpty(),
        overwriteTitles = overwriteTitles,
    )

    val isEInk = LocalEInkMode.current
    var eInkPage by remember { mutableIntStateOf(0) }

    val page1Content: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.series_common_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppTextField(
                value = series,
                onValueChange = { series = stripNewlines(it) },
                label = stringResource(R.string.editor_field_series),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (isMerging) {
                Text(
                    text = stringResource(R.string.series_common_merge_notice, trimmedSeries),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppTextField(
                    value = countText,
                    onValueChange = { countText = it.filter(Char::isDigit) },
                    label = stringResource(R.string.editor_field_count),
                    placeholder = if (countMixed) mixedPlaceholder else null,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = { countText = books.size.toString() },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.series_common_fill_count, books.size),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.series_tool_fill_titles),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                AppSwitch(
                    checked = fillTitles,
                    onCheckedChange = { fillTitles = it },
                )
            }
            if (isEInk || fillTitles) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.series_fill_titles_overwrite),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (fillTitles) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        },
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    AppSwitch(
                        checked = overwriteTitles,
                        onCheckedChange = { overwriteTitles = it },
                        enabled = fillTitles,
                    )
                }
                Text(
                    text = when {
                        !fillTitles -> ""
                        fillTitlePreviewTargets.isEmpty() -> stringResource(R.string.series_fill_titles_none)
                        else -> {
                            val sample = fillTitlePreviewTargets.take(2).joinToString(", ")
                            "${stringResource(R.string.series_fill_titles_target_count, fillTitlePreviewTargets.size)} ($sample${if (fillTitlePreviewTargets.size > 2) "…" else ""})"
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AuthorCreditInput(
                writer = writer,
                penciller = penciller,
                resetKey = "series_common_$currentSeriesName",
                pencillerPlaceholder = if (pencillerMixed || writerMixed) mixedPlaceholder else null,
                writerPlaceholder = if (writerMixed) mixedPlaceholder else null,
                onChange = { w, p ->
                    writer = w
                    penciller = p
                },
            )
        }
    }

    val page2Content: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppTextField(
                value = publisher,
                onValueChange = { publisher = stripNewlines(it) },
                label = stringResource(R.string.editor_field_publisher),
                placeholder = if (publisherMixed) mixedPlaceholder else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            AppTextField(
                value = genre,
                onValueChange = { genre = stripNewlines(it) },
                label = stringResource(R.string.editor_field_genre_short),
                placeholder = if (genreMixed) mixedPlaceholder else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            AppTextField(
                value = languageIso,
                onValueChange = { languageIso = stripNewlines(it) },
                label = stringResource(R.string.batch_tags_lang_label),
                placeholder = if (languageMixed) mixedPlaceholder else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            MangaSelectorRow(
                manga = manga,
                onMangaChange = { manga = it },
                emptyLabel = if (mangaMixed) {
                    stringResource(R.string.batch_tags_keep_unchanged)
                } else {
                    stringResource(R.string.manga_option_none)
                },
            )
        }
    }

    if (isEInk) {
        val density = LocalDensity.current
        var maxPageHeightPx by remember { mutableIntStateOf(0) }
        val minPageHeight = maxOf(360.dp, with(density) { maxPageHeightPx.toDp() })

        AppAlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.series_common_title)) },
            text = {
                EInkHardwarePageTurnHandler(
                    enabled = true,
                    onPrev = { eInkPage = 0 },
                    onNext = { eInkPage = 1 },
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .eInkPageSwipe(
                            enabled = true,
                            onPrev = { eInkPage = 0 },
                            onNext = { eInkPage = 1 },
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = minPageHeight)
                            .onSizeChanged { size ->
                                if (size.height > maxPageHeightPx) {
                                    maxPageHeightPx = size.height
                                }
                            },
                    ) {
                        if (eInkPage == 0) {
                            page1Content()
                        } else {
                            page2Content()
                        }
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(
                            onClick = { eInkPage = 0 },
                            enabled = eInkPage > 0,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.preview_cd_prev),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onDismiss,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(stringResource(R.string.action_cancel))
                            }
                            Button(
                                onClick = { onConfirm(pendingEdit) },
                                enabled = pendingEdit.hasChanges && trimmedSeries.isNotEmpty(),
                                colors = eInkPrimaryButtonColors(true),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(stringResource(R.string.series_fill_titles_confirm))
                            }
                        }
                        IconButton(
                            onClick = { eInkPage = 1 },
                            enabled = eInkPage < 1,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.preview_cd_next),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
        )
    } else {
        AppAlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.series_common_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    page1Content()
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    page2Content()
                }
            },
            confirmButton = {
                Button(
                    onClick = { onConfirm(pendingEdit) },
                    enabled = pendingEdit.hasChanges && trimmedSeries.isNotEmpty(),
                ) {
                    Text(stringResource(R.string.series_fill_titles_confirm))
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
}

@Composable
private fun SeriesMoveBookDialog(
    book: CbzDocumentItem,
    isUnassigned: Boolean,
    currentSeriesName: String,
    existingSeriesNames: List<String>,
    pendingSeriesNames: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onMoveToSeries: (String) -> Unit,
    onExcludeFromSeries: () -> Unit,
) {
    var targetSeries by remember(book.uri) { mutableStateOf(book.comicInfo.series) }
    val trimmedTarget = targetSeries.trim()
    val otherSeries = remember(existingSeriesNames, currentSeriesName, isUnassigned) {
        if (isUnassigned) {
            existingSeriesNames
        } else {
            existingSeriesNames.filterNot { it == currentSeriesName }
        }
    }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (isUnassigned) R.string.series_assign_book_title else R.string.series_move_book_title,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = book.comicInfo.title.ifBlank { book.displayName },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                AppTextField(
                    value = targetSeries,
                    onValueChange = { targetSeries = stripNewlines(it) },
                    label = stringResource(R.string.series_move_target_label),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (otherSeries.isNotEmpty()) {
                    ExistingSeriesPickerList(
                        seriesNames = otherSeries,
                        pendingSeriesNames = pendingSeriesNames,
                        selectedName = trimmedTarget,
                        onSelect = { targetSeries = it },
                    )
                }
                if (!isUnassigned) {
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = onExcludeFromSeries,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.series_action_exclude),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onMoveToSeries(trimmedTarget) },
                enabled = trimmedTarget.isNotEmpty() && trimmedTarget != book.comicInfo.series.trim(),
            ) {
                Text(stringResource(R.string.series_fill_titles_confirm))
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
private fun SeriesBatchMoveBooksDialog(
    bookCount: Int,
    isUnassigned: Boolean,
    currentSeriesName: String,
    existingSeriesNames: List<String>,
    pendingSeriesNames: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onMoveToSeries: (String) -> Unit,
    onExcludeFromSeries: () -> Unit,
) {
    var targetSeries by remember { mutableStateOf("") }
    val trimmedTarget = targetSeries.trim()
    val otherSeries = remember(existingSeriesNames, currentSeriesName, isUnassigned) {
        if (isUnassigned) {
            existingSeriesNames
        } else {
            existingSeriesNames.filterNot { it == currentSeriesName }
        }
    }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (isUnassigned) R.string.series_batch_assign_title else R.string.series_batch_move_title,
                    bookCount,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppTextField(
                    value = targetSeries,
                    onValueChange = { targetSeries = stripNewlines(it) },
                    label = stringResource(R.string.series_move_target_label),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (otherSeries.isNotEmpty()) {
                    ExistingSeriesPickerList(
                        seriesNames = otherSeries,
                        pendingSeriesNames = pendingSeriesNames,
                        selectedName = trimmedTarget,
                        onSelect = { targetSeries = it },
                    )
                }
                if (!isUnassigned) {
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = onExcludeFromSeries,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.series_action_exclude),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onMoveToSeries(trimmedTarget) },
                enabled = trimmedTarget.isNotEmpty() && (isUnassigned || trimmedTarget != currentSeriesName),
            ) {
                Text(stringResource(R.string.series_fill_titles_confirm))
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
private fun SeriesAssignAllDialog(
    bookCount: Int,
    existingSeriesNames: List<String>,
    pendingSeriesNames: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var targetSeries by remember { mutableStateOf("") }
    val trimmedTarget = targetSeries.trim()

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.series_assign_all_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.series_assign_all_desc, bookCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AppTextField(
                    value = targetSeries,
                    onValueChange = { targetSeries = stripNewlines(it) },
                    label = stringResource(R.string.series_move_target_label),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (existingSeriesNames.isNotEmpty()) {
                    ExistingSeriesPickerList(
                        seriesNames = existingSeriesNames,
                        pendingSeriesNames = pendingSeriesNames,
                        selectedName = trimmedTarget,
                        onSelect = { targetSeries = it },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(trimmedTarget) },
                enabled = trimmedTarget.isNotEmpty(),
            ) {
                Text(stringResource(R.string.series_fill_titles_confirm))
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
private fun ExistingSeriesPickerList(
    seriesNames: List<String>,
    selectedName: String,
    onSelect: (String) -> Unit,
    pendingSeriesNames: Set<String> = emptySet(),
) {
    val isEInk = LocalEInkMode.current
    val pendingBadgeText = stringResource(R.string.series_move_pending_badge)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.series_move_existing_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (isEInk) {
            val perPage = 4
            val totalPages = ceil(seriesNames.size / perPage.toFloat()).toInt().coerceAtLeast(1)
            var eInkPage by remember(seriesNames) { mutableIntStateOf(0) }
            val safePage = eInkPage.coerceIn(0, totalPages - 1)
            val pageItems = seriesNames.drop(safePage * perPage).take(perPage)
            EInkHardwarePageTurnHandler(
                enabled = totalPages > 1,
                onPrev = { eInkPage = (safePage - 1 + totalPages) % totalPages },
                onNext = { eInkPage = (safePage + 1) % totalPages },
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (totalPages > 1) {
                            Modifier.height((perPage * 40 + (perPage - 1) * 4).dp)
                        } else {
                            Modifier
                        },
                    )
                    .eInkPageSwipe(
                        enabled = totalPages > 1,
                        onPrev = { eInkPage = (safePage - 1 + totalPages) % totalPages },
                        onNext = { eInkPage = (safePage + 1) % totalPages },
                    ),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                pageItems.forEach { name ->
                    val isSelected = name == selectedName
                    val isPending = name in pendingSeriesNames
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = eInkCardBorder(true, selected = isSelected),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clickable { onSelect(name) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (isPending) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                ) {
                                    Text(
                                        text = pendingBadgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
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
                        fontWeight = FontWeight.Medium,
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
                    .heightIn(max = 160.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                seriesNames.forEach { name ->
                    val isSelected = name == selectedName
                    val isPending = name in pendingSeriesNames
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(name) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (isPending) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Text(
                                        text = pendingBadgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesUnsavedChangesDialog(
    changedCount: Int,
    isClosingSeries: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
) {
    val isEInk = LocalEInkMode.current
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.unsaved_changes_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.series_unsaved_changes_message, changedCount))
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onSave,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(
                            if (isClosingSeries) R.string.unsaved_save_and_leave else R.string.action_save,
                        ),
                    )
                }
                OutlinedButton(
                    onClick = onDiscard,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.unsaved_discard_and_leave),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (isEInk) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.unsaved_keep_editing))
                    }
                } else {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.unsaved_keep_editing))
                    }
                }
            }
        },
        confirmButton = {},
    )
}
