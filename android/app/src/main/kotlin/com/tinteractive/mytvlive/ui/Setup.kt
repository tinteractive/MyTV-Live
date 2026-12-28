// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.tinteractive.mytvlive.AppState
import com.tinteractive.mytvlive.AppState.Action
import com.tinteractive.mytvlive.AppState.Screen
import com.tinteractive.mytvlive.AppState.Step
import com.tinteractive.mytvlive.LANGUAGES
import com.tinteractive.mytvlive.LANGUAGE_NAMES
import com.tinteractive.mytvlive.MainActivity
import com.tinteractive.mytvlive.R
import com.tinteractive.mytvlive.data.Regions
import com.tinteractive.mytvlive.data.Playlist
import com.tinteractive.mytvlive.data.Prefs
import com.tinteractive.mytvlive.quietly
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

/** The whole app for now: the setup wizard, or (once set up) the subscription's summary until the channels play. */
@Composable
fun AppScreen(state: AppState, onExit: () -> Unit, onLanguage: (String?) -> Unit) {
    // Back is handled here, before the focused item sees it: inside a list or grid Compose would use it to leave that.
    Box(
        Modifier.fillMaxSize().background(SCREEN_BG).onPreviewKeyEvent { e ->
            if (e.key != androidx.compose.ui.input.key.Key.Back) return@onPreviewKeyEvent false
            if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyUp && !state.back()) onExit()
            true
        },
    ) {
        if (state.setup) SetupScreen(state, onLanguage)
    }
}

/** The numbered steps (the start and end pages are not steps, as in MyTV's welcome). */
private val NUMBERED = listOf(
    Step.LANGUAGE to R.string.step_language, Step.SUBSCRIPTION to R.string.step_subscription, Step.COUNTRIES to R.string.step_channels,
)

/**
 * The setup wizard, laid out like MyTV's welcome: the step's title and one line about it, its content, and always the
 * same buttons in the same place at the bottom right (Back, and the step's main action). The steps sit at the top
 * rather than in a column on the left, so the subscription step has room for the phone's QR code next to the form.
 */
