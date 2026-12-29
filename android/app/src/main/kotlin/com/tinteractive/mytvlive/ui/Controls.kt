// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.tinteractive.mytvlive.quietly
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal fun isOk(k: Key) = k == Key.DirectionCenter || k == Key.Enter || k == Key.NumPadEnter

/**
 * Remote-safe click: fires on key-up, and only when the key-down was received here too, so the OK press that opened
 * a screen never "clicks" the item that gets the focus on it (as in MyTV).
 */
@Composable
fun Modifier.tvClick(onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    // [0] OK pressed here, [1] the press became a hold (OK held ~0.6 s, timed: some remotes send no repeats).
    val down = remember { booleanArrayOf(false, false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val timer = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val long by androidx.compose.runtime.rememberUpdatedState(onLongClick)
    return this
        .semantics(mergeDescendants = true) { role = Role.Button; onClick { onClick(); true } }
        .onKeyEvent { e ->
            // The Menu key does what holding OK does.
            if (e.key == Key.Menu && onLongClick != null) {
                if (e.type == KeyEventType.KeyUp) onLongClick()
                return@onKeyEvent true
            }
            if (!isOk(e.key)) return@onKeyEvent false
            when (e.type) {
                KeyEventType.KeyDown -> {
                    if (e.nativeKeyEvent.repeatCount == 0) {
                        down[0] = true
                        down[1] = false
                        timer[0]?.cancel()
                        if (onLongClick != null) {
                            timer[0] = scope.launch {
                                kotlinx.coroutines.delay(HOLD_MS)
                                if (down[0] && !down[1]) {
                                    down[1] = true
                                    long?.invoke()
                                }
                            }
                        }
                    } else if (e.nativeKeyEvent.isLongPress && down[0] && !down[1] && onLongClick != null) {
                        // The remote marks the hold itself: no need to wait for the timer.
                        timer[0]?.cancel()
                        down[1] = true
                        onLongClick()
                    }
                    true
                }
                KeyEventType.KeyUp -> {
                    timer[0]?.cancel()
                    if (down[0] && !down[1]) onClick()
                    down[0] = false
                    true
                }
                else -> false
            }
        }
}

/** OK held this long is a hold. */
internal const val HOLD_MS = 600L

/**
 * A focusable surface in MyTV's style: white with dark text when focused (slightly larger, with a shadow), a faint
 * glass row otherwise.
 */
@Composable
fun FocusRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    radius: Dp = 16.dp,
    focusRequester: FocusRequester? = null,
    idle: Color = Color.White.copy(alpha = 0.09f),
    /** Not yet possible: dimmed, and the focus passes it by. */
    enabled: Boolean = true,
    /** OK held (or Menu): a menu for this item. */
    onLongClick: (() -> Unit)? = null,
    content: @Composable RowScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.03f else 1f, tween(160), label = "focus")
    val active = focused && enabled
    Row(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else DISABLED_ALPHA }
            .shadow(if (active) 14.dp else 0.dp, RoundedCornerShape(radius), clip = false)
            .let { m -> focusRequester?.let { m.focusRequester(it) } ?: m }
            .onFocusChanged { focused = it.isFocused }
            .tvClick(onLongClick = onLongClick?.takeIf { enabled }) { if (enabled) onClick() }
            .focusable(enabled)
            .clip(RoundedCornerShape(radius))
            .background(if (active) Color.White else idle),
        verticalAlignment = Alignment.CenterVertically,
        content = { content(active) },
    )
}

private const val DISABLED_ALPHA = 0.35f

