// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import com.tinteractive.mytvlive.StillWatching.ANSWER_MS
import com.tinteractive.mytvlive.StillWatching.ASK_AFTER_MS
import com.tinteractive.mytvlive.StillWatching.Step
import com.tinteractive.mytvlive.StillWatching.step
import org.junit.Assert.assertEquals
import org.junit.Test

class StillWatchingTest {
    @Test fun asksAfterHoursWithoutAKey() {
        assertEquals(Step.NOTHING, step(ASK_AFTER_MS - 1, 0, null))
        assertEquals(Step.ASK, step(ASK_AFTER_MS, 0, null))
        assertEquals(Step.NOTHING, step(ASK_AFTER_MS, 60_000, null))
    }

    @Test fun closesWithoutAnAnswer() {
        val asked = ASK_AFTER_MS
        assertEquals(Step.NOTHING, step(asked + ANSWER_MS - 1, 0, asked))
        assertEquals(Step.CLOSE, step(asked + ANSWER_MS, 0, asked))
        // Moving between the buttons: the time starts again.
        assertEquals(Step.NOTHING, step(asked + ANSWER_MS, asked + 1_000, asked))
        assertEquals(Step.CLOSE, step(asked + 1_000 + ANSWER_MS, asked + 1_000, asked))
    }
}
