// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tinteractive.mytvlive.data.Http
import com.tinteractive.mytvlive.data.LoadException
import com.tinteractive.mytvlive.data.Lineup
import com.tinteractive.mytvlive.data.Loader
import com.tinteractive.mytvlive.data.PhoneLink
import com.tinteractive.mytvlive.data.Playlist
import com.tinteractive.mytvlive.data.PlaylistInfo
import com.tinteractive.mytvlive.data.Prefs
import com.tinteractive.mytvlive.data.Regions
import com.tinteractive.mytvlive.data.Store
import com.tinteractive.mytvlive.data.Xtream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import java.net.URLDecoder
import java.util.UUID

/**
 * What the app shows and does; the screens only draw it.
 *
 * Until set up, the app is a wizard (as MyTV's welcome): a start page, numbered steps (language, subscription) and an
 * end page. It runs once, after installing. Later, changing the subscription or the countries (Settings) uses the same
 * screens without the wizard around them ([editing]): no steps, no start or end page, Back or Done returns to the
 * picture, and the app never starts in them again. Inside the subscription step, [screen] says where adding is.
 */
class AppState(
    private val store: Store,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
    /** The TV's country (ISO code), switched on first in the countries step. */
    private val ownCountry: String = "",
    /** The TV's language, for suggesting countries that speak it. */
    private val ownLanguage: String = "",
    private val now: () -> Long = System::currentTimeMillis,
    /** The wizard's last page is on screen: the TV guide can be fetched already. */
    private val prefetchGuide: (Playlist) -> Unit = {},
    /** Back from the last page: the channels may change, so what was fetched for them goes. */
    private val dropGuide: (Playlist) -> Unit = {},
) {
    enum class Step { INTRO, LANGUAGE, SUBSCRIPTION, COUNTRIES, DONE }

    sealed interface Screen {
        data object Choose : Screen
        data class Form(val kind: Playlist.Kind) : Screen
        data class Loading(val count: Int) : Screen
        data class Ready(val playlist: Playlist, val info: PlaylistInfo?, val refreshing: Boolean = false) : Screen
        data class Failed(val kind: Playlist.Kind, val reason: LoadException.Reason) : Screen
    }

    /** True while the setup screens are shown (the wizard, or one of its screens from Settings). */
    var setup by mutableStateOf(!prefs.setupDone)
        private set
    /** The settings section last shown: Settings opens on it again (also after Countries, which returns there). */
    var settingsSection by mutableStateOf("PLAYLISTS")

    /** The screens are open from Settings (the wizard was done before): one screen, then back to watching. */
    var editing by mutableStateOf(false)
        private set
    var step by mutableStateOf(prefs.setupStep?.let { s -> Step.entries.firstOrNull { it.name == s } } ?: Step.INTRO)
        private set
    var screen by mutableStateOf<Screen>(Screen.Choose)
        private set

    // The form, kept while moving between its screens (a failed load returns to it filled in).
    var server by mutableStateOf("")
    var user by mutableStateOf("")
    var password by mutableStateOf("")
    var url by mutableStateOf("")

    /** The phone page while adding a subscription: its address (for the QR code) and code; null when not running. */
    var phoneUrl by mutableStateOf<String?>(null)
    var phoneAddress by mutableStateOf<String?>(null)
    var phonePin by mutableStateOf("")

    /** The phone page is offered while there is a subscription to fill in. */
    val wantsPhone: Boolean get() = setup && step == Step.SUBSCRIPTION && screen !is Screen.Ready

    val language: String? get() = prefs.language

    /** Countries step: the list's countries, regions and themes; null while looking. */
    var regions by mutableStateOf<List<Regions.Region>?>(null)
        private set
    /** Keys of the regions shown. */
    var shown by mutableStateOf(setOf<String>())
        private set
    var stripNames by mutableStateOf(true)
        private set
    /** Every channel, also from countries the provider adds later. */
    var showAll by mutableStateOf(false)
        private set
    fun isShown(key: String) = showAll || key in shown
    /** Suggested first: the TV's country and countries with the TV's language. */
    val suggested: Set<String> get() = (setOf(ownCountry) + Regions.sameLanguage(ownLanguage)).map { "c:$it" }.toSet()
    val shownCount: Int get() = regions.orEmpty().filter { isShown(it.key) }.sumOf { it.channels }
    val totalCount: Int get() = regions.orEmpty().sumOf { it.channels }
    /** The list had one country or none: the step was skipped (Back from the end page then skips it too). */
    private var countriesSkipped = false

    private var job: Job? = null
    /** The playlist being changed (keeps its id, so its favourites and order stay). */
    private var editingId: String? = null
    /** Another subscription is being added, next to the ones there are (Settings). */
    private var adding = false

    /** Every subscription kept, in the order they were added; [Screen.Ready] has the one in use. */
    var subscriptions by mutableStateOf<List<Pair<Playlist, PlaylistInfo?>>>(emptyList())
        private set

    private fun listSubscriptions() { subscriptions = store.playlists().map { it to store.info(it.id) } }

    fun start() {
        store.cleanTemp()
        listSubscriptions()
        val p = store.active()
        if (p == null) {
            screen = Screen.Choose
            // No subscription: the wizard on first use; once it was done (the subscription removed), only adding one.
            if (prefs.setupDone) openEditing(Step.SUBSCRIPTION) else if (step == Step.DONE) goTo(Step.SUBSCRIPTION)
            return
        }
        val info = store.info(p.id)
        screen = Screen.Ready(p, info)
        if (info == null || now() - info.refreshedAt > REFRESH_AFTER_MS || upgrade(p) != p) refresh(p, quiet = true)
        if (setup && step == Step.COUNTRIES) enterCountries()
    }

    // ---------------------------------------------------------------- wizard

    private fun goTo(s: Step) {
        step = s
        if (s == Step.DONE && !editing) currentPlaylist()?.let(prefetchGuide)
        // Only the wizard resumes at its step after a restart; editing from Settings never comes back by itself.
        if (!editing) prefs.setupStep = s.name
    }

    private fun openEditing(s: Step) {
        editing = true
        setup = true
        goTo(s)
    }

    /** Leaves the screens opened from Settings: back to watching (only with a subscription to watch). */
    private fun finishEditing(): Boolean {
        if (store.playlists().isEmpty()) return false
        // A load the viewer started stops; a refresh in the background goes on (its result still comes in).
        if (screen is Screen.Loading || screen is Screen.Form || screen is Screen.Failed) job?.cancel()
        currentPlaylist()?.let { p -> if (screen !is Screen.Ready) screen = Screen.Ready(p, store.info(p.id)) }
        editing = false
        setup = false
        adding = false
        return true
    }

    /** The step's main button: what it says and whether it can be pressed now. */
    val action: Action get() = when (step) {
        Step.INTRO -> Action.START
        Step.LANGUAGE -> Action.NEXT
        Step.DONE -> Action.FINISH
        Step.COUNTRIES -> when {
            regions == null || shownCount == 0 -> Action.NEXT_DISABLED
            editing -> Action.DONE
            else -> Action.NEXT
        }
        Step.SUBSCRIPTION -> when (val s = screen) {
            // From Settings: only when something was changed (there is nothing to save otherwise).
            is Screen.Form -> if (formComplete(s.kind) && (!editing || formChanged(s.kind))) Action.LOAD else Action.LOAD_DISABLED
            is Screen.Ready -> if (s.info != null && !s.refreshing) Action.NEXT else Action.NEXT_DISABLED
            is Screen.Failed -> Action.RETRY
            else -> Action.NEXT_DISABLED
        }
    }

    enum class Action(val enabled: Boolean) { START(true), NEXT(true), NEXT_DISABLED(false), LOAD(true), LOAD_DISABLED(false), RETRY(true), FINISH(true), DONE(true) }

    fun act() {
        when (action) {
            Action.START -> goTo(Step.LANGUAGE)
            Action.NEXT -> when (step) {
                Step.LANGUAGE -> goTo(Step.SUBSCRIPTION)
                Step.SUBSCRIPTION -> enterCountries()
                else -> goTo(Step.DONE)
            }
            Action.LOAD -> submit()
            Action.RETRY -> (screen as? Screen.Failed)?.let { screen = Screen.Form(it.kind); submit() }
            Action.FINISH -> { setup = false; prefs.setupDone = true; prefs.setupStep = null }
            Action.DONE -> finishEditing()
            Action.NEXT_DISABLED, Action.LOAD_DISABLED -> Unit
        }
    }

    /** Language step: [tag] null = follow the TV. True when it changed (the activity then restarts in it). */
    fun chooseLanguage(tag: String?): Boolean {
        goTo(Step.SUBSCRIPTION)
        if (tag == prefs.language) return false
        prefs.language = tag
        return true
    }

    /** From the settings: the app language ([tag] null = the TV's). True when it changed (the activity restarts). */
    fun setLanguage(tag: String?): Boolean {
        if (tag == prefs.language) return false
        prefs.language = tag
        return true
    }

    /** From the settings: choose the countries again (the countries screen alone, then back to watching). */
    fun chooseCountries() {
        openEditing(Step.COUNTRIES)
        enterCountries()
    }

    /** Back in the app (it may have stayed open for days): a list older than a day is loaded again in the background. */
    fun refreshIfOld() {
        val s = screen as? Screen.Ready ?: return
        if (!s.refreshing && (s.info == null || now() - s.info.refreshedAt > REFRESH_AFTER_MS)) refresh(s.playlist, quiet = true)
    }

    /** From the settings: load the subscription again now, in the background (the picture keeps playing). */
    fun refreshNow() {
        val s = screen as? Screen.Ready ?: return
        if (!s.refreshing) refresh(s.playlist, quiet = true)
    }

    /** The subscription's summary (for the settings). */
    val readyInfo: Pair<Playlist, PlaylistInfo?>? get() = (screen as? Screen.Ready)?.let { it.playlist to it.info }
    val refreshing: Boolean get() = (screen as? Screen.Ready)?.refreshing == true

    fun add(kind: Playlist.Kind) {
        // Something else in place of the demo (changed from Settings): that subscription, not the one in use.
        if (!editing) editingId = null
        screen = Screen.Form(kind)
    }

    /** The demo: made-up channels and a test film, to try the app without a provider. Nothing to fill in. */
    fun addDemo() {
        refresh(Playlist(formId(), com.tinteractive.mytvlive.data.Demo.NAME, Playlist.Kind.DEMO), quiet = false)
    }

    /** The form differs from the subscription being changed (a new one always does). */
    private fun formChanged(kind: Playlist.Kind): Boolean {
        val p = existing() ?: return true
        if (p.kind != kind) return true
        return if (kind == Playlist.Kind.XTREAM) Xtream.normalize(server) != p.server || user.trim() != p.user || password != p.password
        else withScheme(url.trim()) != p.url
    }

    fun formComplete(kind: Playlist.Kind): Boolean =
        if (kind == Playlist.Kind.XTREAM) {
            looksLikeServer(server) && (user.isNotBlank() && password.isNotBlank() || credentialsIn(server) != null)
        } else {
            looksLikeLink(url)
        }

    // ---------------------------------------------------------------- subscription

    /** A form filled in on the phone: shown on the TV as if typed there, then loaded. */
    fun fromPhone(s: PhoneLink.Submission) {
        // Only while there is something to fill in (the page stays a little after a result: a second send is ignored).
        if (!wantsPhone) return
        goTo(Step.SUBSCRIPTION)
        server = s.server; user = s.user; password = s.password; url = s.url
        screen = Screen.Form(s.kind)
        submit()
    }

    fun submit() {
        val kind = (screen as? Screen.Form)?.kind ?: return
        if (!formComplete(kind)) return
        // A provider link with the user name and password in it, typed as the server: take them from it.
        if (kind == Playlist.Kind.XTREAM && (user.isBlank() || password.isBlank())) credentialsIn(server)?.let { (u, pw) -> user = u; password = pw }
        val id = formId()
        val p = if (kind == Playlist.Kind.XTREAM) {
            val base = Xtream.normalize(server)
            Playlist(id, hostOf(base), kind, server = base, user = user.trim(), password = password)
        } else {
            val u = withScheme(url.trim())
            Playlist(id, hostOf(u), kind, url = u)
        }
        refresh(p, quiet = false)
    }

    /** Which subscription the form is for: the one being changed, a new one, or (in the wizard, sent again) the one there is. */
    private fun formId(): String = editingId ?: store.active()?.id?.takeIf { !adding } ?: UUID.randomUUID().toString()

    /** Loads [p] (an Xtream link given as M3U is loaded the Xtream way); quiet = in the background, the screen stays. */
    fun refresh(given: Playlist, quiet: Boolean) {
        val p = upgrade(given)
        job?.cancel()
        screen = if (quiet) Screen.Ready(given, store.info(given.id), refreshing = true) else Screen.Loading(0)
        job = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    Loader.load(p) { n -> if (!quiet && isActive) scope.launch { if (job?.isActive == true) screen = Screen.Loading(n) } }.also { r ->
                        // Cancelled meanwhile (Back, or another load): nothing of it is kept.
                        ensureActive()
                        store.save(p)
                        store.saveChannels(p.id, r.channels)
                        store.saveInfo(p.id, PlaylistInfo.of(r, now()))
                        // The countries now, while loading anyway: the countries step then opens at once.
                        store.saveRegions(p.id, regionsOf(r.channels))
                    }
                }
                Log.i(TAG, "loaded ${result.channels.size} channels from ${p.kind} ${Http.host(p.server.ifEmpty { p.url })}")
                editingId = null
                listSubscriptions()
                // Added or changed from Settings: the one worked on is the one watched next.
                if (!quiet) use(p.id)
                // A background refresh only updates the summary; it never replaces a form or another screen.
                if (!quiet || screen is Screen.Ready) screen = Screen.Ready(p, store.info(p.id))
                // Added in the wizard: straight on to choosing countries, with what was found above them. Changed from
                // Settings: back to watching, unless it is a new list whose countries were never chosen.
                if (setup && !quiet && step == Step.SUBSCRIPTION) {
                    if (editing && store.organise(p.id) != null) finishEditing() else enterCountries()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Anything that went wrong (also a full disk) is a failed load, never a crash.
                val reason = (e as? LoadException)?.reason ?: LoadException.Reason.NO_CONNECTION
                Log.w(TAG, "load failed: $reason (${e.javaClass.simpleName})")
                // A failing background refresh keeps the channels from before; only a new subscription shows the error.
                if (!quiet) screen = Screen.Failed(given.kind, reason)
                else if (screen is Screen.Ready) screen = Screen.Ready(given, store.info(given.id))
            }
        }
    }

    /** Makes a subscription the one in use. The last channel's streams belong to the one before: they are forgotten. */
    private fun use(id: String) {
        if (store.active()?.id != id) prefs.lastVersions = null
        store.setActive(id)
    }

    /** From the settings: watch with another subscription. Its channels are on the TV already; an old list is refreshed. */
    fun activate(id: String) {
        if ((screen as? Screen.Ready)?.playlist?.id == id) return
        val p = store.playlists().firstOrNull { it.id == id } ?: return
        job?.cancel()
        use(id)
        screen = Screen.Ready(p, store.info(id))
        refreshIfOld()
    }

    /** From the settings: one more subscription, with the same screens as the first. */
    fun addAnother() {
        editingId = null
        adding = true
        server = ""; user = ""; password = ""; url = ""
        openEditing(Step.SUBSCRIPTION)
        screen = Screen.Choose
    }

    /** Change a subscription: back into the wizard's subscription step, filled in. */
    fun change(id: String) {
        val p = store.playlists().firstOrNull { it.id == id } ?: return
        editingId = p.id
        val m3u = p.kind == Playlist.Kind.M3U
        server = if (m3u) "" else p.server; user = p.user; password = p.password; url = p.url
        openEditing(Step.SUBSCRIPTION)
        // The demo has nothing to change: the choice of what to add instead.
        screen = if (p.kind == Playlist.Kind.DEMO) Screen.Choose else Screen.Form(p.kind)
    }

    fun remove(id: String) {
        val inUse = (screen as? Screen.Ready)?.playlist?.id == id
        val next = store.playlists().firstOrNull { it.id != id }
        if (next != null) {
            // Another one is left: watching goes on with that; favourites, reminders and locks are for all of them.
            if (inUse) activate(next.id)
            store.remove(id)
            listSubscriptions()
            return
        }
        job?.cancel()
        store.remove(id)
        listSubscriptions()
        // What belonged to that subscription's channels goes with it (and never plays on the next one).
        prefs.forgetChannels()
        server = ""; user = ""; password = ""; url = ""
        editingId = null
        screen = Screen.Choose
        openEditing(Step.SUBSCRIPTION)
    }

    /** Back: one step back; false when there is nothing to go back to (the app then closes). */
    fun back(): Boolean {
        if (!setup) return false
        if (editing) return backEditing()
        when (step) {
            Step.INTRO -> return false
            Step.LANGUAGE -> goTo(Step.INTRO)
            Step.COUNTRIES -> goTo(Step.SUBSCRIPTION)
            Step.DONE -> {
                currentPlaylist()?.let(dropGuide)
                if (countriesSkipped) goTo(Step.SUBSCRIPTION) else enterCountries()
            }
            Step.SUBSCRIPTION -> when (val s = screen) {
                is Screen.Form -> screen = existing()?.let { Screen.Ready(it, store.info(it.id)) } ?: Screen.Choose
                is Screen.Loading -> { job?.cancel(); screen = existing()?.let { Screen.Ready(it, store.info(it.id)) } ?: Screen.Choose }
                is Screen.Failed -> screen = Screen.Form(s.kind)
                else -> goTo(Step.LANGUAGE)
            }
        }
        return true
    }

    /** Back in a screen opened from Settings: out of the form or loading first, then back to watching. */
    private fun backEditing(): Boolean {
        val s = screen
        if (step == Step.SUBSCRIPTION && s is Screen.Failed) {
            screen = Screen.Form(s.kind)
            return true
        }
        if (step == Step.SUBSCRIPTION && (s is Screen.Form || s is Screen.Loading) && editingId == null && (adding || store.playlists().isEmpty())) {
            job?.cancel()
            screen = Screen.Choose
            return true
        }
        return finishEditing()
    }

    // ---------------------------------------------------------------- countries

    private fun currentPlaylist(): Playlist? = (screen as? Screen.Ready)?.playlist ?: store.active()

    /** Looks for the countries in the loaded list; with fewer than two there is nothing to choose and the step is skipped. */
    private fun enterCountries() {
        val p = currentPlaylist() ?: return goTo(Step.SUBSCRIPTION)
        goTo(Step.COUNTRIES)
        regions = null
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                store.regions(p.id) ?: regionsOf(store.channels(p.id).orEmpty()).also { store.saveRegions(p.id, it) }
            }
            countriesSkipped = found.count { it.kind == Regions.Kind.COUNTRY || it.kind == Regions.Kind.AREA } < 2
            if (countriesSkipped) {
                if (editing) finishEditing() else goTo(Step.DONE)
                return@launch
            }
            val saved = store.organise(p.id)
            shown = saved?.shown ?: Regions.defaultShown(found, ownCountry)
            stripNames = saved?.stripNames ?: true
            showAll = saved?.all ?: false
            regions = found
            if (saved == null) saveOrganise()
            Log.i(TAG, "regions: ${found.size} (${found.count { it.kind == Regions.Kind.COUNTRY }} countries), shown ${shown.size}")
        }
    }

    /** The list's countries, regions and themes, counted as the channel list shows them: each TV channel once, without radio and event slots. */
    private fun regionsOf(channels: List<com.tinteractive.mytvlive.data.Channel>): List<Regions.Region> {
        val result = Regions.analyse(channels)
        val tv = Lineup.tvCounts(channels, result::keyOf)
        return result.regions.map { it.copy(channels = tv[it.key] ?: 0) }.sortedByDescending { it.channels }
    }

    fun toggleRegion(key: String) {
        if (showAll) {
            // Switching one off while everything is shown: the rest stays on.
            showAll = false
            shown = regions.orEmpty().map { it.key }.toSet() - key
        } else {
            shown = if (key in shown) shown - key else shown + key
        }
        saveOrganise()
    }

    /** All channels on, or back to the countries chosen before. */
    fun toggleAll() { showAll = !showAll; saveOrganise() }

    private fun saveOrganise() { currentPlaylist()?.let { store.saveOrganise(it.id, Store.Organise(shown, stripNames, showAll)) } }

    /** The playlist being changed, if any. */
    private fun existing() = editingId?.let { id -> store.playlists().firstOrNull { it.id == id } }

    private fun hostOf(u: String) = runCatching { URL(u).host }.getOrNull().orEmpty().ifEmpty { u }

    companion object {
        private const val TAG = "MyTVLive"
        /** The provider's list is loaded again in the background when it is older than this (ticket #3: daily). */
        const val REFRESH_AFTER_MS = 24 * 60 * 60 * 1000L

        private fun withScheme(s: String) = if (s.contains("://")) s else "http://$s"

        /** A server address with a real host (example.com, an IP address, with or without port). */
        fun looksLikeServer(s: String): Boolean = s.isNotBlank() && runCatching {
            val u = URL(Xtream.normalize(s))
            (u.protocol == "http" || u.protocol == "https") && (u.host.contains('.') || u.host == "localhost")
        }.getOrDefault(false)

        /** A complete http(s) link to a list. */
        fun looksLikeLink(s: String): Boolean = s.isNotBlank() && runCatching {
            val u = URL(withScheme(s.trim()))
            (u.protocol == "http" || u.protocol == "https") && u.host.contains('.') && !s.trim().contains(' ')
        }.getOrDefault(false)

        /** User name and password from the query of a provider link (get.php / player_api.php …?username=…&password=…). */
        fun credentialsIn(link: String): Pair<String, String>? {
            val q = link.substringAfter('?', "").split('&').mapNotNull { p ->
                p.indexOf('=').takeIf { it > 0 }?.let { URLDecoder.decode(p.substring(0, it), "UTF-8") to URLDecoder.decode(p.substring(it + 1), "UTF-8") }
            }.toMap()
            val u = q["username"].orEmpty()
            val pw = q["password"].orEmpty()
            return if (u.isNotEmpty() && pw.isNotEmpty()) u to pw else null
        }

        /**
         * An M3U link that is really an Xtream server's (…/get.php?username=…&password=…) is loaded the Xtream way: live
         * channels only (no films and series), with the guide, catch-up and the account's end date, as other players do.
         * The link stays as a fallback.
         */
        fun upgrade(p: Playlist): Playlist {
            if (p.kind != Playlist.Kind.M3U) return p
            val path = runCatching { URL(p.url).path }.getOrNull() ?: return p
            if (!path.endsWith("/get.php")) return p
            val (u, pw) = credentialsIn(p.url) ?: return p
            return p.copy(kind = Playlist.Kind.XTREAM, server = Xtream.normalize(p.url), user = u, password = pw)
        }
    }
}
