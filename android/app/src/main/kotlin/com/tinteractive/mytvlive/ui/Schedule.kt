// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinteractive.mytvlive.R
import com.tinteractive.mytvlive.WatchState
import com.tinteractive.mytvlive.WatchState.Overlay
import com.tinteractive.mytvlive.data.Lineup
import com.tinteractive.mytvlive.data.Programme
import com.tinteractive.mytvlive.quietly
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A channel's programmes (channel list → Right), where the channel list was: earlier ones first (watchable from the
 * archive where the channel allows, marked ↺), the one on now, then later ones. Opens on "Now". OK on an earlier
 * programme plays it from the archive; on the one on now: live. OK held: its menu ([ProgrammeMenu]). The header shows the day
 * in focus and the one before it.
 */
@Composable
fun ScheduleList(w: WatchState) {
    val e = w.scheduleFor ?: return
    val list = remember(e, w.guide, w.lock.open) { w.scheduleOf(e) }
    val nowIndex = list.indexOfFirst { it.stop > w.clock }.coerceAtLeast(0)
    val focus = remember { FocusRequester() }
    // The programme whose menu or reminder was asked for: the focus returns to it after the question.
    var askedFor by remember { mutableStateOf<Programme?>(null) }
    val asked = remember { FocusRequester() }
    LaunchedEffect(w.followAsk, w.programmeMenu) {
        val p = (w.followAsk ?: w.programmeMenu)?.second
        if (p != null) askedFor = p
        else if (askedFor != null) {
            awaitFrame()
            quietly { asked.requestFocus() }
        }
    }
    val state = rememberLazyListState()
    val zone = ZoneId.systemDefault()
    // Left goes back to the channel list (Right came here); earlier and later days are in the list itself.
    Box(
        Modifier.fillMaxSize().padding(start = SAFE_X, top = 29.dp, bottom = 29.dp).onPreviewKeyEvent { k ->
            if (k.key != Key.DirectionLeft) return@onPreviewKeyEvent false
            if (k.type == KeyEventType.KeyDown) w.overlay = Overlay.LIST
            true
        },
    ) {
        Glass(Modifier.width(580.dp).fillMaxHeight()) {
            Column(Modifier.fillMaxSize().padding(17.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChannelTile(w.logos, e, 40.dp)
                    BasicText(e.name, Modifier.padding(start = 12.dp).weight(1f), style = T.ui(16, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (e.catchUp != null && !w.lock.isLocked(e)) {
                        KeyHints(listOf(stringResource(R.string.hint_ok_long) to stringResource(R.string.group_later)), Modifier.padding(start = 12.dp))
                    }
                    BasicText(clock(w.clock), Modifier.padding(start = 16.dp), style = T.ui(14, FontWeight.Medium), maxLines = 1)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f)))
                Spacer(Modifier.height(6.dp))
                if (list.isEmpty()) {
                    BasicText(stringResource(R.string.info_none), Modifier.padding(8.dp), style = T.ui(13, color = T.dim))
                    return@Column
                }
                LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    list.forEachIndexed { i, p ->
                        val d = Instant.ofEpochMilli(p.start).atZone(zone).toLocalDate()
                        val prevDay = list.getOrNull(i - 1)?.let { Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() }
                        if (d != prevDay) item(key = "d$d") { DayLabel(d) }
                        item(key = p.start) {
                            ProgrammeRow(w, e, p, if (p == askedFor) asked else if (i == nowIndex) focus else null)
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(e) {
        // Day labels sit between the programmes: count them before "now" to scroll to the right row.
        val labelsBefore = list.take(nowIndex + 1).map { Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() }.distinct().size
        state.scrollToItem((nowIndex + labelsBefore - ROWS_ABOVE).coerceAtLeast(0))
        awaitFrame()
        quietly { focus.requestFocus() }
    }
}

private const val ROWS_ABOVE = 3

/** "Today", "Yesterday", "Tomorrow", else "Monday 30 November" in the screen's language. */
@Composable
internal fun dayName(day: LocalDate, short: Boolean = false): String {
    val today = LocalDate.now()
    val locale = LocalConfiguration.current.locales[0]
    return when (day) {
        today -> stringResource(R.string.day_today)
        today.minusDays(1) -> stringResource(R.string.day_yesterday)
        today.plusDays(1) -> stringResource(R.string.day_tomorrow)
        else -> day.format(java.time.format.DateTimeFormatter.ofPattern(if (short) "EEE d MMM" else "EEEE d MMMM", locale))
    }
}

@Composable
private fun DayLabel(day: LocalDate) {
    val locale = LocalConfiguration.current.locales[0]
    BasicText(dayName(day).uppercase(locale), Modifier.padding(start = 10.dp, top = 8.dp, bottom = 2.dp),
        style = T.ui(9, FontWeight.Medium, T.faint).copy(letterSpacing = 1.3.sp))
}


@Composable
private fun ProgrammeRow(w: WatchState, e: Lineup.Entry, p: Programme, focus: FocusRequester?) {
    val now = p.start <= w.clock && w.clock < p.stop
    val past = p.stop <= w.clock
    val archive = w.canCatchUp(e, p)
    val reminder = !now && !past && w.hasReminder(e, p)
    val followed = !past && w.followOf(e, p) != null
    val onClick = {
        when {
            now -> { w.play(e, inGroup = w.group); w.overlay = Overlay.NONE }
            past && archive -> w.playArchive(e, p)
            // Not begun yet: OK sets (or removes) a reminder.
            !past -> w.remind(e, p)
            else -> Unit
        }
    }
    FocusRow(onClick, Modifier.fillMaxWidth(), radius = 12.dp, focusRequester = focus,
        idle = if (now) Color.White.copy(alpha = 0.10f) else Color.Transparent, onLongClick = if (w.canSave(e, p)) ({ w.askProgramme(e, p) }) else null) { f ->
        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(clock(p.start) + "–" + clock(p.stop), Modifier.width(108.dp), style = T.ui(12, color = if (f) INK_SUB else if (past) T.faint else T.dim),
                maxLines = 1)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                BasicText(p.title, style = T.ui(13, FontWeight.Bold, if (f) INK_ON_WHITE else if (past && !archive) T.faint else T.white),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val left = if (past && archive) w.placeOf(e, p) else null
                val sub = when {
                    now -> untilText(p.stop - w.clock)
                    left != null -> stringResource(R.string.resume_from, duration(left))
                    f && past && archive -> stringResource(R.string.sched_ended_ok)
                    f && past -> stringResource(R.string.guide_ended)
                    followed -> stringResource(R.string.follow_set)
                    reminder -> stringResource(R.string.remind_set)
                    f -> stringResource(R.string.remind_ok)
                    else -> null
                }
                sub?.let { BasicText(it, Modifier.padding(top = 1.dp), style = T.ui(10, color = if (f) INK_SUB else T.dim), maxLines = 1) }
            }
            if (w.later.has(e, p)) LineIcon("bookmark", 14.dp, if (f) INK_ON_WHITE else T.white, Modifier.padding(end = 6.dp))
            when {
                now -> NowPill()
                past && archive -> LineIcon("refresh", 14.dp, if (f) CATCH_UP_ON_WHITE else CATCH_UP)
                reminder -> LineIcon("bell", 14.dp, if (f) INK_ON_WHITE else T.white)
            }
        }
    }
}

/** The red "NOW" label. */
@Composable
private fun NowPill() {
    Box(Modifier.padding(start = 8.dp).clip(RoundedCornerShape(4.dp)).background(LIVE_RED).padding(horizontal = 6.dp, vertical = 2.dp)) {
        BasicText(stringResource(R.string.now_label).uppercase(LocalConfiguration.current.locales[0]), style = T.ui(9, FontWeight.Bold).copy(letterSpacing = 0.5.sp))
    }
}

/** A small tinted label ("↺ 7 DAYS", "OK TO WATCH BACK"), as the mockups' badges. */
@Composable
internal fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(5.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
        BasicText(text.uppercase(LocalConfiguration.current.locales[0]), style = T.ui(9, FontWeight.Bold, color).copy(letterSpacing = 0.4.sp), maxLines = 1)
    }
}

/**
 * While watching from the archive: what it is, a seek bar with the time gone and left, and the buttons (OK pause,
 * Left/Right skip, Back live). Shown for a few seconds after each key, and all the time while paused.
 */
@Composable
fun ArchiveBar(w: WatchState) {
    val p = w.archive ?: return
    val e = w.current ?: return
    var visible by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    LaunchedEffect(w.archiveTick) { visible = true; delay(ARCHIVE_BAR_MS); visible = w.paused }
    LaunchedEffect(p) { while (true) { position = w.position(); delay(POSITION_STEP_MS) } }
    // A key was pressed: the new time at once, not at the next half second.
    LaunchedEffect(w.archiveTick, w.archiveTarget) { position = w.position() }
    if (!(visible || w.paused) || w.overlay != Overlay.NONE) return
    val length = (p.stop - p.start).coerceAtLeast(1)
    val zone = ZoneId.systemDefault()
    val d = Instant.ofEpochMilli(p.start).atZone(zone).toLocalDate()
    val range = (if (d != LocalDate.now(zone)) dayName(d, short = true) + " " else "") + clock(p.start) + "–" + clock(p.stop)
    val skip = stringResource(if (w.fineSkip) R.string.skip_10 else R.string.skip_60)
    // While keys add up a jump, the time is where the picture will go: coloured, so it reads as the thing changing
    // (the same size: a larger number made the whole bar jump).
    val seeking = w.archiveTarget != null
    Box(Modifier.fillMaxSize().padding(start = SAFE_X, end = SAFE_X, bottom = 31.dp), contentAlignment = Alignment.BottomCenter) {
        Glass(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 23.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChannelTile(w.logos, e, 40.dp)
                    BasicText(p.title, Modifier.padding(start = 13.dp).weight(1f, fill = false), style = T.ui(17, FontWeight.Bold), maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Pill("↺ " + stringResource(if (w.paused) R.string.paused_label else R.string.badge_catchup) + " · " + range, CATCH_UP,
                        Modifier.padding(start = 13.dp))
                }
                SeekBar(position.toFloat() / length)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    BasicText(duration(position), style = T.ui(13, FontWeight.Bold, if (seeking) OK_GREEN else T.white))
                    BasicText(" / " + duration(length), Modifier.padding(start = 2.dp), style = T.ui(13, color = Color.White.copy(alpha = 0.7f)))
                    Spacer(Modifier.weight(1f))
                    BasicText("−" + duration(length - position), style = T.ui(13, color = Color.White.copy(alpha = 0.7f)))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    BarButton("back2", skip, focused = false)
                    BarButton(if (w.paused) "play" else "pause", stringResource(if (w.paused) R.string.archive_play else R.string.archive_pause), focused = true)
                    BarButton("fwd2", skip, focused = false, iconAfter = true)
                    if (w.fineSkip) BasicText(stringResource(R.string.skip_hold), Modifier.padding(start = 4.dp), style = T.ui(11, color = Color.White.copy(alpha = 0.6f)), maxLines = 1)
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier.clip(RoundedCornerShape(21.dp)).background(Color.White.copy(alpha = 0.10f)).padding(horizontal = 13.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // The key that does it, as a key cap (a red dot here read as the remote's red key).
                        Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 5.dp)) {
                            BasicText(stringResource(R.string.key_back), style = T.ui(10, FontWeight.Bold), maxLines = 1)
                        }
                        Spacer(Modifier.width(7.dp))
                        BasicText(stringResource(R.string.archive_live), style = T.ui(12, FontWeight.Medium))
                    }
                }
            }
        }
    }
}

