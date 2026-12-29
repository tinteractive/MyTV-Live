// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.text.Cue
import com.tinteractive.mytvlive.R
import com.tinteractive.mytvlive.SleepTimer
import com.tinteractive.mytvlive.WatchState
import com.tinteractive.mytvlive.WatchState.OptionsPage
import com.tinteractive.mytvlive.WatchState.Overlay
import com.tinteractive.mytvlive.player.TvPlayer
import com.tinteractive.mytvlive.quietly
import kotlinx.coroutines.android.awaitFrame
import java.util.Locale

/**
 * Options (Right while watching), on the right over the picture: sound, subtitles, favourite, from the start (only
 * with catch-up), picture, TV guide, settings. Rows as in MyTV's settings: icon, name, one line of explanation, value.
 * The focus opens on Sound. Sound and subtitles open their choice in the same panel; Back returns to the panel, then
 * closes it.
 */
@Composable
fun OptionsPanel(w: WatchState) {
    val e = w.current ?: return
    val first = remember(w.optionsPage) { FocusRequester() }
    Box(Modifier.fillMaxSize().padding(top = 29.dp, end = SAFE_X, bottom = 29.dp), contentAlignment = Alignment.TopEnd) {
        // As tall as its rows (no empty space under the last one).
        Glass(Modifier.width(420.dp.withText)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 17.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.padding(start = 6.dp, end = 6.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChannelTile(w.logos, e, 70.dp)
                    Column(Modifier.padding(start = 12.dp)) {
                        BasicText(e.name, style = T.ui(16, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        w.nowAndNext(e).first?.let { BasicText(it.title, style = T.ui(11, color = T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                when (w.optionsPage) {
                    // Scrolls when "From the start" makes the list longer than the panel (the focus brings rows into view).
                    OptionsPage.MAIN -> Column(
                        Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) { MainOptions(w, e, first) }
                    OptionsPage.SOUND -> TrackChoice(w, stringResource(R.string.opt_sound), w.soundTracks, offRow = false, first)
                    OptionsPage.SUBTITLES -> TrackChoice(w, stringResource(R.string.opt_subtitles), w.subtitleTracks, offRow = true, first)
                    OptionsPage.SLEEP -> SleepChoice(w, first)
                }
            }
        }
    }
    LaunchedEffect(w.optionsPage) { awaitFrame(); quietly { first.requestFocus() } }
}

@Composable
private fun MainOptions(w: WatchState, e: com.tinteractive.mytvlive.data.Lineup.Entry, first: FocusRequester) {
    val sound = w.soundTracks.firstOrNull { it.selected }
    val sub = w.subtitleTracks.firstOrNull { it.selected }
    val fromSubtitles = w.optionsFrom == OptionsPage.SUBTITLES
    val fromSleep = w.optionsFrom == OptionsPage.SLEEP
    val soundSub = if (w.soundTracks.size > 1) stringResource(R.string.opt_sound_tracks, w.soundTracks.size) else stringResource(R.string.opt_sound_sub)
    val soundNames = trackLabels(w.soundTracks)
    val subNames = trackLabels(w.subtitleTracks)
    OptRow("speaker", stringResource(R.string.opt_sound), soundSub, sound?.let { soundNames[w.soundTracks.indexOf(it)] } ?: "–",
        if (fromSubtitles || fromSleep) null else first) {
        if (w.soundTracks.size > 1) w.openChoice(OptionsPage.SOUND)
    }
    val subSub = when (w.subtitleTracks.size) {
        0 -> stringResource(R.string.opt_sub_none)
        1 -> stringResource(R.string.opt_sub_one)
        else -> stringResource(R.string.opt_sub_languages, w.subtitleTracks.size)
    }
    OptRow("cc", stringResource(R.string.opt_subtitles), subSub, sub?.let { subNames[w.subtitleTracks.indexOf(it)] } ?: stringResource(R.string.off_value),
        if (fromSubtitles) first else null) {
        if (w.subtitleTracks.isNotEmpty()) w.openChoice(OptionsPage.SUBTITLES)
    }
    val place = w.favourites.indexOf(e.id) + 1
    OptRow("star", stringResource(R.string.opt_favourite),
        if (place > 0) stringResource(R.string.opt_fav_place, place) else stringResource(R.string.opt_favourite_sub),
        stringResource(if (place > 0) R.string.yes_value else R.string.no_value)) { w.toggleFavourite(e) }
    // From the start: only for a programme on now, on a channel with catch-up.
    w.nowAndNext(e).first?.takeIf { w.canCatchUp(e, it) }?.let { now ->
        OptRow("restart", stringResource(R.string.opt_from_start), stringResource(R.string.opt_from_start_sub, clock(now.start)), "") { w.playArchive(e, now, from = 0L) }
    }
    // Every episode of what is on now (a coming one: OK on it in the guide).
    (w.archive ?: w.nowAndNext(e).first)?.let { p ->
        OptRow("bell", stringResource(R.string.opt_follow), stringResource(R.string.opt_follow_sub),
            stringResource(if (w.followOf(e, p) != null) R.string.yes_value else R.string.no_value)) { w.toggleFollow(e, p) }
    }
    OptRow("aspect", stringResource(R.string.opt_picture), stringResource(R.string.opt_picture_sub),
        pictureName(w.picture)) { w.togglePicture() }
    // Counts down with the clock on screen.
    val sleepLeft = remember(w.sleep, w.clock) { w.sleepLeft() }
    OptRow("moon", stringResource(R.string.opt_sleep), stringResource(R.string.opt_sleep_sub),
        sleepLeft?.let { untilText(it) } ?: stringResource(R.string.off_value), if (fromSleep) first else null) { w.openChoice(OptionsPage.SLEEP) }
    OptRow("gear", stringResource(R.string.opt_settings), stringResource(R.string.opt_settings_sub), "") { w.openSettings() }
}

/** When the app closes by itself: off, after a while, or with the programme that is on; the one set has a check. */
@Composable
private fun SleepChoice(w: WatchState, first: FocusRequester) {
    val set = w.sleep
    val programme = w.sleepProgramme()
    fun choose(start: () -> Unit) { start(); w.optionsPage = OptionsPage.MAIN }
    BasicText(stringResource(R.string.opt_sleep), Modifier.padding(start = 8.dp, bottom = 6.dp), style = T.ui(14, FontWeight.Bold))
    ChoiceLine(stringResource(R.string.off_value), set == null, { choose(w::stopSleep) }, first)
    SleepTimer.CHOICES.forEach { m ->
        ChoiceLine(stringResource(R.string.sleep_minutes, m), set?.minutes == m, { choose { w.sleepIn(m) } })
    }
    programme?.let { p ->
        ChoiceLine(stringResource(R.string.sleep_programme, clock(p.stop)), set != null && set.minutes == null, { choose { w.sleepAfter(p) } })
    }
}

/** The sound or subtitle tracks to choose from (subtitles: "Off" first); the one in use has a check. */
@Composable
private fun TrackChoice(w: WatchState, title: String, tracks: List<TvPlayer.Track>, offRow: Boolean, first: FocusRequester) {
    val names = trackLabels(tracks)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { BasicText(title, Modifier.padding(start = 8.dp, bottom = 6.dp), style = T.ui(14, FontWeight.Bold)) }
        if (offRow) {
            item { ChoiceLine(stringResource(R.string.off_value), tracks.none { it.selected }, w::subtitlesOff, first) }
        }
        itemsIndexed(tracks) { i, t ->
            ChoiceLine(names[i], t.selected, { w.selectTrack(t) }, if (!offRow && i == 0) first else null)
        }
    }
}

/** A row of the options panel (the mockup's size): icon tile, name, one line of explanation, value. */
@Composable
private fun OptRow(icon: String, title: String, sub: String, value: String, focus: FocusRequester? = null, onClick: () -> Unit) {
    FocusRow(onClick, Modifier.fillMaxWidth(), radius = 16.dp, focusRequester = focus, idle = Color.White.copy(alpha = 0.07f)) { f ->
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(if (f) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) { LineIcon(icon, 19.dp, if (f) INK_ON_WHITE else Color.White) }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                BasicText(title, style = T.ui(14, FontWeight.Medium, if (f) INK_ON_WHITE else T.white), maxLines = 1)
                BasicText(sub, style = T.ui(10, color = if (f) INK_SUB else T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (value.isNotEmpty()) BasicText(value, Modifier.padding(start = 8.dp), style = T.ui(12, color = if (f) INK_ON_WHITE else T.white), maxLines = 1)
        }
    }
}

/** A choice in the options panel; the one in use has a check. */
@Composable
private fun ChoiceLine(title: String, selected: Boolean, onClick: () -> Unit, focus: FocusRequester? = null) {
    FocusRow(onClick, Modifier.fillMaxWidth(), radius = 16.dp, focusRequester = focus, idle = Color.White.copy(alpha = 0.07f)) { f ->
        Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(title, Modifier.weight(1f), style = T.ui(14, FontWeight.Medium, if (f) INK_ON_WHITE else T.white), maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            if (selected) LineIcon("check", 16.dp, if (f) INK_ON_WHITE else OK_GREEN)
        }
    }
}

/** The picture mode's name: Fit, Fill, Zoom. */
@Composable
internal fun pictureName(p: WatchState.Picture): String = stringResource(
    when (p) {
        WatchState.Picture.FIT -> R.string.picture_fit
        WatchState.Picture.FILL -> R.string.picture_fill
        WatchState.Picture.ZOOM -> R.string.picture_zoom
    },
)

/** The tracks' names, each different: a second track with the same name gets a number ("Nederlands · stereo 2"). */
@Composable
private fun trackLabels(tracks: List<TvPlayer.Track>): List<String> {
    val names = tracks.mapIndexed { i, t -> trackLabel(t, i + 1) }
    val seen = HashMap<String, Int>()
    return names.map { n ->
        val k = (seen[n] ?: 0) + 1
        seen[n] = k
        if (k == 1) n else "$n $k"
    }
}

/** "Dutch · stereo", "English · 5.1", or "Track 2" when the stream does not say (a code that is no language: "Track 3 (gos)"). */
@Composable
private fun trackLabel(t: TvPlayer.Track, n: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    val shown = if (t.language.isNotEmpty()) Locale.forLanguageTag(t.language).getDisplayLanguage(locale) else ""
    // A code Android has no name for comes back as the code itself.
    val language = when {
        shown.isEmpty() -> ""
        shown.equals(t.language, ignoreCase = true) -> stringResource(R.string.track_n, n) + " (" + t.language + ")"
        else -> shown.replaceFirstChar { it.titlecase(locale) }
    }
    val name = t.label.ifEmpty { language }.ifEmpty { stringResource(R.string.track_n, n) }
    val layout = if (t.type == C.TRACK_TYPE_AUDIO) when (t.channels) { 1 -> "mono"; 2 -> "stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> null } else null
    return listOfNotNull(name, layout).joinToString(" · ")
}

/** A row as in MyTV's settings: icon, name, one line of explanation, value on the right. */
@Composable
internal fun SettingRow(icon: String, title: String, sub: String, value: String, focus: FocusRequester? = null, onClick: () -> Unit) {
    FocusRow(onClick, Modifier.fillMaxWidth(), focusRequester = focus) { f ->
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(if (f) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) { LineIcon(icon, 22.dp, if (f) INK_ON_WHITE else Color.White) }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                BasicText(title, style = T.style(17, FontWeight.Medium, if (f) INK_ON_WHITE else T.white), maxLines = 1)
                BasicText(sub, style = T.style(13, color = if (f) INK_SUB else T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (value.isNotEmpty()) {
                BasicText(value, Modifier.padding(start = 10.dp), style = T.style(15, FontWeight.Medium, if (f) INK_ON_WHITE else T.white), maxLines = 1)
            }
        }
    }
}

/** Programme information (OK held while watching): what is on now, its description, and what follows. */
@Composable
fun ProgrammeInfo(w: WatchState) {
    val e = w.current ?: return
    val (now, next) = w.nowAndNext(e)
    Box(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, bottom = 36.dp), contentAlignment = Alignment.BottomCenter) {
        Glass(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 32.dp, vertical = 26.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChannelTile(w.logos, e, 56.dp)
                    BasicText(e.name, Modifier.padding(start = 14.dp), style = T.style(18, FontWeight.Medium, T.dim), maxLines = 1)
                }
                if (now == null) {
                    BasicText(stringResource(R.string.info_none), Modifier.padding(top = 14.dp), style = T.style(20, color = T.dim))
                } else {
                    BasicText(now.title, Modifier.padding(top = 14.dp), style = T.style(30, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BasicText(listOf("${clock(now.start)} – ${clock(now.stop)}", now.genre).filter { it.isNotEmpty() }.joinToString("  ·  "),
                        Modifier.padding(top = 6.dp), style = T.style(17, FontWeight.Medium, T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Progress(now, w.clock, Modifier.padding(top = 10.dp).width(520.dp))
                    if (now.desc.isNotEmpty()) {
                        BasicText(now.desc, Modifier.padding(top = 14.dp).width(1100.dp), style = T.style(17, color = T.dim), maxLines = 5, overflow = TextOverflow.Ellipsis)
                    }
                    next?.let {
                        BasicText("${stringResource(R.string.next_label)}  ${clock(it.start)}   ${it.title}", Modifier.padding(top = 16.dp),
                            style = T.style(16, color = T.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/**
 * Subtitles over the picture. Text in the app's own type: white, medium weight, with a soft dark edge, low in the
 * picture. Picture subtitles (DVB: the broadcaster's small coloured images) made white, at their own proportions
 * (not stretched), scaled smoothly, where the broadcaster places them.
 */
@Composable
fun Subtitles(w: WatchState) {
    val cues = w.cues
    if (cues.isEmpty()) return
    val text = cues.mapNotNull { it.text?.toString()?.takeIf { t -> t.isNotBlank() } }.joinToString("\n").ifEmpty { null }
    if (text != null) {
        Box(Modifier.fillMaxSize().padding(start = 160.dp, end = 160.dp, bottom = 64.dp), contentAlignment = Alignment.BottomCenter) {
            SubtitleText(text)
        }
        return
    }
    // The broadcaster's pictures, white instead of their colours, at the width the stream gives, always low in the picture
    // (stacked from the bottom up, whatever height the stream gives them).
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pictures = cues.filter { it.bitmap != null }
        var bottom = maxHeight * SUBTITLE_BOTTOM
        pictures.asReversed().forEach { c ->
            val b = c.bitmap ?: return@forEach
            val height = if (c.bitmapHeight != Cue.DIMEN_UNSET) maxHeight * c.bitmapHeight else maxHeight * DEFAULT_SUB_HEIGHT
            // Prepared at the shape it is shown in (WatchState.crispCue): its own proportions.
            val width = height * b.width / b.height
            bottom -= height
            // Already crisp and white (WatchState prepares the pictures at their size on screen).
            Image(
                b.asImageBitmap(), null, Modifier.offset((maxWidth - width) / 2, bottom).size(width, height), contentScale = ContentScale.FillBounds,
                filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
            )
        }
    }
}

/** Where the lowest subtitle line ends: just above the bottom edge. */
private const val SUBTITLE_BOTTOM = 0.93f

private const val DEFAULT_SUB_HEIGHT = 0.08f

/** One subtitle: centred lines, white with a wide soft shadow and a tight dark edge (legible on any scene). */
@Composable
private fun SubtitleText(text: String) {
    val style = androidx.compose.ui.text.TextStyle(
        fontSize = SUBTITLE_SP.sp, fontWeight = FontWeight.Medium, color = Color.White, textAlign = TextAlign.Center,
        lineHeight = (SUBTITLE_SP * 1.25f).sp,
    )
    Box {
        BasicText(text, style = style.copy(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.75f), androidx.compose.ui.geometry.Offset(0f, 2f), 14f)))
        BasicText(text, style = style.copy(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, androidx.compose.ui.geometry.Offset(0f, 0f), 5f)))
    }
}

private const val SUBTITLE_SP = 30

