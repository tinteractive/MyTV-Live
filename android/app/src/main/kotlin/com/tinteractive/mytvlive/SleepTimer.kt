// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

/**
 * The app closes by itself at [endsAt]; a notice comes [NOTICE_MS] before. Times are the TV's running time
 * (elapsedRealtime), which goes on in standby and does not jump when the clock is set. [minutes]: what was chosen,
 * null = the end of a programme.
 */
data class SleepTimer(val endsAt: Long, val minutes: Int?) {
    fun left(now: Long): Long = (endsAt - now).coerceAtLeast(0)

    /** How long until the notice; 0 when it is time for it. */
    fun untilNotice(now: Long): Long = (left(now) - NOTICE_MS).coerceAtLeast(0)

    /**
     * Whether it is too late for this timer when the app comes back on screen: it ended, or was about to, while the TV
     * slept. It must not close the app under someone who has just switched the TV on.
     */
    fun isStale(now: Long): Boolean = left(now) <= NOTICE_MS

    companion object {
        const val NOTICE_MS = 60_000L
        val CHOICES = listOf(30, 60, 90)
        /** One press on the notice: this much longer. */
        const val LONGER = 30

        fun of(minutes: Int, now: Long) = SleepTimer(now + minutes * 60_000L, minutes)

        /** Until a programme ends ([wallNow] and [stop] by the clock); null when that is too soon to be worth it. */
        fun untilEnd(stop: Long, wallNow: Long, now: Long): SleepTimer? =
            (stop - wallNow).takeIf { it > 2 * NOTICE_MS }?.let { SleepTimer(now + it, null) }
    }
}
