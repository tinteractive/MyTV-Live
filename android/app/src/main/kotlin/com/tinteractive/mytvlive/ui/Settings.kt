// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinteractive.mytvlive.AppState
import com.tinteractive.mytvlive.BuildConfig
import com.tinteractive.mytvlive.LANGUAGES
import com.tinteractive.mytvlive.LANGUAGE_NAMES
import com.tinteractive.mytvlive.R
import com.tinteractive.mytvlive.WatchState
import com.tinteractive.mytvlive.WatchState.SettingsPage
import com.tinteractive.mytvlive.data.Lineup
import com.tinteractive.mytvlive.data.Prefs
import com.tinteractive.mytvlive.languageFor
import com.tinteractive.mytvlive.quietly
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** The settings' sections: the subscription, its channels, watching, and the app itself. */
private enum class Section(val icon: String, val title: Int) {
    PLAYLISTS("playlist", R.string.step_subscription),
    CHANNELS("list", R.string.set_section_channels),
    WATCH("play", R.string.set_section_watch),
    LOOK("palette", R.string.set_section_look),
    SYSTEM("gear", R.string.set_section_system),
    ABOUT("info", R.string.set_about),
}

/**
 * Settings (options panel, channel list), full screen over the picture in MyTV's settings layout: the title and the
 * sections on the left, the section's page on the right (sizes from the design, 1 cqw = 9.6 dp). Focusing a section
 * shows its page; Right goes into the page, Left back to the section. A setting with more than two values opens its
 * choices in the page area; Back returns to the page (the focus on the row it came from), then closes Settings. It
 * opens on Watching. The picture keeps playing behind; only a new language rebuilds the screen.
 */
@Composable
fun SettingsPanel(w: WatchState, app: AppState) {
    val first = remember(w.settingsPage) { FocusRequester() }
    val sectionFocus = remember { Section.entries.associateWith { FocusRequester() } }
    // The section last shown (also after Countries or Organise, which return here); Watching the first time.
    var section by remember {
        mutableStateOf(
            when (w.settingsFrom) {
                SettingsPage.SUBSCRIPTION, SettingsPage.REMOVE -> Section.PLAYLISTS
                SettingsPage.LANGUAGE, SettingsPage.UPDATE -> Section.SYSTEM
                SettingsPage.QUALITY, SettingsPage.AUDIO_LANG, SettingsPage.TEXT_LANG -> Section.WATCH
                SettingsPage.MAIN -> Section.entries.firstOrNull { it.name == app.settingsSection } ?: Section.PLAYLISTS
            },
        )
    }
    LaunchedEffect(section) { app.settingsSection = section.name }
    // A new version: a card over Settings, as the other screens that follow from a setting.
    if (w.settingsPage == SettingsPage.UPDATE) {
        Box(Modifier.fillMaxSize().background(SCREEN_BG), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize()) { SettingsSide(channels = false, system = true) }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)))
            Column(
                Modifier.width(840.dp).clip(RoundedCornerShape(28.dp)).background(TILE_DARK).padding(horizontal = 28.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(stringResource(R.string.upd_title), style = T.style(26, FontWeight.Bold), maxLines = 1)
                val notes = rememberScrollState()
                Column(Modifier.scrollKeys(notes), verticalArrangement = Arrangement.spacedBy(8.dp)) { UpdatePage(w, first, notes) }
            }
        }
        LaunchedEffect(Unit) {
            awaitFrame()
            quietly { first.requestFocus() }
        }
        return
    }
    Box(Modifier.fillMaxSize().background(SCREEN_BG)) {
        // Left: the title and the sections (coming back from the page, the focus goes to the section shown).
        Column(
            Modifier.padding(start = SAFE_X, top = 43.dp).width(250.dp)
                .focusProperties { onEnter = { quietly { sectionFocus.getValue(section).requestFocus() } } }.focusGroup(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            BasicText(stringResource(R.string.opt_settings), Modifier.padding(start = 8.dp, bottom = 17.dp), style = T.style(32, FontWeight.Bold), maxLines = 1)
            Section.entries.forEach { s ->
                SectionRow(s, selected = s == section, focus = sectionFocus.getValue(s), onFocus = { section = s }) {
                    quietly { first.requestFocus() }
                }
            }
        }
        // Right: the section's page, or a setting's choices (into the page, the focus goes to its first row).
        Column(
            Modifier.fillMaxSize().padding(start = SAFE_X + 286.dp, end = SAFE_X, top = 40.dp, bottom = SAFE_Y)
                .focusProperties { onEnter = { quietly { first.requestFocus() } } }.focusGroup(),
        ) {
            val title = when (w.settingsPage) {
                SettingsPage.MAIN -> stringResource(section.title)
                SettingsPage.QUALITY -> stringResource(R.string.set_quality)
                SettingsPage.LANGUAGE -> stringResource(R.string.step_language)
                SettingsPage.UPDATE -> ""
                SettingsPage.SUBSCRIPTION -> stringResource(R.string.step_subscription)
                SettingsPage.REMOVE -> stringResource(R.string.set_remove)
                SettingsPage.AUDIO_LANG -> stringResource(R.string.set_sound_lang)
                SettingsPage.TEXT_LANG -> stringResource(R.string.set_sub_lang)
            }
            BasicText(title, Modifier.padding(start = 2.dp, top = 8.dp, bottom = 10.dp), style = T.style(26, FontWeight.Bold), maxLines = 1)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                when (w.settingsPage) {
                    SettingsPage.MAIN -> Page(section, w, app, first)
                    SettingsPage.QUALITY -> QualityChoice(w, first)
                    SettingsPage.LANGUAGE -> LanguageChoice(w, app, first)
                    SettingsPage.UPDATE -> Unit
                    SettingsPage.SUBSCRIPTION -> SubscriptionPage(w, app, first)
                    SettingsPage.REMOVE -> RemoveAsk(w, app, first)
                    SettingsPage.AUDIO_LANG -> TrackLanguageChoice(w, first, subtitles = false)
                    SettingsPage.TEXT_LANG -> TrackLanguageChoice(w, first, subtitles = true)
                }
            }
        }
    }
    LaunchedEffect(w.settingsPage) {
        awaitFrame()
        quietly { first.requestFocus() }
    }
}

