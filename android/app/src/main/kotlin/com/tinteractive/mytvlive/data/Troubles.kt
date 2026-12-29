// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Which versions of channels stuttered while another one played well: they are tried last for a while. The first time
 * for a day (it may have been a bad evening), after that for a week. Kept as short codes, not as names or addresses.
 */
class Troubles(private val playlist: String, saved: String?, private val save: (String) -> Unit) {
    private data class Mark(val times: Int, val until: Long)

    private val marks = LinkedHashMap<String, Mark>()

    init {
        runCatching {
            val o = JSONObject(saved ?: "{}")
            for (k in o.keys()) o.getJSONArray(k).let { marks[k] = Mark(it.getInt(0), it.getLong(1)) }
        }
    }

    fun mark(versions: List<Channel>, now: Long) {
        if (versions.isEmpty()) return
        for (c in versions) {
            val code = code(c)
            val times = (marks.remove(code)?.times ?: 0) + 1
            marks[code] = Mark(times, now + if (times == 1) DAY_MS else WEEK_MS)
        }
        marks.values.removeAll { now - it.until > FORGET_MS }
        while (marks.size > MAX) marks.remove(marks.keys.first())
        val o = JSONObject()
        marks.forEach { (k, m) -> o.put(k, JSONArray().put(m.times).put(m.until)) }
        save(o.toString())
    }

    /** [versions] in the order to try them: as they were, with the ones that stuttered lately at the end. */
    fun order(versions: List<Channel>, now: Long): List<Channel> {
        if (versions.size < 2 || marks.isEmpty()) return versions
        return versions.sortedBy { c -> marks[code(c)]?.takeIf { it.until > now }?.times ?: 0 }
    }

    private fun code(c: Channel): String =
        MessageDigest.getInstance("SHA-256").digest("$playlist|${c.key}".toByteArray()).take(CODE_BYTES).joinToString("") { "%02x".format(it) }

    private companion object {
        const val CODE_BYTES = 8
        const val MAX = 500
        const val DAY_MS = 24 * 3600_000L
        const val WEEK_MS = 7 * DAY_MS
        /** After its time is over, how long a version still counts as one that stuttered before. */
        const val FORGET_MS = 30 * DAY_MS
    }
}
