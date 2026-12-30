// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import android.view.KeyEvent as AndroidKey
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinteractive.mytvlive.GuideMath
import com.tinteractive.mytvlive.R
import com.tinteractive.mytvlive.WatchState
import com.tinteractive.mytvlive.WatchState.GuideKey
import com.tinteractive.mytvlive.WatchState.GuidePick
import com.tinteractive.mytvlive.data.Lineup
import com.tinteractive.mytvlive.data.Programme
import com.tinteractive.mytvlive.quietly
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Where the picture plays while the guide is open (the watch screen moves its video view there). */
internal val GUIDE_SIDE = SAFE_X
internal val GUIDE_TOP = 29.dp
internal val GUIDE_VIDEO_W = 264.dp
internal val GUIDE_VIDEO_H = 149.dp

private val CHANNEL_W = 175.dp
private val ROW_H = 44.dp
/** A little higher for larger text: half as much as the text grows, for there is room to spare. */
private val rowHeight get() = (ROW_H + ROW_H.withText) / 2
private val GRID_ROW_GAP = 3.dp
private val CELL_GAP = 3.dp
private const val ROWS_ABOVE = 2

/**
 * The TV guide (Back while watching), full screen: the focused programme's details at the top with the picture
 * playing in a window beside them; a toolbar (day, group, to now); the grid of channels against two hours of time,
 * with a red line at now, earlier programmes dimmed and marked ↺ where they can be watched back.
 *
 * The grid is one focus target that moves a highlight (the state lives in [WatchState]): that stays smooth on a slow
 * TV with thousands of channels, where a focusable view per programme would not.
 */
@Composable
fun GuideScreen(w: WatchState) {
    val focus = remember { FocusRequester() }
    val rows = rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val ok = remember { GuideOk(w, scope) }
    Box(
        Modifier.fillMaxSize()
            .focusRequester(focus)
            .onKeyEvent { e -> ok.key(e) || guideKeyEvent(w, e, (rows.layoutInfo.visibleItemsInfo.size - 1).coerceAtLeast(1)) }
            .focusable(),
    ) {
        // The background, with a hole where the picture plays (the video view lies under the screen).
        Canvas(Modifier.fillMaxSize()) {
            drawRect(SCREEN_BG)
            drawRoundRect(
                Color.Transparent,
                topLeft = Offset(size.width - (GUIDE_SIDE + GUIDE_VIDEO_W).toPx(), GUIDE_TOP.toPx()),
                size = Size(GUIDE_VIDEO_W.toPx(), GUIDE_VIDEO_H.toPx()),
                cornerRadius = CornerRadius(14.dp.toPx()),
                blendMode = BlendMode.Clear,
            )
        }
        Column(Modifier.fillMaxSize().padding(start = GUIDE_SIDE, end = GUIDE_SIDE, top = GUIDE_TOP, bottom = 23.dp)) {
            Row(Modifier.fillMaxWidth().height(GUIDE_VIDEO_H)) {
                Details(w, Modifier.weight(1f).fillMaxHeight())
                Spacer(Modifier.width(GUIDE_VIDEO_W + 28.dp))
            }
            Toolbar(w)
            Grid(w, rows, Modifier.weight(1f).fillMaxWidth())
        }
        if (w.guidePick != GuidePick.NONE) Picker(w)
    }
    LaunchedEffect(w.asking) {
        if (w.asking) return@LaunchedEffect
        awaitFrame()
        quietly { focus.requestFocus() }
    }
    // A new list of channels (opening, another group) opens on the row in focus; after that it scrolls only as far as
    // needed to keep that row in view.
    val shownRows = remember { arrayOfNulls<List<Lineup.Entry>>(1) }
    LaunchedEffect(w.guideRows, w.guideRow) {
        if (shownRows[0] !== w.guideRows) {
            shownRows[0] = w.guideRows
            rows.scrollToItem((w.guideRow - ROWS_ABOVE).coerceAtLeast(0))
        } else {
            rows.keepInView(w.guideRow)
        }
    }
}

