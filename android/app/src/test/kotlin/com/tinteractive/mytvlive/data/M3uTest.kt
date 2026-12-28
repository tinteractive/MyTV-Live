// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class M3uTest {
    private fun parse(text: String) = M3u.parse(BufferedReader(text.reader()))

    private val sample = """
        #EXTM3U url-tvg="http://epg.example/a.xml.gz,http://epg.example/b.xml" catchup="shift" catchup-days="3"
        #EXTINF:-1 tvg-id="noord1.nl" tvg-name="NL | Noord 1" tvg-logo="http://logo/n1.png" group-title="NL | Algemeen" tvg-chno="1",NL | Noord 1
        http://stream.example/live/1.ts
        #EXTINF:-1 tvg-id="" group-title="UK, Sport" catchup="append" catchup-days="7" catchup-source="?utc={utc}",UK: Sport, Arena
        http://stream.example/live/2.ts
        #EXTINF:-1,Plain channel
        #EXTGRP:Extra
        #EXTVLCOPT:http-user-agent=Something
        http://stream.example/live/3.m3u8
        #EXTINF:-1 tvg-id="noord1.nl" tvg-name="NL | Noord 1",NL | Noord 1
        http://stream.example/live/1-hd.ts
    """.trimIndent()

    @Test fun readsChannelsGroupsAndGuide() {
        val r = parse(sample)
        assertEquals(listOf("http://epg.example/a.xml.gz", "http://epg.example/b.xml"), r.epgUrls)
        assertEquals(4, r.channels.size)
        val a = r.channels[0]
        val b = r.channels[1]
        val c = r.channels[2]
        val d = r.channels[3]
        assertEquals("NL | Noord 1", a.name)
        assertEquals("NL | Algemeen", a.group)
        assertEquals("http://logo/n1.png", a.logo)
        assertEquals("noord1.nl", a.epgId)
        assertEquals(1, a.number)
        assertEquals("http://stream.example/live/1.ts", a.stream)
        // A comma inside a quoted attribute is not the start of the name; one after it is part of the name.
        assertEquals("UK, Sport", b.group)
        assertEquals("UK: Sport, Arena", b.name)
        assertEquals("Extra", c.group)
        assertEquals("http://stream.example/live/3.m3u8", c.stream)
        // Same id and name twice: both kept, with their own key.
        assertEquals("m:noord1.nl|NL | Noord 1", a.key)
        assertEquals("m:noord1.nl|NL | Noord 1#2", d.key)
    }

    @Test fun catchUpFromChannelOrHeader() {
        val (a, b, c) = parse(sample).channels
        assertEquals(CatchUp(3, "shift", ""), a.catchUp)          // header defaults
        assertEquals(CatchUp(7, "append", "?utc={utc}"), b.catchUp)
        assertEquals(CatchUp(3, "shift", ""), c.catchUp)
        val none = parse("#EXTM3U\n#EXTINF:-1,A\nhttp://x/a\n#EXTINF:-1 catchup=\"disabled\",B\nhttp://x/b\n").channels
        assertNull(none[0].catchUp)
        assertNull(none[1].catchUp)
        val tvgRec = parse("#EXTM3U\n#EXTINF:-1 tvg-rec=\"5\",A\nhttp://x/a\n").channels[0]
        assertEquals(CatchUp(5, "default", ""), tvgRec.catchUp)
    }

    @Test fun notAPlaylistOrEmpty() {
        try { parse("<html>Not found</html>"); fail() } catch (e: LoadException) { assertEquals(LoadException.Reason.NOT_A_PLAYLIST, e.reason) }
        try { parse("#EXTM3U\n"); fail() } catch (e: LoadException) { assertEquals(LoadException.Reason.EMPTY, e.reason) }
    }

    @Test fun gzipAndLargeListsAreQuick() {
        val text = buildString {
            append("#EXTM3U\n")
            for (i in 1..30_000) append("#EXTINF:-1 tvg-id=\"c$i\" tvg-logo=\"http://logo/$i.png\" group-title=\"G${i % 40}\",Channel $i\nhttp://s/$i.ts\n")
        }
        val gz = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(text.toByteArray()) } }.toByteArray()
        val start = System.nanoTime()
        val r = Http.ungzip(ByteArrayInputStream(gz)).bufferedReader().use { M3u.parse(it) }
        val ms = (System.nanoTime() - start) / 1_000_000
        assertEquals(30_000, r.channels.size)
        assertEquals("G0", r.channels.last().group)
        assertTrue("took $ms ms", ms < 3000)
    }

    @Test fun filmsAndSeriesAreSkipped() {
        val r = parse(
            """
            #EXTM3U
            #EXTINF:-1 group-title="NL",Noord 1
            http://line.example:80/tim/pw/101
            #EXTINF:-1 group-title="Films",Een film
            http://line.example:80/movie/tim/pw/5001.mkv
            #EXTINF:-1 group-title="Series",Een serie S01E01
            http://line.example:80/series/tim/pw/7001.mp4
            #EXTINF:-1 group-title="NL",Movie Channel
            http://line.example:80/live/tim/pw/102.ts
            """.trimIndent(),
        )
        assertEquals(listOf("Noord 1", "Movie Channel"), r.channels.map { it.name })
    }

    /** A channel without a name is called after its file: never with what follows the "?" (often the account). */
    @Test fun aNamelessChannelKeepsItsAccountPrivate() {
        val r = parse("#EXTM3U\n#EXTINF:-1,\nhttp://line.example/live/one.m3u8?username=tim&password=pw")
        assertEquals("one.m3u8", r.channels.single().name)
        assertFalse(r.channels.single().key.contains("pw"))
    }

    @Test fun plainStreamIsNotUnzipped() {
        assertEquals("#EXTM3U", Http.ungzip(ByteArrayInputStream("#EXTM3U\n".toByteArray())).bufferedReader().readLine())
    }
}