/** One section's rows; [first] goes to the row the focus belongs on (the first, or the one a choice came from). */
@Composable
private fun Page(section: Section, w: WatchState, app: AppState, first: FocusRequester) {
    val (playlist, info) = app.readyInfo ?: return
    when (section) {
        Section.PLAYLISTS -> {
            // Back from a subscription's page: the focus on its row, when it is still there.
            val from = w.settingsPlaylist.takeIf { id ->
                (w.settingsFrom == SettingsPage.SUBSCRIPTION || w.settingsFrom == SettingsPage.REMOVE) && app.subscriptions.any { it.first.id == id }
            }
            // One refresh for both: the channel list and the TV guide.
            val guide = w.guide
            val sub = when {
                app.refreshing || w.guideLoading -> stringResource(R.string.updating)
                // One time: when the last of the two was refreshed.
                else -> stringResource(R.string.refresh_times, shortTime(maxOf(info?.refreshedAt ?: 0L, guide?.fetchedAt ?: 0L)))
            }
            Line("refresh", stringResource(R.string.set_refresh_all), sub, "", if (from != null) null else first) {
                app.refreshNow()
                w.refreshGuide()
            }
            app.subscriptions.forEach { (p, i) ->
                Line("server", p.name, validUntil(i), if (p.id == playlist.id) stringResource(R.string.sub_in_use) else "", if (p.id == from) first else null) {
                    w.openSubscription(p.id)
                }
            }
            Line("plus", stringResource(R.string.sub_add), stringResource(R.string.sub_add_sub), "") { app.addAnother() }
        }
        Section.CHANNELS -> {
            // Two of these ask for the PIN: when that is over, the focus returns to the row it came from.
            var asked by remember { mutableIntStateOf(0) }
            Line("globe", stringResource(R.string.step_countries), stringResource(R.string.set_countries_sub), "", if (asked == 0) first else null) { app.chooseCountries() }
            Line("list", stringResource(R.string.org_title), stringResource(R.string.org_sub), "", if (asked == 1) first else null) { asked = 1; w.openOrganise() }
            Line("lock", stringResource(R.string.set_pin), stringResource(R.string.set_pin_sub),
                if (w.lock.hasPin) stringResource(R.string.pin_change) else "", if (asked == 2) first else null) { asked = 2; w.lock.change() }
            LaunchedEffect(w.asking) {
                if (asked != 0 && !w.asking) {
                    awaitFrame()
                    quietly { first.requestFocus() }
                }
            }
        }
        Section.WATCH -> {
            // The focus returns to the row whose choice was open; otherwise it starts on the first.
            val from = w.settingsFrom
            fun focusOn(page: SettingsPage) =
                if (from == page || page == SettingsPage.QUALITY && from != SettingsPage.AUDIO_LANG && from != SettingsPage.TEXT_LANG) first else null
            PageLabel(stringResource(R.string.set_label_playing))
            Line("tag", stringResource(R.string.set_quality), stringResource(R.string.set_quality_sub), qualityName(w.quality), focusOn(SettingsPage.QUALITY)) {
                w.openSettingsPage(SettingsPage.QUALITY)
            }
            Line("server", stringResource(R.string.set_tunnel), stringResource(R.string.set_tunnel_sub),
                stringResource(if (w.tunneling) R.string.on_value else R.string.off_value)) { w.toggleTunneling() }
            PageLabel(stringResource(R.string.set_label_sound))
            Line("speaker", stringResource(R.string.set_sound_lang), stringResource(R.string.set_sound_lang_sub),
                if (w.soundLanguage.isEmpty()) stringResource(R.string.pref_none) else langDisplay(w.soundLanguage), focusOn(SettingsPage.AUDIO_LANG)) {
                w.openSettingsPage(SettingsPage.AUDIO_LANG)
            }
            Line("cc", stringResource(R.string.set_sub_lang), stringResource(R.string.set_sub_lang_sub),
                if (w.subtitleLanguage.isEmpty()) stringResource(R.string.off_value) else langDisplay(w.subtitleLanguage), focusOn(SettingsPage.TEXT_LANG)) {
                w.openSettingsPage(SettingsPage.TEXT_LANG)
            }
            PageLabel(stringResource(R.string.set_label_control))
            // ▲ while watching: the channel above in the list (lower number), or the next one (higher number).
            Line("updown", stringResource(R.string.set_zap), stringResource(R.string.set_zap_sub),
                stringResource(if (w.zapReverse) R.string.zap_higher else R.string.zap_lower)) { w.toggleZapReverse() }
        }
        Section.LOOK -> LookPage(w, first) { PageLabel(it) }
        Section.ABOUT -> AboutPage()
        Section.SYSTEM -> {
            // Closing was asked and not done: the focus returns to that row.
            var closing by remember { mutableStateOf(false) }
            val fromUpdate = w.settingsFrom == SettingsPage.UPDATE && !closing
            Line("language", stringResource(R.string.step_language), stringResource(R.string.set_language_sub), languageName(app.language),
                if (fromUpdate || closing) null else first) { w.openSettingsPage(SettingsPage.LANGUAGE) }
            UpdateRows(w, if (fromUpdate) first else null)
            Line("power", stringResource(R.string.set_close), stringResource(R.string.set_close_sub), "", if (closing) first else null) {
                closing = true
                w.askClose()
            }
            LaunchedEffect(w.closeAsk) {
                if (closing && !w.closeAsk) {
                    awaitFrame()
                    quietly { first.requestFocus() }
                }
            }
        }
    }
}