/**
 * OK on a programme that can be watched later: held, its menu; a short press does what OK does, on letting go. On
 * anything else OK works at once, as the other keys.
 */
private class GuideOk(private val w: WatchState, private val scope: kotlinx.coroutines.CoroutineScope) {
    private var down = false
    private var timer: kotlinx.coroutines.Job? = null

    /** True when the key was dealt with here. */
    fun key(e: KeyEvent): Boolean {
        if (!isOk(e.key)) return false
        val n = e.nativeKeyEvent
        if (e.type == KeyEventType.KeyDown && n.repeatCount == 0) {
            timer?.cancel()
            down = w.guideSavable() != null
            if (down) timer = scope.launch { delay(HOLD_MS); held() }
            return down
        }
        val was = down
        // Some remotes mark the hold themselves: no need to wait for the timer.
        if (was && e.type == KeyEventType.KeyDown && n.isLongPress) held()
        if (was && e.type == KeyEventType.KeyUp) {
            timer?.cancel()
            down = false
            w.guideKey(GuideKey.OK, 1, false)
        }
        return was
    }

    private fun held() {
        if (!down) return
        timer?.cancel()
        down = false
        w.guideSavable()?.let { (e, p) -> w.askProgramme(e, p) }
    }
}

/**
 * The remote's keys in the guide; digits go to a channel number. Back is handled by the watch screen (it closes a
 * list first, then the guide).
 */
private fun guideKeyEvent(w: WatchState, e: KeyEvent, page: Int): Boolean {
    val n = e.nativeKeyEvent
    val k = when (n.keyCode) {
        AndroidKey.KEYCODE_DPAD_UP -> GuideKey.UP
        AndroidKey.KEYCODE_DPAD_DOWN -> GuideKey.DOWN
        AndroidKey.KEYCODE_DPAD_LEFT -> GuideKey.LEFT
        AndroidKey.KEYCODE_DPAD_RIGHT -> GuideKey.RIGHT
        AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER -> GuideKey.OK
        AndroidKey.KEYCODE_CHANNEL_DOWN, AndroidKey.KEYCODE_PAGE_UP -> GuideKey.PAGE_UP
        AndroidKey.KEYCODE_CHANNEL_UP, AndroidKey.KEYCODE_PAGE_DOWN -> GuideKey.PAGE_DOWN
        AndroidKey.KEYCODE_PROG_RED -> GuideKey.DAY_BACK
        AndroidKey.KEYCODE_PROG_GREEN -> GuideKey.DAY_FORWARD
        AndroidKey.KEYCODE_PROG_YELLOW -> GuideKey.NOW
        AndroidKey.KEYCODE_PROG_BLUE -> GuideKey.GROUP
        AndroidKey.KEYCODE_MENU -> GuideKey.MENU
        in AndroidKey.KEYCODE_0..AndroidKey.KEYCODE_9 -> {
            if (e.type == KeyEventType.KeyDown && n.repeatCount == 0) w.guideDigit(n.keyCode - AndroidKey.KEYCODE_0)
            return true
        }
        else -> return false
    }
    if (e.type == KeyEventType.KeyDown) w.guideKey(k, page, n.repeatCount > 0)
    return true
}

/**
 * Scrolls as little as possible so item [i] is wholly in view. A row further is scrolled, not jumped to: then the list
 * makes the next row ready between two frames, which keeps a held key smooth.
 */
internal suspend fun LazyListState.keepInView(i: Int) {
    val info = layoutInfo
    val whole = info.visibleItemsInfo.filter { it.offset >= 0 && it.offset + it.size <= info.viewportEndOffset }
    val first = whole.firstOrNull()?.index ?: firstVisibleItemIndex
    val last = whole.lastOrNull()?.index ?: first
    if (i in first..last) return
    val top = if (i < first) i else (i - (last - first)).coerceAtLeast(0)
    val seen = info.visibleItemsInfo
    val by = seen.firstOrNull { it.index == top }?.offset
        ?: seen.firstOrNull()?.takeIf { it.index == top + 1 }?.let { it.offset - it.size - info.mainAxisItemSpacing }
    if (by == null) return scrollToItem(top)
    scrollBy(by.toFloat())
    // The row above had another height (at the end of the list it cannot come to the top).
    if (canScrollForward && (firstVisibleItemIndex != top || firstVisibleItemScrollOffset != 0)) scrollToItem(top)
}

