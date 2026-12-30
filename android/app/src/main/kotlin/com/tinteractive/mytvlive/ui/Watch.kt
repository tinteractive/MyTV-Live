// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import android.view.SurfaceView
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.tinteractive.mytvlive.data.Logos
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.draw.clipToBounds
import com.tinteractive.mytvlive.quietly
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.tinteractive.mytvlive.AppState
import com.tinteractive.mytvlive.R
import com.tinteractive.mytvlive.SleepTimer
import com.tinteractive.mytvlive.StillWatching
import com.tinteractive.mytvlive.WatchState
import com.tinteractive.mytvlive.WatchState.Overlay
import com.tinteractive.mytvlive.data.Genre
import com.tinteractive.mytvlive.data.Lineup
import com.tinteractive.mytvlive.player.TvPlayer
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay

/**
 * Watching: the picture full screen; the info bar after each zap; the channel list (OK) on the left over the picture.
 * Keys while watching: Up/Down and CH+/− zap through the group, Left goes back to the previous channel, OK opens the
 * channel list, Back the TV guide (the picture continues in a window there), Back twice quickly asks whether to close
 * the app, digits type a channel number.
 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun WatchScreen(w: WatchState, app: AppState, player: TvPlayer, onClose: () -> Unit) {
    val root = remember { FocusRequester() }
    // [0] OK pressed on the picture, [1] the press became a hold (programme info instead of the channel list).
    val okDown = remember { booleanArrayOf(false, false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val hold = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides PLAIN_SCROLL) {
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(root)
            // Back is handled here, before the focused item sees it: inside a list Compose would use it to leave the list.
            .onPreviewKeyEvent { e ->
                if (e.key != Key.Back) return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyUp) w.back(e.nativeKeyEvent.eventTime)
                true
            }
            .onKeyEvent { e ->
                if (w.asking) return@onKeyEvent false
                // Programme information closes with any key; OK only closes it, other keys also do their own thing.
                if (w.overlay == Overlay.INFO && e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
                    w.overlay = Overlay.NONE
                    if (isOk(e.key)) return@onKeyEvent true
                }
                if (w.overlay != Overlay.NONE || w.liveAsk) return@onKeyEvent false
                // The sleep timer's notice: OK watches on (Back stops the timer).
                if (w.sleepNotice && isOk(e.key)) {
                    if (e.type == KeyEventType.KeyUp) w.sleepIn(SleepTimer.LONGER)
                    return@onKeyEvent true
                }
                // A reminder on screen: OK goes to its channel (Back puts it away); other keys do their own thing.
                if (w.reminderDue != null && isOk(e.key)) {
                    if (e.type == KeyEventType.KeyUp) w.followReminder()
                    return@onKeyEvent true
                }
                // Watching on where the viewer was: OK plays it from the start. On a new press only: letting go of the OK
                // that chose the programme arrives here too.
                if (w.resumedAt != null && isOk(e.key)) {
                    if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) w.fromStart()
                    return@onKeyEvent true
                }
                // From the archive: OK pauses, Left/Right skip 30 s (held: on and on); the rest as when live.
                if (w.archive != null) archiveKey(w, e)?.let { return@onKeyEvent it }
                if (isOk(e.key)) okKey(w, e, okDown) { hold[0]?.cancel(); hold[0] = scope.launch { delay(HOLD_MS); if (okDown[0] && !okDown[1]) { okDown[1] = true; w.overlay = Overlay.INFO } } }
                else watchKey(w, e)
            }
            .focusable(),
    ) {
        // The picture whole (black bars where its shape differs from the screen's) or filling the screen (edges cut off);
        // in the guide a window top right, filled (the same view, so the stream is not interrupted; the guide's
        // background covers what falls outside the window).
        val inGuide = w.overlay == Overlay.GUIDE
        androidx.compose.foundation.layout.BoxWithConstraints(
            (if (inGuide) Modifier.align(Alignment.TopEnd).padding(top = GUIDE_TOP, end = GUIDE_SIDE).size(GUIDE_VIDEO_W, GUIDE_VIDEO_H) else Modifier.fillMaxSize())
                .clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            val a = w.videoAspect
            val whole = w.picture != WatchState.Picture.FILL || inGuide
            val widthLimited = whole == (a > maxWidth / maxHeight)
            val base = if (widthLimited) androidx.compose.ui.unit.DpSize(maxWidth, maxWidth / a) else androidx.compose.ui.unit.DpSize(maxHeight * a, maxHeight)
            // Zoomed: the whole picture a third larger (black bars inside the broadcast, such as a wide film, go).
            val zoom = if (w.picture == WatchState.Picture.ZOOM && !inGuide) ZOOM else 1f
            val size = androidx.compose.ui.unit.DpSize(base.width * zoom, base.height * zoom)
            AndroidView(
                factory = { ctx -> SurfaceView(ctx).also { player.exo.setVideoSurfaceView(it) } },
                modifier = Modifier.requiredSize(size),
                onRelease = { player.exo.clearVideoSurface() },
            )
        }
        // Not under a menu: they would show through its glass.
        if (w.overlay == Overlay.NONE && !w.asking) Subtitles(w)
        if (!inGuide && w.overlay != Overlay.ORGANISE) Status(w)
        if (w.typed.isNotEmpty()) {
            Glass(Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 48.dp), radius = 18.dp) {
                BasicText(w.typed, Modifier.padding(horizontal = 26.dp, vertical = 10.dp), style = T.ui(40, FontWeight.Bold))
            }
        }
        InfoBar(w)
        ArchiveBar(w)
        if (w.liveAsk) LiveAsk(w)
        UpdatedNote()
        if (w.sleepNotice) SleepCard(w) else if (w.reminderDue != null) ReminderCard(w) else ResumedCard(w)
        if (w.noPauseNote && w.overlay == Overlay.NONE) {
            Box(Modifier.fillMaxSize().padding(top = 58.dp, end = SAFE_X), contentAlignment = Alignment.TopEnd) {
                Glass(radius = 19.dp) {
                    BasicText(stringResource(R.string.live_no_pause), Modifier.padding(horizontal = 13.dp, vertical = 7.dp), style = T.ui(11, FontWeight.Medium))
                }
            }
        }
        when (w.overlay) {
            Overlay.LIST -> ChannelList(w)
            Overlay.SCHEDULE -> ScheduleList(w)
            Overlay.OPTIONS -> OptionsPanel(w)
            Overlay.INFO -> ProgrammeInfo(w)
            Overlay.SETTINGS -> SettingsPanel(w, app)
            Overlay.GUIDE -> GuideScreen(w)
            Overlay.ORGANISE -> OrganiseScreen(w, app)
            Overlay.SEARCH -> SearchPanel(w)
            Overlay.NONE -> Unit
        }
        if (w.closeAsk) CloseAsk(w, onClose)
        if (w.stillAsk) StillAsk(w, onClose)
        w.followAsk?.let { (e, p) -> FollowAsk(w, e, p) }
        w.programmeMenu?.let { (e, p) -> ProgrammeMenu(w, e, p) }
        if (w.lock.ask != null) PinPad(w.lock)
    }
    }
    LaunchedEffect(w.overlay, w.liveAsk, w.asking) {
        if (w.overlay == Overlay.NONE && !w.liveAsk && !w.asking) quietly { root.requestFocus() }
    }
}

/**
 * Lists scroll only as far as needed to show the row in focus. (On a TV Compose otherwise keeps that row at 30 % of
 * the list's height, which leaves the top row cut in half.)
 */