@Composable
private fun SetupScreen(state: AppState, onLanguage: (String?) -> Unit) {
    val action = remember { FocusRequester() }
    // Opened from Settings: a card over Settings. In the wizard: the app's name and the steps across the top.
    val editing = state.editing
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    if (editing) {
        // Settings stays behind, dimmed; the screen is a card over it (Back, Save or Done returns to Settings).
        Box(Modifier.fillMaxSize()) { SettingsSide(channels = state.step == Step.COUNTRIES) }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)))
    }
    Column(
        if (editing) {
            Modifier.width(840.dp).fillMaxHeight().padding(vertical = SAFE_Y).clip(RoundedCornerShape(28.dp)).background(TILE_DARK)
                .padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 20.dp)
        } else {
            Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 30.dp, bottom = 26.dp)
        },
    ) {
        val intro = state.step == Step.INTRO
        // The welcome page has its own layout (the logo, and the steps as a list): no header, no title row.
        if (!editing && !intro) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(stringResource(R.string.app_name), style = T.style(16, FontWeight.Medium, T.faint))
                Box(Modifier.padding(start = 7.dp, bottom = 8.dp).size(7.dp).clip(CircleShape).background(LIVE_RED))
                Spacer(Modifier.weight(1f))
                Stepper(state.step)
            }
        }
        val (title, sub) = when (state.step) {
            Step.INTRO -> R.string.wel_title to R.string.wel_later
            Step.LANGUAGE -> R.string.step_language to R.string.step_language_lead
            Step.SUBSCRIPTION -> R.string.step_subscription to R.string.step_subscription_lead
            Step.COUNTRIES -> (if (editing) R.string.step_countries else R.string.step_channels) to R.string.step_countries_lead
            Step.DONE -> R.string.step_done to R.string.step_done_lead
        }
        if (!intro) Row(Modifier.padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state.step == Step.DONE) {
                Box(Modifier.padding(end = 14.dp).size(34.dp).clip(CircleShape).background(OK_GREEN), contentAlignment = Alignment.Center) {
                    LineIcon("check", 22.dp, Color.White)
                }
            }
            BasicText(stringResource(title), Modifier.weight(1f), style = T.style(if (editing) 26 else 30, FontWeight.Bold))
            // Countries: how many channels the choice makes, next to the title (the columns below need the room).
            if (state.step == Step.COUNTRIES && state.regions != null) {
                val nf = NumberFormat.getIntegerInstance()
                BasicText(stringResource(R.string.countries_summary, nf.format(state.shownCount), nf.format(state.totalCount)),
                    Modifier.padding(bottom = 4.dp), style = T.style(if (editing) 14 else 18, FontWeight.Medium))
            }
        }
        val found = if (state.step == Step.COUNTRIES) foundSummary(state) else null
        if (intro) {
            // Nothing here: the page says it all itself.
        } else if (found != null) {
            // Choosing countries follows loading directly: first what was found.
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon("check", 20.dp, OK_GREEN)
                BasicText(found, Modifier.padding(start = 8.dp), style = T.style(17, color = T.dim), maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        } else {
            BasicText(stringResource(sub), Modifier.padding(top = 6.dp), style = T.style(17, color = T.dim), maxLines = 1)
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 20.dp)) {
            when (state.step) {
                Step.INTRO -> Intro()
                Step.LANGUAGE -> Language(state, onLanguage)
                Step.SUBSCRIPTION -> Subscription(state)
                Step.COUNTRIES -> CountriesStep(state, columns = COUNTRY_COLUMNS)
                Step.DONE -> Done(guideComing = (state.screen as? Screen.Ready)?.info?.epgUrls?.isNotEmpty() == true)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            // From Settings there is one button (Save or Done); the Back key leaves without it.
            if (state.step != Step.INTRO && !editing) {
                PillButton(stringResource(R.string.wel_back), { state.back() }, icon = "left")
                Spacer(Modifier.width(14.dp))
            }
            val a = state.action
            val label = when (a) {
                Action.START -> R.string.wel_start
                Action.FINISH -> R.string.wel_watch
                Action.NEXT, Action.NEXT_DISABLED -> R.string.wel_next
                Action.LOAD, Action.LOAD_DISABLED -> if (editing) R.string.save else R.string.load_channels
                Action.RETRY -> R.string.retry
                Action.DONE -> R.string.edit_done
            }
            PillButton(stringResource(label), state::act, focusRequester = action, enabled = a.enabled,
                icon = if (a == Action.FINISH || a == Action.DONE) "check" else if (a == Action.RETRY) "refresh" else "right")
        }
    }
    }
    // Where the focus goes when a step (or the subscription's part) appears: the main button, unless the step itself has
    // a first thing to choose or fill in (it then takes the focus itself).
    val s = state.screen
    val toAction = when (state.step) {
        Step.INTRO, Step.DONE -> true
        Step.LANGUAGE, Step.COUNTRIES -> false
        Step.SUBSCRIPTION -> s is Screen.Ready || s is Screen.Failed
    }
    LaunchedEffect(state.step, s::class, state.action.enabled) { if (toAction && state.action.enabled) quietly { action.requestFocus() } }
}

@Composable
private fun Stepper(current: Step) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        NUMBERED.forEachIndexed { i, (step, label) ->
            if (i > 0) Box(Modifier.padding(horizontal = 12.dp).width(28.dp).height(1.dp).background(Color.White.copy(alpha = 0.2f)))
            val done = current.ordinal > step.ordinal
            val now = current == step
            Box(
                Modifier.size(26.dp).clip(CircleShape).background(when { now -> Color.White; done -> OK_GREEN; else -> Color.White.copy(alpha = 0.12f) }),
                contentAlignment = Alignment.Center,
            ) {
                if (done) LineIcon("check", 15.dp, Color.White)
                else BasicText("${i + 1}", style = T.style(13, FontWeight.Bold, if (now) INK_ON_WHITE else Color.White))
            }
            BasicText(stringResource(label), Modifier.padding(start = 10.dp), style = T.style(16, if (now) FontWeight.SemiBold else FontWeight.Normal, if (now) T.white else T.dim))
        }
    }
}

