// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tinteractive.mytvlive.data.Backup
import com.tinteractive.mytvlive.data.Channel
import com.tinteractive.mytvlive.data.Follow
import com.tinteractive.mytvlive.data.Follows
import com.tinteractive.mytvlive.data.Genre
import com.tinteractive.mytvlive.data.Lineup
import com.tinteractive.mytvlive.data.Playlist
import com.tinteractive.mytvlive.data.Prefs
import com.tinteractive.mytvlive.data.Programme
import com.tinteractive.mytvlive.data.Regions
import com.tinteractive.mytvlive.data.Store
import com.tinteractive.mytvlive.data.Xtream
import com.tinteractive.mytvlive.player.TvPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Watching: the channels of the shown countries (one entry per channel, see [Lineup]), the one playing, the one
 * before it (Left jumps back), the group zapping goes through, and what is on screen over the picture.
 */
class WatchState(
    private val store: Store,
    private val prefs: Prefs,
    val playlist: Playlist,
    parent: CoroutineScope,
    private val player: TvPlayer,
    val logos: com.tinteractive.mytvlive.data.Logos,
) {
    enum class Overlay { NONE, LIST, SCHEDULE, OPTIONS, INFO, SETTINGS, GUIDE, ORGANISE, SEARCH }

    /** Its own scope (a child of the screen's): everything it started stops with [close]. */
    private val scope = CoroutineScope(parent.coroutineContext + kotlinx.coroutines.SupervisorJob(parent.coroutineContext[Job]))

    /** This watch state is replaced (another subscription, or back from Settings): its clock, loads and guide stop. */
    fun close() {
        keepPlace()
        scope.coroutineContext[Job]?.cancel()
    }

    /** In the guide: no list open, or the list of days or of groups (from the toolbar or a colour key). */
    enum class GuidePick { NONE, DAY, GROUP }

    /** What a key does in the guide (the screen maps the remote's keys to these). */
    enum class GuideKey { UP, DOWN, LEFT, RIGHT, OK, PAGE_UP, PAGE_DOWN, DAY_BACK, DAY_FORWARD, NOW, GROUP, MENU }

    /** The settings panel's pages: the list, or one setting's choices (removing asks first). */
    enum class SettingsPage { MAIN, QUALITY, LANGUAGE, SUBSCRIPTION, REMOVE, AUDIO_LANG, TEXT_LANG, UPDATE }

    /** In the options panel: the panel itself, or the choice of sound or subtitle track. */
    enum class OptionsPage { MAIN, SOUND, SUBTITLES, SLEEP }

    /** The picture: whole (black bars where the shape differs) or filling the screen (edges cut off). */
    enum class Picture { FIT, FILL, ZOOM }

    var entries by mutableStateOf<List<Lineup.Entry>>(emptyList())
        private set
    /** The channels the viewer switched off (Organise); they are not in [entries], so zapping and numbers skip them. */
    var offEntries by mutableStateOf<List<Lineup.Entry>>(emptyList())
        private set
    /** The viewer's order, switched-off channels and own groups (applied over every refresh of the provider's list). */
    var arrangement by mutableStateOf(com.tinteractive.mytvlive.data.Arrangement())
        private set
    /** All channels of the shown countries, in the provider's order, and the provider's groups. */
    private var lineup: List<Lineup.Entry> = emptyList()
    private var providerGroups: List<String> = emptyList()
    /** The countries, regions and themes shown (from the last load), for Organise. */
    var regions by mutableStateOf<List<Regions.Region>>(emptyList())
        private set
    val organise = OrganiseState(this, scope)
    /** The phone page for organising, while the Organise screen is open (set by the activity). */
    var organiseLink by mutableStateOf<Link?>(null)

    data class Link(val url: String, val address: String, val pin: String)
    /** The provider's groups with shown channels, in the provider's order. */
    var groups by mutableStateOf<List<String>>(emptyList())
        private set
    /** Group names lose their provider code ("NL| FILMS" → "FILMS") when only one country is shown. */
    var oneRegion by mutableStateOf(true)
        private set
    var current by mutableStateOf<Lineup.Entry?>(null)
        private set
    private var previous: Lineup.Entry? = null
    /** The channel Left goes back to (shown in the info bar). */
    val previousEntry: Lineup.Entry? get() = previous
    /** The group zapping goes through; null = all channels. */
    var group by mutableStateOf<String?>(null)
        private set
    private var shownOverlay by mutableStateOf(Overlay.NONE)
    /** What was open before (the channel list under the guide, the options under Settings): Back returns to it. */
    private val openedFrom = ArrayList<Overlay>()

    /** The screen on top was opened from Settings (it then shows over Settings rather than over the picture). */
    val overSettings: Boolean get() = openedFrom.lastOrNull() == Overlay.SETTINGS

    /** What is open over the picture; closing it (NONE) forgets what was under it. */
    var overlay: Overlay
        get() = shownOverlay
        set(v) {
            if (v == Overlay.NONE) openedFrom.clear()
            shownOverlay = v
            relock()
        }

    /** Opens [o] over what is open now (Back then returns to that). */
    private fun open(o: Overlay) {
        if (shownOverlay != Overlay.NONE && shownOverlay != o) openedFrom += shownOverlay
        shownOverlay = o
    }

    /** Closes what is open: back to what was under it, or to the picture. */
    private fun closeOverlay() {
        shownOverlay = openedFrom.removeLastOrNull() ?: Overlay.NONE
        relock()
    }

    /** Back on the picture: what the PIN opened closes again, unless a locked channel is being watched. */
    private fun relock() {
        if (shownOverlay == Overlay.NONE && lock.ask == null && current?.let(lock::isLocked) != true) lock.close()
    }
    /** The channel whose menu is open in the channel list; [refocus]: the channel row to give the focus back to. */
    var menuFor by mutableStateOf<Lineup.Entry?>(null)
    /** The group whose menu is open there (OK held on a group). */
    var groupMenu by mutableStateOf<String?>(null)
    /** The channel whose programmes are shown (channel list → Right). */
    var scheduleFor by mutableStateOf<Lineup.Entry?>(null)
    /** The programme playing from the archive; null = live. [archiveTick] changes on every key, to show the bar. */
    var archive by mutableStateOf<Programme?>(null)
        private set
    var archiveTick by mutableIntStateOf(0)
        private set
    var paused by mutableStateOf(false)
        private set
    /** Archive streams that cannot seek start again from a later time: where this stream began, in the programme. */
    private var archiveBase = 0L
    /** Skips pressed in quick succession add up first; the stream restarts once, at this point. */
    var archiveTarget by mutableStateOf<Long?>(null)
        private set
    private var archiveEntry: Lineup.Entry? = null
    private var archiveSeekable = false
    private var restarting: Job? = null
    /** The Xtream server's time zone (catch-up addresses use its local time). */
    private var serverZone: java.time.ZoneId = java.time.ZoneId.systemDefault()
    var optionsPage by mutableStateOf(OptionsPage.MAIN)
    /** The choice last opened from the options panel: back on the panel, the focus returns to its row. */
    var optionsFrom by mutableStateOf(OptionsPage.MAIN)
    /** The playing stream's sound and subtitle tracks, and the subtitles to show now. */
    var soundTracks by mutableStateOf<List<TvPlayer.Track>>(emptyList())
    var subtitleTracks by mutableStateOf<List<TvPlayer.Track>>(emptyList())
    var cues by mutableStateOf<List<androidx.media3.common.text.Cue>>(emptyList())
        private set
    var picture by mutableStateOf(runCatching { Picture.valueOf(prefs.picture) }.getOrDefault(Picture.FIT))
        private set
    var refocus by mutableStateOf<String?>(null)

    /**
     * Back: closes the innermost thing open (a channel's menu, the list or a card); on the bare picture it opens the
     * TV guide (the channel list when the subscription has no guide). Twice quickly on the picture: asks whether to
     * close the app. [at]: the key event's time.
     */
    fun back(at: Long = android.os.SystemClock.uptimeMillis()) {
        val m = menuFor
        val second = backTwice.isSecond(at)
        when {
            lock.ask != null -> lock.cancel()
            stillAsk -> stillHere()
            followAsk != null -> followAsk = null
            programmeMenu != null -> programmeMenu = null
            groupMenu != null -> groupMenu = null
            closeAsk -> stayOpen()
            liveAsk -> stayInArchive()
            m != null -> { menuFor = null; refocus = m.id }
            second && (overlay == Overlay.GUIDE && guidePick == GuidePick.NONE || overlay == Overlay.LIST) -> { overlay = Overlay.NONE; askClose() }
            overlay == Overlay.SCHEDULE || overlay == Overlay.SEARCH -> overlay = Overlay.LIST
            sleepNotice && overlay == Overlay.NONE -> stopSleep()
            reminderDue != null && overlay == Overlay.NONE -> dismissReminder()
            overlay == Overlay.NONE && archive != null -> backToLive()
            overlay == Overlay.OPTIONS && optionsPage != OptionsPage.MAIN -> optionsPage = OptionsPage.MAIN
            overlay == Overlay.SETTINGS && settingsPage == SettingsPage.REMOVE -> settingsPage = SettingsPage.SUBSCRIPTION
            overlay == Overlay.SETTINGS && settingsPage != SettingsPage.MAIN -> settingsPage = SettingsPage.MAIN
            overlay == Overlay.GUIDE && guidePick != GuidePick.NONE -> guidePick = GuidePick.NONE
            overlay == Overlay.ORGANISE -> if (!organise.back()) closeOverlay()
            overlay != Overlay.NONE -> closeOverlay()
            else -> {
                backTwice.first(at)
                if (guide != null || guideLoading) openGuide() else overlay = Overlay.LIST
            }
        }
    }

    /** The first Back on the picture opens the guide at once; a second right after it asks about closing. */
    private val backTwice = DoublePress(BACK_TWICE_MS)

    /** Asked whether to close the app (Back twice, or Settings), over what is open. */
    var closeAsk by mutableStateOf(false)
        private set

    fun askClose() { closeAsk = true }

    fun stayOpen() { closeAsk = false }

    /** A question or the PIN is on screen, over what is open: it has the keys. */
    val asking: Boolean get() = closeAsk || stillAsk || followAsk != null || programmeMenu != null || lock.ask != null

    // ---------------------------------------------------------------- still watching

    /** Nobody touched the remote for hours: asked whether someone is watching ([StillWatching]). */
    var stillAsk by mutableStateOf(false)
        private set
    private var stillAskedAt: Long? = null
    private var lastKey = running()
    private var onScreen = true

    /** A key was pressed, whichever. */
    fun touched() { lastKey = running() }

    fun stillHere() {
        stillAsk = false
        stillAskedAt = null
        touched()
    }

    /** Every half minute; a sleep timer that is set decides by itself. */
    private fun checkWatching() {
        if (!onScreen || sleep != null) return
        when (StillWatching.step(running(), lastKey, stillAskedAt)) {
            StillWatching.Step.NOTHING -> Unit
            StillWatching.Step.ASK -> {
                // Whatever was left open closes: the question is over the picture.
                closeAsk = false
                liveAsk = false
                followAsk = null
                programmeMenu = null
                menuFor = null
                groupMenu = null
                lock.cancel()
                overlay = Overlay.NONE
                stillAskedAt = running()
                stillAsk = true
                Log.i(TAG, "no key for hours: asked whether someone is watching")
            }
            StillWatching.Step.CLOSE -> sleepOver = true
        }
    }

    /** The app leaves the screen (Home, standby): locked channels need the PIN again. */
    fun offScreen() {
        onScreen = false
        keepPlace()
        stillHere()
        lock.close()
    }

    /**
     * The app is on screen again. True when another channel was started: the one before is locked, and does not come
     * back without the PIN.
     */
    fun backOnScreen(): Boolean {
        onScreen = true
        touched()
        dropOldSleep()
        val e = current?.takeIf { lock.hides(it) } ?: return false
        val next = previous?.takeIf { it.id in byId && !lock.hides(it) } ?: entries.firstOrNull { !lock.hides(it) }
        Log.i(TAG, "back on screen: ${numberOf(e)} is locked, ${if (next != null) "another channel plays" else "nothing plays"}")
        if (next != null) play(next)
        return true
    }

    // ---------------------------------------------------------------- locked channels

    val lock = ChannelLock(prefs)

    fun toggleLock(e: Lineup.Entry) {
        menuFor = null
        refocus = e.id
        lock.need { lock.toggle(e); applyLocks() }
    }

    fun toggleGroupLock(g: String) {
        groupMenu = null
        lock.need { lock.toggleGroup(g); applyLocks() }
    }

    /** Which channels are locked now; they are not among the last ones watched, and the app does not start on one. */
    private fun applyLocks() {
        lock.cover(entries + offEntries, arrangement.own.associate { OWN + it.name to it.ids })
        if (!lock.any) return
        val left = recent.filterNot { id -> byId[id]?.let(lock::isLocked) == true }
        if (left != recent) { recent = left; prefs.recent = left }
        if (prefs.lastChannel?.let { byId[it] }?.let(lock::isLocked) == true) { prefs.lastChannel = null; prefs.lastVersions = null }
    }

    // ---------------------------------------------------------------- sleep timer

    /** The app closes by itself then (Options); not kept: it is for this evening. */
    var sleep by mutableStateOf<SleepTimer?>(null)
        private set
    /** The notice is on screen: OK watches on, Back stops the timer. */
    var sleepNotice by mutableStateOf(false)
        private set
    /** The time is up: the activity closes the app. */
    var sleepOver by mutableStateOf(false)
        private set
    private var sleepJob: Job? = null

    private fun running() = android.os.SystemClock.elapsedRealtime()

    /** How long the timer still runs. */
    fun sleepLeft(): Long? = sleep?.left(running())

    private fun startSleep(t: SleepTimer?) {
        sleepJob?.cancel()
        sleep = t
        sleepNotice = false
        sleepJob = t?.let {
            scope.launch {
                delay(t.untilNotice(running()))
                sleepNotice = true
                delay(t.left(running()))
                sleepOver = true
            }
        }
    }

    fun sleepIn(minutes: Int) = startSleep(SleepTimer.of(minutes, running()))

    fun stopSleep() = startSleep(null)

    /** Live, with a guide: the programme on now, when a timer until its end makes sense. */
    fun sleepProgramme(): Programme? = current?.takeIf { archive == null }?.let { nowAndNext(it).first }
        ?.takeIf { SleepTimer.untilEnd(it.stop, System.currentTimeMillis(), running()) != null }

    fun sleepAfter(p: Programme) = startSleep(SleepTimer.untilEnd(p.stop, System.currentTimeMillis(), running()))

    /** The app is on screen again: a timer that ran out in standby is dropped. */
    private fun dropOldSleep() { if (sleep?.isStale(running()) == true) stopSleep() }

    /** A reminder is still to come: it is only said while the app is open. */
    val reminderAhead: Boolean get() = System.currentTimeMillis().let { now ->
        reminders.any { it.start > now } || follows.any { f -> byId[f.channel]?.let { e -> episodes(e).any { it > now } } == true }
    }

    var playerState by mutableStateOf(TvPlayer.State.CONNECTING)
    var videoAspect by mutableStateOf(16f / 9f)
    /** Changes on every zap: the info bar shows for a few seconds after each. */
    var infoShown by mutableStateOf(false)
        private set
    private var infoJob: Job? = null

    /** The info card for a few seconds (after a zap, or OK). */
    fun showInfo() {
        infoShown = true
        infoJob?.cancel()
        infoJob = scope.launch {
            delay(INFO_MS)
            infoShown = false
        }
    }

    /** OK on the picture: the info card, or away with it. */
    fun toggleInfo() {
        if (!infoShown) return showInfo()
        infoJob?.cancel()
        infoShown = false
    }
    var loading by mutableStateOf(true)
        private set
    /** Digits typed for a channel number. */
    var typed by mutableStateOf("")
        private set

    /** Favourite channels (ids, the viewer's order) and the ones watched last (newest first). */
    var favourites by mutableStateOf(prefs.favourites)
        private set
    var recent by mutableStateOf(prefs.recent)
        private set

    /** The TV guide (null until there is one) and the time it is read at (moves on every half minute). */
    var guide by mutableStateOf<com.tinteractive.mytvlive.data.Guide?>(null)
        private set
    var clock by androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis())
        private set
    private var ticking: Job? = null

    private var numbers: Map<String, Int> = emptyMap()
    private var byId: Map<String, Lineup.Entry> = emptyMap()
    /** The shown channels of each provider's group, in order: going through the groups looks them up at every step. */
    private var byGroup: Map<String, List<Lineup.Entry>> = emptyMap()
    private var typing: Job? = null
    private val xtream = if (playlist.kind == Playlist.Kind.XTREAM) Xtream(playlist.server, playlist.user, playlist.password) else null

    val playlistId: String get() = playlist.id

    /** Reads the channels; [replay] starts the last channel (at start-up), otherwise the picture is left alone (after a refresh). */
    fun load(replay: Boolean = true): Job {
        player.preferences(prefs.soundLanguage, prefs.subtitleLanguage)
        player.tunneling(prefs.tunneling)
        player.onArchiveEnd = { backToLive() }
        player.onVersion = { i -> playing = asked.getOrNull(i) }
        player.onWorse = { worse -> troubles.mark(worse.mapNotNull(asked::getOrNull), System.currentTimeMillis()) }
        loadServerZone()
        // The last channel plays at once; the channel list is put together meanwhile (a large list takes seconds).
        // Not when a "Continue watching" card asked for something else: that plays once the channels are known.
        val quick = replay && openAfterLoad == null
        if (quick) prefs.lastVersions?.let(::playVersions)
        val started = android.os.SystemClock.elapsedRealtime()
        return scope.launch {
            // From disk only the first time: later loads (a refresh, another quality) keep the arrangement in memory,
            // so a change made meanwhile is not overwritten by the saved one.
            val arranged = if (arrangementRead) null else withContext(Dispatchers.IO) { store.arrangement(playlist.id) }
            arrangementRead = true
            val (list, groupList, regionCount) = withContext(Dispatchers.IO) {
                val t0 = android.os.SystemClock.elapsedRealtime()
                val channels = store.channels(playlist.id).orEmpty()
                val t1 = android.os.SystemClock.elapsedRealtime()
                // The countries from the last load (worked out then); only without them a new analysis.
                val byGroup = store.regions(playlist.id)?.flatMap { r -> r.groups.map { it to r.key } }?.toMap()
                val regionOf: (Channel) -> String =
                    if (byGroup != null) { c -> byGroup[c.group] ?: Regions.OTHER } else Regions.analyse(channels)::keyOf
                val t2 = android.os.SystemClock.elapsedRealtime()
                val org = store.organise(playlist.id)
                val shown: (String) -> Boolean = { key -> org == null || org.all || key in org.shown }
                val list = Lineup.build(channels, regionOf, shown, quality)
                Log.i(TAG, "lineup parts: read ${t1 - t0} ms, countries ${t2 - t1} ms, merge ${android.os.SystemClock.elapsedRealtime() - t2} ms")
                Triple(list, list.flatMap { it.groups }.distinct(), list.map { it.region }.distinct().size)
            }
            // Channels that were not there before (another country, new at the provider) are not in the guide yet.
            val known = lineup.mapTo(HashSet()) { it.id }
            val more = known.isNotEmpty() && list.any { it.id !in known }
            lineup = list
            providerGroups = groupList
            regions = withContext(Dispatchers.IO) {
                val keys = list.mapTo(HashSet()) { it.region }
                store.regions(playlist.id).orEmpty().filter { it.key in keys }
            }
            arranged?.let { arrangement = it }
            arrange()
            oneRegion = regionCount <= 1
            loading = false
            Log.i(TAG, "lineup: ${entries.size} channels (${offEntries.size} off) in ${groups.size} groups, ${android.os.SystemClock.elapsedRealtime() - started} ms")
            val last = prefs.lastChannel?.let { id -> byId[id] }?.takeIf { !lock.hides(it) }
            // At start the list opens on the favourites when there are any; otherwise where it was last.
            group = if (replay && favourites.any { it in byId }) FAVOURITES else prefs.lastGroup?.takeIf { it in groups || it == FAVOURITES || it == RECENT }
            loadGuide(entries, force = more)
            val wanted = openAfterLoad?.takeIf { it.channel in byId }
            openAfterLoad = null
            val start = last ?: entries.firstOrNull { !lock.hides(it) }
            when {
                wanted != null -> {
                    // A locked one asks for the PIN: something plays meanwhile.
                    if (byId[wanted.channel]?.let(lock::hides) == true) start?.let { play(it) }
                    open(wanted)
                }
                // Already playing from the quick start: only show what it is.
                quick && last != null && prefs.lastVersions != null -> {
                    current = last
                    if (recent.firstOrNull() != last.id) { recent = (listOf(last.id) + (recent - last.id)).take(RECENT_SIZE); prefs.recent = recent }
                    showInfo()
                }
                replay -> start?.let { play(it, showInfo = true) }
                else -> current = last ?: current
            }
        }
    }

    fun numberOf(e: Lineup.Entry): Int = numbers[e.id] ?: 0

    /** What is on now on [e], and what follows (nulls without a guide, and for a locked channel). */
    fun nowAndNext(e: Lineup.Entry): Pair<com.tinteractive.mytvlive.data.Programme?, com.tinteractive.mytvlive.data.Programme?> =
        guide?.takeIf { !lock.hides(e) }?.nowAndNext(e.epgId, e.name, clock) ?: (null to null)

    /**
     * The guide: the one kept on the TV at once, a new one in the background when it is older than [GUIDE_MAX_AGE_MS]
     * (only the shown channels, yesterday to three days ahead). Watching is not interrupted.
     */
    private fun loadGuide(list: List<Lineup.Entry>, force: Boolean = false) {
        // On whole half minutes, so the clock on screen turns over with the minute.
        if (ticking == null) {
            ticking = scope.launch {
                while (true) {
                    delay(CLOCK_STEP_MS - System.currentTimeMillis() % CLOCK_STEP_MS)
                    clock = System.currentTimeMillis()
                    checkReminders()
                    checkWatching()
                    keepPlace()
                    tidyLater()
                    // Not while a list is open: its groups would change under the keys.
                    if (overlay == Overlay.NONE) findGenres()
                }
            }
        }
        scope.launch {
            val kept = withContext(Dispatchers.IO) { store.guide(playlist.id) }
            if (kept != null) { guide = kept; findGenres(); moveLater() }
            val now = System.currentTimeMillis()
            if (!force && kept != null && now - kept.fetchedAt < GUIDE_MAX_AGE_MS) return@launch
            guideLoading = true
            // One fetch at a time: when the wizard's last page already started it, this waits for that one.
            val fresh = try {
                com.tinteractive.mytvlive.data.GuideLoader.fetch(store, playlist.id) { list }.await()
            } catch (e: kotlinx.coroutines.CancellationException) {
                ensureActive()
                null        // the fetch itself was stopped (not this screen)
            } finally {
                guideLoading = false
            }
            if (fresh != null) { guide = fresh; findGenres(); moveLater() }
        }
    }

    // ---------------------------------------------------------------- on now, by genre

    /** Per genre group ([GENRE] and the genre) the channels with such a programme on now; empty when the guide has no genres. */
    var genreNow by mutableStateOf<Map<String, List<Lineup.Entry>>>(emptyMap())
        private set
    private var genreJob: Job? = null
    /** The channels whose programmes have genres, with those programmes: looked up once per guide and list. */
    private var genreChannels: List<Pair<Lineup.Entry, List<Programme>>> = emptyList()
    private var genreGuide: com.tinteractive.mytvlive.data.Guide? = null
    private var genreEntries: List<Lineup.Entry>? = null

    private fun findGenres() {
        val g = guide ?: return
        val list = entries
        val now = System.currentTimeMillis()
        genreJob?.cancel()
        genreJob = scope.launch {
            val same = genreGuide === g && genreEntries === list
            val (channels, found) = withContext(Dispatchers.Default) {
                val channels = if (same) genreChannels
                else list.map { it to g.programmes(it.epgId, it.name) }.filter { (_, ps) -> ps.any { it.genre.isNotEmpty() } }
                val kinds = HashMap<String, Genre?>()
                val byGenre = channels.mapNotNull { (e, ps) ->
                    val p = ps.firstOrNull { now < it.stop }?.takeIf { it.start <= now }
                    p?.let { kinds.getOrPut(it.genre) { Genre.of(it.genre) } }?.let { it to e }
                }.groupBy({ it.first }, { it.second })
                channels to Genre.SHOWN.mapNotNull { k -> byGenre[k]?.let { GENRE + k.name to it } }.toMap()
            }
            genreChannels = channels
            genreGuide = g
            genreEntries = list
            if (found != genreNow) genreNow = found
        }
    }

    /** The genre a group key stands for; null for any other group. */
    fun genreOf(g: String?): Genre? = g?.takeIf { it.startsWith(GENRE) }?.let { Genre.valueOf(it.removePrefix(GENRE)) }

    /**
     * The groups to choose from, in the channel list and the guide: Favourites and Recent when they have channels, all
     * channels, the viewer's own groups, what is on now by genre, the provider's groups.
     */
    val allGroups: List<String?> get() {
        val (own, provided) = groups.partition(::isOwnGroup)
        return listOfNotNull(FAVOURITES.takeIf { favourites.isNotEmpty() }, RECENT.takeIf { recent.isNotEmpty() }) +
            listOf(null) + own + genreNow.keys + provided
    }

    fun channelsIn(g: String?): List<Lineup.Entry> = when {
        g == null -> entries
        g == FAVOURITES -> favourites.mapNotNull { byId[it] }
        g == RECENT -> recent.mapNotNull { byId[it] }
        g.startsWith(GENRE) -> genreNow[g].orEmpty().filter { it.id in byId && !lock.hides(it) }
        isOwnGroup(g) -> arrangement.own.firstOrNull { OWN + it.name == g }?.ids?.mapNotNull { byId[it] }.orEmpty()
        else -> byGroup[g].orEmpty()
    }

    /** A group's name for the screen: an own group's name, a provider group's (the special groups are named by the screen). */
    fun groupName(g: String): String = when {
        isOwnGroup(g) -> g.removePrefix(OWN)
        else -> plainNames.getOrPut(g to oneRegion) {
            // Providers write "ᴿᴬᵂ" and "ᴴᴰ" in small raised letters: plain ones read better on a TV.
            java.text.Normalizer.normalize(if (oneRegion) Regions.strip(g) else g, java.text.Normalizer.Form.NFKC)
        }
    }

    private val plainNames = HashMap<Pair<String, Boolean>, String>()

    fun isOwnGroup(g: String?): Boolean = g != null && g.startsWith(OWN)

    /** How many channels each group has (null = all channels), in one pass: for the channel list. */
    fun groupCounts(): Map<String?, Int> {
        val m = HashMap<String?, Int>()
        m[null] = entries.size
        m[FAVOURITES] = channelsIn(FAVOURITES).size
        m[RECENT] = channelsIn(RECENT).size
        byGroup.forEach { (g, list) -> m[g] = list.size }
        arrangement.own.forEach { g -> m[OWN + g.name] = channelsIn(OWN + g.name).size }
        genreNow.keys.forEach { m[it] = channelsIn(it).size }
        return m
    }

    // ---------------------------------------------------------------- search

    var searchQuery by mutableStateOf("")
        private set
    var searchChannels by mutableStateOf<List<Lineup.Entry>>(emptyList())
        private set
    var searchProgrammes by mutableStateOf<List<Pair<Lineup.Entry, Programme>>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    private var searchJob: Job? = null

    /**
     * Channels whose name has [q] in it, and guide programmes whose title has: on now and later first (soonest first),
     * then earlier ones the archive has (newest first). Letters compare without case or accents.
     */
    fun search(q: String) {
        searchQuery = q
        searchJob?.cancel()
        val key = fold(q)
        if (key.isEmpty()) {
            searchChannels = emptyList()
            searchProgrammes = emptyList()
            searching = false
            return
        }
        val list = entries
        val g = guide
        val now = System.currentTimeMillis()
        searching = true
        searchJob = scope.launch {
            // While typing: only once the typing pauses.
            delay(SEARCH_PAUSE_MS)
            val (channels, programmes) = withContext(Dispatchers.Default) {
                val channels = list.filter { fold(it.name).contains(key) }.take(SEARCH_CHANNELS)
                val coming = ArrayList<Pair<Lineup.Entry, Programme>>()
                val earlier = ArrayList<Pair<Lineup.Entry, Programme>>()
                if (g != null) {
                    for (e in list) {
                        if (lock.hides(e)) continue
                        for (p in g.programmes(e.epgId, e.name)) {
                            if (!fold(p.title).contains(key)) continue
                            if (p.stop > now) coming += e to p else if (canCatchUp(e, p)) earlier += e to p
                        }
                    }
                }
                channels to (coming.sortedBy { it.second.start } + earlier.sortedByDescending { it.second.start }).take(SEARCH_PROGRAMMES)
            }
            searchChannels = channels
            searchProgrammes = programmes
            searching = false
        }
    }

    private fun fold(s: String): String =
        java.text.Normalizer.normalize(s.trim().lowercase(), java.text.Normalizer.Form.NFD).replace(DIACRITICS, "")

    // ---------------------------------------------------------------- organising

    /** Lays the viewer's arrangement over the provider's list: order, numbers, switched-off channels, groups. */
    private fun arrange() {
        val (shown, off) = arrangement.apply(lineup) { it.id }
        entries = shown
        offEntries = off
        numbers = shown.withIndex().associate { it.value.id to it.index + 1 }
        byId = shown.associateBy { it.id }
        byGroup = Lineup.byGroup(shown)
        groups = arrangement.own.filter { g -> g.ids.any { it in byId } }.map { OWN + it.name } + providerGroups.filter { it in byGroup }
        applyLocks()
        findGenres()
    }

    private fun rearrange(a: com.tinteractive.mytvlive.data.Arrangement) {
        arrangement = a
        arrange()
        // One write at a time, and each writes the newest arrangement (quick changes never race or land out of order).
        scope.launch(Dispatchers.IO) {
            saving.withLock { runCatching { store.saveArrangement(playlist.id, arrangement) }.onFailure { Log.w(TAG, "arrangement not saved: ${it.javaClass.simpleName}") } }
        }
    }

    private val saving = kotlinx.coroutines.sync.Mutex()
    private var arrangementRead = false

    fun openOrganise(focus: Lineup.Entry? = null) {
        menuFor = null
        val show = { organise.open(focus); open(Overlay.ORGANISE) }
        // With locks the PIN too: taking a channel out of a locked group would unlock it.
        if (lock.any) lock.need(show) else show()
    }

    /** [block] (ids, in order) put at place [at] among the other channels of [view] (all, favourites, an own group). */
    fun moveChannels(view: String?, block: List<String>, at: Int) {
        val set = block.toHashSet()
        // Channels not in the view (switched off, or gone from the list) keep their place after the visible ones.
        fun moved(all: List<String>, visible: List<String>): List<String> {
            val rest = visible.filter { it !in set }
            val i = at.coerceIn(0, rest.size)
            val shown = visible.toHashSet()
            return rest.take(i) + block + rest.drop(i) + all.filter { it !in shown }
        }
        when {
            view == null -> {
                // Channels not in today's list (a country switched off, a channel the provider left out) keep their place.
                val listed = (entries + offEntries).map { it.id }
                val known = listed.toHashSet()
                rearrange(arrangement.copy(order = moved(listed + arrangement.order.filter { it !in known }, entries.map { it.id })))
            }
            view == FAVOURITES -> {
                favourites = moved(favourites, favourites.filter { it in byId })
                prefs.favourites = favourites
            }
            isOwnGroup(view) -> {
                val name = view.removePrefix(OWN)
                rearrange(arrangement.copy(own = arrangement.own.map { g -> if (g.name == name) g.copy(ids = moved(g.ids, g.ids.filter { it in byId })) else g }))
            }
        }
    }

    /** Switches channels off (out of the list, zapping and numbers) or on again (back at their place). */
    fun setOff(ids: List<String>, off: Boolean) {
        rearrange(arrangement.copy(off = if (off) arrangement.off + ids else arrangement.off - ids.toSet()))
    }

    fun setFavourites(ids: List<String>, on: Boolean) {
        favourites = if (on) favourites + ids.filter { it !in favourites }.distinct() else favourites - ids.toSet()
        prefs.favourites = favourites
    }

    /** Puts channels in an own group (made when it does not exist yet), at its end. */
    fun addToGroup(name: String, ids: List<String>) {
        val own = arrangement.own
        val updated = if (own.none { it.name == name }) {
            own + com.tinteractive.mytvlive.data.Arrangement.OwnGroup(name, ids.distinct())
        } else {
            own.map { g -> if (g.name == name) g.copy(ids = g.ids + ids.filter { it !in g.ids }.distinct()) else g }
        }
        rearrange(arrangement.copy(own = updated))
    }

    /** Takes channels out of an own group; a group left empty is gone. */
    fun removeFromGroup(view: String, ids: List<String>) {
        val name = view.removePrefix(OWN)
        val set = ids.toSet()
        rearrange(arrangement.copy(own = arrangement.own.map { g -> if (g.name == name) g.copy(ids = g.ids.filter { it !in set }) else g }.filter { it.ids.isNotEmpty() }))
    }

    /** For the phone: every channel (shown ones numbered, in order; then the switched-off ones), own groups, favourites. */
    fun organiseData(): String {
        fun channel(e: Lineup.Entry, n: Int, off: Boolean) = org.json.JSONObject()
            .put("id", e.id).put("name", e.name).put("n", n).put("logo", e.logo).put("off", off)
            .put("groups", org.json.JSONArray(e.groups.map(::groupName)))
        val list = org.json.JSONArray()
        entries.forEachIndexed { i, e -> list.put(channel(e, i + 1, false)) }
        offEntries.forEach { list.put(channel(it, 0, true)) }
        return org.json.JSONObject()
            .put("channels", list)
            .put("own", org.json.JSONArray(arrangement.own.map { org.json.JSONObject().put("name", it.name).put("ids", org.json.JSONArray(it.ids)) }))
            .put("favourites", org.json.JSONArray(favourites))
            .toString()
    }

    /** The phone's arrangement, read and checked (off the main thread); [applyOrganise] then takes it over. */
    class PhoneArrangement(val arrangement: com.tinteractive.mytvlive.data.Arrangement, val favourites: List<String>)

    /** The phone's arrangement ({"order","off","own","favourites"}): read, and merged with what only the TV knows; null when not that. */
    fun readOrganise(json: String): PhoneArrangement? = try {
        val o = org.json.JSONObject(json)
        val known = lineup.mapTo(HashSet()) { it.id }
        fun ids(key: String) = com.tinteractive.mytvlive.data.Arrangement.strings(o.getJSONArray(key)).filter { it in known }.distinct()
        // The phone only sees today's channels: what is known about the others (not in the list now) is kept.
        fun unknown(list: Collection<String>) = list.filter { it !in known }
        val before = arrangement.own.associateBy { it.name }
        val ownArray = o.getJSONArray("own")
        val own = List(ownArray.length()) { ownArray.getJSONObject(it) }.map { g ->
            val name = g.getString("name").trim().take(MAX_GROUP_NAME)
            com.tinteractive.mytvlive.data.Arrangement.OwnGroup(
                name,
                com.tinteractive.mytvlive.data.Arrangement.strings(g.getJSONArray("ids")).filter { it in known }.distinct() + unknown(before[name]?.ids.orEmpty()),
            )
        }.filter { it.name.isNotEmpty() }.distinctBy { it.name }
        val arranged = com.tinteractive.mytvlive.data.Arrangement(
            ids("order") + unknown(arrangement.order),
            ids("off").toSet() + unknown(arrangement.off),
            own,
        )
        PhoneArrangement(arranged, ids("favourites") + unknown(favourites))
    } catch (e: org.json.JSONException) {
        null
    }

    /** Takes over the phone's arrangement (main thread): at once on screen. */
    fun applyOrganise(a: PhoneArrangement) {
        favourites = a.favourites
        prefs.favourites = favourites
        rearrange(a.arrangement)
        Log.i(TAG, "organised from the phone: ${a.arrangement.order.size} in order, ${a.arrangement.off.size} off, ${a.arrangement.own.size} own groups")
    }

    /** What the viewer arranged and chose, as a file for the phone. */
    fun backup(): String = Backup.write(
        Backup.Content(
            arrangement, favourites, store.organise(playlist.id),
            Backup.Settings(prefs.language.orEmpty(), prefs.soundLanguage.orEmpty(), prefs.subtitleLanguage, prefs.quality, prefs.picture, prefs.zapReverse,
                prefs.theme, prefs.textSize),
        ),
        com.tinteractive.mytvlive.BuildConfig.VERSION_NAME, java.time.Instant.now().toString(),
    )

    /** A file from the phone, read and checked (off the main thread); null when it is not one of this app. */
    fun readBackup(json: String): Backup.Content? {
        val c = Backup.read(json) ?: return null
        // Countries this provider does not have would leave an empty list: the ones chosen here then stay.
        val here = store.regions(playlist.id).orEmpty().mapTo(HashSet()) { it.key }
        return if (c.countries?.let { o -> o.all || o.shown.any { it in here } } == true) c else c.copy(countries = null)
    }

    /**
     * Puts a backup back in place of what is here (main thread); the picture goes on. Channels the provider does not
     * have are kept out of sight, as after a refresh. The app language is the activity's ([Backup.Settings.language]).
     */
    fun restore(c: Backup.Content): Job {
        favourites = c.favourites
        prefs.favourites = favourites
        rearrange(c.arrangement)
        c.countries?.let { store.saveOrganise(playlist.id, it) }
        val s = c.settings
        Lineup.Preference.entries.firstOrNull { it.name == s.quality }?.let { quality = it; prefs.quality = it.name }
        Picture.entries.firstOrNull { it.name == s.picture }?.let { picture = it; prefs.picture = it.name }
        s.zapReverse?.let { zapReverse = it; prefs.zapReverse = it }
        s.theme?.let { prefs.theme = it }
        s.textSize?.let { prefs.textSize = it }
        com.tinteractive.mytvlive.ui.Look.read(prefs)
        s.sound?.let { soundLanguage = it; prefs.soundLanguage = it.ifEmpty { null } }
        s.subtitles?.let { subtitleLanguage = it; prefs.subtitleLanguage = it }
        Log.i(TAG, "restored: ${c.arrangement.order.size} in order, ${favourites.size} favourites, countries ${if (c.countries != null) "taken over" else "kept"}")
        return load(replay = false)   // also gives the player the languages
    }

    fun isFavourite(e: Lineup.Entry) = e.id in favourites

    // ---------------------------------------------------------------- catch-up

    fun openSchedule(e: Lineup.Entry) { scheduleFor = e; overlay = Overlay.SCHEDULE }

    /** Today's and earlier programmes of [e] (as far back as the guide goes), and the next day's. */
    fun scheduleOf(e: Lineup.Entry): List<Programme> = guide?.programmes(e.epgId, e.name)
        ?.filter { !lock.hides(e) && it.stop > clock - CATCH_UP_DEFAULT_DAYS * DAY_MS && it.start < clock + DAY_MS }.orEmpty()

    /** Whether [p] on [e] can be watched from the archive: started already, and within the channel's catch-up days. */
    fun canCatchUp(e: Lineup.Entry, p: Programme): Boolean {
        val days = archiveDays(e) ?: return false
        return p.start < clock && clock - p.start < days * DAY_MS
    }

    /** How many days the archive of [e] goes back; null without one. */
    private fun archiveDays(e: Lineup.Entry): Int? = e.catchUp?.let { if (it.days > 0) it.days else CATCH_UP_DEFAULT_DAYS }

    // ---------------------------------------------------------------- watch later

    val later = WatchLater(prefs)

    /** OK held on a programme: what can be done with it. */
    var programmeMenu by mutableStateOf<Pair<Lineup.Entry, Programme>?>(null)
        private set

    /** Whether [p] on [e] can be watched later: from the archive, now or once it is over (a locked channel leaves no trace). */
    fun canSave(e: Lineup.Entry, p: Programme): Boolean =
        e.catchUp != null && !lock.isLocked(e) && (p.start >= clock || canCatchUp(e, p))

    fun askProgramme(e: Lineup.Entry, p: Programme) { if (canSave(e, p) || later.has(e, p)) programmeMenu = e to p }

    fun closeProgrammeMenu() { programmeMenu = null }

    /** What is kept to watch later and can still be watched: what the archive loses first at the top, what is to come last. */
    fun laterRows(): List<Pair<Lineup.Entry, Programme>> = later.list.mapNotNull { s ->
        val e = byId[s.channel]?.takeIf { !lock.hides(it) } ?: return@mapNotNull null
        val p = programmesOf(e).firstOrNull { it.start == s.start } ?: Programme(s.start, s.stop, s.title)
        (e to p).takeIf { e.catchUp != null && (p.start >= clock || canCatchUp(e, p)) }
    }.sortedWith(compareBy({ (_, p) -> p.start >= clock }, { (e, p) -> if (p.start >= clock) p.start else goneAt(e, p) }))

    /** When the archive of [e] loses [p]. */
    fun goneAt(e: Lineup.Entry, p: Programme): Long =
        com.tinteractive.mytvlive.data.Later.goneAt(p.start, archiveDays(e) ?: CATCH_UP_DEFAULT_DAYS)

    private fun tidyLater() = later.tidy(clock) { id -> byId[id]?.let(::archiveDays) }

    private fun moveLater() = later.moved { id -> byId[id]?.let { guide?.programmes(it.epgId, it.name) }.orEmpty() }

    /** What a "Continue watching" card asked for while the channels were still being read. */
    var openAfterLoad: com.tinteractive.mytvlive.data.CardRules.Open? = null

    /**
     * A "Continue watching" card was opened: its channel, and its programme (where it was left, else from the start) when
     * that can still be watched from the archive; otherwise the channel live. A channel that is gone changes nothing.
     */
    fun open(o: com.tinteractive.mytvlive.data.CardRules.Open) {
        if (loading) { openAfterLoad = o; return }
        val e = byId[o.channel]
        val p = o.programme
        Log.i(TAG, "card opened: channel ${if (e != null) "found" else "gone"}, ${if (p != null) "a programme" else "live"}")
        if (e == null) return
        when {
            p != null && canCatchUp(e, p) -> if (archive != p || current != e) playArchive(e, p)
            e != current || archive != null || playerState == TvPlayer.State.FAILED -> play(e)
            else -> showInfo()
        }
    }

    private var places = com.tinteractive.mytvlive.data.Places.read(prefs.places)

    /** Where [p] on [e] was left, in millis from its start; null when it begins at its start. */
    fun placeOf(e: Lineup.Entry, p: Programme): Long? = com.tinteractive.mytvlive.data.Places.of(places, e.id, p)

    /** Remembers how far the programme from the archive is (a locked channel leaves no trace). */
    private fun keepPlace() {
        val p = archive ?: return
        val e = archiveEntry?.takeIf { !lock.isLocked(it) } ?: return
        val at = position()
        if (com.tinteractive.mytvlive.data.Places.watched(p, at)) later.watched(e, p)
        val now = com.tinteractive.mytvlive.data.Places.left(places, e.id, p, at, System.currentTimeMillis())
        if (now == places) return
        places = now
        prefs.places = com.tinteractive.mytvlive.data.Places.write(now)
    }

    /** The programme just went on where it was left: said for a moment, with OK for its start. */
    var resumedAt by mutableStateOf<Long?>(null)
        private set
    private var resumedJob: Job? = null

    private fun sayResumed(at: Long?) {
        resumedJob?.cancel()
        resumedAt = at
        if (at != null) resumedJob = scope.launch {
            delay(RESUMED_SHOWN_MS)
            resumedAt = null
        }
    }

    /** OK on that notice. */
    fun fromStart() {
        val p = archive ?: return
        playArchive(archiveEntry ?: return, p, from = 0L)
    }

    /** Plays [p] of [e] from the archive (also the programme on now), [from] millis after its start; null: where it was left. */
    fun playArchive(e: Lineup.Entry, p: Programme, from: Long? = null, pause: Boolean = false) {
        if (lock.hides(e)) {
            overlay = Overlay.NONE
            lock.need { playArchive(e, p, from, pause) }
            return
        }
        if (!lock.isLocked(e)) lock.close()
        keepPlace()
        restarting?.cancel()
        archiveTarget = null
        val was = paused
        paused = pause
        val left = if (from == null) placeOf(e, p) else null
        if (!startArchive(e, p, from ?: left ?: 0L)) { paused = was; return }
        sayResumed(left)
        if (e != current) previous = current
        current = e
        archive = p
        archiveEntry = e
        overlay = Overlay.NONE
        Log.i(TAG, "catch-up: ${(p.stop - p.start) / 60_000} min")
        archiveTick++
    }

    /** Starts [p] of [e] [offset] ms after its beginning (whole minutes: what the servers understand). */
    private fun startArchive(e: Lineup.Entry, p: Programme, offset: Long): Boolean {
        val version = e.versions.firstOrNull { it.catchUp != null } ?: return false
        val from = offset / MINUTE_MS * MINUTE_MS
        val url = com.tinteractive.mytvlive.data.CatchUpUrl.of(version, p.copy(start = p.start + from), xtream, serverZone, System.currentTimeMillis())
            ?: return false
        archiveBase = from
        // HLS archives can seek inside; Xtream's MPEG-TS archives are started again at a later minute.
        archiveSeekable = url.substringBefore('?').endsWith(".m3u8")
        player.playArchive(url)
        player.exo.playWhenReady = !paused
        return true
    }

    /** Pause or rewind was pressed on a channel without catch-up: said for a moment. */
    var noPauseNote by mutableStateOf(false)
        private set

    /**
     * The remote's pause or rewind key on live TV: the programme that is on continues from the archive, a moment
     * behind live ([pause]: standing still there), where the bar and the keys of watching back take over. Only on
     * channels with catch-up; a live stream itself cannot be paused or rewound.
     */
    fun rewindLive(pause: Boolean) {
        val e = current ?: return
        val p = nowAndNext(e).first
        if (p == null || !canCatchUp(e, p)) {
            noPauseNote = true
            scope.launch { delay(NOTE_MS); noPauseNote = false }
            return
        }
        val at = (System.currentTimeMillis() - p.start - if (pause) LIVE_EDGE_MS else MINUTE_MS).coerceAtLeast(0)
        playArchive(e, p, from = at, pause = pause)
    }

    fun backToLive() {
        liveAsk = false
        restarting?.cancel()
        archiveTarget = null
        // The archive is still set here on purpose: play() only starts the live stream when it sees the channel was
        // not playing live (cleared first, it took the channel for "already playing" and the picture stood still).
        val e = current
        if (e != null) play(e) else { archive = null; paused = false }
    }

    /** Watching back and a zap key was pressed: asked first whether to go back to live TV (an easy slip). */
    var liveAsk by mutableStateOf(false)
        private set

    fun askLive() {
        liveAsk = true
    }

    fun stayInArchive() {
        liveAsk = false
        archiveTick++
    }

    fun togglePause() {
        sayResumed(null)
        paused = !paused
        player.exo.playWhenReady = !paused
        archiveTick++
    }

    /**
     * How far one press of Left/Right skips: ten seconds where the stream can seek, a minute when the key is held
     * (every repeat) or when the stream cannot seek (the server then starts again, on whole minutes).
     */
    fun skipMs(held: Boolean): Long = if (archiveSeekable && !held) SKIP_TAP_MS else MINUTE_MS

    /** Whether a short press skips less than a held one (the bar then says both). */
    val fineSkip: Boolean get() = archiveSeekable

    /**
     * Forward or back by [ms] in the archive programme. The presses are added up and shown on the bar at once; the
     * picture follows when the keys rest (a seek, or the stream started again at that point).
     */
    fun seek(ms: Long) {
        val p = archive ?: return
        val length = p.stop - p.start
        sayResumed(null)
        archiveTick++
        // A programme that is still on can only be watched up to a moment ago: forward past that is live TV again.
        val edge = System.currentTimeMillis() - p.start - LIVE_EDGE_MS
        val wanted = (archiveTarget ?: position()) + ms
        if (ms > 0 && edge < length && wanted >= edge) { backToLive(); return }
        val end = (length - if (archiveSeekable) SKIP_TAP_MS else MINUTE_MS).coerceAtLeast(0)
        val target = wanted.coerceIn(0, end)
        archiveTarget = target
        restarting?.cancel()
        restarting = scope.launch {
            delay(if (archiveSeekable) SEEK_SETTLE_MS else SKIP_SETTLE_MS)
            val e = archiveEntry ?: return@launch
            if (archiveSeekable && target >= archiveBase) player.exo.seekTo(target - archiveBase) else startArchive(e, p, target)
            archiveTarget = null
        }
    }

    /** Where the archive programme is, in millis from its start. */
    fun position(): Long = archiveTarget ?: (archiveBase + player.exo.currentPosition)

    fun openOptions() { optionsPage = OptionsPage.MAIN; optionsFrom = OptionsPage.MAIN; overlay = Overlay.OPTIONS }

    fun openChoice(page: OptionsPage) { optionsFrom = page; optionsPage = page }

    /** A sound or subtitle track; its language becomes the preference for every channel. */
    fun selectTrack(t: TvPlayer.Track) {
        player.select(t)
        if (t.language.isNotEmpty()) {
            if (t.type == androidx.media3.common.C.TRACK_TYPE_AUDIO) {
                prefs.soundLanguage = t.language
                soundLanguage = t.language
            } else {
                prefs.subtitleLanguage = t.language
                subtitleLanguage = t.language
            }
        }
        optionsPage = OptionsPage.MAIN
    }

    /**
     * New subtitles from the stream (text, or the broadcaster's pictures). At most the newest two lines; a subtitle
     * stays at least [MIN_SUBTITLE_MS] (streams often clear them after a moment), unless a new one replaces it.
     */
    fun onCues(c: List<androidx.media3.common.text.Cue>) {
        clearing?.cancel()
        crisping?.cancel()
        if (c.isNotEmpty()) {
            // One picture per place: a channel that sends a line again (its region updated) would otherwise show the old one
            // on top of the new; the later one in the list wins.
            val placed = c.filter { it.bitmap != null }.asReversed().fold(emptyList<androidx.media3.common.text.Cue>()) { kept, cue ->
                if (kept.any { k -> overlaps(k, cue) }) kept else kept + cue
            }
            val pictures = placed.sortedBy { it.line }.takeLast(MAX_SUBTITLE_LINES)
            if (cues.isNotEmpty()) Log.d(TAG, "subtitle replaced after ${android.os.SystemClock.elapsedRealtime() - shownAt} ms")
            val texts = c.filter { it.bitmap == null }
            shownAt = android.os.SystemClock.elapsedRealtime()
            if (pictures.isEmpty()) {
                cues = texts
                return
            }
            // The broadcaster's small pictures: scaled up and made crisp (some milliseconds each) before they show.
            crisping = scope.launch {
                val crisp = withContext(Dispatchers.Default) { pictures.map(::crispCue) }
                cues = crisp + texts
            }
            return
        }
        val left = MIN_SUBTITLE_MS - (android.os.SystemClock.elapsedRealtime() - shownAt)
        // How long the stream itself showed it (to tune the minimum): one short line per subtitle.
        Log.d(TAG, "subtitle shown ${android.os.SystemClock.elapsedRealtime() - shownAt} ms by the stream" + if (left > 0) ", kept $left ms longer" else "")
        if (left <= 0) { cues = emptyList(); return }
        clearing = scope.launch { delay(left); cues = emptyList() }
    }

    /** Two picture cues cover (mostly) the same lines of the screen. */
    private fun overlaps(a: androidx.media3.common.text.Cue, b: androidx.media3.common.text.Cue): Boolean {
        val unset = androidx.media3.common.text.Cue.DIMEN_UNSET
        if (a.line == unset || b.line == unset || a.bitmapHeight == unset || b.bitmapHeight == unset) return false
        val top = maxOf(a.line, b.line)
        val bottom = minOf(a.line + a.bitmapHeight, b.line + b.bitmapHeight)
        return bottom - top > minOf(a.bitmapHeight, b.bitmapHeight) / 2
    }

    private var shownAt = 0L
    private var clearing: Job? = null
    private var crisping: Job? = null
    private var lastShape = ""

    /** A picture cue at the size it is shown on a 1080p screen (the stream's width, or SD's widening), crisp and white. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun crispCue(cue: androidx.media3.common.text.Cue): androidx.media3.common.text.Cue {
        val raw = cue.bitmap ?: return cue
        // Teletext-style letters (each in a cell of the same width) back to normal spacing first.
        val b = runCatching { com.tinteractive.mytvlive.player.SubtitlePicture.tighten(raw) }.getOrDefault(raw)
        val unset = androidx.media3.common.text.Cue.DIMEN_UNSET
        val h = ((if (cue.bitmapHeight != unset) cue.bitmapHeight else SUB_HEIGHT) * SCREEN_H).toInt()
        // Its own shape, made wider only for SD pictures (720 pixels shown at 16:9). The stream's width is used when it
        // is narrower; a wider one (some channels give the whole subtitle area) would stretch the letters apart.
        val natural = h.toFloat() * b.width / b.height * (if (b.width > SD_WIDTH) 1f else SD_WIDENING)
        val w = (if (cue.size != unset) minOf(cue.size * SCREEN_W * b.width / raw.width, natural) else natural).toInt()
        val started = android.os.SystemClock.elapsedRealtime()
        val out = runCatching { cue.buildUpon().setBitmap(com.tinteractive.mytvlive.player.SubtitlePicture.crisp(b, w, h)).build() }.getOrDefault(cue)
        val shape = "${raw.width}x${raw.height} (${b.width} tightened) size ${cue.size} height ${cue.bitmapHeight}"
        if (shape != lastShape) {
            lastShape = shape
            Log.i(TAG, "subtitle picture $shape -> ${w}x$h in ${android.os.SystemClock.elapsedRealtime() - started} ms")
        }
        return out
    }

    fun subtitlesOff() {
        player.subtitlesOff()
        prefs.subtitleLanguage = ""
        subtitleLanguage = ""
        clearing?.cancel()
        cues = emptyList()
        optionsPage = OptionsPage.MAIN
    }

    /** Whole picture, filling the screen (edges cut off), or zoomed in (black bars in the broadcast itself gone). */
    fun togglePicture() {
        picture = Picture.entries[(picture.ordinal + 1) % Picture.entries.size]
        prefs.picture = picture.name
    }

    /** Adds to the end of the favourites, or takes it out. */
    fun toggleFavourite(e: Lineup.Entry) {
        favourites = if (e.id in favourites) favourites - e.id else favourites + e.id
        prefs.favourites = favourites
    }

    private val troubles = com.tinteractive.mytvlive.data.Troubles(playlist.id, prefs.troubles) { prefs.troubles = it }
    /** The versions given to the player, in that order. */
    private var asked: List<Channel> = emptyList()
    /** The version of the channel that plays (null until it does). */
    var playing by mutableStateOf<Channel?>(null)
        private set

    /** Plays the first of [versions] that works; the ones that stuttered lately are tried last. */
    private fun playVersions(versions: List<Channel>) {
        asked = troubles.order(versions, System.currentTimeMillis())
        playing = null
        player.play(asked.map(::urlOf))
    }

    /** Plays [e]; from the channel list also sets the group zapping goes through. */
    fun play(e: Lineup.Entry, inGroup: String? = group, showInfo: Boolean = true) {
        // The channel already playing (chosen again in the list or the guide): it keeps playing, nothing reloads.
        if (e == current && archive == null && playerState != TvPlayer.State.FAILED) {
            group = inGroup
            prefs.lastGroup = inGroup
            if (showInfo) showInfo()
            return
        }
        // Locked: the PIN first. A channel without a lock ends what the PIN opened.
        if (lock.hides(e)) { lock.need { play(e, inGroup, showInfo) }; return }
        val locked = lock.isLocked(e)
        if (!locked) lock.close()
        keepPlace()
        sayResumed(null)
        restarting?.cancel()
        archiveTarget = null
        if (e != current) previous = current
        current = e
        archive = null
        paused = false
        player.exo.playWhenReady = true
        group = inGroup
        prefs.lastGroup = inGroup
        // A locked channel leaves no trace: the app does not start on it, and it is not among the recent ones.
        if (!locked) {
            prefs.lastChannel = e.id
            prefs.lastVersions = e.versions
            recent = (listOf(e.id) + (recent - e.id)).take(RECENT_SIZE)
            prefs.recent = recent
        }
        playVersions(e.versions)
        if (zaps < HINT_ZAPS) {
            zaps++
            prefs.zaps = zaps
        }
        if (showInfo) showInfo()
    }

    private var zaps = prefs.zaps

    /** The info bar shows the keys (Left previous, OK channels, …) for the first [HINT_ZAPS] channels played. */
    val showKeyHints: Boolean get() = zaps < HINT_ZAPS

    /** Up/Down and CH+/−: the next or previous channel in the group, round at the ends (reversed when set so). */
    fun zap(delta: Int) {
        // Locked channels are passed over: zapping never asks for the PIN.
        val list = channelsIn(group).ifEmpty { entries }.filter { !lock.hides(it) }
        if (list.isEmpty()) return
        val i = list.indexOf(current).coerceAtLeast(0)
        play(list[(i + if (zapReverse) -delta else delta).mod(list.size)])
    }

    // ---------------------------------------------------------------- guide grid

    /** The group the guide shows (null = all channels), its channels, and the row in focus. */
    var guideGroup by mutableStateOf<String?>(null)
        private set
    var guideRows by mutableStateOf<List<Lineup.Entry>>(emptyList())
        private set
    var guideRow by mutableIntStateOf(0)
        private set
    /** The time in focus (Up/Down keep it, Left/Right move it) and where the two hours in view begin. */
    var guideAnchor by androidx.compose.runtime.mutableLongStateOf(0L)
        private set
    var guideStart by androidx.compose.runtime.mutableLongStateOf(0L)
        private set
    /** The toolbar chip in focus (0 a day back, 1 a day on, 2 group, 3 now); -1 = the focus is in the grid. */
    var guideTool by mutableIntStateOf(-1)
        private set
    var guidePick by mutableStateOf(GuidePick.NONE)
        private set
    var guidePickIndex by mutableIntStateOf(0)
        private set

    private val programmeCache = HashMap<String, List<Programme>>()
    private var cachedGuide: com.tinteractive.mytvlive.data.Guide? = null

    /** All programmes of [e] (sorted), looked up once per guide. */
    fun programmesOf(e: Lineup.Entry): List<Programme> {
        val g = guide?.takeIf { !lock.hides(e) } ?: return emptyList()
        if (cachedGuide !== g) {
            programmeCache.clear()
            cachedGuide = g
        }
        return programmeCache.getOrPut(e.id) { g.programmes(e.epgId, e.name) }
    }

    /** The time the focused programme is looked up at: the anchor, but not before the window. */
    val guideAt: Long get() = maxOf(guideAnchor, guideStart)

    /** The guide opens on the group being zapped through, the channel playing, and now. */
    fun openGuide() {
        clock = System.currentTimeMillis()
        showGuideGroup(group.takeIf { channelsIn(it).isNotEmpty() })
        guideToNow()
        guideTool = -1
        guidePick = GuidePick.NONE
        open(Overlay.GUIDE)
    }

    private fun showGuideGroup(g: String?) {
        guideGroup = g
        guideRows = channelsIn(g)
        guideRow = guideRows.indexOf(current).coerceAtLeast(0)
    }

    private fun guideToNow() {
        val now = System.currentTimeMillis()
        guideStart = GuideMath.windowFor(now)
        guideAnchor = now
    }

    /** The days the guide can show: a week back, three days ahead (as far as it is loaded), as offsets from today. */
    val guideDays: List<Int> get() = (-GUIDE_DAYS_BACK..GUIDE_DAYS_AHEAD).toList()

    val guideGroups: List<String?> get() = allGroups

    /** The day in view, as an offset from today. */
    fun guideDay(): Int {
        val zone = java.time.ZoneId.systemDefault()
        val day = java.time.Instant.ofEpochMilli(guideAt).atZone(zone).toLocalDate()
        return java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(zone), day).toInt()
    }

    /** A key in the guide; [page] = the rows in view (CH+/-), [repeat] = the key is held. */
    fun guideKey(k: GuideKey, page: Int, repeat: Boolean) {
        // Menu: straight to the toolbar (day, group, now) from anywhere in the grid, and back.
        if (k == GuideKey.MENU) {
            if (!repeat) {
                guidePick = GuidePick.NONE
                guideTool = if (guideTool >= 0) -1 else 0
            }
            return
        }
        when {
            guidePick != GuidePick.NONE -> pickKey(k, page, repeat)
            guideTool >= 0 -> toolKey(k, repeat)
            else -> gridKey(k, page, repeat)
        }
    }

    private fun gridKey(k: GuideKey, page: Int, repeat: Boolean) {
        val last = (guideRows.size - 1).coerceAtLeast(0)
        when (k) {
            // Up on the first row: to the toolbar (not while held, so scrolling up stops at the top).
            GuideKey.UP -> if (guideRow > 0) guideRow-- else if (!repeat) guideTool = 0
            GuideKey.DOWN -> if (guideRow < last) guideRow++
            GuideKey.PAGE_UP -> guideRow = (guideRow - page).coerceAtLeast(0)
            GuideKey.PAGE_DOWN -> guideRow = (guideRow + page).coerceAtMost(last)
            GuideKey.LEFT, GuideKey.RIGHT -> {
                val list = guideRows.getOrNull(guideRow)?.let(::programmesOf).orEmpty()
                moveGuideTo(GuideMath.step(list, guideAt, if (k == GuideKey.RIGHT) 1 else -1))
            }
            GuideKey.OK -> if (!repeat) guideOk()
            else -> commonGuideKey(k)
        }
    }

    private fun toolKey(k: GuideKey, repeat: Boolean) {
        when (k) {
            GuideKey.LEFT -> guideTool = (guideTool - 1).coerceAtLeast(0)
            GuideKey.RIGHT -> guideTool = (guideTool + 1).coerceAtMost(TOOLS - 1)
            GuideKey.DOWN -> guideTool = -1
            GuideKey.OK -> if (!repeat) toolOk()
            GuideKey.UP, GuideKey.PAGE_UP, GuideKey.PAGE_DOWN -> Unit
            else -> commonGuideKey(k)
        }
    }

    private fun toolOk() {
        when (guideTool) {
            0 -> shiftGuideDays(-1)
            1 -> shiftGuideDays(1)
            2 -> openGuidePick(GuidePick.GROUP)
            else -> {
                guideToNow()
                guideTool = -1
            }
        }
    }

    /** The colour keys (Philips): red a day back, green a day on, yellow now, blue the groups. */
    private fun commonGuideKey(k: GuideKey) {
        when (k) {
            GuideKey.DAY_BACK -> shiftGuideDays(-1)
            GuideKey.DAY_FORWARD -> shiftGuideDays(1)
            GuideKey.NOW -> guideToNow()
            GuideKey.GROUP -> openGuidePick(GuidePick.GROUP)
            else -> Unit
        }
    }

    private fun openGuidePick(p: GuidePick) {
        guidePickIndex = when (p) {
            GuidePick.DAY -> guideDays.indexOf(guideDay()).coerceAtLeast(0)
            else -> guideGroups.indexOf(guideGroup).coerceAtLeast(0)
        }
        guidePick = p
    }

    private fun pickKey(k: GuideKey, page: Int, repeat: Boolean) {
        val last = (if (guidePick == GuidePick.DAY) guideDays.size else guideGroups.size) - 1
        when (k) {
            GuideKey.UP -> guidePickIndex = (guidePickIndex - 1).coerceAtLeast(0)
            GuideKey.DOWN -> guidePickIndex = (guidePickIndex + 1).coerceAtMost(last)
            GuideKey.PAGE_UP -> guidePickIndex = (guidePickIndex - page).coerceAtLeast(0)
            GuideKey.PAGE_DOWN -> guidePickIndex = (guidePickIndex + page).coerceAtMost(last)
            GuideKey.OK -> if (!repeat) pickOk()
            else -> Unit
        }
    }

    private fun pickOk() {
        if (guidePick == GuidePick.DAY) {
            guideDays.getOrNull(guidePickIndex)?.let { shiftGuideDays(it - guideDay()) }
        } else {
            showGuideGroup(guideGroups.getOrNull(guidePickIndex))
        }
        guidePick = GuidePick.NONE
        guideTool = -1
    }

    /** A digit in the guide: after a short pause the focus goes to that channel number (all channels if needed). */
    fun guideDigit(d: Int) {
        if (typed.length >= MAX_DIGITS) typed = ""
        typed += d
        typing?.cancel()
        typing = scope.launch {
            delay(NUMBER_PAUSE_MS)
            val e = entries.getOrNull((typed.toIntOrNull() ?: 0) - 1)
            typed = ""
            if (e == null) return@launch
            if (e !in guideRows) showGuideGroup(null)
            guideRows.indexOf(e).takeIf { it >= 0 }?.let { guideRow = it }
            guideTool = -1
            guidePick = GuidePick.NONE
        }
    }

    /** The same time of day [days] days earlier or later (within what the guide holds). */
    private fun shiftGuideDays(days: Int) {
        if (days == 0) return
        val now = System.currentTimeMillis()
        val start = guideStart + days * DAY_MS
        if (start + GuideMath.SPAN <= now - GUIDE_DAYS_BACK * DAY_MS || start > now + GUIDE_DAYS_AHEAD * DAY_MS) return
        guideStart = start
        guideAnchor = (guideAnchor + days * DAY_MS).coerceIn(start, start + GuideMath.SPAN - 1)
    }

    /** Moves the time in focus; the window follows when it leaves it (a little ahead, so what follows shows too). */
    private fun moveGuideTo(t: Long) {
        val now = System.currentTimeMillis()
        val at = t.coerceIn(now - GUIDE_DAYS_BACK * DAY_MS, now + GUIDE_DAYS_AHEAD * DAY_MS)
        guideAnchor = at
        if (at < guideStart) {
            guideStart = GuideMath.floorHalfHour(at)
        } else if (at >= guideStart + GuideMath.SPAN) {
            guideStart = GuideMath.floorHalfHour(at) - GuideMath.HALF_HOUR
        }
    }

    // ---------------------------------------------------------------- reminders

    /** Programmes the viewer wants to be told about (set with OK on a programme that has not begun). */
    var reminders by mutableStateOf(com.tinteractive.mytvlive.data.Reminders.read(prefs.reminders))
        private set

    /** The reminder on screen now: its programme begins in a moment. OK goes to its channel, Back puts it away. */
    var reminderDue by mutableStateOf<com.tinteractive.mytvlive.data.Reminder?>(null)
        private set

    fun hasReminder(e: Lineup.Entry, p: Programme): Boolean =
        com.tinteractive.mytvlive.data.Reminders.has(reminders, e.id, p.start) || p.start in episodes(e)

    /** Programmes the viewer follows: a reminder for every episode ([Follows]). */
    var follows by mutableStateOf(Follows.read(prefs.follows))
        private set

    private fun saveFollows(list: List<Follow>) { follows = list; prefs.follows = Follows.write(list) }

    /** When the coming episodes begin of what is followed on [e]; kept until the guide, the clock or the choice changes. */
    private fun episodes(e: Lineup.Entry): Set<Long> {
        val mine = follows.filter { it.channel == e.id }
        if (mine.isEmpty()) return emptySet()
        val at = Triple(guide, follows, clock)
        if (at != episodesAt) { episodesAt = at; episodesOf.clear() }
        return episodesOf.getOrPut(e.id) { mine.flatMapTo(HashSet()) { Follows.starts(it, programmesOf(e), clock) } }
    }

    private var episodesAt: Triple<Any?, Any?, Long>? = null
    private val episodesOf = HashMap<String, Set<Long>>()

    fun followOf(e: Lineup.Entry, p: Programme): Follow? = Follows.of(follows, e.id, p.title)

    /** Asked with a reminder: only this time, or every episode? */
    var followAsk by mutableStateOf<Pair<Lineup.Entry, Programme>?>(null)
        private set

    /** OK on a programme that has not begun: takes its reminder away, or asks which one to set. */
    fun remind(e: Lineup.Entry, p: Programme) {
        when {
            p.start <= System.currentTimeMillis() -> Unit
            followOf(e, p) != null -> toggleFollow(e, p)
            com.tinteractive.mytvlive.data.Reminders.has(reminders, e.id, p.start) -> toggleReminder(e, p)
            else -> followAsk = e to p
        }
    }

    fun remindOnce() { followAsk?.let { (e, p) -> toggleReminder(e, p) }; followAsk = null }

    fun remindAlways() { followAsk?.let { (e, p) -> toggleFollow(e, p) }; followAsk = null }

    fun toggleFollow(e: Lineup.Entry, p: Programme) {
        val f = followOf(e, p)
        if (f != null) return saveFollows(follows - f)
        // Followed while it is on: this episode needs no telling any more, nor do its repeats.
        val new = Follow(e.id, p.title).let { if (p.start <= System.currentTimeMillis()) Follows.told(it, p) else it }
        saveFollows(Follows.add(follows, new))
        val key = Follows.key(p.title)
        reminders = reminders.filterNot { it.channel == e.id && Follows.key(it.title) == key }
        prefs.reminders = com.tinteractive.mytvlive.data.Reminders.write(reminders)
    }

    /** The episode of a followed programme that begins now, told once; not when its channel is already on. */
    private fun dueEpisode(now: Long): com.tinteractive.mytvlive.data.Reminder? {
        for (f in follows) {
            val e = byId[f.channel] ?: continue
            val list = programmesOf(e)
            val start = Follows.starts(f, list, now).firstOrNull { now >= it - com.tinteractive.mytvlive.data.Reminders.LEAD_MS } ?: continue
            if (!told.add(e.id to start)) continue
            val p = list.first { it.start == start }
            saveFollows(follows.map { if (it === f) Follows.told(f, p) else it })
            if (e != current || archive != null) return com.tinteractive.mytvlive.data.Reminder(e.id, start, p.title)
        }
        return null
    }

    private val told = HashSet<Pair<String, Long>>()

    private fun toggleReminder(e: Lineup.Entry, p: Programme) {
        if (p.start <= System.currentTimeMillis()) return
        reminders = com.tinteractive.mytvlive.data.Reminders.toggle(reminders, com.tinteractive.mytvlive.data.Reminder(e.id, p.start, p.title))
        prefs.reminders = com.tinteractive.mytvlive.data.Reminders.write(reminders)
    }

    /** The channel a reminder is for, if it is still in the list. */
    fun reminderChannel(r: com.tinteractive.mytvlive.data.Reminder): Lineup.Entry? = byId[r.channel]

    /** Every half minute: says the reminder that is due (once), and forgets the ones that were missed. */
    private fun checkReminders() {
        if (reminders.isEmpty() && follows.isEmpty()) return
        val now = System.currentTimeMillis()
        val due = com.tinteractive.mytvlive.data.Reminders.due(reminders, now)?.takeIf { r -> byId[r.channel]?.let { !lock.hides(it) } == true }
        val left = com.tinteractive.mytvlive.data.Reminders.after(reminders, due, now)
        if (left != reminders) {
            reminders = left
            prefs.reminders = com.tinteractive.mytvlive.data.Reminders.write(left)
        }
        val say = due ?: dueEpisode(now) ?: return
        reminderDue = say
        scope.launch {
            delay(REMINDER_SHOWN_MS)
            if (reminderDue == say) reminderDue = null
        }
    }

    /** OK on the reminder: its channel, live. */
    fun followReminder() {
        val e = reminderDue?.let(::reminderChannel)
        reminderDue = null
        if (e != null) { overlay = Overlay.NONE; play(e) }
    }

    fun dismissReminder() { reminderDue = null }

    /** OK in the grid: an earlier programme the archive has plays from there; anything else plays the channel live. */
    /** The programme in focus in the guide's grid when it can be watched later: OK held opens its menu. */
    fun guideSavable(): Pair<Lineup.Entry, Programme>? {
        if (guideTool >= 0 || guidePick != GuidePick.NONE) return null
        val e = guideRows.getOrNull(guideRow) ?: return null
        val p = GuideMath.programmeAt(programmesOf(e), guideAt) ?: return null
        return (e to p).takeIf { canSave(e, p) }
    }

    private fun guideOk() {
        val e = guideRows.getOrNull(guideRow) ?: return
        val p = GuideMath.programmeAt(programmesOf(e), guideAt)
        if (p != null && p.start > System.currentTimeMillis()) {
            // Not begun yet: OK sets (or removes) a reminder.
            remind(e, p)
        } else if (p != null && p.stop <= System.currentTimeMillis() && canCatchUp(e, p)) {
            playArchive(e, p)
        } else {
            play(e, inGroup = guideGroup)
            overlay = Overlay.NONE
        }
    }

    // ---------------------------------------------------------------- settings

    var settingsPage by mutableStateOf(SettingsPage.MAIN)
        private set
    /** The page last opened: back on the list, the focus returns to its row. */
    var settingsFrom by mutableStateOf(SettingsPage.MAIN)
        private set

    fun openSettings() {
        settingsPage = SettingsPage.MAIN
        settingsFrom = SettingsPage.MAIN
        open(Overlay.SETTINGS)
    }

    /** The subscription whose page is open there. */
    var settingsPlaylist by mutableStateOf("")
        private set

    fun openSubscription(id: String) { settingsPlaylist = id; openSettingsPage(SettingsPage.SUBSCRIPTION) }

    fun openSettingsPage(page: SettingsPage) { settingsFrom = page; settingsPage = page }

    fun closeSettingsPage() { settingsPage = SettingsPage.MAIN }

    var quality by mutableStateOf(runCatching { Lineup.Preference.valueOf(prefs.quality) }.getOrDefault(Lineup.Preference.HIGH))
        private set
    var zapReverse by mutableStateOf(prefs.zapReverse)
        private set
    var guideLoading by mutableStateOf(false)
        private set

    /** Which version plays first; the channel list is put together again (the picture keeps playing). */
    fun chooseQuality(q: Lineup.Preference) {
        closeSettingsPage()
        if (q == quality) return
        quality = q
        prefs.quality = q.name
        load(replay = false)
    }

    /** The language of sound and subtitles chosen first on every channel ("" = no preference / subtitles off). */
    var soundLanguage by mutableStateOf(prefs.soundLanguage.orEmpty())
        private set
    var subtitleLanguage by mutableStateOf(prefs.subtitleLanguage)
        private set
    var tunneling by mutableStateOf(prefs.tunneling)
        private set

    fun chooseSoundLanguage(tag: String) {
        closeSettingsPage()
        soundLanguage = tag
        prefs.soundLanguage = tag.ifEmpty { null }
        player.preferences(prefs.soundLanguage, prefs.subtitleLanguage)
    }

    fun chooseSubtitleLanguage(tag: String) {
        closeSettingsPage()
        subtitleLanguage = tag
        prefs.subtitleLanguage = tag
        player.preferences(prefs.soundLanguage, prefs.subtitleLanguage)
    }

    fun toggleTunneling() {
        tunneling = !tunneling
        prefs.tunneling = tunneling
        player.tunneling(tunneling)
    }

    fun chooseLook(theme: com.tinteractive.mytvlive.ui.Look.Theme) = com.tinteractive.mytvlive.ui.Look.choose(prefs, theme)

    fun chooseLook(size: com.tinteractive.mytvlive.ui.Look.Size) = com.tinteractive.mytvlive.ui.Look.choose(prefs, size)

    fun toggleZapReverse() { zapReverse = !zapReverse; prefs.zapReverse = zapReverse }

    /** Back in the app: a guide older than [GUIDE_MAX_AGE_MS] is fetched again in the background. */
    fun refreshGuideIfOld() {
        val g = guide
        if (!loading && !guideLoading && (g == null || System.currentTimeMillis() - g.fetchedAt > GUIDE_MAX_AGE_MS)) loadGuide(entries)
    }

    /** Fetches the guide again now (normally at most every 12 hours). */
    fun refreshGuide() { if (!guideLoading) loadGuide(entries, force = true) }

    /** Left: back to the channel before, and again to return. */
    fun recall() { previous?.let { play(it, inGroup = null) } }

    /**
     * The Xtream server's time zone: from the last load, or asked once from the server (lists loaded before it was
     * kept). Catch-up addresses need the start in the server's local time.
     */
    private fun loadServerZone() {
        val x = xtream ?: return
        scope.launch {
            val info = withContext(Dispatchers.IO) { store.info(playlist.id) }
            val tz = info?.timezone ?: withContext(Dispatchers.IO) {
                runCatching { Xtream.parseAccount(com.tinteractive.mytvlive.data.Http.text(x.apiUrl())).timezone }.getOrNull()
                    ?.also { zone -> info?.let { store.saveInfo(playlist.id, it.copy(timezone = zone)) } }
            }
            tz?.let { runCatching { java.time.ZoneId.of(it) }.getOrNull() }?.let { serverZone = it }
            Log.i(TAG, "server time zone: $serverZone")
        }
    }

    /** A digit: after a short pause the channel with that number plays. */
    fun digit(d: Int) {
        if (typed.length >= MAX_DIGITS) typed = ""
        typed += d
        typing?.cancel()
        typing = scope.launch {
            delay(NUMBER_PAUSE_MS)
            val n = typed.toIntOrNull()
            typed = ""
            entries.getOrNull((n ?: 0) - 1)?.let { play(it, inGroup = null) }
        }
    }

    private fun urlOf(c: Channel): String =
        if (c.key.startsWith("x:") && xtream != null) xtream.streamUrl(c.stream, "ts") else c.stream

    companion object {
        /** The special groups in the channel list. */
        const val FAVOURITES = "\u0000favourites"
        const val RECENT = "\u0000recent"
        /** The programmes kept to watch later: only in the channel list, for it holds no channels. */
        const val LATER = "\u0000later"
        /** The switched-off channels, as a view in Organise. */
        const val OFF = "\u0000off"
        /** Own groups are keyed by this before their name (provider groups never start with it). */
        const val OWN = "\u0001"
        /** What is on now, by genre: this before the genre's name. */
        const val GENRE = "\u0002"
        private const val MAX_GROUP_NAME = 40
        private const val HINT_ZAPS = 150
        /** The guide's toolbar: a day back, a day on, group, now. */
        private const val TOOLS = 4
        private const val INFO_MS = 4_000L
        /** Back twice within this time on the picture: the question whether to close the app. */
        private const val BACK_TWICE_MS = 1_000L
        /** Picture subtitles are prepared for a 1080p screen (the TV's own scaling does the rest). */
        private const val SCREEN_W = 1920f
        private const val SCREEN_H = 1080f
        private const val SUB_HEIGHT = 0.08f
        private const val SD_WIDTH = 720
        /** SD pictures (720 × 576) shown at 16:9: each pixel is this much wider than tall. */
        private const val SD_WIDENING = 1.42f
        private const val SEARCH_CHANNELS = 40
        private const val SEARCH_PAUSE_MS = 350L
        private const val SEARCH_PROGRAMMES = 60
        private val DIACRITICS = Regex("\\p{Mn}+")
        private const val RECENT_SIZE = 8
        private const val CLOCK_STEP_MS = 30_000L
        private const val REMINDER_SHOWN_MS = 60_000L
        private const val RESUMED_SHOWN_MS = 8_000L
        private const val DAY_MS = 24 * 60 * 60 * 1000L
        private const val GUIDE_MAX_AGE_MS = 12 * 60 * 60 * 1000L
        /** The guide goes back a week: catch-up goes back that far at most providers. */
        /** Catch-up days when the provider does not say how many. */
        private const val CATCH_UP_DEFAULT_DAYS = 7
        private const val GUIDE_DAYS_BACK = 7
        private const val GUIDE_DAYS_AHEAD = 3
        private const val MAX_SUBTITLE_LINES = 2
        private const val MIN_SUBTITLE_MS = 3_000L
        private const val MINUTE_MS = 60_000L
        private const val SKIP_TAP_MS = 10_000L
        private const val LIVE_EDGE_MS = 30_000L
        private const val NOTE_MS = 4_000L
        private const val SEEK_SETTLE_MS = 300L
        /** Skips pressed within this time add up before the stream starts again. */
        private const val SKIP_SETTLE_MS = 800L
        private const val TAG = "MyTVLive"
        private const val MAX_DIGITS = 4
        private const val NUMBER_PAUSE_MS = 1_500L
    }
}