private val PLAIN_SCROLL = object : androidx.compose.foundation.gestures.BringIntoViewSpec {}

/** Keys while watching from the archive; null = not an archive key (handled as when live). */
private fun archiveKey(w: WatchState, e: androidx.compose.ui.input.key.KeyEvent): Boolean? {
    val down = e.type == KeyEventType.KeyDown
    val pause = isOk(e.key) || e.key == Key.MediaPlayPause || e.key == Key.MediaPlay || e.key == Key.MediaPause
    // A short press of Left/Right: ten seconds. Held, or the remote's rewind and forward keys: a minute a time.
    val held = e.nativeKeyEvent.repeatCount > 0
    val skip = when (e.key) {
        Key.DirectionLeft -> -w.skipMs(held)
        Key.DirectionRight -> w.skipMs(held)
        Key.MediaRewind -> -w.skipMs(held = true)
        Key.MediaFastForward -> w.skipMs(held = true)
        else -> 0L
    }
    val zap = e.key == Key.DirectionUp || e.key == Key.DirectionDown || e.key == Key.ChannelUp || e.key == Key.ChannelDown
    if (zap) {
        if (down && e.nativeKeyEvent.repeatCount == 0) w.askLive()
        return true
    }
    if (!pause && skip == 0L) return null
    if (down) {
        // Held Left/Right repeat the skip; a held OK pauses only once.
        if (skip != 0L) w.seek(skip) else if (e.nativeKeyEvent.repeatCount == 0) w.togglePause()
    }
    return true
}


private const val CONNECT_QUIET_MS = 2_500L
private const val ZOOM = 4f / 3f

/**
 * OK on the picture: released = the info card, or away with it (on release, so the press is not also a choice); held
 * (timed by [startHold], or marked by the remote) = programme information.
 */
private fun okKey(w: WatchState, e: androidx.compose.ui.input.key.KeyEvent, okDown: BooleanArray, startHold: () -> Unit): Boolean {
    val n = e.nativeKeyEvent
    if (e.type == KeyEventType.KeyDown) {
        if (n.repeatCount == 0) {
            okDown[0] = true
            okDown[1] = false
            startHold()
        } else if (n.isLongPress && okDown[0] && !okDown[1]) {
            okDown[1] = true
            w.overlay = Overlay.INFO
        }
    } else if (e.type == KeyEventType.KeyUp) {
        if (okDown[0] && !okDown[1]) w.toggleInfo()
        okDown[0] = false
    }
    return true
}

/** A key on the picture; true when it was used. Zapping acts on the press (held keys do not race through channels). */
private fun watchKey(w: WatchState, e: androidx.compose.ui.input.key.KeyEvent): Boolean {
    val first = e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0
    val zap = when (e.key) {
        Key.DirectionUp, Key.ChannelDown -> -1
        Key.DirectionDown, Key.ChannelUp -> 1
        else -> 0
    }
    val digit = digitOf(e.key)
    when {
        zap != 0 -> if (first) w.zap(zap)
        e.key == Key.DirectionLeft -> if (first) w.overlay = Overlay.LIST
        digit != null -> if (first) w.digit(digit)
        e.key == Key.DirectionRight -> if (first) w.openOptions()
        e.key == Key.Info -> if (first) w.overlay = Overlay.INFO
        // The remote's pause and rewind keys on live TV: into the archive of what is on (channels with catch-up).
        e.key == Key.MediaPause || e.key == Key.MediaPlayPause -> if (first) w.rewindLive(pause = true)
        e.key == Key.MediaRewind -> if (first) w.rewindLive(pause = false)
        else -> return false
    }
    return true
}

internal fun digitOf(k: Key): Int? = when (k) {
    Key.Zero, Key.NumPad0 -> 0
    Key.One, Key.NumPad1 -> 1
    Key.Two, Key.NumPad2 -> 2
    Key.Three, Key.NumPad3 -> 3
    Key.Four, Key.NumPad4 -> 4
    Key.Five, Key.NumPad5 -> 5
    Key.Six, Key.NumPad6 -> 6
    Key.Seven, Key.NumPad7 -> 7
    Key.Eight, Key.NumPad8 -> 8
    Key.Nine, Key.NumPad9 -> 9
    else -> null
}

