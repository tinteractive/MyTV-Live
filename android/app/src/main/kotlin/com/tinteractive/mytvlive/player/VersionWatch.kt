// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.player

/**
 * Decides when a version of a channel stutters too much, and which one is next. A provider often has a channel several
 * times; one of them may keep stopping for a moment, too short to count as broken. One of these per channel played,
 * with the number of [versions] it has.
 *
 * A version is only blamed once another one proves to play well: when all of them stutter it is the connection.
 */
class VersionWatch(private val versions: Int) {
    /** The versions that were left since the last one that played well. */
    private val left = LinkedHashSet<Int>()
    private val hitches = ArrayDeque<Long>()
    private var flowing = false
    /** Since when the version now playing plays; 0 while it did not yet. */
    private var since = 0L
    private var restUntil = 0L

    /** The stream plays (again). */
    fun plays(now: Long) {
        flowing = true
        if (since == 0L) since = now
    }

    /**
     * The picture of [version] stopped: loading, an error, a hanging decoder. What follows from the same stop does not
     * count again. Returns the version to go to when it was once too often, else null.
     */
    fun hitch(version: Int, now: Long): Int? {
        if (!flowing) return null
        flowing = false
        hitches.addLast(now)
        while (now - hitches.first() > WINDOW_MS) hitches.removeFirst()
        if (versions < 2 || hitches.size < LIMIT || now < restUntil) return null
        leave(version)
        val next = (1 until versions).map { (version + it) % versions }.firstOrNull { it !in left }
        if (next != null) return next
        // All of them stutter: the first one again, and no more switching for a while.
        left.clear()
        restUntil = now + REST_MS
        return 0
    }

    /** [version] did not start at all, and the next one is tried. */
    fun dead(version: Int) = leave(version)

    private fun leave(version: Int) {
        left += version
        hitches.clear()
        since = 0L
        flowing = false
    }

    /** The viewer left the app: connecting again on return is not a stutter, and the time away does not count as playing. */
    fun paused() {
        flowing = false
        since = 0L
    }

    /** Nothing plays (no connection): no version is to blame. */
    fun nothingPlays() {
        left.clear()
        hitches.clear()
        since = 0L
        flowing = false
    }

    /** Asked every few seconds: the versions that were worse than [version], once that one has played well for a while. */
    fun worse(version: Int, now: Long): List<Int> {
        if (left.isEmpty() || since == 0L || !flowing || now - since < WINDOW_MS) return emptyList()
        return (left - version).toList().also { left.clear() }
    }

    companion object {
        /** So many stops within [WINDOW_MS] is too many; a version that lasts as long without them plays well. */
        const val LIMIT = 3
        const val WINDOW_MS = 3 * 60_000L
        const val REST_MS = 30 * 60_000L
    }
}