@Composable
private fun validUntil(i: com.tinteractive.mytvlive.data.PlaylistInfo?): String =
    i?.expires?.let { stringResource(R.string.valid_until, DateFormat.getDateInstance(DateFormat.LONG).format(Date(it))) }.orEmpty()
        .replaceFirstChar { it.titlecase() }

/** One subscription: use it (when another is in use), change it, remove it. */
@Composable
private fun SubscriptionPage(w: WatchState, app: AppState, first: FocusRequester) {
    val (p, info) = app.subscriptions.firstOrNull { it.first.id == w.settingsPlaylist } ?: return
    val inUse = app.readyInfo?.first?.id == p.id
    PageLabel(listOf(p.name, validUntil(info)).filter { it.isNotEmpty() }.joinToString(" · "))
    if (!inUse) Line("check", stringResource(R.string.sub_use), stringResource(R.string.sub_use_sub), "", first) {
        w.closeSettingsPage()
        app.activate(p.id)
    }
    Line("link", stringResource(R.string.set_change), stringResource(R.string.set_change_sub), "", if (inUse) first else null) { app.change(p.id) }
    Line("trash", stringResource(R.string.set_remove), stringResource(R.string.set_remove_sub), "") { w.openSettingsPage(SettingsPage.REMOVE) }
}

