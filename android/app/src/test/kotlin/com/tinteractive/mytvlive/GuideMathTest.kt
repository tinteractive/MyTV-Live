// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import com.tinteractive.mytvlive.data.Programme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.TimeZone

class GuideMathTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val india = TimeZone.getTimeZone("Asia/Kolkata")
    private val min = 60_000L

    // 19:30–20:00, 20:00–20:25, gap, 20:40–21:40
    private val list = listOf(
        Programme(1170 * min, 1200 * min, "a"),
        Programme(1200 * min, 1225 * min, "b"),
        Programme(1240 * min, 1300 * min, "c"),
    )

    @Test fun halfHours() {
        assertEquals(1200 * min, GuideMath.floorHalfHour(1212 * min, utc))
        assertEquals(1170 * min, GuideMath.windowFor(1212 * min, utc))
        // UTC+5:30: half hours fall on whole UTC hours.
        assertEquals(1200 * min, GuideMath.floorHalfHour(1225 * min, india))
    }

    @Test fun programmeAtTime() {
        assertEquals("a", GuideMath.programmeAt(list, 1170 * min)?.title)
        assertEquals("b", GuideMath.programmeAt(list, 1200 * min)?.title)
        assertNull(GuideMath.programmeAt(list, 1230 * min))
        assertNull(GuideMath.programmeAt(list, 1300 * min))
        assertNull(GuideMath.programmeAt(emptyList(), 0))
    }

    @Test fun visibleInWindow() {
        assertEquals(listOf("b", "c"), GuideMath.visible(list, 1210 * min, 1330 * min).map { it.title })
        assertEquals(listOf("a"), GuideMath.visible(list, 1100 * min, 1180 * min).map { it.title })
    }

    @Test fun rightGoesToTheNextProgramme() {
        assertEquals(1200 * min, GuideMath.step(list, 1180 * min, 1, utc))
        // From the gap to the programme after it; from the last one to its end.
        assertEquals(1240 * min, GuideMath.step(list, 1230 * min, 1, utc))
        assertEquals(1300 * min, GuideMath.step(list, 1250 * min, 1, utc))
        // Without programmes: half an hour on.
        assertEquals(1230 * min, GuideMath.step(emptyList(), 1212 * min, 1, utc))
    }

    @Test fun leftGoesToThePreviousProgramme() {
        assertEquals(1170 * min, GuideMath.step(list, 1210 * min, -1, utc))
        // Before the first: half hours back; after a gap: the half hour before it.
        assertEquals(1140 * min, GuideMath.step(list, 1175 * min, -1, utc))
        assertEquals(1230 * min, GuideMath.step(list, 1250 * min, -1, utc))
    }
}
