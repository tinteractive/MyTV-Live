// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * The viewer's own arrangement of a playlist's channels, laid over every new version of the provider's list: the
 * order, the channels switched off, and the viewer's own groups. Everything is keyed by [Lineup.Entry.id] (which stays
 * the same across refreshes), never by position. Channels the provider adds later come after the arranged ones, in the
 * provider's order; nothing is ever deleted, only switched off.
 */
data class Arrangement(
    val order: List<String> = emptyList(),
    val off: Set<String> = emptySet(),
    val own: List<OwnGroup> = emptyList(),
) {
    /** A group of the viewer's own: a name and its channels in the viewer's order (a channel may be in several). */
    data class OwnGroup(val name: String, val ids: List<String>)

    /** [entries] in the viewer's order, split into the ones shown and the ones switched off. */
    fun <T> apply(entries: List<T>, id: (T) -> String): Pair<List<T>, List<T>> {
        val sorted = if (order.isEmpty()) {
            entries
        } else {
            val at = HashMap<String, Int>(order.size * 2)
            order.forEachIndexed { i, s -> at.putIfAbsent(s, i) }
            // Stable: unarranged (new) channels keep the provider's order, after the arranged ones.
            entries.withIndex().sortedWith(compareBy({ at[id(it.value)] ?: Int.MAX_VALUE }, { it.index })).map { it.value }
        }
        if (off.isEmpty()) return sorted to emptyList()
        return sorted.partition { id(it) !in off }
    }

    fun toJson(): String = JSONObject()
        .put("order", JSONArray(order))
        .put("off", JSONArray(off.toList()))
        .put("own", JSONArray(own.map { JSONObject().put("name", it.name).put("ids", JSONArray(it.ids)) }))
        .toString()

    companion object {
        fun parse(s: String): Arrangement? = try {
            val o = JSONObject(s)
            Arrangement(
                order = strings(o.optJSONArray("order")),
                off = strings(o.optJSONArray("off")).toSet(),
                own = o.optJSONArray("own")?.let { a ->
                    List(a.length()) { a.getJSONObject(it) }.map { g -> OwnGroup(g.getString("name"), strings(g.optJSONArray("ids"))) }
                }.orEmpty(),
            )
        } catch (e: JSONException) {
            null
        }

        fun strings(a: JSONArray?): List<String> = if (a == null) emptyList() else List(a.length()) { a.getString(it) }
    }
}
