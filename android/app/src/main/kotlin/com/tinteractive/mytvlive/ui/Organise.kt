// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import android.view.KeyEvent as AndroidKey
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinteractive.mytvlive.AppState
import com.tinteractive.mytvlive.OrganiseState
import com.tinteractive.mytvlive.OrganiseState.Action
import com.tinteractive.mytvlive.OrganiseState.Area
import com.tinteractive.mytvlive.R
import com.tinteractive.mytvlive.WatchState
import com.tinteractive.mytvlive.data.Lineup
import com.tinteractive.mytvlive.data.Regions
import com.tinteractive.mytvlive.quietly
import kotlinx.coroutines.android.awaitFrame
import java.text.NumberFormat

/**
 * Organise channels (channel menu or Settings), full screen as in the design (1 cqw = 9.6 dp, text [UI_SCALE] larger),
 * on a solid background. Left: the title; all channels; COUNTRIES with their counts and "Choose countries…"; YOUR
 * GROUPS (favourites, own groups, "+ New group"); the provider's groups; switched off; the phone's QR code at the
 * bottom. Right: one bar with the search field, how many are chosen and the actions; the view's channels; the keys.
 * See [OrganiseState] for what the keys do.
 */
@Composable
fun OrganiseScreen(w: WatchState, app: AppState) {
    val o = w.organise
    o.chooseCountries = { app.chooseCountries() }
    val focus = remember { FocusRequester() }
    val list = rememberLazyListState()
    val viewList = rememberLazyListState()
    // [0] OK is down, [1] it became a hold (select all) — the release then does nothing more.
    val ok = remember { BooleanArray(2) }
    val views = o.views
    val rows = o.rows()
    val nf = NumberFormat.getIntegerInstance()
    val locale = LocalConfiguration.current.locales[0]
    // Channels per provider group and per country: one pass over the list, again only when it changes.
    val counts = remember(w.entries, w.arrangement) {
        val m = HashMap<String, Int>()
        w.entries.forEach { e ->
            e.groups.forEach { g -> m[g] = (m[g] ?: 0) + 1 }
            val c = OrganiseState.COUNTRY + e.region
            m[c] = (m[c] ?: 0) + 1
        }
        m
    }
    fun countOf(v: String?): Int? = when {
        v == null -> w.entries.size
        OrganiseState.isAction(v) -> null
        v == WatchState.OFF -> w.offEntries.size
        v == WatchState.FAVOURITES || w.isOwnGroup(v) -> w.channelsIn(v).size
        else -> counts[v] ?: 0
    }
    val byKey = remember(w.regions) { w.regions.associateBy { OrganiseState.COUNTRY + it.key } }
    // The left column: views with small-caps headings before the countries, your groups and the provider's groups.
    val headCountries = stringResource(R.string.step_countries)
    val headYours = stringResource(R.string.org_your_groups)
    val headTheirs = stringResource(R.string.org_provider_groups)
    val side = remember(views, headCountries, headYours, headTheirs) {
        buildList<Side> {
            var section = ""
            views.forEachIndexed { i, v ->
                val now = when {
                    v == null -> ""
                    v.startsWith(OrganiseState.COUNTRY) || v == OrganiseState.CHOOSE_COUNTRIES -> headCountries
                    v == WatchState.FAVOURITES || w.isOwnGroup(v) || v == OrganiseState.NEW_GROUP -> headYours
                    v == WatchState.OFF -> section
                    else -> headTheirs
                }
                if (now != section && now.isNotEmpty()) add(Side.Head(now))
                section = now
                add(Side.View(i, v))
            }
        }
    }
    // A card over what it was opened from: Settings (dimmed behind it), or the picture, which keeps playing.
    Box(Modifier.fillMaxSize().then(if (w.overSettings) Modifier.background(SCREEN_BG) else Modifier)) {
    if (w.overSettings) SettingsSide(channels = true)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)))
    Box(
        Modifier.fillMaxSize().padding(horizontal = SAFE_X, vertical = SAFE_Y).clip(RoundedCornerShape(28.dp)).background(TILE_DARK)
            .focusRequester(focus)
            .onKeyEvent { e -> organiseKeyEvent(o, e, ok, (list.layoutInfo.visibleItemsInfo.size - 1).coerceAtLeast(1)) }
            .focusable(),
    ) {
        Column(Modifier.padding(start = CARD_PAD, top = 20.dp, bottom = 18.dp).width(LEFT_W).fillMaxHeight()) {
            BasicText(stringResource(R.string.org_title), Modifier.padding(start = 7.dp, bottom = 10.dp), style = T.style(26, FontWeight.Bold), maxLines = 1)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = viewList, userScrollEnabled = false, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items(side) { item ->
                    when (item) {
                        is Side.Head -> SmallCaps(item.text)
                        is Side.View -> {
                            val v = item.key
                            val region = v?.let { byKey[it] }
                            val label = when {
                                region != null -> regionName(region, locale)
                                v == OrganiseState.CHOOSE_COUNTRIES -> stringResource(R.string.org_choose_countries)
                                v == OrganiseState.NEW_GROUP -> stringResource(R.string.org_add_group)
                                else -> groupLabel(w, v)
                            }
                            val icon = when {
                                v == null -> "list"
                                v == WatchState.FAVOURITES -> "star"
                                w.isOwnGroup(v) -> "folder"
                                v == WatchState.OFF -> "eye_off"
                                v == OrganiseState.CHOOSE_COUNTRIES -> "globe"
                                else -> null
                            }
                            ViewRow(
                                label, countOf(v)?.let(nf::format), icon, code = region?.let(::shortCode),
                                shown = v == o.view, focused = o.area == Area.GROUPS && item.index == o.groupIndex,
                                dim = v == WatchState.OFF || OrganiseState.isAction(v),
                            )
                        }
                    }
                }
            }
            w.organiseLink?.let { PhoneCard(it) }
        }
        Column(Modifier.fillMaxSize().padding(start = CARD_PAD + LEFT_W + 22.dp, end = CARD_PAD, top = 20.dp, bottom = 18.dp)) {
            // One bar, as in the design: the search field, how many are chosen, the actions (dimmed while moving).
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                o.actions.forEachIndexed { i, a ->
                    val focused = o.moving == null && o.area == Area.ACTIONS && i == o.actionIndex
                    if (a == Action.SEARCH) {
                        SearchField(o.filter, focused, Modifier.weight(1f))
                        val inView = if (o.selected.isEmpty()) 0 else rows.count { it.id in o.selected }
                        if (o.typed.isNotEmpty()) BasicText(o.typed, style = T.ui(18, FontWeight.Bold))
                        // How many are chosen (the view's size stands on the left already).
                        if (o.selected.isNotEmpty()) {
                            BasicText(stringResource(R.string.org_selected_of, nf.format(inView), nf.format(rows.size)), style = T.ui(11, color = OK_GREEN), maxLines = 1)
                        }
                    } else {
                        ActionChip(actionLabel(a, o), focused, dim = o.moving != null)
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (rows.isEmpty()) {
                    BasicText(stringResource(R.string.org_empty), Modifier.padding(10.dp), style = T.ui(13, color = T.dim))
                } else {
                    val block = o.moving?.toHashSet().orEmpty()
                    val numbered = o.view == null && o.filter.isBlank()
                    LazyColumn(Modifier.fillMaxSize(), state = list, userScrollEnabled = false, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        // Keyed by position while moving: keyed by channel, the list would hold the lifted channel still on screen.
                        itemsIndexed(rows, key = if (o.moving == null) { _, e -> e.id } else null) { i, e ->
                            ChannelLine(w, e, if (numbered) i + 1 else w.numberOf(e), checked = e.id in o.selected,
                                cursor = o.area == Area.LIST && i == o.cursor, lifted = e.id in block)
                        }
                    }
                }
            }
            if (o.moving != null) {
                BasicText(stringResource(R.string.org_move_hint), Modifier.padding(start = 4.dp, top = 12.dp), style = T.ui(10, color = HINT),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Hints(
                    listOf(
                        "OK" to stringResource(R.string.org_hint_choose),
                        "▲" to stringResource(R.string.org_hint_actions),
                        stringResource(R.string.hint_ok_long) to stringResource(R.string.org_select_all),
                        stringResource(R.string.org_hint_phone_key) to stringResource(R.string.org_hint_phone),
                    ),
                    Modifier.padding(start = 4.dp, top = 12.dp),
                )
            }
        }
        if (o.picking) GroupPicker(w, o)
        if (o.naming) NameDialog(o)
        if (o.filtering) FilterDialog(o)
    }
    }
    LaunchedEffect(o.naming, o.filtering) {
        if (!o.naming && !o.filtering) {
            awaitFrame()
            quietly { focus.requestFocus() }
        }
    }
    // First on the channel the screen was opened for (a few rows from the top), then only as far as needed.
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(o.cursor, o.view, o.filter) {
        if (first[0]) {
            first[0] = false
            list.scrollToItem((o.cursor - ROWS_ABOVE).coerceAtLeast(0))
        } else {
            list.keepInView(o.cursor)
        }
    }
    LaunchedEffect(o.groupIndex, side) {
        val i = side.indexOfFirst { it is Side.View && it.index == o.groupIndex }
        // The heading above the first view of a section scrolls in with it.
        if (i > 0 && side[i - 1] is Side.Head) viewList.keepInView(i - 1)
        if (i >= 0) viewList.keepInView(i)
    }
}

