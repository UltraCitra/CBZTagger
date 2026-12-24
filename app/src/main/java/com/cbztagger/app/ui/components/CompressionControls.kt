package com.cbztagger.app.ui.components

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cbztagger.app.R
import com.cbztagger.app.ui.theme.LocalEInkMode
import kotlin.math.roundToInt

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
                AppSwitch(
                    checked = skipInefficientCompression,
                    onCheckedChange = onSkipInefficientCompressionChange,
                    enabled = toggleEnabled,
                )
            }
        }
    }
}
