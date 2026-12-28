// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureWatchTest {
    private val w = PictureWatch()

    @Test fun aMovingPictureIsFine() {
        for (s in 0..60 step 2) assertFalse(w.stopped(s * 25, true, s * 1000L))
    }

    @Test fun aHangingDecoderIsNoticed() {
        assertFalse(w.stopped(500, true, 20_000))
        assertFalse(w.stopped(500, true, 26_000))
        assertTrue(w.stopped(500, true, 28_000))
    }

    @Test fun pausedOrBufferingDoesNotCount() {
        assertFalse(w.stopped(500, true, 20_000))
        assertFalse(w.stopped(500, false, 27_000))
        assertFalse(w.stopped(500, true, 34_000))
        assertTrue(w.stopped(500, true, 35_000))
    }

    @Test fun aStillCoverIsLeftAlone() {
        assertFalse(w.stopped(1, true, 0))
        assertFalse(w.stopped(1, true, 600_000))
    }

    /** After reconnecting the count starts again: no new alarm straight away. */
    @Test fun aNewConnectionStartsAgain() {
        w.stopped(500, true, 0)
        assertTrue(w.stopped(500, true, 9_000))
        assertFalse(w.stopped(0, true, 11_000))
        assertFalse(w.stopped(200, true, 13_000))
    }
}
