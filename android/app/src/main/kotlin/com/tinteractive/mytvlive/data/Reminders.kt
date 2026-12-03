// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.json.JSONArray
import org.json.JSONObject

/** A programme the viewer wants to be told about: [channel] is the channel's id in the list. */
data class Reminder(val channel: String, val start: Long, val title: String)

/**
 * The plain rules of reminders, with no Android in them. A reminder is shown shortly before its programme begins,
 * while the app is open; it is said once, and one whose programme began a while ago is dropped unsaid.
 */
object Reminders {
    /** Said this long before the programme begins. */
    const val LEAD_MS = 2 * 60_000L

    /** A programme that began longer ago than this is no longer worth saying (the app was not open in time). */
    const val LATE_MS = 5 * 60_000L

    private const val MAX = 50
    private const val MAX_TEXT = 200

    fun read(json: String?): List<Reminder> = runCatching {
        val a = JSONArray(json ?: "[]")
        (0 until minOf(a.length(), MAX)).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val channel = o.optString("channel")
            val start = o.optLong("start")
            if (channel.isBlank() || start <= 0) null else Reminder(channel.take(MAX_TEXT), start, o.optString("title").take(MAX_TEXT))
        }
    }.getOrDefault(emptyList())

    fun write(list: List<Reminder>): String =
        JSONArray(list.map { JSONObject().put("channel", it.channel).put("start", it.start).put("title", it.title) }).toString()

    fun has(list: List<Reminder>, channel: String, start: Long): Boolean = list.any { it.channel == channel && it.start == start }

    /** Sets or removes the reminder for this programme; the earliest first, at most [MAX]. */
    fun toggle(list: List<Reminder>, r: Reminder): List<Reminder> =
        if (has(list, r.channel, r.start)) list.filterNot { it.channel == r.channel && it.start == r.start }
        else (list + r).sortedBy { it.start }.take(MAX)

    /** The reminder to say at [now] (the one that begins first), or null. */
    fun due(list: List<Reminder>, now: Long): Reminder? = list.filter { now >= it.start - LEAD_MS && now < it.start + LATE_MS }.minByOrNull { it.start }

    /** Without [said] and without the ones whose programme began too long ago. */
    fun after(list: List<Reminder>, said: Reminder?, now: Long): List<Reminder> = list.filter { it != said && now < it.start + LATE_MS }
}