/** The left column's items: a small-caps heading, or a view ([index] into [OrganiseState.views]). */
private sealed interface Side {
    data class Head(val text: String) : Side
    data class View(val index: Int, val key: String?) : Side
}

private val LEFT_W = 270.dp
private val CARD_PAD = 22.dp
private val HINT = Color.White.copy(alpha = 0.62f)
private const val ROWS_ABOVE = 3
/** Key repeats before a held OK counts as held, for remotes that do not mark long presses. */
private const val HELD_REPEATS = 8

/** "NL", or the provider's short code for a region or theme. */
private fun shortCode(r: Regions.Region): String = r.code.take(3).uppercase()

private fun organiseKeyEvent(o: OrganiseState, e: KeyEvent, ok: BooleanArray, page: Int): Boolean {
    // While naming a group or typing a search, the text field and its buttons have the keys.
    if (o.naming || o.filtering) return false
    val n = e.nativeKeyEvent
    val down = e.type == KeyEventType.KeyDown
    val k = when (n.keyCode) {
        AndroidKey.KEYCODE_DPAD_UP -> OrganiseState.Key.UP
        AndroidKey.KEYCODE_DPAD_DOWN -> OrganiseState.Key.DOWN
        AndroidKey.KEYCODE_DPAD_LEFT -> OrganiseState.Key.LEFT
        AndroidKey.KEYCODE_DPAD_RIGHT -> OrganiseState.Key.RIGHT
        AndroidKey.KEYCODE_CHANNEL_DOWN, AndroidKey.KEYCODE_PAGE_UP -> OrganiseState.Key.PAGE_UP
        AndroidKey.KEYCODE_CHANNEL_UP, AndroidKey.KEYCODE_PAGE_DOWN -> OrganiseState.Key.PAGE_DOWN
        AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER -> {
            okKey(o, e, ok, page)
            return true
        }
        in AndroidKey.KEYCODE_0..AndroidKey.KEYCODE_9 -> {
            if (down && n.repeatCount == 0) o.digit(n.keyCode - AndroidKey.KEYCODE_0)
            return true
        }
        else -> return false
    }
    if (down) o.key(k, page, n.repeatCount > 0)
    return true
}

