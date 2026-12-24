package com.cbztagger.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cbztagger.app.R
import com.cbztagger.app.core.ComicInfo
import com.cbztagger.app.core.PageInfo
import com.cbztagger.app.core.PagePreviewNavigation
import com.cbztagger.app.core.PageType
import com.cbztagger.app.ui.components.AppAlertDialog
import com.cbztagger.app.ui.components.AppTextField
import com.cbztagger.app.ui.components.DisableDialogWindowAnimationsIfEInk
import com.cbztagger.app.ui.components.EInkDismissButton
import com.cbztagger.app.ui.components.EInkHardwarePageTurnHandler
import com.cbztagger.app.ui.components.eInkPrimaryButtonColors
import com.cbztagger.app.ui.components.shortLabel
import com.cbztagger.app.ui.components.stripNewlines
import com.cbztagger.app.ui.theme.LocalEInkMode

@Composable
internal fun PageBookmarkDialog(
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
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.pages_bookmark_dialog_title, pageNumber)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(
                    value = bookmarkName,
                    onValueChange = { bookmarkName = stripNewlines(it) },
                    label = stringResource(R.string.pages_bookmark_name_label),
                    placeholder = stringResource(R.string.pages_bookmark_name_placeholder),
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
internal fun PageImagePreviewDialog(
    uri: Uri,
    pageNames: List<String>,
    displayPageNames: List<String>,
    pages: List<PageInfo>,
    initialIndex: Int,
    isRtl: Boolean,
    onLoad: suspend (Uri, String) -> Bitmap?,
    onUpdateBookmark: (Int, String) -> Unit,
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
    var showBookmarkDialog by remember { mutableStateOf(false) }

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

    BackHandler(enabled = !showBookmarkDialog, onBack = onDismiss)
    EInkHardwarePageTurnHandler(
        enabled = pageNames.size > 1 && !showBookmarkDialog,
        onPrev = { if (currentIndex > 0) currentIndex -= 1 },
        onNext = { if (currentIndex < pageNames.lastIndex) currentIndex += 1 },
    )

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
                            .pointerInput(headerIndex) {
                                detectTapGestures(
                                    onLongPress = { showBookmarkDialog = true },
                                )
                            }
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

    if (showBookmarkDialog) {
        PageBookmarkDialog(
            pageNumber = headerIndex + 1,
            existingBookmark = bookmarkName,
            onSave = { newBookmark ->
                showBookmarkDialog = false
                onUpdateBookmark(headerIndex, newBookmark.trim())
            },
            onDelete = {
                showBookmarkDialog = false
                onUpdateBookmark(headerIndex, "")
            },
            onDismiss = { showBookmarkDialog = false },
        )
    }
}

/**
 * E-Ink KOReader-style 3x4 grid popup for selecting ComicInfo page attributes,
 * with a dedicated bottom row for DoublePage setting.
 */
@Composable
internal fun PageAttributePickerDialog(
    title: String,
    currentType: String?,
    currentDoublePage: Boolean?,
    isBatchMode: Boolean,
    onSelectType: (String) -> Unit,
    onSetDoublePage: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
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
            border = BorderStroke(1.5.dp, outlineColor),
            tonalElevation = 0.dp,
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
                HorizontalDivider(color = outlineColor)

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
                                    border = BorderStroke(1.dp, outlineColor),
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

                HorizontalDivider(color = outlineColor)

                // Bottom single row: DoublePage control
                if (isBatchMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onSetDoublePage(true) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, outlineColor),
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
                            border = BorderStroke(1.dp, outlineColor),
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
                            border = BorderStroke(1.dp, outlineColor),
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
