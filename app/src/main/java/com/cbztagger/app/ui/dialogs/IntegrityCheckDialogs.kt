package com.cbztagger.app.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cbztagger.app.R
import com.cbztagger.app.core.IntegrityCheckMode
import com.cbztagger.app.core.IntegrityCheckResult
import com.cbztagger.app.core.IntegrityFileReport
import com.cbztagger.app.core.IntegrityIssue
import com.cbztagger.app.core.IntegrityIssueCode
import com.cbztagger.app.ui.components.AppAlertDialog
import com.cbztagger.app.ui.components.EInkDismissButton
import com.cbztagger.app.ui.components.EInkHardwarePageTurnHandler
import com.cbztagger.app.ui.theme.LocalEInkMode
import kotlin.math.ceil

@Composable
fun IntegrityCheckModeDialog(
    totalBooks: Int,
    onDismiss: () -> Unit,
    onSelectMode: (IntegrityCheckMode) -> Unit,
) {
    val isEInk = LocalEInkMode.current
    val borderColor = if (isEInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.integrity_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.integrity_mode_prompt, totalBooks),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { onSelectMode(IntegrityCheckMode.QUICK) },
                    border = BorderStroke(1.dp, borderColor),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.integrity_mode_quick_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.integrity_mode_quick_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { onSelectMode(IntegrityCheckMode.DEEP) },
                    border = BorderStroke(1.dp, borderColor),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.FactCheck, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.integrity_mode_deep_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.integrity_mode_deep_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            EInkDismissButton(
                onClick = onDismiss,
                text = stringResource(R.string.action_cancel),
            )
        },
    )
}

@Composable
fun IntegrityCheckResultDialog(
    result: IntegrityCheckResult,
    onOpenBook: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val isEInk = LocalEInkMode.current
    val perPage = 4
    val totalPages = ceil(result.reports.size / perPage.toFloat()).toInt().coerceAtLeast(1)
    var currentPage by remember(result) { mutableIntStateOf(0) }
    val safePage = currentPage.coerceIn(0, totalPages - 1)

    val modeLabel = stringResource(
        if (result.mode == IntegrityCheckMode.QUICK) {
            R.string.integrity_mode_quick_title
        } else {
            R.string.integrity_mode_deep_title
        },
    )
    val baseSummary = if (result.reports.isEmpty()) {
        stringResource(R.string.integrity_summary_ok, result.totalChecked)
    } else {
        stringResource(R.string.integrity_summary_issues, result.totalChecked, result.reports.size)
    }
    val summaryText = if (result.cancelled) {
        "$baseSummary${stringResource(R.string.msg_batch_cancelled_suffix)}"
    } else {
        baseSummary
    }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.integrity_result_title, modeLabel)) },
        text = {
            EInkHardwarePageTurnHandler(
                enabled = isEInk && totalPages > 1,
                onPrev = { currentPage = (safePage - 1 + totalPages) % totalPages },
                onNext = { currentPage = (safePage + 1) % totalPages },
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (result.reports.isEmpty()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
                if (result.reports.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.integrity_tap_to_open_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider()
                    if (isEInk) {
                        val pageReports = result.reports.drop(safePage * perPage).take(perPage)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            pageReports.forEach { report ->
                                IntegrityReportRow(
                                    report = report,
                                    isEInk = true,
                                    onClick = { onOpenBook(report.uriString) },
                                )
                            }
                        }
                        if (totalPages > 1) {
                            Spacer(Modifier.height(2.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = { currentPage = (safePage - 1 + totalPages) % totalPages },
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Icon(Icons.Default.ChevronLeft, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Text(
                                    text = "${safePage + 1} / $totalPages",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                OutlinedButton(
                                    onClick = { currentPage = (safePage + 1) % totalPages },
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            result.reports.forEach { report ->
                                IntegrityReportRow(
                                    report = report,
                                    isEInk = false,
                                    onClick = { onOpenBook(report.uriString) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            EInkDismissButton(
                onClick = onDismiss,
                text = stringResource(R.string.action_close),
            )
        },
    )
}

@Composable
private fun IntegrityReportRow(
    report: IntegrityFileReport,
    isEInk: Boolean,
    onClick: () -> Unit,
) {
    val canOpenInEditor = report.issues.none { it.code == IntegrityIssueCode.CORRUPT_ARCHIVE }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isEInk) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = if (isEInk) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (canOpenInEditor) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = report.displayName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            report.issues.forEach { issue ->
                Text(
                    text = "• ${formatIntegrityIssue(issue)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isEInk) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun formatIntegrityIssue(issue: IntegrityIssue): String {
    val base = when (issue.code) {
        IntegrityIssueCode.CORRUPT_ARCHIVE -> stringResource(R.string.integrity_issue_corrupt_archive)
        IntegrityIssueCode.EMPTY_ARCHIVE -> stringResource(R.string.integrity_issue_empty_archive)
        IntegrityIssueCode.ZERO_BYTE_IMAGE -> stringResource(R.string.integrity_issue_zero_byte_image)
        IntegrityIssueCode.DUPLICATE_ENTRY -> stringResource(R.string.integrity_issue_duplicate_entry)
        IntegrityIssueCode.INVALID_COMIC_INFO_XML -> stringResource(R.string.integrity_issue_invalid_xml)
        IntegrityIssueCode.NESTED_OR_DUPLICATE_COMIC_INFO -> stringResource(R.string.integrity_issue_nested_xml)
        IntegrityIssueCode.PAGE_COUNT_MISMATCH -> stringResource(R.string.integrity_issue_page_mismatch)
        IntegrityIssueCode.CRC_OR_READ_ERROR -> stringResource(R.string.integrity_issue_crc_error)
        IntegrityIssueCode.CORRUPT_IMAGE -> stringResource(R.string.integrity_issue_corrupt_image)
    }
    val detail = issue.detail?.takeIf { it.isNotBlank() }
    return if (detail != null && issue.code != IntegrityIssueCode.CORRUPT_ARCHIVE) {
        "$base ($detail)"
    } else {
        base
    }
}
