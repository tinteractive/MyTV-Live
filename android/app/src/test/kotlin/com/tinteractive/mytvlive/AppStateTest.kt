// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import com.tinteractive.mytvlive.data.Playlist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStateTest {
    @Test fun aServerMustHaveARealHost() {
        assertTrue(AppState.looksLikeServer("iptv.example:8080"))
        assertTrue(AppState.looksLikeServer("http://192.0.2.5:25461"))
        assertTrue(AppState.looksLikeServer("https://iptv.example/player_api.php?username=a&password=b"))
        assertFalse(AppState.looksLikeServer(""))
        assertFalse(AppState.looksLikeServer("http://"))
        assertFalse(AppState.looksLikeServer("iptv"))
        assertFalse(AppState.looksLikeServer("ftp://iptv.example"))
    }

    @Test fun aLinkMustBeComplete() {
        assertTrue(AppState.looksLikeLink("http://iptv.example/get.php?username=a&password=b&type=m3u_plus"))
        assertTrue(AppState.looksLikeLink("iptv.example/list.m3u"))
        assertFalse(AppState.looksLikeLink("http://iptv"))
        assertFalse(AppState.looksLikeLink("http://iptv.example/my list.m3u"))
        assertFalse(AppState.looksLikeLink(""))
    }

    @Test fun anXtreamLinkIsLoadedTheXtreamWay() {
        val m3u = Playlist("1", "line.example", Playlist.Kind.M3U, url = "http://line.example:80/get.php?username=tim&password=p%26w&type=m3u_plus&output=ts")
        val x = AppState.upgrade(m3u)
        assertEquals(Playlist.Kind.XTREAM, x.kind)
        assertEquals("http://line.example:80", x.server)
        assertEquals("tim", x.user)
        assertEquals("p&w", x.password)
        assertEquals(m3u.url, x.url)          // kept as a fallback
        assertEquals("1", x.id)
        // A plain list, or one without credentials, stays an M3U list.
        val plain = Playlist("2", "x", Playlist.Kind.M3U, url = "http://lists.example/nl.m3u")
        assertSame(plain, AppState.upgrade(plain))
        val noLogin = Playlist("3", "x", Playlist.Kind.M3U, url = "http://line.example/get.php?type=m3u")
        assertSame(noLogin, AppState.upgrade(noLogin))
    }
}
