package com.cbztagger.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cbztagger.app.R
import com.cbztagger.app.core.FileRenamer

@Composable
fun RenameOptionsSection(
    template: String,
    onTemplateChange: (String) -> Unit,
    templateLabel: String,
    issuePadding: Int,
    onIssuePaddingChange: (Int) -> Unit,
    smartCleanup: Boolean,
    onSmartCleanupChange: (Boolean) -> Unit,
    useTitleForOneshot: Boolean,
    onUseTitleForOneshotChange: (Boolean) -> Unit,
    useLocalizedPresetLabels: Boolean = false,
    useSwitches: Boolean = false,
) {
    var templateField by remember {
        mutableStateOf(TextFieldValue(template, TextRange(template.length)))
    }
    if (templateField.text != template) {
        templateField = TextFieldValue(template, TextRange(template.length))
    }
    var advancedExpanded by remember { mutableStateOf(false) }
    var showOneshotInfoDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = templateField,
            onValueChange = { next ->
                templateField = next
                if (next.text != template) {
                    onTemplateChange(next.text)
                }
            },
            label = { Text(templateLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        // Compact tag-insert pills (insert at current cursor/selection)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FileRenamer.AVAILABLE_TAGS.forEach { tag ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val cur = templateField
                            val start = minOf(cur.selection.start, cur.selection.end).coerceIn(0, cur.text.length)
                            val end = maxOf(cur.selection.start, cur.selection.end).coerceIn(0, cur.text.length)
                            val nextText = cur.text.substring(0, start) + tag + cur.text.substring(end)
                            val nextCursor = start + tag.length
                            templateField = TextFieldValue(nextText, TextRange(nextCursor))
                            onTemplateChange(nextText)
                        },
                ) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // Compact preset template pills (replace entire template)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FileRenamer.PRESET_TEMPLATES.forEach { (preset, desc) ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            templateField = TextFieldValue(preset, TextRange(preset.length))
                            onTemplateChange(preset)
                        },
                ) {
                    Text(
                        text = if (useLocalizedPresetLabels) localizedRenamePresetLabel(preset, desc) else preset,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // Collapsible advanced options (padding, smart cleanup, oneshot title)
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .clickable { advancedExpanded = !advancedExpanded }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.rename_advanced_options),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                imageVector = if (advancedExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = stringResource(
                    if (advancedExpanded) R.string.rename_advanced_collapse else R.string.rename_advanced_expand,
                ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }

        AnimatedVisibility(visible = advancedExpanded) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, top = 2.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_rename_padding_label),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val clamped = issuePadding.coerceIn(0, 5)
                        IconButton(
                            onClick = { if (clamped > 0) onIssuePaddingChange(clamped - 1) },
                            enabled = clamped > 0,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = clamped.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(min = 24.dp),
                        )
                        IconButton(
                            onClick = { if (clamped < 5) onIssuePaddingChange(clamped + 1) },
                            enabled = clamped < 5,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                if (useSwitches) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_rename_cleanup),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                        )
                        Switch(
                            checked = smartCleanup,
                            onCheckedChange = onSmartCleanupChange,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.batch_rename_oneshot_title),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = stringResource(R.string.rename_oneshot_info_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { showOneshotInfoDialog = true }
                                    .padding(4.dp)
                                    .size(16.dp),
                            )
                        }
                        Switch(
                            checked = useTitleForOneshot,
                            onCheckedChange = onUseTitleForOneshotChange,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSmartCleanupChange(!smartCleanup) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = smartCleanup,
                            onCheckedChange = onSmartCleanupChange,
                        )
                        Text(
                            text = stringResource(R.string.settings_rename_cleanup),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onUseTitleForOneshotChange(!useTitleForOneshot) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = useTitleForOneshot,
                            onCheckedChange = onUseTitleForOneshotChange,
                        )
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.batch_rename_oneshot_title),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = stringResource(R.string.rename_oneshot_info_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { showOneshotInfoDialog = true }
                                    .padding(4.dp)
                                    .size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showOneshotInfoDialog) {
        AlertDialog(
            onDismissRequest = { showOneshotInfoDialog = false },
            title = { Text(stringResource(R.string.rename_oneshot_info_title)) },
            text = {
                Text(
                    text = stringResource(R.string.rename_oneshot_info_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = { showOneshotInfoDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}
