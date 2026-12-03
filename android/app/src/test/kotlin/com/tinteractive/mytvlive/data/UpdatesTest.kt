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

    @Test fun listsTheNotesOfEveryNewerVersion() {
        fun note(tag: String, en: String, nl: String? = null) = JSONObject().put("tag", tag).put("en", en).apply { if (nl != null) put("nl", nl) }
        fun release(version: String, vararg notes: JSONObject) = JSONObject().put("version", version).put("date", "2026-12-03").put("notes", org.json.JSONArray(notes.toList()))
        val json = manifest(version = "2026.12.3").put("releases", org.json.JSONArray(listOf(
            release("2026.12.3", note("new", "Card", "Kaart"), note("odd", "Other")),
            release("2026.12.2", note("fixed", "Fix", "Opgelost")),
            release("2026.12.1", note("new", "First")),
            release("nonsense", note("new", "x")),
        )))
        val r = Updates.parseManifest("o/r", json, 2026120001L, "nl")
        val versions = org.json.JSONArray(r.history)
        // Only what is newer than the installed version, newest first, in the viewer's language (else English).
        assertEquals(2, versions.length())
        assertEquals("2026.12.3", versions.getJSONObject(0).getString("version"))
        val first = versions.getJSONObject(0).getJSONArray("notes")
        assertEquals("Kaart", first.getJSONObject(0).getString("text"))
        assertEquals("new", first.getJSONObject(0).getString("tag"))
        // An unknown tag is shown as "improved"; a note without this language in English.
        assertEquals("improved", first.getJSONObject(1).getString("tag"))
        assertEquals("Other", first.getJSONObject(1).getString("text"))
        assertEquals("fixed", versions.getJSONObject(1).getJSONArray("notes").getJSONObject(0).getString("tag"))
    }

    @Test fun anUpdateFileWithoutTheListStillShowsItsNotes() {
        val versions = org.json.JSONArray(Updates.parseManifest("o/r", manifest(), 2026110001L, "nl").history)
        assertEquals(1, versions.length())
        assertEquals("Tv-gids als raster", versions.getJSONObject(0).getJSONArray("notes").getJSONObject(0).getString("text"))
        assertEquals("[]", Updates.parseManifest("o/r", manifest(), 2026120001L, "nl").history)
    }

    @Test fun aNewMonthStartsAtBuildZeroAndIsStillNewer() {
        assertEquals(2027010000L, Updates.codeOf("2027.01.0"))
        assertEquals(true, Updates.codeOf("2027.01.0")!! > Updates.codeOf("2026.12.9")!!)
        assertEquals(true, Updates.codeOf("2027.02.0")!! > Updates.codeOf("2027.01.14")!!)
        assertEquals("2027.01.0", Updates.parseManifest("o/r", manifest(version = "2027.01.0"), 1, "en").version)
    }

    @Test fun refusesWhatCouldPointElsewhereOrIsIncomplete() {
        assertThrows(IllegalArgumentException::class.java) { Updates.parseManifest("o/r", manifest(apk = "../evil.apk"), 1, "en") }
        assertThrows(IllegalArgumentException::class.java) { Updates.parseManifest("o/r", manifest(apk = "https://x.y/a.apk"), 1, "en") }
        assertThrows(IllegalArgumentException::class.java) { Updates.parseManifest("o/r", manifest(sha256 = "abc"), 1, "en") }
        assertThrows(IllegalArgumentException::class.java) { Updates.parseManifest("o/r", manifest(size = 0), 1, "en") }
        assertThrows(IllegalArgumentException::class.java) { Updates.parseManifest("o/r", manifest(version = "1.0"), 1, "en") }
    }
}
