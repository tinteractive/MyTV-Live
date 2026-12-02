// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UpdatesTest {
    private val sha = "a".repeat(64)

    private fun manifest(apk: String = "MyTVLive-2026.12.1.apk", version: String = "2026.12.1", sha256: String = sha, size: Long = 5_000_000) =
        JSONObject().put("version", version).put("code", 2026120001L).put("apk", apk).put("size", size).put("sha256", sha256)
            .put("notes", JSONObject().put("en", "Guide grid").put("nl", "Tv-gids als raster"))

    @Test fun readsTheReleaseFromThisRepository() {
        val r = Updates.parseManifest("owner/mytv-live", manifest(), 2026110001L, "nl")
        assertEquals("2026.12.1", r.version)
        assertEquals("https://github.com/owner/mytv-live/releases/download/v2026.12.1/MyTVLive-2026.12.1.apk", r.apkUrl)
        assertEquals("Tv-gids als raster", r.notes)
        // An unknown language falls back to English; nothing new for a version already installed.
        assertEquals("Guide grid", Updates.parseManifest("owner/mytv-live", manifest(), 2026110001L, "sv").notes)
        assertEquals("", Updates.parseManifest("owner/mytv-live", manifest(), 2026120001L, "nl").notes)
    }

    @Test fun refusesWhatCouldPointElsewhereOrIsIncomplete() {
        assertThrows(IllegalArgumentException::class.java) { Updates.parseManifest("o/r", manifest(apk = "../evil.apk"), 1, "en") }
        assertThrows(IllegalArgumentException::class.java) { Updates.parseManifest("o/r", manifest(apk = "https://x.y/a.apk"), 1, "en") }
        assertThrows(IllegalArgumentException::class.java) { Updates.parseManifest("o/r", manifest(sha256 = "abc"), 1, "en") }
        assertThrows(IllegalArgumentException::class.java) { Updates.parseManifest("o/r", manifest(size = 0), 1, "en") }
        assertThrows(IllegalArgumentException::class.java) { Updates.parseManifest("o/r", manifest(version = "1.0"), 1, "en") }
    }
}