/** Top right, only when there is something to say: connecting, reconnecting (the last picture stays), not playing. */
@Composable
private fun Status(w: WatchState) {
    // Connecting is normal after a zap (the info card shows then): only said when it takes long.
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(w.playerState, w.current) {
        late = false
        delay(CONNECT_QUIET_MS)
        late = true
    }
    if (w.playerState == TvPlayer.State.CONNECTING && !late) return
    val text = when (w.playerState) {
        TvPlayer.State.PLAYING -> return
        TvPlayer.State.CONNECTING -> if (w.loading) R.string.channels_loading else R.string.status_connecting
        TvPlayer.State.RECONNECTING -> R.string.status_reconnecting
        TvPlayer.State.SWITCHING -> R.string.status_switching
        TvPlayer.State.FAILED -> return NotPlaying(w)
    }
    Box(Modifier.fillMaxSize().padding(top = 58.dp, end = SAFE_X), contentAlignment = Alignment.TopEnd) {
        Glass(radius = 19.dp) {
            Row(Modifier.padding(horizontal = 13.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Spinner()
                BasicText(stringResource(text), Modifier.padding(start = 7.dp), style = T.ui(11, FontWeight.Medium))
            }
        }
    }
}

/**
 * No version of the channel plays: said in the middle of the screen, with whose side it is on (the TV has no
 * internet, or it has and so it is the channel or the provider) and what happens next. The player keeps trying.
 */
@Composable
private fun NotPlaying(w: WatchState) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // Looked at again every few seconds: the network may come back while this is on screen.
    var online by remember { mutableStateOf(true) }
    LaunchedEffect(w.current) {
        while (true) {
            online = isOnline(context)
            delay(ONLINE_CHECK_MS)
        }
    }
    if (w.overlay != Overlay.NONE || w.asking) return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Glass(Modifier.width(520.dp)) {
            Column(Modifier.padding(horizontal = 26.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(stringResource(if (online) R.string.status_failed_title else R.string.status_offline_title), style = T.ui(17, FontWeight.Bold))
                BasicText(stringResource(if (online) R.string.status_failed_text else R.string.status_offline_text), style = T.ui(12, color = T.soft(0.75f)))
                KeyHints(listOf("\u25B2 \u25BC" to stringResource(R.string.status_failed_other), "\u25C0" to stringResource(R.string.hint_channels)), Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** The TV has a network that reaches the internet (as Android itself judges it). */
private fun isOnline(c: android.content.Context): Boolean = runCatching {
    val cm = c.getSystemService(android.net.ConnectivityManager::class.java)
    val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
    caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}.getOrDefault(true)

private const val ONLINE_CHECK_MS = 5_000L
private const val FOCUS_GUARD_MS = 400L
internal const val FOCUS_TRIES = 12

@Composable
private fun Spinner() {
    val t = rememberInfiniteTransition(label = "spin")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(SPIN_MS, easing = LinearEasing)), label = "a")
    androidx.compose.foundation.Canvas(Modifier.size(12.dp)) {
        drawArc(Color.White.copy(alpha = 0.25f), 0f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        drawArc(Color.White, angle, 90f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
    }
}

private const val SPIN_MS = 1000

/** After each zap, for a few seconds: number, logo and name; now and next; badges; and the keys. */
@Composable
private fun InfoBar(w: WatchState) {
    val e = w.current ?: return
    if (!w.infoShown || w.overlay != Overlay.NONE) return
    val (now, next) = w.nowAndNext(e)
    Box(Modifier.fillMaxSize().padding(start = SAFE_X, end = SAFE_X, bottom = 31.dp), contentAlignment = Alignment.BottomCenter) {
        Glass(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(start = 23.dp, end = 23.dp, top = 18.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.widthIn(min = 250.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicText("${w.numberOf(e)}", style = T.ui(25, FontWeight.Bold))
                        Spacer(Modifier.width(12.dp))
                        ChannelTile(w.logos, e, 72.dp)
                        Spacer(Modifier.width(12.dp))
                        BasicText(e.name, Modifier.widthIn(max = 300.dp), style = T.ui(18, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(17.dp))
                    Row(Modifier.weight(1f).height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                        Box(Modifier.width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.15f)))
                        Spacer(Modifier.width(19.dp))
                        if (now == null && next == null) {
                            BasicText(groupLabel(w, w.group), Modifier.align(Alignment.CenterVertically), style = T.ui(13, color = T.dim), maxLines = 1)
                        }
                        now?.let { p ->
                            Column(Modifier.weight(1f)) {
                                BasicText(caps(stringResource(R.string.now_label)) + " · " + clock(p.start) + "–" + clock(p.stop), style = T.ui(11, color = T.faint), maxLines = 1)
                                BasicText(p.title, Modifier.padding(top = 2.dp), style = T.ui(16, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Progress(p, w.clock, Modifier.padding(top = 8.dp).fillMaxWidth(), thin = true)
                            }
                        }
                        if (now != null && next != null) Spacer(Modifier.width(23.dp))
                        next?.let { p ->
                            Column(Modifier.weight(1f)) {
                                BasicText(caps(stringResource(R.string.next_label)) + " · " + clock(p.start), style = T.ui(11, color = T.faint), maxLines = 1)
                                BasicText(p.title, Modifier.padding(top = 2.dp), style = T.ui(16, FontWeight.Bold, T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                BasicText(untilText(p.start - w.clock), Modifier.padding(top = 2.dp), style = T.ui(11, color = T.faint), maxLines = 1)
                            }
                        }
                    }
                    Spacer(Modifier.width(17.dp))
                    // The time, and the picture quality playing (catch-up shows where it is used: the ↺ in the lists).
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        BasicText(clock(w.clock), style = T.ui(16, FontWeight.Medium), maxLines = 1)
                        Badge(Lineup.quality(w.playing?.takeIf { it in e.versions } ?: e.first).label(), Color.White)
                    }
                }
                if (w.showKeyHints) KeyHints(
                    listOfNotNull(
                        "◀" to stringResource(R.string.hint_channels),
                        "▶" to stringResource(R.string.hint_options),
                        stringResource(R.string.key_back) to stringResource(R.string.opt_guide),
                        stringResource(R.string.hint_ok_long) to stringResource(R.string.hint_info),
                    ),
                )
            }
        }
    }
}


/** "20:00" in the TV's way of writing times. */
internal fun clock(t: Long): String = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(t))

/** How far a programme is along at [now]: a slim bar. */
@Composable
internal fun Progress(p: com.tinteractive.mytvlive.data.Programme, now: Long, modifier: Modifier, focused: Boolean = false, thin: Boolean = false) {
    val f = if (p.stop > p.start) ((now - p.start).toFloat() / (p.stop - p.start)).coerceIn(0f, 1f) else 0f
    Box(modifier.height(if (thin) 3.dp else 4.dp).clip(RoundedCornerShape(2.dp)).background(if (focused) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.22f))) {
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(if (focused) INK_ON_WHITE else Color.White))
    }
}

/** Small-caps labels in the screen's own language. */
@Composable
private fun caps(s: String) = s.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])

private fun Lineup.Quality.label() = when (this) {
    Lineup.Quality.UHD -> "4K"
    Lineup.Quality.FHD -> "FHD"
    Lineup.Quality.HD -> "HD"
    Lineup.Quality.RAW -> "RAW"
    Lineup.Quality.SD -> "SD"
}

@Composable
private fun Badge(text: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(5.dp)).background(color.copy(alpha = if (color == Color.White) 0.13f else 0.16f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
        BasicText(caps(text), style = T.ui(9, FontWeight.Bold, color).copy(letterSpacing = 0.4.sp), maxLines = 1)
    }
}

/**
 * The channel's logo on MyTV's dark tile (fetched once, kept on the TV); its initials until it is there, or when
 * the provider has none.
 */
@Composable
internal fun ChannelTile(logos: Logos, e: Lineup.Entry, size: androidx.compose.ui.unit.Dp, focused: Boolean = false) {
    val url = e.logo
    var bmp by remember(url) { mutableStateOf(logos.cached(url)) }
    LaunchedEffect(url) { if (bmp == null && url.isNotEmpty()) bmp = logos.load(url) }
    // A dark logo (dark letters on nothing) would vanish on the dark tile: it gets a light one. Light logos keep the
    // dark tile, also on a white (focused) row.
    val tile = when {
        bmp != null && logos.isDark(url) -> LOGO_LIGHT
        bmp != null -> TILE_DARK
        focused -> Color.Black.copy(alpha = 0.07f)
        else -> TILE_DARK
    }
    Box(
        Modifier.size(width = size, height = size * 3 / 4).clip(RoundedCornerShape(size / 6)).background(tile),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), null, Modifier.fillMaxSize().padding(size / 12), contentScale = ContentScale.Fit)
        } else {
            val words = e.name.split(' ').filter { it.isNotBlank() }
            val letters = (if (words.size >= 2) words.take(2).joinToString("") { w -> w.take(if (w.all(Char::isDigit)) 2 else 1) } else e.name.take(3)).uppercase()
            BasicText(letters, style = T.style((size.value / 4).toInt(), FontWeight.Bold, if (focused) INK_ON_WHITE else Color.White), maxLines = 1)
        }
    }
}

