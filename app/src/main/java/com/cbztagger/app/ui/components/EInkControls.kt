package com.cbztagger.app.ui.components

import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.cbztagger.app.R
import com.cbztagger.app.ui.theme.LocalEInkMode
import kotlin.math.abs

@Composable
fun eInkCardBorder(isEInk: Boolean, selected: Boolean = false): BorderStroke? =
    if (isEInk) BorderStroke(if (selected) 2.5.dp else 1.dp, MaterialTheme.colorScheme.outline) else null

@Composable
fun eInkSurfaceColor(
    isEInk: Boolean,
    normalColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
): Color = if (isEInk) MaterialTheme.colorScheme.surface else normalColor

@Composable
fun eInkPrimaryButtonColors(isEInk: Boolean): ButtonColors = if (isEInk) {
    ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        disabledContainerColor = MaterialTheme.colorScheme.primary,
        disabledContentColor = MaterialTheme.colorScheme.onPrimary,
    )
} else {
    ButtonDefaults.buttonColors()
}

/**
 * Dismiss/Cancel/Close button: renders as a bordered OutlinedButton in E-Ink mode
 * and a standard TextButton in normal mode.
 */
@Composable
fun EInkDismissButton(
    onClick: () -> Unit,
    text: String,
    modifier: Modifier = Modifier,
) {
    if (LocalEInkMode.current) {
        OutlinedButton(
            onClick = onClick,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = modifier,
        ) {
            Text(text)
        }
    } else {
        TextButton(onClick = onClick, modifier = modifier) {
            Text(text)
        }
    }
}

/**
 * Strips Android's dialog enter/exit window animations and background dim scrim when E-Ink mode is active.
 * Call inside any AlertDialog or Dialog content lambda.
 */
@Composable
fun DisableDialogWindowAnimationsIfEInk() {
    if (!LocalEInkMode.current) return
    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
        dialogWindow?.setWindowAnimations(0)
        dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialogWindow?.setDimAmount(0f)
    }
}

/**
 * Drop-in replacement for Material 3 AlertDialog that renders with a crisp border,
 * zero elevation/shadow, zero dim scrim, and zero enter/exit animation in E-Ink mode.
 */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
) {
    if (!LocalEInkMode.current) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            title = title,
            text = text,
            properties = properties,
        )
        return
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        DisableDialogWindowAnimationsIfEInk()
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                if (title != null) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                        ProvideTextStyle(MaterialTheme.typography.headlineSmall) {
                            title()
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                if (text != null) {
                    Box(modifier = Modifier.weight(1f, fill = false)) {
                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                            ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                                text()
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (dismissButton != null) {
                        dismissButton()
                        Spacer(Modifier.width(8.dp))
                    }
                    confirmButton()
                }
            }
        }
    }
}

/**
 * Instant, non-animated monochrome option picker dialog for E-Ink mode
 * (replaces Compose DropdownMenu's built-in scale/fade animation).
 */
@Composable
fun <T> EInkOptionPickerDialog(
    title: String,
    options: List<T>,
    selectedOption: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        DisableDialogWindowAnimationsIfEInk()
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                options.forEachIndexed { idx, option ->
                    val isSelected = option == selectedOption
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                onSelect(option)
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = optionLabel(option),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (idx < options.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    }
                }
            }
        }
    }
}

/**
 * Stack-based dispatcher for E-Ink hardware page-turn keys (volume, PageUp/Down, D-Pad).
 * The most recently registered active handler (e.g. a full-screen preview overlay) takes priority.
 */
class EInkPageTurnDispatcher {
    internal class Entry(
        val onPrev: () -> Unit,
        val onNext: () -> Unit,
    )

    private val stack = mutableListOf<Entry>()

    val hasActiveHandler: Boolean
        get() = stack.isNotEmpty()

    internal fun push(entry: Entry) {
        stack.add(entry)
    }

    internal fun remove(entry: Entry) {
        stack.remove(entry)
    }

    fun dispatchPrev(): Boolean {
        val top = stack.lastOrNull() ?: return false
        top.onPrev()
        return true
    }

    fun dispatchNext(): Boolean {
        val top = stack.lastOrNull() ?: return false
        top.onNext()
        return true
    }
}

val LocalEInkPageTurnDispatcher = staticCompositionLocalOf<EInkPageTurnDispatcher?> { null }

/**
 * Registers hardware page-turn callbacks while [enabled] is true and this composable is in composition.
 */
