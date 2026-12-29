// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.tinteractive.mytvlive.AppState.Screen
import com.tinteractive.mytvlive.data.LoadException.Reason
import com.tinteractive.mytvlive.data.OrganisePage
import com.tinteractive.mytvlive.data.PhoneLink
import com.tinteractive.mytvlive.data.PhonePage
import com.tinteractive.mytvlive.data.Prefs
import com.tinteractive.mytvlive.data.Store
import com.tinteractive.mytvlive.player.TvPlayer
import com.tinteractive.mytvlive.ui.AppScreen
import com.tinteractive.mytvlive.ui.WatchScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

/** The only activity: full screen, landscape, started from the TV's launcher (or MyTV). */
class MainActivity : ComponentActivity() {
    private lateinit var state: AppState
    private var link: PhoneLink? = null
    private var organiseLink: PhoneLink? = null
    /** A screen from Settings is open: when it closes, Settings opens again. */
    private var backToSettings = false
    /** How often the phone link was locked by wrong codes (each lock waits longer). */
    private var locks = 0
    private lateinit var player: TvPlayer
    private val logos by lazy { com.tinteractive.mytvlive.data.Logos(applicationContext) }
    /** Watching (once set up, with a loaded subscription); null during the setup wizard. */
    private var watch by mutableStateOf<WatchState?>(null)