/** The name of a group in the channel list: the special groups, all channels, or the provider's group. */
@Composable
internal fun groupLabel(w: WatchState, g: String?): String = when (g) {
    null -> stringResource(R.string.countries_all)
    WatchState.FAVOURITES -> stringResource(R.string.group_favourites)
    WatchState.RECENT -> stringResource(R.string.group_recent)
    WatchState.LATER -> stringResource(R.string.group_later)
    WatchState.OFF -> stringResource(R.string.org_off_group)
    else -> w.genreOf(g)?.let { stringResource(genreName(it)) } ?: w.groupName(g)
}

private fun genreName(g: Genre): Int = when (g) {
    Genre.FILM -> R.string.genre_film
    Genre.SERIES -> R.string.genre_series
    Genre.SPORT -> R.string.genre_sport
    Genre.NEWS -> R.string.genre_news
    Genre.KIDS -> R.string.genre_kids
    Genre.DOCUMENTARY -> R.string.genre_documentary
    Genre.MUSIC -> R.string.genre_music
}

/**
 * The channel list over the picture, on the left (the picture keeps playing on the right): groups with their counts
 * (Search, the guide and Settings first), then the channels of the group in focus with what is on now and what comes
 * next. It opens on the channel playing; OK plays a channel and closes the list; OK held (or Menu) on a channel or
 * a group opens its menu.
 */