/** The focused programme: channel, day, times and whether it is over; title, description, and what OK does. */
@Composable
private fun Details(w: WatchState, modifier: Modifier) {
    val e = w.guideRows.getOrNull(w.guideRow)
    val p = e?.let { GuideMath.programmeAt(w.programmesOf(it), w.guideAt) }
    val now = w.clock
    val locale = LocalConfiguration.current.locales[0]
    Column(modifier.padding(top = 6.dp)) {
        if (e != null) {
            val state = when {
                p == null -> null
                p.stop <= now -> stringResource(R.string.guide_ended)
                p.start <= now -> stringResource(R.string.now_label)
                else -> stringResource(R.string.guide_later)
            }
            val time = p?.let { dayName(Instant.ofEpochMilli(it.start).atZone(ZoneId.systemDefault()).toLocalDate()) + "  " + clock(it.start) + "–" + clock(it.stop) }
            BasicText(listOfNotNull(e.name, time, state, p?.genre?.takeIf { it.isNotEmpty() }).joinToString("  ·  ").uppercase(locale),
                style = T.ui(11, color = T.faint).copy(letterSpacing = 0.6.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(p?.title ?: stringResource(R.string.guide_no_programmes), Modifier.padding(top = 4.dp),
                style = T.ui(24, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p != null && p.desc.isNotEmpty()) {
                BasicText(p.desc, Modifier.padding(top = 4.dp), style = T.ui(12, color = T.soft(0.72f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Day, group and "To now"; Up on the first row of the grid comes here, Down goes back. */
@Composable
private fun Toolbar(w: WatchState) {
    // What OK does on the programme in focus (watch back, or watch), with the other keys.
    val e = w.guideRows.getOrNull(w.guideRow)
    val p = e?.let { GuideMath.programmeAt(w.programmesOf(it), w.guideAt) }
    val back = e != null && p != null && p.stop <= w.clock && w.canCatchUp(e, p)
    val later = e != null && p != null && p.start > w.clock
    val reminded = later && w.hasReminder(e, p)
    val followed = later && w.followOf(e, p) != null
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        // The day in view, then what each button does, with its colour key (most TV remotes have them); ▲ from the top
        // channel reaches the buttons too.
        val today = LocalDate.now().plusDays(w.guideDay().toLong())
        BasicText(dayName(today), Modifier.padding(end = 6.dp), style = T.ui(16, FontWeight.Bold), maxLines = 1)
        Chip(null, "‹ " + dayName(today.minusDays(1)), w.guideTool == 0, listOf(KEY_RED))
        Chip(null, dayName(today.plusDays(1)) + " ›", w.guideTool == 1, listOf(KEY_GREEN))
        Chip(if (w.guideGroup == WatchState.FAVOURITES) "star" else "list", groupLabel(w, w.guideGroup), w.guideTool == 2, listOf(KEY_BLUE))
        Chip(null, stringResource(R.string.guide_to_now), w.guideTool == 3, listOf(KEY_YELLOW))
        Spacer(Modifier.weight(1f))
        KeyHints(
            listOfNotNull(
                "OK" to stringResource(when {
                    followed -> R.string.follow_stop
                    reminded -> R.string.remind_remove
                    later -> R.string.remind_me
                    back -> R.string.hint_watch_back
                    else -> R.string.hint_watch
                }),
                // With larger text there is no room for it (the list of a channel's programmes says it too).
                if (!Look.large && e != null && p != null && w.canSave(e, p)) stringResource(R.string.hint_ok_long) to stringResource(R.string.group_later) else null,
            ),
        )
    }
}

private val KEY_RED = Color(0xFFE5483F)
private val KEY_GREEN = Color(0xFF3DBB5B)
private val KEY_YELLOW = Color(0xFFF2C230)
private val KEY_BLUE = Color(0xFF3D7FE0)

@Composable
private fun Chip(icon: String?, text: String, focused: Boolean, keys: List<Color> = emptyList()) {
    val color = if (focused) INK_ON_WHITE else T.white
    Row(
        Modifier.clip(RoundedCornerShape(19.dp)).background(if (focused) Color.White else Color.White.copy(alpha = 0.10f))
            .padding(horizontal = 11.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        keys.forEach { k ->
            Box(Modifier.padding(end = 4.dp).size(9.dp).clip(androidx.compose.foundation.shape.CircleShape).background(k))
        }
        if (keys.isNotEmpty()) Spacer(Modifier.width(4.dp))
        icon?.let {
            LineIcon(it, 12.dp, color)
            Spacer(Modifier.width(6.dp))
        }
        BasicText(text, Modifier.widthIn(max = 240.dp), style = T.ui(11, FontWeight.Medium, color), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The time ruler, the channels with their programmes, and the line at now. */
@Composable
private fun Grid(w: WatchState, state: LazyListState, modifier: Modifier) {
    val start = w.guideStart
    val end = start + GuideMath.SPAN
    val inGrid = w.guideTool < 0 && w.guidePick == GuidePick.NONE
    val emptyText = stringResource(if (w.guide == null && w.guideLoading) R.string.guide_loading else R.string.guide_no_programmes)
    Column(modifier) {
        Row(Modifier.fillMaxWidth().height(21.dp.withText)) {
            Spacer(Modifier.width(CHANNEL_W + CELL_GAP))
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                for (i in 0 until 4) {
                    BasicText(clock(start + i * GuideMath.HALF_HOUR), Modifier.offset(x = maxWidth * (i / 4f) + 4.dp),
                        style = T.ui(10, color = T.faint), maxLines = 1)
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (w.guideRows.isEmpty()) {
                BasicText(stringResource(R.string.channels_loading), Modifier.padding(8.dp), style = T.ui(16, color = T.dim))
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = state, userScrollEnabled = false, verticalArrangement = Arrangement.spacedBy(GRID_ROW_GAP)) {
                    itemsIndexed(w.guideRows, key = { _, e -> e.id }) { i, e ->
                        GuideRow(w, e, inGrid && i == w.guideRow, start, end, emptyText)
                    }
                }
            }
            val now = w.clock
            if (now in start until end) {
                BoxWithConstraints(Modifier.fillMaxSize().padding(start = CHANNEL_W + CELL_GAP)) {
                    Box(Modifier.offset(x = maxWidth * ((now - start).toFloat() / GuideMath.SPAN) - 1.dp).width(2.dp).fillMaxHeight().background(LIVE_RED))
                }
            }
        }
    }
}

@Composable
private fun GuideRow(w: WatchState, e: Lineup.Entry, focused: Boolean, start: Long, end: Long, emptyText: String) {
    Row(Modifier.fillMaxWidth().height(rowHeight)) {
        Row(
            Modifier.width(CHANNEL_W).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                .background(if (focused) Color.White.copy(alpha = 0.14f) else Color.Transparent).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChannelTile(w.logos, e, 34.dp)
            BasicText(e.name, Modifier.padding(start = 9.dp).weight(1f, fill = false), style = T.ui(12, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (w.lock.isLocked(e)) LineIcon("lock", 11.dp, T.dim, Modifier.padding(start = 5.dp))
        }
        Spacer(Modifier.width(CELL_GAP))
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            val list = w.programmesOf(e)
            val shown = GuideMath.visible(list, start, end)
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.04f)).padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart) {
                    BasicText(emptyText, style = T.ui(11, color = T.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val at = if (focused) GuideMath.programmeAt(list, w.guideAt) else null
            val span = GuideMath.SPAN.toFloat()
            shown.forEach { p ->
                val from = maxOf(p.start, start)
                val to = minOf(p.stop, end)
                val width = (maxWidth * ((to - from) / span) - CELL_GAP).coerceAtLeast(1.dp)
                ProgrammeCell(
                    p, w.clock, archive = p.stop <= w.clock && w.canCatchUp(e, p), reminder = p.start > w.clock && w.hasReminder(e, p),
                    saved = w.later.has(e, p),
                    focused = p == at, roomy = width > 36.dp,
                    modifier = Modifier.offset(x = maxWidth * ((from - start) / span)).width(width).fillMaxHeight(),
                )
            }
        }
    }
}

/** One programme in the grid: on now a little lighter, earlier ones dimmed (↺ where the archive has them). */
@Composable
private fun ProgrammeCell(p: Programme, time: Long, archive: Boolean, reminder: Boolean, saved: Boolean, focused: Boolean, roomy: Boolean, modifier: Modifier) {
    val past = p.stop <= time
    val on = !past && p.start <= time
    val bg = when {
        focused -> Color.White
        on -> Color.White.copy(alpha = 0.14f)
        past -> Color.White.copy(alpha = 0.04f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    Row(modifier.clip(RoundedCornerShape(7.dp)).background(bg).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (roomy) {
            Column(Modifier.weight(1f)) {
                BasicText(p.title, style = T.ui(11, FontWeight.Medium, if (focused) INK_ON_WHITE else if (past) T.dim else T.white),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(clock(p.start), style = T.ui(9, color = if (focused) INK_SUB else T.faint), maxLines = 1)
            }
            if (archive) LineIcon("refresh", 11.dp, if (focused) CATCH_UP_ON_WHITE else CATCH_UP)
            if (reminder) LineIcon("bell", 11.dp, if (focused) INK_ON_WHITE else T.white)
            if (saved) LineIcon("bookmark", 11.dp, if (focused) INK_ON_WHITE else T.white)
        }
    }
}

/** The days or the groups to choose from (toolbar, or the blue key), under the toolbar; the one shown has a check. */
@Composable
private fun Picker(w: WatchState) {
    val state = rememberLazyListState()
    val days = w.guidePick == GuidePick.DAY
    val today = LocalDate.now()
    val labels = if (days) w.guideDays.map { dayName(today.plusDays(it.toLong())) } else w.guideGroups.map { groupLabel(w, it) }
    val selected = if (days) w.guideDays.indexOf(w.guideDay()) else w.guideGroups.indexOf(w.guideGroup)
    // A panel on the left over the guide, as the channel list's groups: the title, then the choices.
    Box(Modifier.fillMaxSize().padding(start = SAFE_X, top = 29.dp, bottom = 29.dp)) {
        Box(Modifier.width(380.dp).fillMaxHeight().shadow(18.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(TILE_DARK)) {
            Column(Modifier.fillMaxSize().padding(15.dp)) {
            BasicText(stringResource(if (days) R.string.guide_pick_day else R.string.guide_pick_group), Modifier.padding(start = 8.dp, bottom = 10.dp),
                style = T.ui(16, FontWeight.Bold), maxLines = 1)
            LazyColumn(state = state, userScrollEnabled = false) {
                itemsIndexed(labels) { i, label ->
                    val f = i == w.guidePickIndex
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (f) Color.White else Color.Transparent)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(label, Modifier.weight(1f), style = T.ui(15, FontWeight.Medium, if (f) INK_ON_WHITE else T.white),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (i == selected) LineIcon("check", 16.dp, if (f) INK_ON_WHITE else OK_GREEN)
                    }
                }
            }
            }
        }
    }
    LaunchedEffect(w.guidePick) { state.scrollToItem((w.guidePickIndex - ROWS_ABOVE).coerceAtLeast(0)) }
    LaunchedEffect(w.guidePickIndex) { state.keepInView(w.guidePickIndex) }
}