/** The first thing in a part gets the focus when it appears. */
@Composable
private fun firstFocus(key: Any): FocusRequester {
    val f = remember(key) { FocusRequester() }
    LaunchedEffect(key) { quietly { f.requestFocus() } }
    return f
}

@Composable
private fun Para(text: String, top: Int = 0, dim: Boolean = true) =
    BasicText(text, Modifier.padding(top = top.dp).widthIn(max = 720.dp), style = T.style(19, color = if (dim) T.dim else T.white))

/** The welcome page: the logo, what the app is, and next to it the three steps that follow. */
@Composable
private fun Intro() {
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Image(androidx.compose.ui.res.painterResource(R.drawable.banner), null, Modifier.size(192.dp, 108.dp).clip(RoundedCornerShape(18.dp)))
            BasicText(stringResource(R.string.wel_title), Modifier.padding(top = 26.dp), style = T.style(38, FontWeight.Bold))
            BasicText(stringResource(R.string.wel_intro_text), Modifier.padding(top = 12.dp).widthIn(max = 560.dp), style = T.style(18, color = T.dim))
        }
        Spacer(Modifier.width(40.dp))
        Column(Modifier.width(330.dp).clip(RoundedCornerShape(24.dp)).background(TILE_DARK).padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionLabel(stringResource(R.string.wel_steps))
            listOf(
                R.string.step_language to R.string.wel_step_language,
                R.string.step_subscription to R.string.wel_step_subscription,
                R.string.step_channels to R.string.wel_step_channels,
            ).forEachIndexed { i, (name, about) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        BasicText("${i + 1}", style = T.style(14, FontWeight.Bold))
                    }
                    Column(Modifier.padding(start = 14.dp)) {
                        BasicText(stringResource(name), style = T.style(17, FontWeight.SemiBold), maxLines = 1)
                        BasicText(stringResource(about), style = T.style(14, color = T.dim), maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
            }
            BasicText(stringResource(R.string.wel_later), style = T.style(13, color = T.faint))
        }
    }
}

