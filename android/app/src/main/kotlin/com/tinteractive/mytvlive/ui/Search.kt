// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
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
import java.time.Instant
import java.time.ZoneId

/**
 * Search (channel list → Search), where the channel list was: one field (OK opens the TV's keyboard), then channels
 * whose name matches and programmes from the guide whose title matches: on now and later first, then earlier ones the
 * archive has. OK plays a channel, a programme on now, or an earlier one from the archive.
 */
@Composable
fun SearchPanel(w: WatchState) {
    val field = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().padding(start = SAFE_X, top = 29.dp, bottom = 29.dp)) {
        Glass(Modifier.width(620.dp).fillMaxHeight()) {
            Column(Modifier.fillMaxSize().padding(15.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(stringResource(R.string.search_title), Modifier.weight(1f), style = T.ui(16, FontWeight.Bold))
                    BasicText(clock(w.clock), style = T.ui(14, FontWeight.Medium), maxLines = 1)
                }
                TextFieldRow(stringResource(R.string.search_field), w.searchQuery, stringResource(R.string.search_hint), w::search, focusRequester = field,
                    startEditing = true, onType = w::search)
                val channels = w.searchChannels
                val programmes = w.searchProgrammes
                when {
                    w.searching -> Note(stringResource(R.string.search_busy))
                    w.searchQuery.isNotBlank() && channels.isEmpty() && programmes.isEmpty() -> Note(stringResource(R.string.search_none))
                }
                LazyColumn(Modifier.padding(top = 10.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (channels.isNotEmpty()) item { Label(stringResource(R.string.search_channels)) }
                    items(channels, key = { "c" + it.id }) { e -> ChannelHit(w, e) }
                    if (programmes.isNotEmpty()) item { Label(stringResource(R.string.search_programmes)) }
                    items(programmes, key = { "p" + it.first.id + "@" + it.second.start }) { (e, p) -> ProgrammeHit(w, e, p) }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        awaitFrame()
        quietly { field.requestFocus() }
    }
}

@Composable
private fun Note(text: String) {
    BasicText(text, Modifier.padding(start = 8.dp, top = 14.dp), style = T.ui(16, color = T.dim))
}

@Composable
private fun Label(text: String) {
    BasicText(text.uppercase(LocalConfiguration.current.locales[0]), Modifier.padding(start = 10.dp, top = 10.dp, bottom = 2.dp),
        style = T.ui(12, FontWeight.Medium, T.faint).copy(letterSpacing = 1.4.sp))
}

@Composable
private fun ChannelHit(w: WatchState, e: Lineup.Entry) {
    FocusRow({ w.play(e, inGroup = null); w.overlay = Overlay.NONE }, Modifier.fillMaxWidth(), radius = 14.dp, idle = Color.Transparent) { f ->
        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("${w.numberOf(e)}", Modifier.width(44.dp.withText), style = T.ui(12, FontWeight.Medium, if (f) INK_SUB else T.faint), maxLines = 1)
            ChannelTile(w.logos, e, 40.dp, f)
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                BasicText(e.name, style = T.ui(13, FontWeight.Bold, if (f) INK_ON_WHITE else T.white), maxLines = 1, overflow = TextOverflow.Ellipsis)
                w.nowAndNext(e).first?.let {
                    BasicText(it.title, style = T.ui(11, color = if (f) INK_SUB else T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ProgrammeHit(w: WatchState, e: Lineup.Entry, p: Programme) {
    val now = p.start <= w.clock && w.clock < p.stop
    val past = p.stop <= w.clock
    val archive = past && w.canCatchUp(e, p)
    val onClick = {
        if (archive) {
            w.playArchive(e, p)
        } else {
            w.play(e, inGroup = null)
            w.overlay = Overlay.NONE
        }
    }
    FocusRow(onClick, Modifier.fillMaxWidth(), radius = 14.dp, idle = Color.Transparent) { f ->
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(108.dp.withText)) {
                BasicText(dayName(Instant.ofEpochMilli(p.start).atZone(ZoneId.systemDefault()).toLocalDate(), short = true),
                    style = T.ui(10, FontWeight.Medium, if (f) INK_SUB else T.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(clock(p.start), style = T.ui(12, FontWeight.Medium, if (f) INK_SUB else T.dim), maxLines = 1)
            }
            Column(Modifier.weight(1f)) {
                BasicText(p.title, style = T.ui(13, FontWeight.Bold, if (f) INK_ON_WHITE else T.white), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(e.name, style = T.ui(11, color = if (f) INK_SUB else T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            when {
                now -> Pill(stringResource(R.string.now_label), LIVE_RED)
                archive -> LineIcon("refresh", 14.dp, if (f) CATCH_UP_ON_WHITE else CATCH_UP)
            }
        }
    }
}