/** OK on release (so the press that opened something is not also a choice); held = select everything in the view. */
private fun okKey(o: OrganiseState, e: KeyEvent, ok: BooleanArray, page: Int) {
    val n = e.nativeKeyEvent
    if (e.type == KeyEventType.KeyDown) {
        if (n.repeatCount == 0) {
            ok[0] = true
            ok[1] = false
        } else if ((n.isLongPress || n.repeatCount >= HELD_REPEATS) && ok[0] && !ok[1]) {
            ok[1] = true
            o.key(OrganiseState.Key.OK_HELD, page, false)
        }
    } else if (e.type == KeyEventType.KeyUp) {
        if (ok[0] && !ok[1]) o.key(OrganiseState.Key.OK, page, false)
        ok[0] = false
    }
}

@Composable
private fun actionLabel(a: Action, o: OrganiseState): String = stringResource(
    when (a) {
        Action.SEARCH -> R.string.search_title
        Action.MOVE -> R.string.org_move
        Action.TO_GROUP -> R.string.org_to_group
        Action.FAVOURITE -> R.string.opt_favourite
        Action.OFF -> if (o.view == WatchState.OFF) R.string.org_switch_on else R.string.org_switch_off
        Action.OUT_OF_GROUP -> R.string.org_out_of_group
        Action.CLEAR -> R.string.org_clear
    },
)