@Composable
private fun ChannelList(w: WatchState) {
    // The group the list was on, unless it is gone (the favourites when the last one was removed, a group switched
    // off): then all channels. Decided before anything is drawn: the list opens on the channel playing in that group.
    var shown by remember {
        mutableStateOf(w.group.takeIf { it in w.allGroups })
    }
    // The programmes to watch later are a group of their own, above the others.
    val later = remember(w.later.list, w.entries, w.guide, w.clock, w.lock.open) { w.laterRows() }
    val laterFocus = remember { FocusRequester() }
    val entering = remember { booleanArrayOf(false) }
    val channels = remember(shown, w.entries, w.favourites, w.recent, w.arrangement, w.genreNow, w.lock.open) { w.channelsIn(shown) }
    val counts = remember(w.entries, w.favourites, w.recent, w.arrangement, w.genreNow, w.lock.open) { w.groupCounts() }
    val listState = rememberLazyListState()
    val groupState = rememberLazyListState()
    val rowKeys = remember { RowKeys(listState) }
    val groupKeys = remember { RowKeys(groupState) }
    val nf = remember { java.text.NumberFormat.getIntegerInstance() }
    val groups = remember(w.groups, w.favourites, w.recent, w.genreNow, later.isEmpty()) {
        if (later.isEmpty()) w.allGroups else listOf(WatchState.LATER) + w.allGroups
    }
    // Another group: its channels from the top (not half-way a row of the group before).
    fun show(g: String?) {
        if (g == shown) return
        shown = g
        rowKeys.at = -1
        listState.requestScrollToItem(0)
    }
    // Going fast through the groups: the channels beside them are still those of an earlier one.
    var waiting by remember { mutableStateOf(false) }
    fun rowOf(g: String?) = groups.indexOf(g).coerceAtLeast(0) + TOP_ROWS
    // The group in focus, unless the keys are on Search, the guide or Settings (then the one shown).
    fun groupAtKeys(): String? = if (groupKeys.at - TOP_ROWS in groups.indices) groups[groupKeys.at - TOP_ROWS] else shown
    fun focusGroup() { if (!groupKeys.tryFocus(groupKey(shown))) groupKeys.moveTo(rowOf(shown)) }
    val latestChannels by rememberUpdatedState(channels)
    val latestGroups by rememberUpdatedState(groups)
    LaunchedEffect(Unit) { rowKeys.follow({ latestChannels.getOrNull(it)?.id }) }
    LaunchedEffect(Unit) {
        groupKeys.follow({ if (it < TOP_ROWS) TOP_KEYS.getOrNull(it) else latestGroups.getOrNull(it - TOP_ROWS).let(::groupKey) }) { quick ->
            // Going fast, the channels wait until the keys rest: a whole list of them for every group passed by was
            // more than a TV can draw, and the groups stood still.
            val g = latestGroups.getOrElse(groupKeys.at - TOP_ROWS) { shown }
            waiting = g != shown
            if (quick) delay(SETTLE_MS)
            show(g)
            waiting = false
        }
    }
    LaunchedEffect(groups) {
        // The group shown is gone (the last favourite removed, a group switched off): all channels instead.
        if (shown !in groups) show(null)
        // Groups came or went above the one in focus: the keys stay on it.
        val i = groups.indexOfFirst { groupKey(it) == groupKeys.focused }
        if (i >= 0) groupKeys.at = i + TOP_ROWS
    }
    // Whether the focus is somewhere in the list. When it is nowhere (the list opened on a group without the channel
    // playing, or the row in focus went away: a favourite removed), no key but Back would do anything.
    var inside by remember { mutableStateOf(true) }
    val busy = w.menuFor != null || w.groupMenu != null || w.asking
    LaunchedEffect(inside, channels, busy) {
        if (inside || busy) return@LaunchedEffect
        // A moment: the focus is often on its way (the list opening, a menu closing).
        delay(FOCUS_GUARD_MS)
        if (inside) return@LaunchedEffect
        // The row the keys were on, else the channel playing, else the first of the group; without channels, the group.
        val e = channels.getOrNull(rowKeys.at) ?: w.current?.takeIf { it in channels } ?: channels.firstOrNull()
        if (e != null) listState.keepInView(channels.indexOf(e))
        if (e == null || !rowKeys.focus(e.id)) focusGroup()
    }
    Box(Modifier.fillMaxSize().padding(start = SAFE_X, top = 29.dp, bottom = 29.dp)) {
        Glass(Modifier.width(minOf(LIST_W.withText, LIST_MAX_W)).fillMaxHeight().onFocusChanged { inside = it.hasFocus }) {
            Row(Modifier.fillMaxSize().padding(15.dp)) {
                // Coming in from the channels, the focus goes to the group they belong to (not the row at that height).
                LazyColumn(
                    Modifier.width(GROUPS_W).fillMaxHeight()
                        // Right: to the top of the channels shown (the one playing when it is in view), not to the row
                        // that happens to be at the same height as the group.
                        .onPreviewKeyEvent { k ->
                            val step = stepOf(k.key)
                            if (step != 0) {
                                // The line between Settings and the groups is no row to stop at.
                                val to = (groupKeys.at + step).let { if (it == LINE_ROW) it + step else it }.coerceIn(0, groups.lastIndex + TOP_ROWS)
                                if (k.type == KeyEventType.KeyDown && to != groupKeys.at) groupKeys.moveTo(to)
                                return@onPreviewKeyEvent true
                            }
                            if (k.key != Key.DirectionRight) return@onPreviewKeyEvent false
                            if (k.type == KeyEventType.KeyDown && groupAtKeys() != shown) {
                                // The channels of this group are not there yet: first those, then into them.
                                entering[0] = true
                                show(groupAtKeys())
                            } else if (k.type == KeyEventType.KeyDown && shown == WatchState.LATER) {
                                quietly { laterFocus.requestFocus() }
                            } else if (k.type == KeyEventType.KeyDown) {
                                val inView = listState.layoutInfo.visibleItemsInfo.map { it.index }
                                val at = channels.indexOf(w.current).takeIf { it in inView } ?: listState.firstVisibleItemIndex
                                channels.getOrNull(at)?.let { rowKeys.tryFocus(it.id) }
                            }
                            true
                        }
                        .focusProperties { onEnter = { focusGroup() } }.focusGroup(),
                    state = groupState, userScrollEnabled = false, verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    fun top(i: Int, name: Int, icon: String, open: () -> Unit) = item(key = TOP_KEYS[i]) {
                        GroupRow(stringResource(name), false, open, icon, focus = groupKeys.handle(TOP_KEYS[i])) { groupKeys.onFocus(TOP_KEYS[i], i, it) }
                    }
                    top(0, R.string.search_title, "search") { w.overlay = Overlay.SEARCH }
                    top(1, R.string.opt_guide, "guide", w::openGuide)
                    top(2, R.string.opt_settings, "gear", w::openSettings)
                    item { Box(Modifier.padding(horizontal = 8.dp, vertical = 6.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f))) }
                    itemsIndexed(groups, key = { _, g -> groupKey(g) }) { i, g ->
                        val icon = when {
                            g == null -> "list"
                            w.lock.isGroupLocked(g) -> "lock"
                            w.genreOf(g) != null -> "play"
                            g == WatchState.LATER -> "bookmark"
                            g == WatchState.FAVOURITES -> "star"
                            g == WatchState.RECENT -> "clock"
                            w.isOwnGroup(g) -> "tag"
                            else -> "folder"
                        }
                        val count = if (g == WatchState.LATER) later.size else counts[g]
                        GroupRow(groupLabel(w, g), shown == g, onClick = { show(g) }, icon = icon, count = count?.let(nf::format), focus = groupKeys.handle(groupKey(g)),
                            // Only groups that keep their channels can be locked.
                            onMenu = if (g != null && g in w.groups) ({ show(g); w.groupMenu = g }) else null) { groupKeys.onFocus(groupKey(g), i + TOP_ROWS, it) }
                    }
                }
                Box(Modifier.padding(start = 10.dp, end = 12.dp).width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.12f)))
                Column(Modifier.weight(1f).fillMaxHeight().graphicsLayer {
                    alpha = if (waiting) WAITING_ALPHA else 1f
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }) {
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 7.dp), verticalAlignment = Alignment.Bottom) {
                        BasicText(groupLabel(w, shown), Modifier.weight(1f), style = T.ui(16, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (shown != WatchState.LATER) BasicText(stringResource(R.string.list_hint), Modifier.padding(start = 8.dp), style = T.ui(10, color = T.faint), maxLines = 1)
                        // The time in the panel (top right of the screen is where channels put their logo).
                        BasicText(clock(w.clock), Modifier.padding(start = 16.dp), style = T.ui(14, FontWeight.Medium), maxLines = 1)
                    }
                    if (shown == WatchState.LATER) {
                        LaterList(w, later, laterFocus, Modifier.weight(1f).fillMaxWidth())
                        return@Column
                    }
                    LazyColumn(
                        Modifier.weight(1f).fillMaxWidth().onPreviewKeyEvent { k ->
                            val step = stepOf(k.key)
                            if (step == 0) return@onPreviewKeyEvent false
                            if (k.type == KeyEventType.KeyDown && channels.isNotEmpty()) {
                                val from = if (rowKeys.at in channels.indices) rowKeys.at else listState.firstVisibleItemIndex
                                val to = (from + step).coerceIn(0, channels.lastIndex)
                                if (to != from) rowKeys.moveTo(to)
                            }
                            true
                        },
                        state = listState, userScrollEnabled = false, verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        itemsIndexed(channels, key = { _, e -> e.id }) { i, e ->
                            ChannelRow(w, e, rowKeys.handle(e.id), { rowKeys.onFocus(e.id, i, it) }, onMenu = { w.menuFor = e }) {
                                w.play(e, inGroup = shown)
                                w.overlay = Overlay.NONE
                            }
                        }
                    }
                }
            }
        }
    }
    w.menuFor?.let { e -> ChannelMenu(w, e) { w.menuFor = null; w.refocus = e.id } }
    w.groupMenu?.let { g -> GroupMenu(w, g) }
    // From a group's menu (and the PIN it asked for) back to that group.
    val fromGroup = remember { booleanArrayOf(false) }
    LaunchedEffect(w.groupMenu, w.asking) {
        if (w.groupMenu != null) fromGroup[0] = true
        else if (fromGroup[0] && !w.asking) {
            fromGroup[0] = false
            awaitFrame()
            focusGroup()
        }
    }
    // Right was pressed before the channels of the group were there: to the first of them.
    LaunchedEffect(shown) {
        if (!entering[0]) return@LaunchedEffect
        entering[0] = false
        awaitFrame()
        if (shown == WatchState.LATER) quietly { laterFocus.requestFocus() } else channels.firstOrNull()?.let { rowKeys.focus(it.id) }
    }
    LaunchedEffect(w.refocus, w.asking) {
        val id = w.refocus?.takeIf { !w.asking } ?: return@LaunchedEffect
        awaitFrame()
        rowKeys.tryFocus(id)
        w.refocus = null
    }
    // Open on the channel playing (scrolled into view, a few rows from the top).
    LaunchedEffect(Unit) {
        val i = channels.indexOf(w.current)
        // The top (Search, guide, settings) stays in view unless the group is further down than the panel shows.
        val at = rowOf(shown)
        groupState.scrollToItem(if (at < GROUPS_IN_VIEW) 0 else at - ROWS_ABOVE)
        if (i >= 0) {
            listState.scrollToItem((i - ROWS_ABOVE).coerceAtLeast(0))
            awaitFrame()
            w.current?.let { rowKeys.focus(it.id) }
        } else {
            // The channel playing is not in this group: the first channel of the group (or the group itself).
            awaitFrame()
            val top = channels.firstOrNull()
            if (top == null || !rowKeys.focus(top.id)) focusGroup()
        }
    }
}