/**
 * The settings' left side as a still picture (the title and the sections, one marked): beside a screen opened from
 * Settings (the subscription, the countries), so it reads as a page of Settings.
 */
@Composable
internal fun SettingsSide(channels: Boolean, system: Boolean = false) {
    val marked = if (system) Section.SYSTEM else if (channels) Section.CHANNELS else Section.PLAYLISTS
    Column(Modifier.padding(start = SAFE_X, top = 43.dp).width(250.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        BasicText(stringResource(R.string.opt_settings), Modifier.padding(start = 8.dp, bottom = 17.dp), style = T.style(32, FontWeight.Bold), maxLines = 1)
        Section.entries.forEach { s ->
            val on = s == marked
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) Color.White.copy(alpha = 0.13f) else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
                    LineIcon(s.icon, 19.dp, Color.White)
                }
                BasicText(stringResource(s.title), Modifier.padding(start = 12.dp),
                    style = T.style(17, FontWeight.Medium, if (on) T.white else T.soft(0.5f)), maxLines = 1)
            }
        }
    }
}

/** About the app (as MyTV's): a card with the banner, name and version; what it is; and what it is made with. */
@Composable
private fun AboutPage() {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.07f)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(R.drawable.banner), null, Modifier.size(128.dp, 72.dp).clip(RoundedCornerShape(12.dp)),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            BasicText(stringResource(R.string.app_name), style = T.style(26, FontWeight.Bold))
            BasicText(stringResource(R.string.about_version, BuildConfig.VERSION_NAME), style = T.style(15, color = T.dim))
        }
    }
    BasicText(stringResource(R.string.about_what), Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = T.style(15, color = T.dim))
    PageLabel(stringResource(R.string.about_know))
    Credit("shield", stringResource(R.string.about_private), stringResource(R.string.about_private_line))
    Credit("server", stringResource(R.string.about_login), stringResource(R.string.about_login_line))
    PageLabel(stringResource(R.string.about_built_title))
    Credit("play", "AndroidX Media3", stringResource(R.string.credit_playing) + " · Apache-2.0")
    Credit("list", "Compose · Kotlin", stringResource(R.string.credit_screens) + " · Apache-2.0")
    Credit("link", "ZXing", stringResource(R.string.credit_qr) + " · Apache-2.0")
}