/** A choice with an icon, a name and one line of explanation (the welcome screen's tiles). */
@Composable
fun ChoiceRow(icon: String, title: String, sub: String, onClick: () -> Unit, focusRequester: FocusRequester? = null) {
    FocusRow(onClick, Modifier.fillMaxWidth(), focusRequester = focusRequester) { f ->
        Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(if (f) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) { LineIcon(icon, 24.dp, if (f) INK_ON_WHITE else Color.White) }
            Spacer(Modifier.width(18.dp))
            Column {
                BasicText(title, style = T.style(19, FontWeight.Medium, if (f) INK_ON_WHITE else T.white))
                BasicText(sub, style = T.style(15, color = if (f) INK_SUB else T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A pill button, optionally with an icon before the text. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    icon: String? = null,
) {
    FocusRow(onClick, modifier, radius = 26.dp, focusRequester = focusRequester, idle = Color.White.copy(alpha = 0.12f), enabled = enabled) { f ->
        Row(Modifier.padding(horizontal = 26.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.let { LineIcon(it, 20.dp, if (f) INK_ON_WHITE else T.white); Spacer(Modifier.width(10.dp)) }
            BasicText(text, style = T.style(18, FontWeight.Medium, if (f) INK_ON_WHITE else T.white))
        }
    }
}

/** A choice in a list (language): name, optional sub line, a check when it is the current one. */
@Composable
fun OptionRow(title: String, selected: Boolean, onClick: () -> Unit, focusRequester: FocusRequester? = null, sub: String? = null) {
    FocusRow(onClick, Modifier.fillMaxWidth(), focusRequester = focusRequester) { f ->
        Row(Modifier.padding(horizontal = 22.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(title, style = T.style(19, FontWeight.Medium, if (f) INK_ON_WHITE else T.white))
                sub?.let { BasicText(it, style = T.style(14, color = if (f) INK_SUB else T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (selected) LineIcon("check", 22.dp, if (f) INK_ON_WHITE else OK_GREEN)
        }
    }
}

/**
 * A text setting: a row with its name and value; OK opens the keyboard to edit it in place (moving through a form
 * never pops up the keyboard). Done, or Back, closes it again.
 */
@Composable
fun TextFieldRow(
    label: String,
    value: String,
    hint: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    focusRequester: FocusRequester? = null,
    /** Opens with the keyboard up (a search field: typing is why the screen was opened). */
    startEditing: Boolean = false,
    /** Every change while typing (results that follow the typing). */
    onType: ((String) -> Unit)? = null,
) {
    var editing by remember { mutableStateOf(startEditing) }
    // After editing the focus returns to the row (only then: on first show the screen decides where the focus goes).
    var refocus by remember { mutableStateOf(false) }
    val rowFocus = focusRequester ?: remember { FocusRequester() }
    if (!editing) {
        LaunchedEffect(refocus) { if (refocus) { refocus = false; quietly { rowFocus.requestFocus() } } }
        FocusRow({ editing = true }, modifier.fillMaxWidth(), focusRequester = rowFocus) { f ->
            Column(Modifier.padding(horizontal = 22.dp, vertical = 13.dp)) {
                BasicText(label, style = T.style(15, color = if (f) INK_SUB else T.dim))
                val shown = when {
                    value.isEmpty() -> hint
                    secret -> "•".repeat(value.length.coerceAtMost(MAX_DOTS))
                    else -> value
                }
                val color = when { f && value.isEmpty() -> INK_SUB; f -> INK_ON_WHITE; value.isEmpty() -> T.faint; else -> T.white }
                BasicText(shown, style = T.style(19, FontWeight.Medium, color), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    } else {
        val edit = remember { FocusRequester() }
        val keyboardCtl = LocalSoftwareKeyboardController.current
        var tf by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
        var hadFocus by remember { mutableStateOf(false) }
        fun close() { if (editing) { onChange(tf.text.trim()); editing = false; refocus = true } }
        Column(
            modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(horizontal = 22.dp, vertical = 13.dp)
                .onPreviewKeyEvent { e -> if (e.key == Key.Back && e.type == KeyEventType.KeyUp) { close(); true } else false },
        ) {
            BasicText(label, style = T.style(15, color = INK_SUB))
            BasicTextField(
                tf, { tf = it; onType?.invoke(it.text) },
                // Losing the focus (after having had it) also ends editing; the first, unfocused state does not.
                Modifier.fillMaxWidth().focusRequester(edit).onFocusChanged { if (it.isFocused) hadFocus = true else if (hadFocus) close() },
                textStyle = T.style(19, FontWeight.Medium, INK_ON_WHITE),
                singleLine = true,
                cursorBrush = SolidColor(INK_ON_WHITE),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onDone = { close() }),
            )
        }
        LaunchedEffect(Unit) { edit.requestFocus(); keyboardCtl?.show() }
    }
}

private const val MAX_DOTS = 16

/** Grey text on a white (focused) surface. */
internal val INK_SUB = Color(0xFF4A515B)

/** Space between the rows of a form or list. */
val ROW_GAP = Arrangement.spacedBy(10.dp)

/**
 * A slim scrollbar on the right of a lazy grid whenever its content does not fit (as MyTV's settings pages): a faint
 * track with a white thumb, sized and placed by how many items are on screen.
 */
fun Modifier.gridScrollBar(state: androidx.compose.foundation.lazy.grid.LazyGridState): Modifier = drawWithContent {
    drawContent()
    val info = state.layoutInfo
    val total = info.totalItemsCount
    val visible = info.visibleItemsInfo
    if (total == 0 || visible.isEmpty()) return@drawWithContent
    val first = visible.first().index
    val count = visible.size
    if (first == 0 && count >= total) return@drawWithContent
    val h = size.height
    val w = SCROLLBAR_WIDTH.toPx()
    val x = size.width - w
    val thumb = (h * count / total).coerceAtLeast(SCROLLBAR_MIN.toPx())
    val y = (h - thumb) * (first.toFloat() / (total - count).coerceAtLeast(1)).coerceIn(0f, 1f)
    drawRoundRect(Color.White.copy(alpha = 0.12f), Offset(x, 0f), Size(w, h), CornerRadius(w / 2))
    drawRoundRect(Color.White.copy(alpha = 0.75f), Offset(x, y), Size(w, thumb), CornerRadius(w / 2))
}

private val SCROLLBAR_WIDTH = 4.dp
private val SCROLLBAR_MIN = 28.dp
