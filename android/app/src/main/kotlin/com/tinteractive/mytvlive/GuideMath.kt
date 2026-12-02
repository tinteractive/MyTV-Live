// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import com.tinteractive.mytvlive.data.Programme
import java.util.TimeZone

/**
 * The guide grid's time arithmetic: which programme is on at a time, where Left/Right go, and which two hours are in
 * view. Programme lists are sorted by start and do not overlap (see [com.tinteractive.mytvlive.data.XmlTv]).
 */
object GuideMath {
    const val HALF_HOUR = 30 * 60_000L

    /** The time in view: two hours. */
    const val SPAN = 4 * HALF_HOUR

    /** [t] rounded down to the half hour in the TV's time zone (also for zones half an hour off UTC). */
    fun floorHalfHour(t: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val offset = zone.getOffset(t).toLong()
        return Math.floorDiv(t + offset, HALF_HOUR) * HALF_HOUR - offset
    }

    /** The window opened on [now]: from the half hour before the current one, so what just began is in view. */
    fun windowFor(now: Long, zone: TimeZone = TimeZone.getDefault()): Long = floorHalfHour(now, zone) - HALF_HOUR

    /** Index of the first programme that has not ended at [t] (list size when all have). */
    private fun firstEndingAfter(list: List<Programme>, t: Long): Int {
        var lo = 0
        var hi = list.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (list[mid].stop > t) hi = mid else lo = mid + 1
        }
        return lo
    }

    /** The programme on at [t]; null in a gap or without programmes. */
    fun programmeAt(list: List<Programme>, t: Long): Programme? =
        list.getOrNull(firstEndingAfter(list, t))?.takeIf { it.start <= t }

    /** The programmes (partly) between [from] and [to]. */
    fun visible(list: List<Programme>, from: Long, to: Long): List<Programme> {
        val out = ArrayList<Programme>()
        var i = firstEndingAfter(list, from)
        while (i < list.size && list[i].start < to) out += list[i++]
        return out
    }

    /**
     * Left ([dir] < 0) or Right from the time [at]: to the start of the previous or next programme. Where there is no
     * programme (a gap, or no guide for the channel) half an hour at a time.
     */
    fun step(list: List<Programme>, at: Long, dir: Int, zone: TimeZone = TimeZone.getDefault()): Long {
        val on = programmeAt(list, at)
        if (dir > 0) {
            if (on != null) return on.stop
            val next = list.getOrNull(firstEndingAfter(list, at))
            return next?.start?.takeIf { it - at <= SPAN } ?: (floorHalfHour(at, zone) + HALF_HOUR)
        }
        val from = on?.start ?: at
        val before = programmeAt(list, from - 1)
        return before?.start ?: (floorHalfHour(from - 1, zone))
    }
}