/** A plain line of information (not selectable): icon, name, detail. */
@Composable
private fun Credit(icon: String, name: String, detail: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(icon, 20.dp, T.dim)
        Spacer(Modifier.width(14.dp))
        BasicText(name, Modifier.width(190.dp), style = T.style(15, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(detail, style = T.style(14, color = T.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A new version: what is new in it, and Install or Later. */
@Composable
private fun UpdatePage(w: WatchState, first: FocusRequester, notes: ScrollState) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val u = com.tinteractive.mytvlive.data.Updates.ui
    val idle = u.phase == com.tinteractive.mytvlive.data.UpdateUi.Phase.IDLE
    BasicText(stringResource(R.string.upd_available, u.latest), Modifier.padding(start = 2.dp), style = T.style(22, FontWeight.Bold))
    BasicText(stringResource(R.string.upd_you_have, BuildConfig.VERSION_NAME), Modifier.padding(start = 2.dp, bottom = 4.dp), style = T.style(16, color = T.dim))
    UpdateNotes(u.history, notes)
    val status = when {
        u.phase == com.tinteractive.mytvlive.data.UpdateUi.Phase.DOWNLOADING -> stringResource(R.string.upd_downloading, u.percent)
        u.phase == com.tinteractive.mytvlive.data.UpdateUi.Phase.INSTALLING -> stringResource(R.string.upd_installing)
        u.problem != com.tinteractive.mytvlive.data.UpdateUi.Problem.NONE -> stringResource(updateProblem(u.problem))
        else -> null
    }
    status?.let { BasicText(it, Modifier.padding(start = 2.dp, top = 4.dp), style = T.style(15, FontWeight.Medium, WARN)) }
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PillButton(stringResource(R.string.upd_install), { com.tinteractive.mytvlive.data.Updates.install(context) }, focusRequester = first, enabled = idle && u.available, icon = "check")
        PillButton(stringResource(R.string.upd_later), w::closeSettingsPage)
    }
}

/** A section on the left: icon tile and name; the one shown lighter, the one in focus white. OK goes into the page. */
@Composable
private fun SectionRow(s: Section, selected: Boolean, focus: FocusRequester, onFocus: () -> Unit, onClick: () -> Unit) {
    FocusRow(
        onClick, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocus() }, radius = 16.dp, focusRequester = focus,
        idle = if (selected) Color.White.copy(alpha = 0.13f) else Color.Transparent,
    ) { f ->
        Row(Modifier.padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(if (f) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) { LineIcon(s.icon, 19.dp, if (f) INK_ON_WHITE else Color.White) }
            BasicText(stringResource(s.title), Modifier.padding(start = 12.dp),
                style = T.style(17, FontWeight.Medium, if (f) INK_ON_WHITE else if (selected) T.white else T.soft(0.76f)), maxLines = 1)
        }
    }
}

/** A setting (the design's .row): icon, name, one line of explanation, value on the right. */
@Composable
private fun Line(icon: String, title: String, sub: String, value: String, focus: FocusRequester? = null, onClick: () -> Unit) {
    FocusRow(onClick, Modifier.fillMaxWidth(), radius = 16.dp, focusRequester = focus, idle = Color.White.copy(alpha = 0.09f)) { f ->
        Row(Modifier.padding(horizontal = 15.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(icon, 19.dp, if (f) INK_ON_WHITE else Color.White)
            Column(Modifier.padding(start = 13.dp).weight(1f)) {
                BasicText(title, style = T.style(17, FontWeight.Medium, if (f) INK_ON_WHITE else T.white), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sub.isNotEmpty()) {
                    BasicText(sub, style = T.style(14, color = if (f) INK_SUB else T.soft(0.72f)), maxLines = if (Look.large) 2 else 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (value.isNotEmpty()) {
                BasicText(value, Modifier.padding(start = 12.dp), style = T.style(15, color = if (f) INK_ON_WHITE else T.white), maxLines = 1)
            }
        }
    }
}

/** One of a setting's values, in the row style; the one in use has a check. */
@Composable
private fun Choice(title: String, sub: String?, selected: Boolean, focus: FocusRequester?, onClick: () -> Unit) {
    FocusRow(onClick, Modifier.fillMaxWidth(), radius = 16.dp, focusRequester = focus, idle = Color.White.copy(alpha = 0.09f)) { f ->
        Row(Modifier.padding(horizontal = 15.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(title, style = T.style(17, FontWeight.Medium, if (f) INK_ON_WHITE else T.white), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!sub.isNullOrEmpty()) {
                    BasicText(sub, style = T.style(14, color = if (f) INK_SUB else T.soft(0.72f)), maxLines = if (Look.large) 2 else 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (selected) LineIcon("check", 19.dp, if (f) INK_ON_WHITE else OK_GREEN, Modifier.padding(start = 12.dp))
        }
    }
}

/** Which version of a channel plays first, each with one line on what it suits. */
@Composable
private fun QualityChoice(w: WatchState, first: FocusRequester) {
    Lineup.Preference.entries.forEach { q ->
        val sub = when (q) {
            Lineup.Preference.HIGH -> R.string.quality_high_sub
            Lineup.Preference.BEST -> R.string.quality_best_sub
            Lineup.Preference.LIGHT -> R.string.quality_light_sub
        }
        Choice(qualityName(q), stringResource(sub), w.quality == q, if (w.quality == q) first else null) { w.chooseQuality(q) }
    }
}

/** The TV's own language, or one of the app's; a new one rebuilds the screen in it (the picture continues after). */
@Composable
private fun LanguageChoice(w: WatchState, app: AppState, first: FocusRequester) {
    val activity = LocalActivity.current
    val current = app.language
    fun choose(tag: String?) {
        w.closeSettingsPage()
        if (app.setLanguage(tag)) activity?.recreate()
    }
    Choice(languageName(null), null, current == null, if (current == null) first else null) { choose(null) }
    LANGUAGES.forEach { tag ->
        Choice(LANGUAGE_NAMES.getValue(tag), null, current == tag, if (current == tag) first else null) { choose(tag) }
    }
}

/** The language sound or subtitles start in on every channel; the one chosen has a check. */
@Composable
private fun TrackLanguageChoice(w: WatchState, first: FocusRequester, subtitles: Boolean) {
    val current = if (subtitles) w.subtitleLanguage else w.soundLanguage
    // A language taken over from a track (not in the list) is shown too, so the check and the focus have a row.
    val tags = (listOf("") + PREFERRED_LANGUAGES).let { if (current in it) it else it + current }
    tags.forEach { tag ->
        val title = if (tag.isEmpty()) stringResource(if (subtitles) R.string.off_value else R.string.pref_none) else langDisplay(tag)
        Choice(title, null, current == tag, if (current == tag) first else null) {
            if (subtitles) w.chooseSubtitleLanguage(tag) else w.chooseSoundLanguage(tag)
        }
    }
}

/** The languages offered first (the app's four, then the ones IPTV lists carry most). */
private val PREFERRED_LANGUAGES = listOf("nl", "en", "de", "fr", "es", "it", "pt", "tr", "ar", "pl")

/** "Nederlands", "English": a language's name in the screen's language. */
@Composable
private fun langDisplay(tag: String): String {
    val locale = LocalConfiguration.current.locales[0]
    return java.util.Locale.forLanguageTag(tag).getDisplayLanguage(locale).ifEmpty { tag }.replaceFirstChar { it.titlecase(locale) }
}

/** Up and Down scroll [scroll] while there is more that way; around the buttons, as they keep the focus. */
@Composable
private fun Modifier.scrollKeys(scroll: ScrollState): Modifier {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    return onPreviewKeyEvent { e ->
        val step = when (e.key) {
            Key.DirectionDown -> if (scroll.canScrollForward) NOTES_STEP else 0f
            Key.DirectionUp -> if (scroll.canScrollBackward) -NOTES_STEP else 0f
            else -> 0f
        }
        if (step != 0f && e.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(step) }
        step != 0f
    }
}

/**
 * What is new, as in MyTV Launcher: per version its number and date, then every note with a coloured tag (New,
 * Improved, Fixed, Security). Long notes scroll with Up and Down ([scrollKeys]).
 */
@Composable
private fun UpdateNotes(history: String, scroll: ScrollState) {
    val versions = remember(history) { runCatching { org.json.JSONArray(history) }.getOrDefault(org.json.JSONArray()) }
    if (versions.length() == 0) return
    val locale = LocalConfiguration.current.locales[0]
    val more = scroll.canScrollForward
    Column(
        Modifier.fillMaxWidth().heightIn(max = 290.dp / Look.scale).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.07f))
            .verticalScroll(scroll).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (i in 0 until versions.length()) {
            val v = versions.optJSONObject(i) ?: continue
            val date = runCatching {
                java.time.LocalDate.parse(v.optString("date")).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG).withLocale(locale))
            }.getOrNull()
            PageLabel(listOfNotNull(v.optString("version"), date).joinToString(" · "))
            val notes = v.optJSONArray("notes") ?: continue
            for (j in 0 until notes.length()) {
                val n = notes.optJSONObject(j) ?: continue
                val (label, color) = when (n.optString("tag")) {
                    "new" -> R.string.tag_new to OK_GREEN
                    "fixed" -> R.string.tag_fixed to Color(0xFFFFB340)
                    "security" -> R.string.tag_security to Color(0xFFFF6B6B)
                    else -> R.string.tag_improved to Color(0xFF64A8FF)
                }
                Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.width(104.dp.withText)) {
                        BasicText(stringResource(label), Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.22f)).padding(horizontal = 9.dp, vertical = 3.dp),
                            style = T.style(14, FontWeight.SemiBold, color), maxLines = 1)
                    }
                    BasicText(n.optString("text"), Modifier.weight(1f), style = T.style(17))
                }
            }
        }
    }
    if (more) MoreNotes()
}

private const val NOTES_STEP = 160f

/** Under the notes while there are more below: which key shows them. */
@Composable
private fun MoreNotes() {
    Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 5.dp)) {
            BasicText("▼", style = T.style(11, FontWeight.Bold), maxLines = 1)
        }
        BasicText(stringResource(R.string.upd_more), Modifier.padding(start = 7.dp), style = T.style(14, color = T.dim), maxLines = 1)
    }
}

