// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import com.tinteractive.mytvlive.data.LoadException.Reason

/** Loads a playlist from its provider (blocking: call it off the main thread). */
object Loader {
    /** Xtream failures after which the playlist's own M3U link is tried (the server's API is off or different). */
    private val FALL_BACK = setOf(Reason.NOT_FOUND, Reason.NOT_A_PLAYLIST)

    fun load(p: Playlist, onProgress: (Int) -> Unit = {}): LoadResult = raw(p, onProgress).let { r ->
        // Headers some providers list as channels ("#### NL BASIS FHD ####") are not channels.
        r.copy(channels = r.channels.filterNot { Regions.isHeader(it.name) })
    }

    private fun raw(p: Playlist, onProgress: (Int) -> Unit): LoadResult = when (p.kind) {
        Playlist.Kind.XTREAM -> try {
            Xtream(p.server, p.user, p.password).load(onProgress)
        } catch (e: LoadException) {
            if (p.url.isEmpty() || e.reason !in FALL_BACK) throw e
            // The list itself rarely names its guide; the same server's xmltv.php usually has it (as other players do).
            m3u(p.url, onProgress).let { r -> if (r.epgUrls.isEmpty()) r.copy(epgUrls = listOf(Xtream(p.server, p.user, p.password).epgUrl)) else r }
        }
        Playlist.Kind.M3U -> m3u(p.url, onProgress)
        Playlist.Kind.DEMO -> Demo.load()
    }

    private fun m3u(url: String, onProgress: (Int) -> Unit) = Http.reading { Http.open(url).bufferedReader(Charsets.UTF_8).use { M3u.parse(it, onProgress) } }
}
