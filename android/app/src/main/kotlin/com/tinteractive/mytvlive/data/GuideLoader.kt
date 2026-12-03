// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/**
 * Fetches the TV guide of a subscription and keeps it on the TV, one fetch at a time per subscription: the wizard's
 * last page starts it while the viewer reads, and the watch screen, opened a moment later, waits for that same fetch
 * instead of starting a second one.
 */
object GuideLoader {
    private const val TAG = "MyTVLive"
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val BACK_MS = 7 * DAY_MS
    private const val AHEAD_MS = 3 * DAY_MS
    private const val CONNECT_MS = 15_000
    private const val READ_MS = 120_000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var running: Pair<String, Deferred<Guide?>>? = null

    /**
     * The guide for [playlistId], fetched now (or the fetch already under way), saved when it has programmes; null
     * when there is none. [entries] gives the channels to keep programmes for (called off the main thread).
     */
    fun fetch(store: Store, playlistId: String, entries: () -> List<Lineup.Entry>): Deferred<Guide?> = synchronized(lock) {
        running?.takeIf { it.first == playlistId && it.second.isActive }?.second
            ?: scope.async { load(store, playlistId, entries()) }.also { running = playlistId to it }
    }

    /** The channels the viewer sees (the chosen countries), as the watch screen puts them together. */
    fun shownEntries(store: Store, playlistId: String, quality: Lineup.Preference): List<Lineup.Entry> {
        val channels = store.channels(playlistId).orEmpty()
        val byGroup = store.regions(playlistId)?.flatMap { r -> r.groups.map { it to r.key } }?.toMap()
        val regionOf: (Channel) -> String = if (byGroup != null) { c -> byGroup[c.group] ?: Regions.OTHER } else Regions.analyse(channels)::keyOf
        val org = store.organise(playlistId)
        return Lineup.build(channels, regionOf, { key -> org == null || org.all || key in org.shown }, quality)
    }

    /** The channels changed before the guide was used (back in the wizard): the fetch stops and its guide goes. */
    fun drop(store: Store, playlistId: String) {
        synchronized(lock) {
            running?.takeIf { it.first == playlistId }?.second?.cancel()
            running = null
        }
        store.removeGuide(playlistId)
    }

    private fun load(store: Store, playlistId: String, list: List<Lineup.Entry>): Guide? {
        val now = System.currentTimeMillis()
        val started = android.os.SystemClock.elapsedRealtime()
        val urls = store.info(playlistId)?.epgUrls.orEmpty()
        val ids = list.mapNotNullTo(HashSet()) { e -> e.epgId.takeIf { it.isNotEmpty() } }
        val names = list.mapTo(HashSet()) { Lineup.matchKey(it.name) }
        val fresh = urls.firstNotNullOfOrNull { url ->
            if (url == Demo.GUIDE) return@firstNotNullOfOrNull Demo.guide(now)
            runCatching {
                Http.open(url, CONNECT_MS, READ_MS).use { input ->
                    XmlTv.parse(input, android.util.Xml.newPullParser(), ids, names, now - BACK_MS, now + AHEAD_MS, now)
                }
            }.onFailure { Log.w(TAG, "guide not loaded: ${it.javaClass.simpleName}") }.getOrNull()?.takeIf { it.byChannel.isNotEmpty() }
        } ?: return null
        runCatching { store.saveGuide(playlistId, fresh) }.onFailure { Log.w(TAG, "guide not saved: ${it.javaClass.simpleName}") }
        Log.i(TAG, "guide: ${fresh.byChannel.size} channels, ${fresh.byChannel.values.sumOf { it.size }} programmes, " +
            "${android.os.SystemClock.elapsedRealtime() - started} ms")
        return fresh
    }
}