@Composable
private fun Language(state: AppState, onLanguage: (String?) -> Unit) {
    // The TV's own language (not the app's, which may have been chosen here before).
    val tv = LANGUAGE_NAMES[com.tinteractive.mytvlive.languageFor(Prefs.systemLocale())] ?: LANGUAGE_NAMES.getValue("en")
    val current = state.language
    val first = firstFocus(Step.LANGUAGE)
    // "Same as the TV" on its own row, then the languages in two columns (seven would not fit under each other).
    Column(Modifier.width(760.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionRow(stringResource(R.string.language_auto, tv), current == null, { onLanguage(null) }, if (current == null) first else null)
        LANGUAGES.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { tag ->
                    Box(Modifier.weight(1f)) { OptionRow(LANGUAGE_NAMES.getValue(tag), current == tag, { onLanguage(tag) }, if (current == tag) first else null) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Subscription(state: AppState) {
    val s = state.screen
    val phone = state.phoneUrl?.takeIf { s is Screen.Choose || s is Screen.Form }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (s) {
                Screen.Choose -> {
                    ChoiceRow("server", stringResource(R.string.add_xtream), stringResource(R.string.add_xtream_sub), { state.add(Playlist.Kind.XTREAM) }, firstFocus(s))
                    ChoiceRow("link", stringResource(R.string.add_m3u), stringResource(R.string.add_m3u_sub), { state.add(Playlist.Kind.M3U) })
                    ChoiceRow("play", stringResource(R.string.add_demo), stringResource(R.string.add_demo_sub), { state.addDemo() })
                }
                is Screen.Form -> Form(state, s)
                is Screen.Loading -> {
                    BasicText(stringResource(R.string.loading_title), style = T.style(24, FontWeight.Bold))
                    if (s.count > 0) Para(stringResource(R.string.loading_count, NumberFormat.getIntegerInstance().format(s.count)))
                    Para(stringResource(R.string.loading_hint))
                }
                is Screen.Ready -> Summary(s)
                is Screen.Failed -> {
                    BasicText(stringResource(R.string.err_title), style = T.style(24, FontWeight.Bold, WARN))
                    Para(stringResource(MainActivity.reasonText(s.reason)))
                }
            }
        }
        if (phone != null) {
            Box(Modifier.padding(horizontal = 28.dp).width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.12f)))
            PhonePanel(phone, state.phoneAddress.orEmpty(), state.phonePin)
        }
    }
}

@Composable
private fun ColumnScope.Form(state: AppState, s: Screen.Form) {
    val xtream = s.kind == Playlist.Kind.XTREAM
    val first = firstFocus(s.kind)
    BasicText(caps(stringResource(if (xtream) R.string.add_xtream else R.string.add_m3u)),
        Modifier.padding(start = 4.dp), style = T.style(12, FontWeight.Medium, T.faint).copy(letterSpacing = 1.4.sp))
    if (xtream) {
        TextFieldRow(stringResource(R.string.field_server), state.server, stringResource(R.string.field_server_hint), { state.server = it },
            keyboard = KeyboardType.Uri, focusRequester = first)
        TextFieldRow(stringResource(R.string.field_user), state.user, stringResource(R.string.field_empty), { state.user = it })
        TextFieldRow(stringResource(R.string.field_password), state.password, stringResource(R.string.field_empty), { state.password = it },
            secret = true, keyboard = KeyboardType.Password)
    } else {
        TextFieldRow(stringResource(R.string.field_url), state.url, stringResource(R.string.field_url_hint), { state.url = it },
            keyboard = KeyboardType.Uri, focusRequester = first)
    }
}

/** What loading gave: channels, groups, guide, catch-up, end date. */
@Composable
private fun Summary(s: Screen.Ready) {
    val nf = NumberFormat.getIntegerInstance()
    val info = s.info ?: return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(s.playlist.name, style = T.style(15, FontWeight.Medium, T.faint))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LineIcon("check", 26.dp, OK_GREEN)
            BasicText(stringResource(R.string.ready_title, nf.format(info.channels)), Modifier.padding(start = 10.dp), style = T.style(24, FontWeight.Bold))
        }
        Para(stringResource(R.string.ready_groups, nf.format(info.groups)))
        Para(stringResource(if (info.epgUrls.isNotEmpty()) R.string.ready_guide_yes else R.string.ready_guide_no))
        if (info.catchUp > 0) Para(stringResource(R.string.ready_catchup, nf.format(info.catchUp)))
        info.expires?.let { Para(stringResource(R.string.ready_expires, DateFormat.getDateInstance(DateFormat.LONG).format(Date(it)))) }
    }
}

/** "31.472 channels loaded · TV guide · catch-up on 1.087 channels · valid until 26 May 2027"; null while counting. */
@Composable
private fun foundSummary(state: AppState): String? {
    val info = (state.screen as? Screen.Ready)?.info ?: return null
    if (state.regions == null) return null
    val nf = NumberFormat.getIntegerInstance()
    return listOfNotNull(
        stringResource(R.string.ready_title, nf.format(state.totalCount)),
        if (info.epgUrls.isNotEmpty()) stringResource(R.string.found_guide) else null,
        if (info.catchUp > 0) stringResource(R.string.found_catchup, nf.format(info.catchUp)) else null,
        info.expires?.let { stringResource(R.string.found_until, DateFormat.getDateInstance(DateFormat.LONG).format(Date(it))) },
    ).joinToString("  ·  ")
}

