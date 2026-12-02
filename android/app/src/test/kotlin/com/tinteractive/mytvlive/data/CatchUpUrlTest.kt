// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

class CatchUpUrlTest {
    private val ams = ZoneId.of("Europe/Amsterdam")
    // 30 Nov 2026 20:00-20:25 Amsterdam time (19:00 UTC).
    private val p = Programme(XmlTv.time("20261130200000 +0100"), XmlTv.time("20261130202500 +0100"), "Journaal")
    private val now = XmlTv.time("20261130210000 +0100")

    @Test fun xtreamUsesTheServersTimeZone() {
        val x = Xtream("iptv.example:8080", "tim", "pw")
        val c = Channel("x:101", "NPO 1", "NL", "101", catchUp = CatchUp(7, "xtream"))
        assertEquals("http://iptv.example:8080/timeshift/tim/pw/30/2026-11-30:20-00/101.ts", CatchUpUrl.of(c, p, x, ams, now))
        assertEquals("http://iptv.example:8080/timeshift/tim/pw/30/2026-11-30:19-00/101.ts", CatchUpUrl.of(c, p, x, ZoneId.of("UTC"), now))
    }

    @Test fun m3uTypes() {
        val start = p.start / 1000
        val shift = Channel("m:1", "A", "", "http://s/live/1.m3u8", catchUp = CatchUp(3, "shift"))
        assertEquals("http://s/live/1.m3u8?utc=$start&lutc=${now / 1000}", CatchUpUrl.of(shift, p, null, ams, now))
        val append = Channel("m:2", "B", "", "http://s/live/2.ts?token=x", catchUp = CatchUp(3, "append", "&utc={utc}&dur={duration}"))
        assertEquals("http://s/live/2.ts?token=x&utc=$start&dur=1500", CatchUpUrl.of(append, p, null, ams, now))
        val template = Channel("m:3", "C", "", "http://s/3", catchUp = CatchUp(3, "default", "http://arch/3/{Y}{m}{d}{H}{M}/\${duration}.ts"))
        assertEquals("http://arch/3/202611302000/1500.ts", CatchUpUrl.fill(template.catchUp!!.source, start, start + 1500, 1500, now / 1000, ams))
        assertNull(CatchUpUrl.of(Channel("m:4", "D", "", "http://s/4"), p, null, ams, now))
    }
}
