// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import com.tinteractive.mytvlive.AppState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