/** How far along: a white line with a knob in a soft ring. */
@Composable
private fun SeekBar(fraction: Float) {
    val f = fraction.coerceIn(0f, 1f)
    BoxWithConstraints(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.22f)))
        Box(Modifier.width(maxWidth * f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White))
        Box(
            Modifier.offset(x = maxWidth * f - 11.dp).size(22.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(14.dp).clip(CircleShape).background(Color.White)) }
    }
}

/** A button of the catch-up bar; the one OK works on is white. */
@Composable
private fun BarButton(icon: String, text: String, focused: Boolean, iconAfter: Boolean = false) {
    val c = if (focused) INK_ON_WHITE else T.white
    Row(
        Modifier.clip(RoundedCornerShape(21.dp)).background(if (focused) Color.White else Color.White.copy(alpha = 0.10f)).padding(horizontal = 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!iconAfter) {
            LineIcon(icon, 13.dp, c)
            Spacer(Modifier.width(6.dp))
        }
        BasicText(text, style = T.ui(12, FontWeight.Medium, c))
        if (iconAfter) {
            Spacer(Modifier.width(6.dp))
            LineIcon(icon, 13.dp, c)
        }
    }
}

private const val ARCHIVE_BAR_MS = 4_000L
private const val POSITION_STEP_MS = 500L

/** 8:12 or 1:05:30. */
internal fun duration(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000).toInt()
    val h = s / 3600
    val m = s % 3600 / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
