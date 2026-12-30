// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val full = Backup.Content(
        Arrangement(listOf("NL|NPO 1", "NL|NPO 2"), setOf("NL|NPO 3"), listOf(Arrangement.OwnGroup("News", listOf("NL|NPO 1")))),
        listOf("NL|NPO 2"),
        Store.Organise(setOf("NL", "BE"), stripNames = false, all = false),
        Backup.Settings(language = "nl", sound = "", subtitles = "nl", quality = "BEST", picture = "FILL", zapReverse = true, theme = "BLUE", textSize = "LARGE"),
    )

    private fun file(rest: String) = """{"app":"MyTV Live","format":1,$rest}"""

    @Test fun comesBackAsItWas() {
        assertEquals(full, Backup.read(Backup.write(full, "2026.12.5", "2026-12-28T20:00:00Z")))
    }

    @Test fun neverArranged() {
        val c = Backup.Content(Arrangement(), emptyList())
        assertEquals(c, Backup.read(Backup.write(c, "1", "")))
    }

    @Test fun anotherFileIsRefused() {
        assertNull(Backup.read("not json"))
        assertNull(Backup.read("{}"))
        assertNull(Backup.read("""{"app":"MyTV","format":1,"channels":{}}"""))
        assertNull(Backup.read("""{"app":"MyTV Live","format":0,"channels":{}}"""))
        assertNull(Backup.read(file(""""channels":[]""")))
    }

    @Test fun addressesStayOut() {
        val address = "NL|http://iptv.example/user/secret/1.ts"
        val c = Backup.Content(Arrangement(listOf(address, "NL|A"), setOf(address), listOf(Arrangement.OwnGroup("G", listOf(address, "NL|A")))), listOf(address))
        assertFalse(Backup.write(c, "1", "").contains("secret"))
        val back = Backup.read(file(""""channels":{"favourites":["$address","NL|A"]}"""))
        assertEquals(listOf("NL|A"), back?.favourites)
    }

    @Test fun oddValuesAreLeftOut() {
        val c = Backup.read(
            file(
                """"channels":{"order":["NL|A",5,null,"NL|A",""],"own":[{"name":" ","ids":["NL|A"]},{"name":"Empty","ids":[]},7,
                {"name":"${"x".repeat(90)}","ids":["NL|A"]}]},
                "settings":{"language":"xx","sound":"<b>","subtitles":3,"quality":"best","picture":["FILL"],"zapReverse":"yes","later":1}""",
            ),
        )!!
        assertEquals(listOf("NL|A"), c.arrangement.order)
        assertEquals(1, c.arrangement.own.size)
        assertEquals(40, c.arrangement.own.single().name.length)
        assertEquals(Backup.Settings(), c.settings)
        assertNull(c.countries)
    }

    @Test fun aNewerFileStillWorks() {
        val c = Backup.read("""{"app":"MyTV Live","format":7,"channels":{"order":["NL|A"],"colours":{}},"countries":{"all":true},"more":[]}""")
        assertEquals(listOf("NL|A"), c?.arrangement?.order)
        assertTrue(c?.countries?.all == true)
    }
}
