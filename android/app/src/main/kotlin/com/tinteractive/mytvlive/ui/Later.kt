// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tinteractive.mytvlive.R
import com.tinteractive.mytvlive.WatchState
import com.tinteractive.mytvlive.data.Lineup
import com.tinteractive.mytvlive.data.Programme
import com.tinteractive.mytvlive.quietly
import kotlinx.coroutines.android.awaitFrame
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The programmes kept to watch later, where the channel list shows a group's channels. OK plays one (one that is still
 * to come: a reminder), OK held opens its menu. [entry] is the row the keys are on: coming in from the groups starts there.
 */
@Composable
internal fun LaterList(w: WatchState, rows: List<Pair<Lineup.Entry, Programme>>, entry: FocusRequester, modifier: Modifier) {
    val state = rememberLazyListState()
    var cursor by remember { mutableIntStateOf(0) }
    val at = cursor.coerceIn(0, rows.lastIndex.coerceAtLeast(0))
    // How often the focus was asked to go to the row the keys are on, and the row that has it.
    var moves by remember { mutableIntStateOf(0) }
    val focused = remember { intArrayOf(-1) }
    LaunchedEffect(moves) {
        if (moves == 0) return@LaunchedEffect
        state.keepInView(at)
        repeat(FOCUS_TRIES) {
            awaitFrame()
            quietly { entry.requestFocus() }
            if (focused[0] == at) return@LaunchedEffect
        }
    }
    // After a row's menu or question: back to that row, or to the one that took its place.
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(w.asking) { if (asked && !w.asking) { asked = false; moves++ } }
    LazyColumn(
        modifier.onPreviewKeyEvent { k ->
            val step = when (k.key) {
                Key.DirectionUp -> -1
                Key.DirectionDown -> 1
                else -> return@onPreviewKeyEvent false
            }
            // Counted here, as in the list of channels: a held key does not outrun the rows.
            val to = (at + step).coerceIn(0, rows.lastIndex.coerceAtLeast(0))
            if (k.type == KeyEventType.KeyDown && to != at) { cursor = to; moves++ }
            true
        },
        state = state, userScrollEnabled = false, verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        itemsIndexed(rows, key = { _, r -> r.first.id + "\u0000" + r.second.start }) { i, (e, p) ->
            val toCome = p.start >= w.clock
            LaterRow(w, e, p, if (i == at) entry else null,
                Modifier.onFocusChanged { if (it.isFocused) focused[0] = i else if (focused[0] == i) focused[0] = -1 },
                onMenu = { asked = true; w.askProgramme(e, p) }) {
                if (toCome) { w.remind(e, p); asked = w.asking } else w.playArchive(e, p)
            }
        }
    }
}

/** A programme: its channel's logo, the title, where and when it was on, and until when the archive has it. */
@Composable
private fun LaterRow(w: WatchState, e: Lineup.Entry, p: Programme, focus: FocusRequester?, modifier: Modifier, onMenu: () -> Unit, onClick: () -> Unit) {
    val toCome = p.start >= w.clock
    val reminder = toCome && w.hasReminder(e, p)
    FocusRow(onClick, modifier.fillMaxWidth(), radius = 12.dp, focusRequester = focus, idle = Color.Transparent, onLongClick = onMenu) { f ->
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelTile(w.logos, e, 40.dp, f)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                BasicText(p.title, style = T.ui(13, FontWeight.Bold, if (f) INK_ON_WHITE else T.white), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val left = if (toCome) null else w.placeOf(e, p)
                val sub = when {
                    left != null -> stringResource(R.string.resume_from, duration(left))
                    f && toCome && !reminder -> stringResource(R.string.remind_ok)
                    else -> dayName(dayOf(p.start), short = true) + "  " + clock(p.start) + "–" + clock(p.stop)
                }
                BasicText(e.name + "  ·  " + sub, Modifier.padding(top = 1.dp), style = T.ui(11, color = if (f) INK_SUB else T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (reminder) LineIcon("bell", 14.dp, if (f) INK_ON_WHITE else T.white, Modifier.padding(start = 10.dp))
            Column(Modifier.padding(start = 12.dp).width(UNTIL_W)) {
                if (toCome) {
                    BasicText(stringResource(R.string.guide_later), style = T.ui(11, color = if (f) INK_SUB else T.dim), maxLines = 1)
                } else {
                    val until = w.goneAt(e, p)
                    BasicText(stringResource(R.string.later_until), style = T.ui(10, FontWeight.Medium, if (f) INK_SUB else T.faint), maxLines = 1)
                    // The last day turns orange: watch it now, or it is gone.
                    val soon = until - w.clock < DAY_MS
                    BasicText(dayName(dayOf(until), short = true) + "  " + clock(until),
                        style = T.ui(11, color = if (f) INK_SUB else if (soon) WARN else T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun dayOf(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate()

private const val DAY_MS = 24 * 3600_000L
private val UNTIL_W = 140.dp

/** OK held on a programme: keep it to watch later (or no longer), and what else there is to do with it. */
@Composable
internal fun ProgrammeMenu(w: WatchState, e: Lineup.Entry, p: Programme) {
    val first = remember { FocusRequester() }
    val shape = RoundedCornerShape(28.dp)
    val center = TextAlign.Center
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(400.dp).clip(shape).background(TILE_DARK).border(1.dp, Color.White.copy(alpha = 0.10f), shape)
                .padding(horizontal = 24.dp, vertical = 24.dp)
                .focusProperties { onExit = { cancelFocusChange() } }.focusGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(p.title, style = T.style(23, FontWeight.Bold).copy(textAlign = center), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(e.name + "  ·  " + dayName(dayOf(p.start), short = true) + "  " + clock(p.start) + "–" + clock(p.stop),
                Modifier.padding(top = 7.dp, bottom = 16.dp), style = T.style(16, color = T.dim).copy(textAlign = center), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val saved = w.later.has(e, p)
                MenuRow("bookmark", stringResource(if (saved) R.string.later_remove else R.string.group_later), first) {
                    w.closeProgrammeMenu()
                    w.later.toggle(e, p)
                }
                if (p.start < w.clock) {
                    MenuRow("restart", stringResource(R.string.opt_from_start)) { w.closeProgrammeMenu(); w.playArchive(e, p, from = 0L) }
                } else {
                    val stop = w.followOf(e, p) != null
                    val set = w.hasReminder(e, p)
                    MenuRow("bell", stringResource(if (stop) R.string.follow_stop else if (set) R.string.remind_remove else R.string.remind_me)) {
                        w.closeProgrammeMenu()
                        w.remind(e, p)
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { awaitFrame(); quietly { first.requestFocus() } }
}