/** Updates: the state in one line; OK checks, or installs a newer version. The weekly check is a choice. */
@Composable
private fun UpdateRows(w: WatchState, focus: FocusRequester?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val u = com.tinteractive.mytvlive.data.Updates.ui
    val sub = when {
        !u.supported -> stringResource(R.string.upd_not_yet)
        u.phase == com.tinteractive.mytvlive.data.UpdateUi.Phase.CHECKING -> stringResource(R.string.upd_checking)
        u.phase == com.tinteractive.mytvlive.data.UpdateUi.Phase.DOWNLOADING -> stringResource(R.string.upd_downloading, u.percent)
        u.phase == com.tinteractive.mytvlive.data.UpdateUi.Phase.INSTALLING -> stringResource(R.string.upd_installing)
        u.problem != com.tinteractive.mytvlive.data.UpdateUi.Problem.NONE -> stringResource(updateProblem(u.problem))
        u.available -> listOf(stringResource(R.string.upd_available, u.latest), u.notes.lineSequence().firstOrNull().orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
        u.checkedAt > 0 -> stringResource(R.string.upd_current, dateTime(u.checkedAt))
        else -> stringResource(R.string.upd_never)
    }
    val value = when {
        u.available && u.phase == com.tinteractive.mytvlive.data.UpdateUi.Phase.IDLE -> stringResource(R.string.upd_view)
        u.supported && u.phase == com.tinteractive.mytvlive.data.UpdateUi.Phase.IDLE -> stringResource(R.string.upd_check)
        else -> ""
    }
    // A check the viewer started that finds a new version shows it right away.
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(u.phase, u.available) {
        if (asked && u.phase == com.tinteractive.mytvlive.data.UpdateUi.Phase.IDLE) {
            asked = false
            if (u.available) w.openSettingsPage(SettingsPage.UPDATE)
        }
    }
    Line("refresh", stringResource(R.string.upd_title), sub, value, focus) {
        when {
            !u.supported -> Unit
            // What is new first; installing is chosen there.
            u.available -> w.openSettingsPage(SettingsPage.UPDATE)
            else -> { asked = true; com.tinteractive.mytvlive.data.Updates.check(context, asked = true) }
        }
    }
    if (u.supported) {
        Line("clock", stringResource(R.string.upd_weekly), stringResource(R.string.upd_weekly_sub),
            stringResource(if (u.auto) R.string.yes_value else R.string.no_value)) { com.tinteractive.mytvlive.data.Updates.setAuto(context, !u.auto) }
    }
    // Only on a TV with Network debugging on: there an update can be installed without Android's question.
    LaunchedEffect(Unit) { com.tinteractive.mytvlive.data.Updates.lookForSilent(context) }
    val silent = u.silent
    if (u.supported && silent != com.tinteractive.mytvlive.data.UpdateUi.Silent.UNAVAILABLE) {
        val asking = silent == com.tinteractive.mytvlive.data.UpdateUi.Silent.ASKING
        val on = silent == com.tinteractive.mytvlive.data.UpdateUi.Silent.ON
        Line("refresh", stringResource(R.string.upd_silent), stringResource(if (asking) R.string.upd_silent_asking else R.string.upd_silent_sub),
            if (asking) "" else stringResource(if (on) R.string.yes_value else R.string.no_value)) {
            com.tinteractive.mytvlive.data.Updates.setSilent(context, !on)
        }
    }
}

private fun updateProblem(p: com.tinteractive.mytvlive.data.UpdateUi.Problem): Int = when (p) {
    com.tinteractive.mytvlive.data.UpdateUi.Problem.OFFLINE -> R.string.upd_offline
    com.tinteractive.mytvlive.data.UpdateUi.Problem.CORRUPT -> R.string.upd_corrupt
    com.tinteractive.mytvlive.data.UpdateUi.Problem.FOREIGN_KEY -> R.string.upd_foreign
    com.tinteractive.mytvlive.data.UpdateUi.Problem.NEEDS_PERMISSION -> R.string.upd_permission
    com.tinteractive.mytvlive.data.UpdateUi.Problem.CANCELLED -> R.string.upd_cancelled
    com.tinteractive.mytvlive.data.UpdateUi.Problem.NO_SPACE -> R.string.upd_no_space
    com.tinteractive.mytvlive.data.UpdateUi.Problem.FAILED, com.tinteractive.mytvlive.data.UpdateUi.Problem.NONE -> R.string.upd_failed
}

/** Removing the subscription asks first; the focus starts on Cancel. */
@Composable
private fun RemoveAsk(w: WatchState, app: AppState, first: FocusRequester) {
    val id = w.settingsPlaylist
    val name = app.subscriptions.firstOrNull { it.first.id == id }?.first?.name.orEmpty()
    BasicText(stringResource(R.string.set_remove_ask, name), Modifier.padding(start = 2.dp), style = T.style(19, FontWeight.Bold))
    BasicText(stringResource(R.string.set_remove_text), Modifier.padding(start = 2.dp), style = T.style(15, color = T.dim))
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PillButton(stringResource(R.string.cancel), { w.openSubscription(id) }, focusRequester = first)
        PillButton(stringResource(R.string.remove), { w.closeSettingsPage(); app.remove(id) }, icon = "trash")
    }
}