@Composable
fun EInkHardwarePageTurnHandler(
    enabled: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val dispatcher = LocalEInkPageTurnDispatcher.current ?: return
    val currentPrev by rememberUpdatedState(onPrev)
    val currentNext by rememberUpdatedState(onNext)
    DisposableEffect(dispatcher, enabled) {
        if (!enabled) {
            onDispose { }
        } else {
            val entry = EInkPageTurnDispatcher.Entry(
                onPrev = { currentPrev() },
                onNext = { currentNext() },
            )
            dispatcher.push(entry)
            onDispose {
                dispatcher.remove(entry)
            }
        }
    }
}

/**
 * Detects horizontal or vertical swipes (>= 60dp) in E-Ink mode without interfering with child taps
 * or already-consumed horizontal scrolls (such as badge strips).
 * Swipe left or up -> [onNext]; swipe right or down -> [onPrev].
 */
fun Modifier.eInkPageSwipe(
    enabled: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
): Modifier = composed {
    if (!enabled) return@composed this
    val currentPrev by rememberUpdatedState(onPrev)
    val currentNext by rememberUpdatedState(onNext)
    val thresholdPx = with(LocalDensity.current) { 60.dp.toPx() }
    this.pointerInput(thresholdPx) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val pointerId = down.id
            var lastPos = down.position
            var totalX = 0f
            var totalY = 0f
            var multiTouch = false
            var childConsumedDrag = false

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                if (event.changes.count { it.pressed } > 1) {
                    multiTouch = true
                }
                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                if (!change.pressed) {
                    if (!multiTouch && !childConsumedDrag) {
                        val absX = abs(totalX)
                        val absY = abs(totalY)
                        if (absX >= thresholdPx || absY >= thresholdPx) {
                            if (absX >= absY) {
                                if (totalX < 0f) currentNext() else currentPrev()
                            } else {
                                if (totalY < 0f) currentNext() else currentPrev()
                            }
                        }
                    }
                    break
                }
                if (change.isConsumed) {
                    childConsumedDrag = true
                }
                val delta = change.position - lastPos
                lastPos = change.position
                if (!childConsumedDrag) {
                    totalX += delta.x
                    totalY += delta.y
                    if (!multiTouch && (abs(totalX) >= thresholdPx || abs(totalY) >= thresholdPx)) {
                        change.consume()
                    }
                }
            }
        }
    }
}

/**
 * E-reader style discrete page navigation bar (Prev / "X / Y" / Next) for E-Ink mode.
 */
@Composable
fun EInkPagerBar(
    currentPage: Int,
    totalPages: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectPage: ((Int) -> Unit)? = null,
) {
    val safeTotal = totalPages.coerceAtLeast(1)
    val safePage = currentPage.coerceIn(0, safeTotal - 1)
    val canTurn = safeTotal > 1
    var showJumpDialog by remember { mutableStateOf(false) }
    var jumpInput by remember { mutableStateOf("") }
    EInkHardwarePageTurnHandler(
        enabled = LocalEInkMode.current && canTurn && !showJumpDialog,
        onPrev = onPrev,
        onNext = onNext,
    )
    val outlineColor = MaterialTheme.colorScheme.outline
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 1.dp, color = outlineColor)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onPrev,
                    enabled = canTurn,
                    border = BorderStroke(1.dp, if (canTurn) outlineColor else outlineColor.copy(alpha = 0.3f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.eink_pager_prev), maxLines = 1)
                }
                if (canTurn && onSelectPage != null) {
                    OutlinedButton(
                        onClick = {
                            jumpInput = ""
                            showJumpDialog = true
                        },
                        border = BorderStroke(1.dp, outlineColor),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "${safePage + 1} / $safeTotal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                } else {
                    Text(
                        text = "${safePage + 1} / $safeTotal",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                OutlinedButton(
                    onClick = onNext,
                    enabled = canTurn,
                    border = BorderStroke(
                        1.dp,
                        if (canTurn) outlineColor else outlineColor.copy(alpha = 0.3f),
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(R.string.eink_pager_next), maxLines = 1)
                    Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    if (showJumpDialog && onSelectPage != null) {
        val parsedPage = jumpInput.toIntOrNull()
        val isValid = parsedPage != null && parsedPage in 1..safeTotal
        val submitJump = {
            if (isValid && parsedPage != null) {
                onSelectPage(parsedPage - 1)
                showJumpDialog = false
            }
        }
        AppAlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text(stringResource(R.string.eink_pager_jump_title)) },
            text = {
                OutlinedTextField(
                    value = jumpInput,
                    onValueChange = { raw -> jumpInput = raw.filter { it.isDigit() } },
                    label = { Text(stringResource(R.string.eink_pager_jump_hint, safeTotal)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = { submitJump() },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = submitJump,
                    enabled = isValid,
                ) {
                    Text(stringResource(R.string.eink_pager_jump_go), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                EInkDismissButton(
                    onClick = { showJumpDialog = false },
                    text = stringResource(R.string.action_cancel),
                )
            },
        )
    }
}