private const val ROWS_ABOVE = 3
/** Search, guide, settings and the line under them, above the groups. */
private const val TOP_ROWS = 4
private val TOP_KEYS = listOf("\u0000search", "\u0000guide", "\u0000settings")
private const val LINE_ROW = 3
/** Going fast through the groups, their channels follow when the keys have rested this long. */
private const val SETTLE_MS = 120L
private const val WAITING_ALPHA = 0.35f

private fun groupKey(g: String?): String = g ?: "\u0000all"

/** Up and Down as a step in a list; 0 for any other key. */
private fun stepOf(k: Key): Int = when (k) {
    Key.DirectionUp -> -1
    Key.DirectionDown -> 1
    else -> 0
}
private const val GROUPS_IN_VIEW = 12
/** Wide enough for now and next beside each channel; the picture stays in view on the right. */
private val LIST_W = 840.dp
/** The whole screen, but for its safe area. */
private val LIST_MAX_W = 864.dp
private val GROUPS_W = 250.dp
private val NEXT_W = 150.dp

/** A channel's menu (OK held or Menu): favourite on or off, switch it off, or organise the channels from here. */
@Composable
private fun ChannelMenu(w: WatchState, e: Lineup.Entry, close: () -> Unit) {
    val first = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().padding(end = SAFE_X + 24.dp, top = 110.dp), contentAlignment = Alignment.TopEnd) {
        Glass(Modifier.width(360.dp.withText), radius = 22.dp) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.padding(start = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChannelTile(w.logos, e, 46.dp)
                    BasicText(e.name, Modifier.padding(start = 10.dp), style = T.ui(14, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val fav = w.isFavourite(e)
                MenuRow("star", stringResource(if (fav) R.string.favourite_remove else R.string.favourite_add), first) { w.toggleFavourite(e); close() }
                MenuRow("eye_off", stringResource(R.string.org_switch_off)) {
                    w.setOff(listOf(e.id), off = true)
                    w.menuFor = null
                }
                // One that is only locked by its group is unlocked there.
                val locked = w.lock.isLockedItself(e)
                if (locked || !w.lock.isLocked(e)) {
                    MenuRow("lock", stringResource(if (locked) R.string.lock_channel_off else R.string.lock_channel)) { w.toggleLock(e) }
                }
                MenuRow("list", stringResource(R.string.org_title) + "…") { w.openOrganise(e) }
            }
        }
    }
    LaunchedEffect(Unit) { awaitFrame(); quietly { first.requestFocus() } }
}

/** A group's menu (OK held or Menu): lock it, or unlock it. */
@Composable
private fun GroupMenu(w: WatchState, g: String) {
    val first = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().padding(start = SAFE_X + GROUPS_W + 30.dp, top = 110.dp)) {
        Glass(Modifier.width(360.dp.withText), radius = 22.dp) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                BasicText(groupLabel(w, g), Modifier.padding(start = 4.dp, bottom = 4.dp), style = T.ui(14, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                MenuRow("lock", stringResource(if (w.lock.isGroupLocked(g)) R.string.lock_group_off else R.string.lock_group), first) { w.toggleGroupLock(g) }
            }
        }
    }
    LaunchedEffect(Unit) { awaitFrame(); quietly { first.requestFocus() } }
}

@Composable
internal fun MenuRow(icon: String, text: String, focus: FocusRequester? = null, onClick: () -> Unit) {
    FocusRow(onClick, Modifier.fillMaxWidth(), radius = 12.dp, focusRequester = focus) { f ->
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(icon, 19.dp, if (f) INK_ON_WHITE else Color.White)
            BasicText(text, Modifier.padding(start = 10.dp), style = T.ui(13, FontWeight.Medium, if (f) INK_ON_WHITE else Color.White), maxLines = 1)
        }
    }
}

