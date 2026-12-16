package com.cbztagger.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cbztagger.app.R
import com.cbztagger.app.ui.theme.LocalEInkMode
import kotlin.math.roundToInt

/**
 * 1) Equal-sized segmented toggle between "기존 유지" (-1) and "압축" (0..9)
 * 2) When "압축" is selected, shows an integer 0..9 Slider with a paragraph description underneath
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZipCompressionControl(
    level: Int,
    onLevelChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    initialSliderLevel: Int = 6,
    skipInefficientCompression: Boolean = false,
    onSkipInefficientCompressionChange: ((Boolean) -> Unit)? = null,
) {
    val isCompressMode = level >= 0
    var lastSliderLevel by remember(initialSliderLevel) {
        mutableIntStateOf(if (level in 0..9) level else initialSliderLevel.coerceIn(0, 9))
    }

    LaunchedEffect(level) {
        if (level in 0..9) {
            lastSliderLevel = level
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.zip_section_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (isCompressMode) {
                    stringResource(R.string.zip_level_value, level.coerceIn(0, 9))
                } else {
                    stringResource(R.string.zip_mode_keep)
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Spacer(Modifier.height(8.dp))

        val isEInk = LocalEInkMode.current
        if (isEInk) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isCompressMode) {
                    Button(
                        onClick = { onLevelChange(-1) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).height(40.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.zip_mode_keep),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = { onLevelChange(lastSliderLevel) },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).height(40.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.zip_mode_compress),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = { onLevelChange(-1) },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).height(40.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.zip_mode_keep),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = { onLevelChange(lastSliderLevel) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).height(40.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.zip_mode_compress),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth(),
            ) {
                SegmentedButton(
                    selected = !isCompressMode,
                    onClick = { onLevelChange(-1) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.height(40.dp),
                ) {
                    Text(
                        text = stringResource(R.string.zip_mode_keep),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SegmentedButton(
                    selected = isCompressMode,
                    onClick = { onLevelChange(lastSliderLevel) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.height(40.dp),
                ) {
                    Text(
                        text = stringResource(R.string.zip_mode_compress),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (isEInk) {
            if (isCompressMode) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(8.dp))
                    ZipCompressionSlider(
                        level = if (level in 0..9) level else lastSliderLevel,
                        onLevelChange = { newLevel ->
                            lastSliderLevel = newLevel
                            onLevelChange(newLevel)
                        },
                        showHeader = false,
                        skipInefficientCompression = skipInefficientCompression,
                        onSkipInefficientCompressionChange = onSkipInefficientCompressionChange,
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.zip_keep_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            AnimatedContent(
                targetState = isCompressMode,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(220)) + expandVertically(animationSpec = tween(220), expandFrom = Alignment.Top))
                        .togetherWith(
                            fadeOut(animationSpec = tween(160)) + shrinkVertically(animationSpec = tween(200), shrinkTowards = Alignment.Top),
                        )
                        .using(SizeTransform(clip = true))
                },
                label = "zip_compression_mode",
            ) { compress ->
                if (compress) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(6.dp))
                        ZipCompressionSlider(
                            level = if (level in 0..9) level else lastSliderLevel,
                            onLevelChange = { newLevel ->
                                lastSliderLevel = newLevel
                                onLevelChange(newLevel)
                            },
                            showHeader = false,
                            skipInefficientCompression = skipInefficientCompression,
                            onSkipInefficientCompressionChange = onSkipInefficientCompressionChange,
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.zip_keep_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Integer 0..9 slider for ZIP compression level (0 = Store, 1..9 = Deflate)
 * with a concise explanation paragraph below.
 */
@Composable
fun ZipCompressionSlider(
    level: Int,
    onLevelChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true,
    skipInefficientCompression: Boolean = false,
    onSkipInefficientCompressionChange: ((Boolean) -> Unit)? = null,
) {
    val clamped = level.coerceIn(0, 9)
    val isEInk = LocalEInkMode.current

    Column(modifier = modifier.fillMaxWidth()) {
        if (showHeader) {
            Text(
                text = stringResource(R.string.zip_level_value, clamped),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (isEInk) {
            val outlineColor = MaterialTheme.colorScheme.outline
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { if (clamped > 0) onLevelChange(clamped - 1) },
                    enabled = clamped > 0,
                    border = BorderStroke(1.dp, if (clamped > 0) outlineColor else outlineColor.copy(alpha = 0.3f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = "$clamped / 9",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = { if (clamped < 9) onLevelChange(clamped + 1) },
                    enabled = clamped < 9,
                    border = BorderStroke(1.dp, if (clamped < 9) outlineColor else outlineColor.copy(alpha = 0.3f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(0, 1, 6, 9).forEach { preset ->
                    val selected = clamped == preset
                    if (selected) {
                        Button(
                            onClick = { onLevelChange(preset) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).widthIn(min = 0.dp),
                        ) {
                            Text(preset.toString(), maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onLevelChange(preset) },
                            border = BorderStroke(1.dp, outlineColor),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).widthIn(min = 0.dp),
                        ) {
                            Text(preset.toString(), maxLines = 1)
                        }
                    }
                }
            }
        } else {
            Slider(
                value = clamped.toFloat(),
                onValueChange = { raw ->
                    val snapped = raw.roundToInt().coerceIn(0, 9)
                    if (snapped != clamped) {
                        onLevelChange(snapped)
                    }
                },
                valueRange = 0f..9f,
                steps = 8, // Interior ticks 1..8 -> exact integer snaps 0..9
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "0",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "9",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.zip_slider_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onSkipInefficientCompressionChange != null) {
            val toggleEnabled = clamped > 0
            Spacer(Modifier.height(10.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.zip_skip_inefficient_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (toggleEnabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        },
                    )
                    Text(
                        text = stringResource(R.string.zip_skip_inefficient_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (toggleEnabled) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                        },
                    )
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = skipInefficientCompression,
                    onCheckedChange = onSkipInefficientCompressionChange,
                    enabled = toggleEnabled,
                )
            }
        }
    }
}