/**
 * Countries in two columns: on the left what fits this TV (its own country, countries with its language) and "All
 * channels", so Next is a few presses down; on the right every other country, region and theme (A-Z, with a
 * scrollbar). Above them how many channels that makes.
 */
@Composable
private fun CountriesStep(state: AppState, columns: Int) {
    val list = state.regions
    if (list == null) { Para(stringResource(R.string.countries_working)); return }
    val nf = NumberFormat.getIntegerInstance()
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val names = list.associate { it.key to regionName(it, locale) }
    val collator = remember(locale) { java.text.Collator.getInstance(locale) }
    val own = list.filter { it.key in state.suggested }
        .sortedWith(compareByDescending<Regions.Region> { it.key == state.suggested.first() }.thenByDescending { it.channels }).take(MAX_SUGGESTED)
    val blocks = listOf(
        R.string.countries_countries to list.filter { it.kind == Regions.Kind.COUNTRY && it !in own }.sortedWith(compareBy(collator) { names.getValue(it.key) }),
        R.string.countries_areas to list.filter { it.kind == Regions.Kind.AREA },
        // "Other" (channels without any country or theme) always last.
        R.string.countries_themes to list.filter { it.kind == Regions.Kind.THEME } + list.filter { it.kind == Regions.Kind.OTHER },
    ).filter { it.second.isNotEmpty() }
    val first = firstFocus(list.size)
    fun tile(r: Regions.Region, focus: FocusRequester?): @Composable () -> Unit = {
        CountryTile(r.kind, r.code, names.getValue(r.key), stringResource(R.string.countries_channels, nf.format(r.channels)),
            state.isShown(r.key), focus) { state.toggleRegion(r.key) }
    }
    Column {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(300.dp).padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (own.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.countries_for_you))
                    own.forEachIndexed { i, r -> tile(r, if (i == 0) first else null)() }
                }
                AllTile(state.showAll, if (own.isEmpty()) first else null, state::toggleAll)
            }
            Spacer(Modifier.width(18.dp))
            val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            // A slim scrollbar on the right, as in MyTV's settings: there are often dozens of countries.
            Box(Modifier.weight(1f).fillMaxHeight().gridScrollBar(grid)) {
                LazyVerticalGrid(
                    GridCells.Fixed(columns), Modifier.fillMaxSize().padding(end = 18.dp), state = grid,
                    contentPadding = PaddingValues(6.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    blocks.forEach { (title, regions) ->
                        item(key = "h$title", span = { GridItemSpan(maxLineSpan) }) { SectionLabel(stringResource(title)) }
                        regions.forEach { r -> item(key = r.key) { tile(r, null)() } }
                    }
                }
            }
        }
    }
}

private const val COUNTRY_COLUMNS = 2
private const val MAX_SUGGESTED = 4

@Composable
private fun SectionLabel(text: String) =
    BasicText(caps(text), Modifier.padding(start = 4.dp, top = 4.dp), style = T.style(12, FontWeight.Medium, T.faint).copy(letterSpacing = 1.4.sp))

/** "All channels": every country, also ones the provider adds later; a tile like the countries, with the same check. */
@Composable
private fun AllTile(on: Boolean, focusRequester: FocusRequester?, onClick: () -> Unit) {
    FocusRow(onClick, Modifier.fillMaxWidth().padding(top = 4.dp), focusRequester = focusRequester) { f ->
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(36.dp)) { LineIcon("globe", 22.dp, if (f) INK_ON_WHITE else T.white) }
            Column(Modifier.weight(1f)) {
                BasicText(stringResource(R.string.countries_all), style = T.style(15, FontWeight.Medium, if (f) INK_ON_WHITE else T.white), maxLines = 1)
                BasicText(stringResource(R.string.countries_all_sub), style = T.style(13, color = if (f) INK_SUB else T.faint), maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            CheckCircle(on, f)
        }
    }
}