/** A group: icon, name and count; focusing it shows its channels next to it. */
@Composable
private fun GroupRow(
    name: String,
    selected: Boolean,
    onClick: () -> Unit = {},
    icon: String? = null,
    count: String? = null,
    focus: FocusRequester? = null,
    onMenu: (() -> Unit)? = null,
    onFocus: (Boolean) -> Unit,
) {
    FocusRow(onClick, Modifier.fillMaxWidth().onFocusChanged { onFocus(it.isFocused) }, radius = 11.dp, focusRequester = focus,
        idle = if (selected) Color.White.copy(alpha = 0.13f) else Color.Transparent, onLongClick = onMenu) { f ->
        val color = if (f) INK_ON_WHITE else if (selected) T.white else T.dim
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.let { LineIcon(it, 16.dp, color); Spacer(Modifier.width(9.dp)) }
            // One line; a name that does not fit scrolls past while its row has the focus.
            BasicText(name, Modifier.weight(1f).let { if (f) it.basicMarquee(iterations = Int.MAX_VALUE) else it },
                style = T.ui(12, FontWeight.Medium, color), maxLines = 1, overflow = if (f) TextOverflow.Clip else TextOverflow.Ellipsis)
            count?.let { BasicText(it, Modifier.padding(start = 4.dp), style = T.ui(10, color = if (f) INK_SUB else T.faint), maxLines = 1) }
        }
    }
}