    /** The app's own language when one was chosen (Settings or the setup wizard). */
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Prefs.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(applicationContext)
        val prefs = Prefs(applicationContext)
        com.tinteractive.mytvlive.ui.Look.read(prefs)
        state = AppState(
            store, prefs, lifecycleScope, ownCountry = Prefs.systemLocale().country, ownLanguage = Prefs.systemLocale().language,
            prefetchGuide = { p ->
                val quality = runCatching { com.tinteractive.mytvlive.data.Lineup.Preference.valueOf(prefs.quality) }
                    .getOrDefault(com.tinteractive.mytvlive.data.Lineup.Preference.HIGH)
                com.tinteractive.mytvlive.data.GuideLoader.fetch(store, p.id) { com.tinteractive.mytvlive.data.GuideLoader.shownEntries(store, p.id, quality) }
            },
            dropGuide = { p -> com.tinteractive.mytvlive.data.GuideLoader.drop(store, p.id) },
        )
        // Started from a "Continue watching" card (not again when the screen is rebuilt, as after a language change).
        if (savedInstanceState == null) pendingOpen = openRequest(intent)
        player = TvPlayer(this, onState = { watch?.playerState = it }, onVideoSize = { watch?.videoAspect = it })
        player.onTracks = { sound, subtitles -> watch?.let { it.soundTracks = sound; it.subtitleTracks = subtitles } }
        player.onCues = { c -> watch?.onCues(c) }
        state.start()
        com.tinteractive.mytvlive.data.Updates.init(applicationContext)
        setContent {
            val w = watch
            if (state.setup || w == null) {
                BackHandler { if (!state.back()) finish() }
                // A new language: the screen is built again in it, on the wizard's next step.
                AppScreen(state, onExit = ::finish) { tag -> if (state.chooseLanguage(tag)) recreate() }
            } else {
                // Back closes what is open; on the picture it opens the channel list (the guide, once there is one).
                BackHandler { w.back() }
                WatchScreen(w, state, player, onClose = ::closeApp)
            }
        }
        val wizard = state
        com.tinteractive.mytvlive.ui.Look.inWizard = { wizard.setup }
        // Set up with a loaded subscription: watching, starting on the last channel. Otherwise the player rests.
        lifecycleScope.launch {
            snapshotFlow { Triple(state.setup, state.editing, (state.screen as? Screen.Ready)?.playlist) }.collectLatest { (setup, editing, p) ->
                // A screen opened from Settings (countries, the subscription): watching waits behind it, and Settings
                // opens again when it is done.
                if (setup && editing && watch != null) {
                    backToSettings = true
                    player.pause()
                    return@collectLatest
                }
                if (setup || p == null) {
                    watch?.close()
                    watch = null
                    player.pause()
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    val back = backToSettings
                    backToSettings = false
                    val w = watch
                    if (w == null || w.playlist != p) {
                        // Another subscription, or the same one changed (an M3U link turned into Xtream): a fresh watch state.
                        w?.close()
                        val inSettings = w?.overlay == WatchState.Overlay.SETTINGS
                        watch = WatchState(Store(applicationContext), Prefs(applicationContext), p, lifecycleScope, player, logos).also {
                            it.openAfterLoad = pendingOpen
                            pendingOpen = null
                            it.load()
                            // Changed from Settings: it stays open.
                            if (inSettings) it.openSettings()
                        }
                    } else if (back) {
                        // Back from choosing countries: the channel list again, the picture goes on.
                        w.load(replay = false)
                        player.resume()
                    }
                    if (back) watch?.openSettings()
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
        // The channel watched for a while goes to the front of the TV's "Continue watching" (MyTV, Google TV).
        lifecycleScope.launch {
            snapshotFlow { watch?.current to watch?.archive }.collectLatest { (e, _) ->
                if (e != null) {
                    delay(WATCH_NEXT_AFTER_MS)
                    publishWatchNext(e)
                }
            }
        }
        // The sleep timer ran out.
        lifecycleScope.launch {
            snapshotFlow { watch?.sleepOver == true }.collect { if (it) closeApp() }
        }
        // A refresh in the background (daily): the new list without interrupting the picture.
        lifecycleScope.launch {
            snapshotFlow { (state.screen as? Screen.Ready)?.takeIf { !it.refreshing }?.info?.refreshedAt }.drop(1).collect { at ->
                if (at != null) watch?.load(replay = false)
            }
        }
        // The phone page for organising runs while the Organise screen is open.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    snapshotFlow { watch?.takeIf { it.overlay == WatchState.Overlay.ORGANISE } }.collectLatest { w ->
                        if (w != null) startOrganiseLink(w) else stopOrganiseLink()
                    }
                } finally {
                    stopOrganiseLink()
                }
            }
        }
        // The phone page runs while the app is on screen and there is something to fill in; after a result it stays
        // a little longer, so the phone can still show how loading went.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    snapshotFlow { state.wantsPhone }.collectLatest { wanted ->
                        if (wanted) startLink() else { delay(LINGER_MS); stopLink() }
                    }
                } finally {
                    stopLink()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        com.tinteractive.mytvlive.data.Updates.onResume(applicationContext)
    }

    /** A "Continue watching" card opened while the app was already running. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val o = openRequest(intent) ?: return
        val w = watch
        if (w != null && !state.setup) w.open(o) else pendingOpen = o
    }

    private var pendingOpen: com.tinteractive.mytvlive.data.CardRules.Open? = null

    private fun openRequest(i: Intent?): com.tinteractive.mytvlive.data.CardRules.Open? {
        i ?: return null
        val r = com.tinteractive.mytvlive.data.CardRules
        return runCatching {
            r.open(i.getStringExtra(r.EXTRA_CHANNEL), i.getLongExtra(r.EXTRA_START, 0L), i.getLongExtra(r.EXTRA_STOP, 0L), i.getStringExtra(r.EXTRA_TITLE), System.currentTimeMillis())
        }.getOrNull()
    }

    override fun onStart() {
        super.onStart()
        val w = watch
        if (w != null && !w.backOnScreen()) player.resume()
        // Channels daily and the guide twice a day, also when the app stays open (it is often never closed on a TV).
        if (!state.setup) state.refreshIfOld()
        watch?.refreshGuideIfOld()
    }

    /** Leaving the app (Home, another app): the stream stops; it connects again on return. */
    override fun onStop() {
        super.onStop()
        watch?.current?.let { e -> lifecycleScope.launch { publishWatchNext(e) } }
        watch?.offScreen()
        player.pause()
    }

    /** Any key, whatever is on screen: someone is watching. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        watch?.touched()
    }

    /** Closing the app (asked first, or the sleep timer): the stream stops, "Continue watching" is brought up to date, and the app is gone. */
    private fun closeApp() {
        player.pause()
        lifecycleScope.launch {
            watch?.current?.let { e -> kotlinx.coroutines.withTimeoutOrNull(CLOSE_CARD_MS) { publishWatchNext(e) } }
            finishAndRemoveTask()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        player.release()
    }

    private fun startLink() {
        if (link != null) return
        val l = PhoneLink(
            page = { PhonePage.html(PhonePage.KEYS.associateWith(::text), Locale.getDefault().toLanguageTag()) },
            onSubmit = { s -> runOnUiThread { state.fromPhone(s) } },
            status = ::phoneStatus,
            onLocked = {
                // Too many wrong codes: a new code after a pause that doubles each time, and only while the app is in
                // front (guessing stays hopeless).
                runOnUiThread { link = null; state.phoneUrl = null }
                locks++
                lifecycleScope.launch {
                    delay(LOCK_PAUSE_MS shl minOf(locks - 1, MAX_LOCK_DOUBLINGS))
                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && state.wantsPhone) startLink()
                }
            },
        )
        if (l.start()) {
            link = l
            state.phoneUrl = l.url(); state.phoneAddress = l.address(true); state.phonePin = l.pin
        }
    }

    private suspend fun publishWatchNext(e: com.tinteractive.mytvlive.data.Lineup.Entry) {
        val w = watch ?: return
        // A locked channel stays off the home screen.
        if (w.lock.isLocked(e)) return
        // Watching back: that programme. Otherwise what is on now.
        val programme = w.archive?.takeIf { w.current == e } ?: w.nowAndNext(e).first
        val card = com.tinteractive.mytvlive.data.CardRules.card(e.name, programme, programme != null && w.canCatchUp(e, programme), getString(R.string.card_live))
        val logo = if (e.logo.isEmpty()) null else logos.cached(e.logo) ?: logos.load(e.logo)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.tinteractive.mytvlive.data.WatchNextCard.publish(applicationContext, e, card, logo)
        }
    }

    private fun startOrganiseLink(w: WatchState) {
        if (organiseLink != null) return
        val l = PhoneLink(
            page = { OrganisePage.html(OrganisePage.KEYS.associateWith(::text), Locale.getDefault().toLanguageTag()) },
            onLocked = { runOnUiThread { organiseLink = null; w.organiseLink = null } },
            organise = object : PhoneLink.Organise {
                // The JSON is built and read on the link's own thread (state can be read from any thread); only
                // taking the result over happens on the main thread.
                override fun data() = w.organiseData()
                override fun save(json: String): Boolean {
                    val a = w.readOrganise(json) ?: return false
                    onMain { w.applyOrganise(a) }
                    return true
                }
                override fun backup() = w.backup()
                override fun restore(json: String): Boolean {
                    val c = w.readBackup(json) ?: return false
                    val loading = onMain { w.restore(c) }
                    // Answered once the channel list is there: the phone then reads it again.
                    kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(RESTORE_WAIT_MS) { loading.join() } }
                    c.settings.language?.let { tag ->
                        lifecycleScope.launch {
                            delay(RESTART_AFTER_MS)   // the phone gets its answer first
                            if (state.setLanguage(tag.ifEmpty { null })) recreate()
                        }
                    }
                    return true
                }
            },
        )
        if (l.start()) {
            organiseLink = l
            w.organiseLink = WatchState.Link(l.url().orEmpty(), l.address(true).orEmpty(), l.pin)
        }
    }

    private fun stopOrganiseLink() {
        organiseLink?.stop()
        organiseLink = null
        watch?.organiseLink = null
    }

    /** Runs [block] on the main thread (the screen's state lives there) and waits for its result. */
    private fun <T> onMain(block: () -> T): T {
        val latch = java.util.concurrent.CountDownLatch(1)
        var result: Result<T>? = null
        runOnUiThread {
            result = runCatching(block)
            latch.countDown()
        }
        latch.await(ON_MAIN_WAIT_S, java.util.concurrent.TimeUnit.SECONDS)
        return result?.getOrThrow() ?: error("main thread busy")
    }

    private fun stopLink() {
        link?.stop(); link = null
        state.phoneUrl = null; state.phoneAddress = null
    }

    private fun text(name: String): String {
        val id = resources.getIdentifier(name, "string", packageName)
        return if (id != 0) getString(id) else ""
    }

    /** For the phone: phase, title and text of what the TV is doing (read from the server thread). */
    private fun phoneStatus(): Triple<String, String, String> {
        val nf = NumberFormat.getIntegerInstance()
        return when (val s = state.screen) {
            is Screen.Loading -> Triple("loading", getString(R.string.loading_title), if (s.count > 0) getString(R.string.loading_count, nf.format(s.count)) else "")
            is Screen.Ready -> Triple("ready", s.info?.let { getString(R.string.ready_title, nf.format(it.channels)) } ?: getString(R.string.loading_title), "")
            is Screen.Failed -> Triple("failed", getString(R.string.err_title), getString(reasonText(s.reason)))
            else -> Triple("idle", "", "")
        }
    }

    companion object {
        private const val LINGER_MS = 30_000L
        private const val LOCK_PAUSE_MS = 60_000L
        private const val ON_MAIN_WAIT_S = 10L
        /** Putting a backup back: how long the phone waits for the channel list, and the pause before a new language restarts the screen. */
        private const val RESTORE_WAIT_MS = 30_000L
        private const val RESTART_AFTER_MS = 1_500L
        private const val MAX_LOCK_DOUBLINGS = 6
        /** A channel counts as watched (for Continue watching) after this long. */
        private const val WATCH_NEXT_AFTER_MS = 20_000L
        /** Closing waits at most this long for the "Continue watching" card (its logo may have to be fetched). */
        private const val CLOSE_CARD_MS = 500L

        fun reasonText(r: Reason) = when (r) {
            Reason.NO_CONNECTION -> R.string.err_no_connection
            Reason.NOT_FOUND -> R.string.err_not_found
            Reason.LOGIN -> R.string.err_login
            Reason.EXPIRED -> R.string.err_expired
            Reason.NOT_A_PLAYLIST -> R.string.err_not_playlist
            Reason.EMPTY -> R.string.err_empty
        }
    }
}