/** What a region is called: the country in the screen's language, a known region, the countries in it, or the theme. */
@Composable
internal fun regionName(r: Regions.Region, locale: java.util.Locale): String = when (r.kind) {
    Regions.Kind.COUNTRY -> Regions.country(r.code).getDisplayCountry(locale).ifEmpty { r.code }
    Regions.Kind.AREA -> when (r.code) {
        "AR", "ARAB", "ARABIC", "MENA" -> language("ar", locale)
        "KU", "KURD" -> language("ku", locale)
        "LAT", "LATAM", "LATINO" -> stringResource(R.string.area_latin_america)
        "AFR", "AFRICA" -> stringResource(R.string.area_africa)
        "ASIA" -> stringResource(R.string.area_asia)
        "EXYU", "BALKAN" -> stringResource(R.string.area_balkan)
        "CRB", "CARIB" -> stringResource(R.string.area_caribbean)
        "EU", "EUR" -> stringResource(R.string.area_europe)
        "NA" -> stringResource(R.string.area_north_america)
        else -> r.countries.take(3).joinToString(", ") { Regions.country(it).getDisplayCountry(locale) }.ifEmpty { r.code }
    }
    Regions.Kind.THEME -> if (r.code in ADULT_CODES) stringResource(R.string.theme_adults) else themeName(r)
    Regions.Kind.OTHER -> stringResource(R.string.countries_none)
}

private val ADULT_CODES = setOf("18", "18+", "XXX", "ADULT", "ADULTS")

private fun language(tag: String, locale: java.util.Locale) =
    java.util.Locale.forLanguageTag(tag).getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }

/** A theme by the words its groups start with ("FORMULA 1 + MOTO GP", "FORMULA 1 ONBOARDS" → "Formula 1"). */
private fun themeName(r: Regions.Region): String {
    val texts = r.groups.map { Regions.strip(it).filter { ch -> ch.code < 0x2B0 }.trim().split(WHITESPACE) }
    val common = texts.reduce { a, b -> a.zip(b).takeWhile { (x, y) -> x.equals(y, ignoreCase = true) }.map { it.first } }
    val words = common.ifEmpty { listOf(r.code) }
    return words.joinToString(" ") { w -> if (w.any(Char::isDigit) || w.uppercase() in ACRONYMS) w.uppercase() else w.lowercase().replaceFirstChar(Char::titlecase) }
}

private val WHITESPACE = Regex("""\s+""")

private val ACRONYMS = setOf("TV", "HD", "FHD", "UHD", "PPV", "VIP", "GP", "F1", "UFC", "NBA", "NFL", "NHL", "MLB", "WWE", "USA", "UK")