/** A channel: number, logo, name, what is on now with how far along it is, and what comes next (with its time). */
@Composable
private fun ChannelRow(w: WatchState, e: Lineup.Entry, focus: FocusRequester?, onFocus: (Boolean) -> Unit = {}, onMenu: () -> Unit, onClick: () -> Unit) {
    // Right: this channel's programmes (earlier ones from the archive).
    FocusRow(onClick, Modifier.fillMaxWidth().onFocusChanged { onFocus(it.isFocused) }.onKeyEvent { k ->
        if (k.key == Key.DirectionRight && k.type == KeyEventType.KeyDown) { w.openSchedule(e); true } else false
    }, radius = 12.dp, focusRequester = focus, idle = Color.Transparent, onLongClick = onMenu) { f ->
        val (now, next) = remember(e, w.guide, w.clock, w.lock.hides(e)) { w.nowAndNext(e) }
        Row(Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.width(32.dp.withText), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (e == w.current) Box(Modifier.padding(end = 4.dp).size(5.dp).clip(CircleShape).background(OK_GREEN))
                BasicText("${w.numberOf(e)}", style = T.ui(12, FontWeight.Medium, if (f) INK_SUB else T.faint), maxLines = 1)
            }
            Spacer(Modifier.width(10.dp))
            ChannelTile(w.logos, e, 40.dp, f)
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(e.name, Modifier.weight(1f, fill = false), style = T.ui(13, FontWeight.Bold, if (f) INK_ON_WHITE else T.white),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (e.catchUp != null) LineIcon("refresh", 11.dp, if (f) CATCH_UP_ON_WHITE else CATCH_UP, Modifier.padding(start = 5.dp))
                    if (w.lock.isLocked(e)) LineIcon("lock", 11.dp, if (f) INK_SUB else T.dim, Modifier.padding(start = 5.dp))
                    if (w.isFavourite(e)) LineIcon("star", 11.dp, if (f) INK_SUB else WARN, Modifier.padding(start = 4.dp))
                }
                now?.let { BasicText(it.title, style = T.ui(11, color = if (f) INK_SUB else T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                now?.let { Progress(it, w.clock, Modifier.padding(top = 4.dp, end = 12.dp).fillMaxWidth(), focused = f, thin = true) }
            }
            // What comes next: its start time and title.
            Column(Modifier.padding(start = 12.dp).width(NEXT_W)) {
                next?.let {
                    BasicText(remember(it.start) { clock(it.start) }, style = T.ui(10, FontWeight.Medium, if (f) INK_SUB else T.faint), maxLines = 1)
                    BasicText(it.title, style = T.ui(11, color = if (f) INK_SUB else T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Watching back and Up/Down pressed: stay, or back to live TV? */
@Composable
private fun LiveAsk(w: WatchState) = Question(
    title = stringResource(R.string.live_ask_title),
    text = w.archive?.let { stringResource(R.string.live_ask_text, it.title) },
    stay = stringResource(R.string.live_ask_stay), onStay = w::stayInArchive,
    go = stringResource(R.string.archive_live), onGo = w::backToLive,
)

/** Closing the app, asked first (Back twice on the picture, or Settings); Back also stays. */
@Composable
private fun CloseAsk(w: WatchState, onClose: () -> Unit) = Question(
    title = stringResource(R.string.close_title),
    text = if (w.reminderAhead) stringResource(R.string.close_reminder) else null,
    stay = stringResource(if (w.overlay == Overlay.NONE) R.string.close_stay else R.string.cancel), onStay = w::stayOpen,
    go = stringResource(R.string.close_yes), onGo = onClose,
)

/** Hours without a key: still there? Without an answer the app closes. */
@Composable
private fun StillAsk(w: WatchState, onClose: () -> Unit) = Question(
    title = stringResource(R.string.still_title),
    text = stringResource(R.string.still_text, StillWatching.ANSWER_MINUTES),
    stay = stringResource(R.string.close_stay), onStay = w::stillHere,
    go = stringResource(R.string.close_yes), onGo = onClose,
)

/** A reminder for a programme: only this time, or for every episode. */
@Composable
private fun FollowAsk(w: WatchState, e: Lineup.Entry, p: com.tinteractive.mytvlive.data.Programme) = Question(
    title = p.title,
    text = stringResource(R.string.follow_ask, clock(p.start), e.name),
    stay = stringResource(R.string.follow_once), onStay = w::remindOnce,
    go = stringResource(R.string.follow_all), onGo = w::remindAlways,
)

/**
 * A question in the middle of the screen, over what is there: two buttons of the same width. The focus starts on
 * staying and does not leave the card for the screen under it.
 */
@Composable
private fun Question(title: String, text: String?, stay: String, onStay: () -> Unit, go: String, onGo: () -> Unit) {
    val first = remember { FocusRequester() }
    val shape = RoundedCornerShape(28.dp)
    val center = androidx.compose.ui.text.style.TextAlign.Center
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(460.dp.withText).clip(shape).background(TILE_DARK).border(1.dp, EDGE, shape)
                .padding(horizontal = 24.dp, vertical = 26.dp)
                .focusProperties { onExit = { cancelFocusChange() } }.focusGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(title, style = T.style(23, FontWeight.Bold).copy(textAlign = center), maxLines = 2, overflow = TextOverflow.Ellipsis)
            text?.let {
                BasicText(it, Modifier.padding(top = 7.dp), style = T.style(16, color = T.dim).copy(textAlign = center), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.padding(top = 21.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                QuestionButton(stay, onStay, Modifier.weight(1f), first)
                QuestionButton(go, onGo, Modifier.weight(1f))
            }
        }
    }
    LaunchedEffect(Unit) {
        awaitFrame()
        quietly { first.requestFocus() }
    }
}

@Composable
private fun QuestionButton(text: String, onClick: () -> Unit, modifier: Modifier, focus: FocusRequester? = null) {
    FocusRow(onClick, modifier, radius = 24.dp, focusRequester = focus, idle = Color.White.copy(alpha = 0.12f)) { f ->
        Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            BasicText(text, style = T.style(18, FontWeight.Medium, if (f) INK_ON_WHITE else T.white), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Once after an update: "Updated to version …", top left, for a few seconds. */
@Composable
private fun UpdatedNote() {
    val version = com.tinteractive.mytvlive.data.Updates.ui.justUpdated
    if (version.isEmpty()) return
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(version) {
        delay(UPDATED_NOTE_MS)
        com.tinteractive.mytvlive.data.Updates.announced(context)
    }
    Box(Modifier.fillMaxSize().padding(start = SAFE_X, top = SAFE_Y + 10.dp)) {
        Glass(radius = 19.dp) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon("check", 16.dp, OK_GREEN)
                BasicText(stringResource(R.string.upd_updated, version), Modifier.padding(start = 8.dp), style = T.ui(12, FontWeight.Medium))
            }
        }
    }
}

private const val UPDATED_NOTE_MS = 8_000L

/** A programme with a reminder begins in a moment: said at the top right, over whatever is on screen. */
@Composable
private fun ReminderCard(w: WatchState) {
    val r = w.reminderDue ?: return
    val e = w.reminderChannel(r) ?: return
    val begun = w.clock >= r.start
    Box(Modifier.fillMaxSize().padding(top = SAFE_Y + 10.dp, end = SAFE_X), contentAlignment = Alignment.TopEnd) {
        Glass(Modifier.width(430.dp.withText)) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineIcon("bell", 14.dp, T.soft(0.75f))
                    BasicText(if (begun) stringResource(R.string.remind_begun) else stringResource(R.string.remind_soon, clock(r.start)),
                        Modifier.padding(start = 7.dp), style = T.ui(11, FontWeight.Medium, T.soft(0.75f)), maxLines = 1)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChannelTile(w.logos, e, 40.dp)
                    Column(Modifier.padding(start = 12.dp)) {
                        BasicText(r.title, style = T.ui(15, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(e.name, style = T.ui(11, color = T.soft(0.7f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                // The keys only work on the picture: in a menu the card is just a notice.
                if (w.overlay == Overlay.NONE) {
                    KeyHints(listOf("OK" to stringResource(R.string.hint_watch), stringResource(R.string.key_back) to stringResource(R.string.remind_close)))
                }
            }
        }
    }
}

/** A programme from the archive goes on where it was left: said at the top right, with OK for its start. */
@Composable
private fun ResumedCard(w: WatchState) {
    val at = w.resumedAt ?: return
    if (w.overlay != Overlay.NONE) return
    Box(Modifier.fillMaxSize().padding(top = SAFE_Y + 10.dp, end = SAFE_X), contentAlignment = Alignment.TopEnd) {
        Glass(Modifier.width(300.dp.withText)) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText(stringResource(R.string.resume_from, duration(at)), style = T.ui(15, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                KeyHints(listOf("OK" to stringResource(R.string.opt_from_start)))
            }
        }
    }
}

/** The sleep timer closes the app in a moment: said at the top right, over whatever is on screen. */
@Composable
private fun SleepCard(w: WatchState) {
    Box(Modifier.fillMaxSize().padding(top = SAFE_Y + 10.dp, end = SAFE_X), contentAlignment = Alignment.TopEnd) {
        Glass(Modifier.width(430.dp.withText)) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineIcon("moon", 14.dp, T.soft(0.75f))
                    BasicText(stringResource(R.string.opt_sleep), Modifier.padding(start = 7.dp), style = T.ui(11, FontWeight.Medium, T.soft(0.75f)), maxLines = 1)
                }
                BasicText(stringResource(R.string.sleep_soon), style = T.ui(15, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                // The keys only work on the picture: in a menu the card is just a notice.
                if (w.overlay == Overlay.NONE) {
                    KeyHints(listOf("OK" to stringResource(R.string.sleep_longer, SleepTimer.LONGER), stringResource(R.string.key_back) to stringResource(R.string.sleep_stop)))
                }
            }
        }
    }
}

/** Keys and what they do, as small chips on one line ("OK Zenders  ▶ Opties"). */
@Composable
internal fun KeyHints(keys: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        keys.forEach { (k, text) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 4.dp)) {
                    BasicText(k, style = T.ui(10, FontWeight.Bold), maxLines = 1)
                }
                Spacer(Modifier.width(4.dp))
                BasicText(text, style = T.ui(10, color = T.soft(0.62f)), maxLines = 1)
            }
        }
    }
}

/** "nog 13 min", "nog 1 uur 48 min": how long until [ms] from now. */
@Composable
internal fun untilText(ms: Long): String {
    val minutes = ((ms + 59_999L) / 60_000L).toInt().coerceAtLeast(0)
    return if (minutes >= 60) stringResource(R.string.in_hours_min, minutes / 60, minutes % 60) else stringResource(R.string.in_min, minutes)
}


/** The catch-up colour on a white (focused) row. */
internal val CATCH_UP_ON_WHITE = Color(0xFF1F6FB2)
