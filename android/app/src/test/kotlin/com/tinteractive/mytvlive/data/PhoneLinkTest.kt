// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import com.tinteractive.mytvlive.AppState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class PhoneLinkTest {
    @Test fun readsTheFormFromThePhone() {
        assertEquals(
            PhoneLink.Submission(Playlist.Kind.XTREAM, "iptv.example:8080", "tim", " p w ", ""),
            PhoneLink.parse("""{"kind":"xtream","server":" iptv.example:8080 ","user":"tim","password":" p w ","url":""}"""),
        )
        assertEquals(Playlist.Kind.M3U, PhoneLink.parse("""{"kind":"m3u","url":"http://x/list.m3u"}""")?.kind)
        assertNull(PhoneLink.parse("""{"kind":"other"}"""))
        assertNull(PhoneLink.parse("not json"))
    }

    /** The real server, on this computer's own network address (skipped where there is none). */
    @Test fun keepsAndRestoresAFile() {
        var restored: String? = null
        val l = PhoneLink(
            page = { "" },
            onLocked = {},
            organise = object : PhoneLink.Organise {
                override fun data() = "{}"
                override fun save(json: String) = false
                override fun backup() = """{"app":"MyTV Live"}"""
                override fun restore(json: String) = json.startsWith("{").also { if (it) restored = json }
            },
        )
        assumeTrue(l.start())
        try {
            fun open(path: String, body: String? = null) =
                (java.net.URL("http://${l.address(true)}$path").openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 5_000; readTimeout = 5_000
                    if (body != null) { doOutput = true; outputStream.use { it.write(body.toByteArray()) } }
                }
            assertEquals(403, open("/${Backup.FILE_NAME}?pin=0000").responseCode)
            val file = open("/${Backup.FILE_NAME}?pin=${l.pin}")
            assertEquals("attachment; filename=\"mytv-live.json\"", file.getHeaderField("Content-Disposition"))
            assertEquals("""{"app":"MyTV Live"}""", file.inputStream.bufferedReader().readText())
            assertEquals(403, open("/organise/restore?pin=0000", "{}").responseCode)
            assertNull(restored)
            assertEquals(400, open("/organise/restore?pin=${l.pin}", "no file").responseCode)
            assertEquals(200, open("/organise/restore?pin=${l.pin}", "{\"é\":1}").responseCode)
            assertEquals("{\"é\":1}", restored)
        } finally {
            l.stop()
        }
    }

    @Test fun credentialsFromAProviderLink() {
        assertEquals("tim" to "p&w", AppState.credentialsIn("http://iptv.example:8080/get.php?username=tim&password=p%26w&type=m3u_plus"))
        assertNull(AppState.credentialsIn("http://iptv.example:8080"))
    }

    @Test fun pageEscapesTexts() {
        val t = PhonePage.KEYS.associateWith { "x" } + ("phone_page_title" to "<b>\"Hi\"</b>") + ("phone_sent" to "</script>")
        val html = PhonePage.html(t, "nl")
        assertTrue(html.contains("&lt;b&gt;&quot;Hi&quot;&lt;/b&gt;"))
        assertFalse(html.contains("<b>\"Hi\"</b>"))
        assertFalse(html.contains("\"</script>\""))      // a text cannot end the script early
        assertTrue(html.contains("lang=\"nl\""))
    }
}
