package com.cbztagger.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cbztagger.app.R
import com.cbztagger.app.ui.theme.LocalEInkMode

/**
 * Removes CR/LF characters from pasted or typed input in single-line metadata fields.
 */
fun stripNewlines(text: String): String =
    if ('\n' in text || '\r' in text) text.replace("\r", "").replace("\n", "") else text

/**
 * Shared metadata text field with single-line ellipsized label so empty and filled fields
 * keep identical heights even in narrow multi-column rows on phones.
 */
@Composable
fun EditorTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    AppTextField(
        value = value,
        onValueChange = { raw ->
            onValueChange(if (singleLine) stripNewlines(raw) else raw)
        },
        label = label,
        placeholder = placeholder,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        trailingIcon = trailingIcon,
        modifier = modifier,
    )
}

/**
 * Dropdown selector for ComicInfo `<Manga>` tag styled consistently with settings dropdowns,
 * listing options in order: empty/default, `Yes`, `YesAndRightToLeft`, `No`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaSelectorRow(
    manga: String,
    onMangaChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    emptyLabel: String? = null,
) {
    val resolvedEmpty = emptyLabel ?: stringResource(R.string.manga_option_none)
    val optYes = stringResource(R.string.manga_option_yes)
    val optRtl = stringResource(R.string.manga_option_rtl)
    val optNo = stringResource(R.string.manga_option_no)
    val options = remember(resolvedEmpty, optYes, optRtl, optNo) {
        listOf(
            "" to resolvedEmpty,
            "Yes" to optYes,
            "YesAndRightToLeft" to optRtl,
            "No" to optNo,
        )
    }
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = options.firstOrNull { it.first.equals(manga, ignoreCase = true) }?.second
        ?: manga.ifBlank { resolvedEmpty }

    val isEInk = LocalEInkMode.current
    if (isEInk) {
        OutlinedTextField(
            value = currentLabel,
            onValueChange = {},
            readOnly = true,
            enabled = false,
            singleLine = true,
            label = {
                Text(
                    text = stringResource(R.string.manga_selector_label),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            modifier = modifier
                .fillMaxWidth()
                .clickable { expanded = true },
        )
        if (expanded) {
            EInkOptionPickerDialog(
                title = stringResource(R.string.manga_selector_label),
                options = options.map { it.first },
                selectedOption = options.firstOrNull { it.first.equals(manga, ignoreCase = true) }?.first ?: "",
                optionLabel = { value -> options.firstOrNull { it.first == value }?.second ?: value },
                onSelect = { onMangaChange(it) },
                onDismiss = { expanded = false },
            )
        }
    } else {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
            modifier = modifier.fillMaxWidth(),
        ) {
            OutlinedTextField(
                value = currentLabel,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                label = {
                    Text(
                        text = stringResource(R.string.manga_selector_label),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                options.forEach { (value, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            expanded = false
                            onMangaChange(value)
                        },
                    )
                }
            }
        }
    }
}

/**
 * Combined Penciller & Writer input by default, with a switch row to split into
 * separate Penciller (그림작가) and Writer (글작가) fields when they differ.
 *
 * Standard ComicInfo.xml convention:
 * - Penciller = 그림작가 (art/pencils) — prioritized first
 * - Writer = 글작가 (story/script)
 */
@Composable
fun AuthorCreditInput(
    writer: String,
    penciller: String,
    resetKey: Any? = Unit,
    onChange: (writer: String, penciller: String) -> Unit,
    modifier: Modifier = Modifier,
    pencillerPlaceholder: String? = null,
    writerPlaceholder: String? = null,
) {
    val initialSeparate = remember(resetKey) {
        writer.isNotBlank() && penciller.isNotBlank() && !writer.trim().equals(penciller.trim(), ignoreCase = true)
    }
    var separateAuthors by remember(resetKey) { mutableStateOf(initialSeparate) }

    fun setSeparate(checked: Boolean) {
        if (checked == separateAuthors) return
        separateAuthors = checked
        if (checked) {
            if (writer.isBlank() && penciller.isNotBlank()) {
                onChange(penciller, penciller)
            } else if (penciller.isBlank() && writer.isNotBlank()) {
                onChange(writer, writer)
            }
        } else {
            val unified = penciller.ifBlank { writer }
            onChange(unified, unified)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EditorTextField(
            value = if (separateAuthors) penciller else penciller.ifBlank { writer },
            onValueChange = { v ->
                if (separateAuthors) {
                    onChange(writer, v)
                } else {
                    onChange(v, v)
                }
            },
            label = stringResource(
                if (separateAuthors) R.string.author_penciller_label else R.string.author_combined_label,
            ),
            placeholder = pencillerPlaceholder,
            modifier = Modifier.fillMaxWidth(),
        )

        val isEInk = LocalEInkMode.current
        if (isEInk) {
            if (separateAuthors) {
                EditorTextField(
                    value = writer,
                    onValueChange = { v -> onChange(v, penciller) },
                    label = stringResource(R.string.author_writer_label),
                    placeholder = writerPlaceholder,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            AnimatedVisibility(
                visible = separateAuthors,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            ) {
                EditorTextField(
                    value = writer,
                    onValueChange = { v -> onChange(v, penciller) },
                    label = stringResource(R.string.author_writer_label),
                    placeholder = writerPlaceholder,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .clickable { setSeparate(!separateAuthors) },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.author_split_label),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppSwitch(
                checked = separateAuthors,
                onCheckedChange = { checked -> setSeparate(checked) },
            )
        }
    }
}
