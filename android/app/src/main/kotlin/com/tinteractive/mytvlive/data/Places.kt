// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.json.JSONArray
import org.json.JSONObject

/** How far the viewer got in a programme from the archive: [at] millis after its [start] on [channel] (its id in the list). */
data class Place(val channel: String, val start: Long, val at: Long)

/**
 * The plain rules of watching on where you were, with no Android in them. The first minutes and the end are not worth
 * a place: then the programme begins at its start the next time.
 */
object Places {
    /** Less than this watched: from the start again. */
    const val MIN_MS = 2 * 60_000L

    /** What may be left when it counts as watched: this part of the programme (credits, the next one's announcement), or [MIN_MS]. */
    private const val END_PART = 20

    /** No archive goes back further. */
    private const val KEEP_MS = 31L * 24 * 3600_000

    private const val MAX = 100
    private const val MAX_TEXT = 200

    fun read(json: String?): List<Place> = runCatching {
        val a = JSONArray(json ?: "[]")
        (0 until minOf(a.length(), MAX)).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val p = Place(o.optString("channel").take(MAX_TEXT), o.optLong("start"), o.optLong("at"))
            p.takeIf { it.channel.isNotBlank() && it.start > 0 && it.at >= MIN_MS }
        }
    }.getOrDefault(emptyList())

    fun write(list: List<Place>): String =
        JSONArray(list.map { JSONObject().put("channel", it.channel).put("start", it.start).put("at", it.at) }).toString()

    /** Where [p] on [channel] was left, or null to begin at its start. */
    fun of(list: List<Place>, channel: String, p: Programme): Long? =
        list.firstOrNull { it.channel == channel && it.start == p.start }?.at?.takeIf { !watched(p, it) }

    /** [list] after leaving [p] at [at]: the newest first; ones no archive has any more are dropped. */
    fun left(list: List<Place>, channel: String, p: Programme, at: Long, now: Long): List<Place> {
        val others = list.filter { (it.channel != channel || it.start != p.start) && now - it.start < KEEP_MS }
        return if (at < MIN_MS || watched(p, at)) others else (listOf(Place(channel, p.start, at)) + others).take(MAX)
    }

    /** Whether [p] counts as watched when it is left [at] millis after its start. */
    fun watched(p: Programme, at: Long): Boolean {
        val length = p.stop - p.start
        return length - at < maxOf(MIN_MS, length / END_PART)
    }
}