/** The search field at the start of the bar (the design's .field): the search icon and the filter, or "Search". */
@Composable
private fun SearchField(filter: String, focused: Boolean, modifier: Modifier) {
    val color = if (focused) INK_ON_WHITE else if (filter.isEmpty()) T.faint else T.white
    Row(
        modifier.widthIn(min = 200.dp).clip(RoundedCornerShape(17.dp)).background(if (focused) Color.White else Color.White.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon("search", 15.dp, color)
        BasicText(filter.ifEmpty { stringResource(R.string.search_title) }, Modifier.padding(start = 9.dp), style = T.ui(12, color = color),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** An action (the design's .act): white when in focus, dimmed while moving. */
@Composable
private fun ActionChip(text: String, focused: Boolean, dim: Boolean) {
    Box(
        Modifier.clip(RoundedCornerShape(19.dp)).background(if (focused) Color.White else Color.White.copy(alpha = if (dim) 0.05f else 0.10f))
            .padding(horizontal = 13.dp, vertical = 8.dp),
    ) {
        BasicText(text, style = T.ui(11, FontWeight.Medium, if (focused) INK_ON_WHITE else if (dim) T.faint else T.white), maxLines = 1)
    }
}

/** A small-caps heading in the left column (the design's .label). */
@Composable
private fun SmallCaps(text: String) {
    BasicText(text.uppercase(LocalConfiguration.current.locales[0]), Modifier.padding(start = 7.dp, top = 10.dp, bottom = 2.dp),
        style = T.ui(9, FontWeight.Medium, T.faint).copy(letterSpacing = 1.6.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** A view on the left (the design's .og): code or icon, name, count; the one shown lighter, the one in focus white. */
@Composable
private fun ViewRow(name: String, count: String?, icon: String?, code: String?, shown: Boolean, focused: Boolean, dim: Boolean) {
    val color = when {
        focused -> INK_ON_WHITE
        dim -> Color.White.copy(alpha = 0.55f)
        shown -> T.white
        else -> T.dim
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (focused) Color.White else if (shown) Color.White.copy(alpha = 0.13f) else Color.Transparent)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            code != null -> BasicText(code, Modifier.width(36.dp), style = T.ui(12, FontWeight.Bold, color), maxLines = 1)
            icon != null -> {
                LineIcon(icon, 16.dp, color)
                Spacer(Modifier.width(11.dp))
            }
        }
        BasicText(name, Modifier.weight(1f), style = T.ui(12, FontWeight.Medium, color), maxLines = 1, overflow = TextOverflow.Ellipsis)
        count?.let { BasicText(it, Modifier.padding(start = 8.dp), style = T.ui(10, color = if (focused) INK_SUB else T.faint), maxLines = 1) }
    }
}

/**
 * A channel (the design's .oc): tick circle, number, logo, name, favourite star, the provider's group on the right;
 * chosen rows green, white under the cursor, lighter while being moved.
 */
@Composable
private fun ChannelLine(w: WatchState, e: Lineup.Entry, number: Int, checked: Boolean, cursor: Boolean, lifted: Boolean) {
    val bg = when {
        cursor -> Color.White
        lifted -> Color.White.copy(alpha = 0.18f)
        checked -> OK_GREEN.copy(alpha = 0.16f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(15.dp)).background(bg).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val circle = Modifier.size(22.dp).clip(CircleShape)
        if (checked) {
            Box(circle.background(OK_GREEN), contentAlignment = Alignment.Center) { LineIcon("check", 14.dp, Color.White) }
        } else {
            Box(circle.border(2.dp, if (cursor) Color.Black.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.4f), CircleShape))
        }
        BasicText(if (number > 0) "$number" else "–", Modifier.padding(start = 6.dp, end = 12.dp).width(40.dp),
            style = T.ui(10, FontWeight.Medium, if (cursor) INK_SUB else T.faint).copy(textAlign = TextAlign.End), maxLines = 1)
        ChannelTile(w.logos, e, 41.dp, cursor)
        BasicText(e.name, Modifier.padding(start = 12.dp).weight(1f), style = T.ui(12, FontWeight.Medium, if (cursor) INK_ON_WHITE else T.white),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (w.isFavourite(e)) LineIcon("star", 15.dp, if (cursor) INK_SUB else WARN, Modifier.padding(start = 8.dp))
        e.groups.firstOrNull()?.let { g ->
            BasicText(w.groupName(g), Modifier.padding(start = 12.dp).widthIn(max = 200.dp), style = T.ui(10, color = if (cursor) INK_SUB else T.faint),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The keys at the bottom (the design's .hint): each key as a chip, then what it does. */
@Composable
private fun Hints(keys: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically) {
        keys.forEach { (k, text) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 1.dp)) {
                    BasicText(k, style = T.ui(10, FontWeight.Bold), maxLines = 1)
                }
                BasicText(text, Modifier.padding(start = 6.dp), style = T.ui(10, color = HINT), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The phone page's QR code and address, compact at the bottom of the left column. */
@Composable
private fun PhoneCard(link: WatchState.Link) {
    val qr = remember(link.url) { qrBitmap(link.url) }
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(TILE_DARK).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(qr, null, Modifier.size(80.dp).clip(RoundedCornerShape(8.dp)).background(Color.White).padding(5.dp), filterQuality = FilterQuality.None)
        Column(Modifier.padding(start = 11.dp)) {
            BasicText(stringResource(R.string.org_phone_title), style = T.ui(11, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(stringResource(R.string.org_phone_text), style = T.ui(10, color = T.dim), maxLines = 2)
            BasicText(link.address, Modifier.padding(top = 3.dp), style = T.ui(10, FontWeight.Medium, T.faint), maxLines = 1)
            BasicText(link.pin, style = T.ui(10, FontWeight.Medium, T.faint).copy(letterSpacing = 1.5.sp), maxLines = 1)
        }
    }
}

/** "To group…": the own groups, then "New group…". */
@Composable
private fun GroupPicker(w: WatchState, o: OrganiseState) {
    val state = rememberLazyListState()
    val labels = w.arrangement.own.map { it.name } + stringResource(R.string.org_new_group)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
        Box(Modifier.width(400.dp).heightIn(max = 400.dp).shadow(18.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(TILE_DARK)) {
            LazyColumn(Modifier.padding(10.dp), state = state, userScrollEnabled = false) {
                itemsIndexed(labels) { i, label ->
                    val f = i == o.pickIndex
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (f) Color.White else Color.Transparent)
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LineIcon(if (i < labels.size - 1) "folder" else "list", 16.dp, if (f) INK_ON_WHITE else T.dim)
                        BasicText(label, Modifier.padding(start = 11.dp), style = T.ui(13, FontWeight.Medium, if (f) INK_ON_WHITE else T.white),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    LaunchedEffect(o.pickIndex) { state.keepInView(o.pickIndex) }
}

/** "New group…": the name (the TV's keyboard opens on OK), then Make or Cancel. */
@Composable
private fun NameDialog(o: OrganiseState) {
    val field = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(560.dp).clip(RoundedCornerShape(24.dp)).background(TILE_DARK).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BasicText(stringResource(R.string.org_new_group), style = T.ui(18, FontWeight.Bold))
            TextFieldRow(stringResource(R.string.org_group_name), o.newName, stringResource(R.string.org_group_hint), { o.newName = it }, focusRequester = field)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(stringResource(R.string.org_make), o::finishNaming, enabled = o.newName.isNotBlank())
                PillButton(stringResource(R.string.cancel), o::cancelNaming)
            }
        }
    }
    LaunchedEffect(Unit) {
        awaitFrame()
        quietly { field.requestFocus() }
    }
}

/** Search: part of a channel name (the TV's keyboard opens on OK), then Search, or Clear to show everything again. */
@Composable
private fun FilterDialog(o: OrganiseState) {
    val field = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(560.dp).clip(RoundedCornerShape(24.dp)).background(TILE_DARK).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BasicText(stringResource(R.string.search_title), style = T.ui(18, FontWeight.Bold))
            TextFieldRow(stringResource(R.string.org_filter_label), o.filterDraft, stringResource(R.string.org_group_hint), { o.filterDraft = it },
                focusRequester = field)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(stringResource(R.string.search_title), o::finishFilter)
                PillButton(stringResource(R.string.org_clear), o::clearFilter)
            }
        }
    }
    LaunchedEffect(Unit) {
        awaitFrame()
        quietly { field.requestFocus() }
    }
}