/** A small-caps label above rows (the design's .label). */
@Composable
private fun PageLabel(text: String) {
    val locale = LocalConfiguration.current.locales[0]
    BasicText(text.uppercase(locale), Modifier.padding(start = 2.dp, top = 6.dp, bottom = 2.dp),
        style = T.style(14, FontWeight.Medium, T.faint).copy(letterSpacing = 1.3.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun qualityName(q: Lineup.Preference) = stringResource(
    when (q) {
        Lineup.Preference.HIGH -> R.string.quality_high
        Lineup.Preference.BEST -> R.string.quality_best
        Lineup.Preference.LIGHT -> R.string.quality_light
    },
)

/** A language's own name; null = the TV's ("Same as the TV (Nederlands)"). */
@Composable
private fun languageName(tag: String?): String {
    if (tag != null) return LANGUAGE_NAMES[tag] ?: tag
    val tv = LANGUAGE_NAMES[languageFor(Prefs.systemLocale())] ?: LANGUAGE_NAMES.getValue("en")
    return stringResource(R.string.language_auto, tv)
}

/** "18:05" today, "1 dec 18:05" before. */
private fun shortTime(at: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    val t = java.time.Instant.ofEpochMilli(at).atZone(zone)
    return if (t.toLocalDate() == java.time.LocalDate.now(zone)) clock(at)
    else t.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.getDefault())) + " " + clock(at)
}

private fun dateTime(at: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at))
