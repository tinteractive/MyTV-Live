// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class XtreamTest {
    @Test fun normalizesWhatPeopleType() {
        assertEquals("http://iptv.example:8080", Xtream.normalize("iptv.example:8080"))
        assertEquals("http://iptv.example:8080", Xtream.normalize(" http://iptv.example:8080/ "))
        assertEquals("https://iptv.example", Xtream.normalize("https://iptv.example/player_api.php?username=a&password=b"))
        assertEquals("http://iptv.example", Xtream.normalize("http://iptv.example/get.php?username=a&password=b&type=m3u"))
    }

    @Test fun buildsAddressesWithEncodedCredentials() {
        val x = Xtream("iptv.example:8080", "tim", "p&ss word")
        assertEquals("http://iptv.example:8080/player_api.php?username=tim&password=p%26ss+word&action=get_live_streams", x.apiUrl("get_live_streams"))
        assertEquals("http://iptv.example:8080/xmltv.php?username=tim&password=p%26ss+word", x.epgUrl)
        assertEquals("http://iptv.example:8080/live/tim/p%26ss+word/123.ts", x.streamUrl("123", "ts"))
    }

    @Test fun readsTheAccount() {
        val a = Xtream.parseAccount(
            """{"user_info":{"username":"tim","auth":1,"status":"Active","exp_date":"1798761600","is_trial":"0","max_connections":"2",
               "allowed_output_formats":["m3u8","ts"]},"server_info":{"timezone":"Europe/Amsterdam"}}""",
        )
        assertEquals(1_798_761_600_000L, a.expires)
        assertEquals(2, a.maxConnections)
        assertEquals(listOf("m3u8", "ts"), a.formats)
        assertNull(Xtream.parseAccount("""{"user_info":{"auth":"1","status":"Active","exp_date":null}}""").expires)
    }

    @Test fun refusesWrongLoginOrExpiredAccount() {
        fun reason(json: String) = try { Xtream.parseAccount(json); fail(); null } catch (e: LoadException) { e.reason }
        assertEquals(LoadException.Reason.LOGIN, reason("""{"user_info":{"auth":0}}"""))
        assertEquals(LoadException.Reason.LOGIN, reason("""[]"""))
        assertEquals(LoadException.Reason.EXPIRED, reason("""{"user_info":{"auth":1,"status":"Expired"}}"""))
        assertEquals(LoadException.Reason.LOGIN, reason("""{"user_info":{"auth":1,"status":"Banned"}}"""))
        assertEquals(LoadException.Reason.NOT_A_PLAYLIST, reason("<html>"))
    }

    @Test fun readsGroupsAndStreams() {
        val groups = Xtream.parseCategories("""[{"category_id":"1","category_name":"NL | Algemeen "},{"category_id":"2","category_name":"UK | Sport"}]""")
        assertEquals(mapOf("1" to "NL | Algemeen", "2" to "UK | Sport"), groups)
        val ch = Xtream.parseStreams(
            """[{"num":1,"name":"NL | Noord 1","stream_id":101,"stream_icon":"http://logo/1.png","epg_channel_id":"noord1.nl",
                 "category_id":"1","tv_archive":1,"tv_archive_duration":"7"},
                {"num":2,"name":"UK | Arena","stream_id":"202","stream_icon":"","epg_channel_id":null,"category_id":"9","tv_archive":0},
                {"num":3,"name":"no id"}]""",
            groups,
        )
        assertEquals(2, ch.size)
        assertEquals(Channel("x:101", "NL | Noord 1", "NL | Algemeen", "101", "http://logo/1.png", "noord1.nl", 1, CatchUp(7, "xtream")), ch[0])
        assertEquals("", ch[1].epgId)          // JSON null is not the text "null"
        assertEquals("", ch[1].group)          // unknown category
        assertNull(ch[1].catchUp)
        assertTrue(Xtream.parseCategories("{}").isEmpty())
    }
}
