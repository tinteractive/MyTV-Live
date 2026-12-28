// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tinteractive.mytvlive.data.Lineup
import org.json.JSONArray
import org.json.JSONObject

/**
 * Channels and groups behind a PIN of four digits. The right PIN opens all of them while the menus are open or a
 * locked channel plays ([close] ends it). Without anything locked there is no PIN: the last lock takes it along. A simple lock for in the living room, not a safe: who clears the app's data is past it too.
 */
class ChannelLock(private val keep: Keep, private val now: () -> Long = System::currentTimeMillis) {
    /** Where the PIN and the locks are kept (the PIN encrypted). */
    interface Keep {
        var pin: String?
        var locks: String?
    }

    /** Typing the PIN, choosing a new one, or typing the new one again. */
    enum class Step { ENTER, NEW, REPEAT }

    /** The PIN is being asked; [then] goes on when it is right. [wrong]: the last one typed was not. */
    data class Ask(val step: Step, val wrong: Boolean = false, val first: String = "", val then: () -> Unit)

    var ask by mutableStateOf<Ask?>(null)
        private set
    var typed by mutableStateOf("")
        private set
    /** Opened with the PIN. */
    var open by mutableStateOf(false)
        private set
    private var channels: Set<String>
    private var groups by mutableStateOf<Set<String>>(emptySet())
    /** Every channel locked, itself or by a group it is in. */
    private var lockedIds by mutableStateOf<Set<String>>(emptySet())
    private var wrongs = 0
    private var blockedUntil = 0L

    init {
        val o = runCatching { JSONObject(keep.locks ?: "{}") }.getOrDefault(JSONObject())
        fun set(key: String) = o.optJSONArray(key)?.let { a -> (0 until a.length()).mapTo(HashSet()) { a.optString(it) } }.orEmpty()
        channels = set("channels")
        groups = set("groups")
        lockedIds = channels
    }

    val hasPin: Boolean get() = keep.pin != null
    val any: Boolean get() = channels.isNotEmpty() || groups.isNotEmpty()

    fun isLocked(e: Lineup.Entry): Boolean = e.id in lockedIds
    fun isGroupLocked(g: String): Boolean = g in groups
    /** Locked by itself (one that only a group locks is unlocked with the group). */
    fun isLockedItself(e: Lineup.Entry): Boolean = e.id in channels
    /** Locked, and the PIN was not given: does not play, and what is on stays unsaid. */
    fun hides(e: Lineup.Entry): Boolean = !open && e.id in lockedIds

    /** Works out which channels the locks cover in this list; [own]: the channels of the viewer's own groups, by group. */
    fun cover(entries: List<Lineup.Entry>, own: Map<String, List<String>>) {
        lockedIds = if (groups.isEmpty()) channels
        else channels + entries.filter { e -> e.groups.any { it in groups } }.map { it.id } + groups.flatMap { own[it].orEmpty() }
    }

    fun toggle(e: Lineup.Entry) { channels = if (e.id in channels) channels - e.id else channels + e.id; write() }

    fun toggleGroup(g: String) { groups = if (g in groups) groups - g else groups + g; write() }

    private fun write() {
        if (!any) keep.pin = null
        keep.locks = JSONObject().put("channels", JSONArray(channels.toList())).put("groups", JSONArray(groups.toList())).toString()
    }

    /** The PIN is needed again. */
    fun close() {
        open = false
        cancel()
    }

    // ---------------------------------------------------------------- asking

    /** Goes on with [then] once the PIN is given (at once when it was already; without a PIN one is chosen first). */
    fun need(then: () -> Unit) = when {
        !hasPin -> start(Step.NEW, then)
        open -> then()
        else -> start(Step.ENTER, then)
    }

    /** Another PIN: the one there is first. */
    fun change() = if (hasPin) need { start(Step.NEW) {} } else start(Step.NEW) {}

    private fun start(step: Step, then: () -> Unit) {
        typed = ""
        ask = Ask(step, then = then)
    }

    fun cancel() {
        ask = null
        typed = ""
    }

    /** Too many wrong ones: a pause. */
    val blocked: Boolean get() = now() < blockedUntil

    fun digit(d: Int) {
        val a = ask ?: return
        if (a.step == Step.ENTER && blocked || typed.length >= LENGTH) return
        typed += d
        if (typed.length == LENGTH) complete(a, typed)
    }

    fun erase() { typed = typed.dropLast(1) }

    private fun complete(a: Ask, pin: String) {
        typed = ""
        when (a.step) {
            Step.ENTER -> if (pin == keep.pin) {
                wrongs = 0
                done(a)
            } else {
                if (++wrongs >= TRIES) { wrongs = 0; blockedUntil = now() + PAUSE_MS }
                ask = a.copy(wrong = true)
            }
            Step.NEW -> ask = a.copy(step = Step.REPEAT, first = pin, wrong = false)
            Step.REPEAT -> if (pin == a.first) {
                keep.pin = pin
                done(a)
            } else {
                ask = a.copy(step = Step.NEW, first = "", wrong = true)
            }
        }
    }

    private fun done(a: Ask) {
        open = true
        ask = null
        a.then()
    }

    companion object {
        const val LENGTH = 4
        private const val TRIES = 5
        private const val PAUSE_MS = 60_000L
    }
}