/** Green with a check when on, an empty ring when off. */
@Composable
private fun CheckCircle(on: Boolean, focused: Boolean) {
    Box(
        Modifier.padding(start = 8.dp).size(22.dp).clip(CircleShape)
            .background(if (on) OK_GREEN else Color.Transparent)
            .then(if (on) Modifier else Modifier.border(1.5.dp, if (focused) INK_SUB else Color.White.copy(alpha = 0.4f), CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (on) LineIcon("check", 14.dp, Color.White) }
}

@Composable
private fun CountryTile(kind: Regions.Kind, code: String, name: String, count: String, on: Boolean, focusRequester: FocusRequester?, onClick: () -> Unit) {
    FocusRow(onClick, Modifier.fillMaxWidth(), focusRequester = focusRequester) { f ->
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val lead = if (f) INK_ON_WHITE else if (on) T.white else T.faint
            // Countries show their two-letter code; regions and themes (codes such as EXYU or FORMULA) an icon.
            Box(Modifier.width(36.dp)) {
                when (kind) {
                    // The flag from the system's emoji font (two "regional indicator" letters): no images to ship or load.
                    Regions.Kind.COUNTRY -> BasicText(flag(code), style = T.style(22, color = Color.White), maxLines = 1)
                    Regions.Kind.AREA -> LineIcon("globe", 22.dp, lead)
                    Regions.Kind.THEME -> LineIcon("tag", 22.dp, lead)
                    Regions.Kind.OTHER -> LineIcon("more", 22.dp, lead)
                }
            }
            Column(Modifier.weight(1f)) {
                BasicText(name, style = T.style(15, FontWeight.Medium, if (f) INK_ON_WHITE else if (on) T.white else T.dim), maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                BasicText(count, style = T.style(13, color = if (f) INK_SUB else T.faint), maxLines = 1)
            }
            CheckCircle(on, f)
        }
    }
}

/** The last page: the keys of the remote while watching, each as a key cap with what it does. */
@Composable
private fun Done(guideComing: Boolean) {
    Column {
        Column(Modifier.width(620.dp).clip(RoundedCornerShape(24.dp)).background(TILE_DARK).padding(horizontal = 22.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                "◀" to R.string.tip_list, "▲ ▼" to R.string.tip_zap, "▶" to R.string.tip_options,
                "OK" to R.string.tip_info, stringResource(R.string.key_back) to R.string.tip_guide,
            ).forEach { (key, text) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(76.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.14f)).padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center) {
                        BasicText(key, style = T.style(15, FontWeight.Bold), maxLines = 1)
                    }
                    BasicText(stringResource(text), Modifier.padding(start = 16.dp), style = T.style(17), maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
        if (guideComing) BasicText(stringResource(R.string.done_guide), Modifier.padding(top = 14.dp, start = 4.dp), style = T.style(15, color = T.dim))
    }
}

/**
 * QR code to the phone page, then one line of heading and one of explanation (each fits on one line in every
 * language at this width), then the address and code for typing by hand, each with its own label.
 */
@Composable
private fun PhonePanel(url: String, address: String, pin: String) {
    val qr = remember(url) { qrBitmap(url) }
    Column(Modifier.width(270.dp)) {
        Image(qr, null, Modifier.size(150.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(10.dp), filterQuality = FilterQuality.None)
        BasicText(stringResource(R.string.phone_qr_title), Modifier.padding(top = 14.dp), style = T.style(17, FontWeight.Bold), maxLines = 1)
        BasicText(stringResource(R.string.phone_qr_text), Modifier.padding(top = 3.dp), style = T.style(14, color = T.dim), maxLines = 1)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            LabelValue(stringResource(R.string.phone_address_label), address)
            LabelValue(stringResource(R.string.phone_code_label), pin, spaced = true)
        }
    }
}

/** A small-caps label with its value under it (MyTV's section-label style). */
@Composable
private fun LabelValue(label: String, value: String, spaced: Boolean = false) {
    Column {
        BasicText(caps(label), style = T.style(11, FontWeight.Medium, T.faint).copy(letterSpacing = 1.4.sp))
        BasicText(value, Modifier.padding(top = 3.dp), style = T.style(15, FontWeight.Medium).copy(letterSpacing = if (spaced) 3.sp else 0.sp), maxLines = 1)
    }
}

/** QR code as a small bitmap (one pixel per module), drawn scaled up without smoothing. */
internal fun qrBitmap(text: String): ImageBitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
    val px = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) BLACK else WHITE }
    return Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

/** Small-caps labels in the screen's own language (read the observable way, so a language change redraws them). */
@Composable
private fun caps(s: String) = s.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])

/** A country's flag as an emoji: each letter of the ISO code as its regional indicator symbol (NL → 🇳🇱). */
internal fun flag(iso: String): String =
    if (iso.length == 2 && iso.all { it in 'A'..'Z' }) iso.map { String(Character.toChars(REGIONAL_A + (it - 'A'))) }.joinToString("") else iso

private const val REGIONAL_A = 0x1F1E6
