// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoTest {
    private val day = 86_400_000L
    private val now = 20_000 * day + 13 * 3_600_000L

    @Test fun everyChannelHasAGuideWithoutGaps() {
        val channels = Demo.load().channels
        val guide = Demo.guide(now)
        assertEquals(20, channels.size)
        assertEquals(channels.size, channels.map { it.key }.toSet().size)
        for (c in channels) {
            val list = guide.programmes(c.epgId, c.name)
            assertTrue(list.first().start <= now - 2 * day && list.last().stop >= now + 3 * day)
            assertTrue(list.zipWithNext().all { (a, b) -> a.stop == b.start })
            assertNotNull(guide.nowAndNext(c.epgId, c.name, now).first)
        }
    }

    @Test fun theGuideIsTheSameWheneverItIsMade() {
        val a = Demo.guide(now).programmes("demo.cinemaone", "Cinema One")
        val b = Demo.guide(now + 3_600_000L).programmes("demo.cinemaone", "Cinema One")
        assertEquals(a, b)
    }

    @Test fun becomesChannelsTheListCanShow() {
        val list = Lineup.build(Demo.load().channels, { Regions.OTHER }, { true }, Lineup.Preference.HIGH)
        assertEquals(20, list.size)
        assertTrue(list.any { it.catchUp != null })
    }
}
