// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.json.JSONArray
import org.json.JSONObject

/** A programme kept to watch later, on [channel] (its id in the list). */
data class Saved(val channel: String, val start: Long, val stop: Long, val title: String) {
    fun isOf(channel: String, start: Long) = this.channel == channel && this.start == start
}

/**
 * The plain rules of "Watch later", with no Android in them. A programme stays until it was watched or the archive no
 * longer has it, so nobody has to tidy the list.
 */
object Later {
    private const val HOUR_MS = 3600_000L
    private const val DAY_MS = 24 * HOUR_MS

    /** For a channel that is not in the list now (switched off, another subscription): no archive goes back further. */
    private const val LONGEST_DAYS = 31

    /** A programme that moved in the guide by at most this is still the same broadcast. */
    private const val MOVED_MS = 3 * HOUR_MS

    private const val MAX = 100
    private const val MAX_TEXT = 200

    fun read(json: String?): List<Saved> = runCatching {
        val a = JSONArray(json ?: "[]")
        (0 until minOf(a.length(), MAX)).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val s = Saved(o.optString("channel").take(MAX_TEXT), o.optLong("start"), o.optLong("stop"), o.optString("title").take(MAX_TEXT))
            s.takeIf { it.channel.isNotBlank() && it.title.isNotBlank() && it.start > 0 && it.stop > it.start }
        }
    }.getOrDefault(emptyList())

    fun write(list: List<Saved>): String =
        JSONArray(list.map { JSONObject().put("channel", it.channel).put("start", it.start).put("stop", it.stop).put("title", it.title) }).toString()

    /** [list] with [p] on [channel] added, or without it when it was in there. The oldest make room when it is full. */
    fun toggle(list: List<Saved>, channel: String, p: Programme): List<Saved> =
        if (list.any { it.isOf(channel, p.start) }) list.filterNot { it.isOf(channel, p.start) }
        else (list + Saved(channel, p.start, p.stop, p.title.take(MAX_TEXT))).sortedBy { it.start }.takeLast(MAX)

    /** When the archive of a channel that keeps [days] days loses a programme that began at [start]. */
    fun goneAt(start: Long, days: Int): Long = start + days * DAY_MS

    /** [list] without what the archive has lost by [now]; [days]: how long a channel keeps programmes, null when unknown. */
    fun tidy(list: List<Saved>, now: Long, days: (String) -> Int?): List<Saved> =
        list.filter { goneAt(it.start, days(it.channel) ?: LONGEST_DAYS) > now }

    /** [list] with the times the guide has now: broadcasters move programmes, mostly after a match that runs late. */
    fun moved(list: List<Saved>, programmes: (String) -> List<Programme>): List<Saved> = list.map { s ->
        val all = programmes(s.channel)
        val p = all.firstOrNull { it.start == s.start }
            ?: all.filter { it.title == s.title && kotlin.math.abs(it.start - s.start) <= MOVED_MS }.minByOrNull { kotlin.math.abs(it.start - s.start) }
        if (p == null || p.title != s.title) s else s.copy(start = p.start, stop = p.stop)
    }.distinctBy { it.channel to it.start }
}
