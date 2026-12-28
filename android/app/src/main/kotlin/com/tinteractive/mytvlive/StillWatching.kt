// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

/**
 * After [ASK_AFTER_MS] without a key the app asks whether someone is still watching, and closes when nobody answers
 * within [ANSWER_MS]: a stream left on all night costs data and keeps the TV on. Times are the TV's running time.
 */
object StillWatching {
    const val ASK_AFTER_MS = 4 * 60 * 60_000L
    const val ANSWER_MINUTES = 5
    const val ANSWER_MS = ANSWER_MINUTES * 60_000L

    enum class Step { NOTHING, ASK, CLOSE }

    /** [lastKey]: when a key was last pressed; [askedAt]: when the question came on screen, null when it is not there. */
    fun step(now: Long, lastKey: Long, askedAt: Long?): Step = when {
        askedAt == null -> if (now - lastKey >= ASK_AFTER_MS) Step.ASK else Step.NOTHING
        // A key while the question is there (moving between its buttons): someone is, so the time starts again.
        now - maxOf(askedAt, lastKey) >= ANSWER_MS -> Step.CLOSE
        else -> Step.NOTHING
    }
}
