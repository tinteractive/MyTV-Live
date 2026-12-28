// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoublePressTest {
    private val press = DoublePress(1_000)

    @Test fun quickSecondPress() {
        press.first(5_000)
        assertTrue(press.isSecond(5_400))
        press.first(9_000)
        assertTrue(press.isSecond(10_000))
    }

    @Test fun slowSecondPress() {
        press.first(5_000)
        assertFalse(press.isSecond(6_001))
    }

    @Test fun aPressCountsOnce() {
        assertFalse(press.isSecond(100))
        press.first(5_000)
        assertTrue(press.isSecond(5_200))
        assertFalse(press.isSecond(5_400))
        // Too late: the next press is not measured against the old one either.
        press.first(8_000)
        assertFalse(press.isSecond(9_500))
        assertFalse(press.isSecond(8_100))
    }
}
