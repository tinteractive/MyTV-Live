// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tinteractive.mytvlive.data.Later
import com.tinteractive.mytvlive.data.Lineup
import com.tinteractive.mytvlive.data.Prefs
import com.tinteractive.mytvlive.data.Programme
import com.tinteractive.mytvlive.data.Saved

/** The programmes kept to watch later, as the screens see them ([Later] has the rules). */
class WatchLater(private val prefs: Prefs) {
    var list by mutableStateOf(Later.read(prefs.later))
        private set

    fun has(e: Lineup.Entry, p: Programme): Boolean = list.any { it.isOf(e.id, p.start) }

    fun toggle(e: Lineup.Entry, p: Programme) = keep(Later.toggle(list, e.id, p))

    /** [p] on [e] was watched to the end. */
    fun watched(e: Lineup.Entry, p: Programme) = keep(list.filterNot { it.isOf(e.id, p.start) })

    fun tidy(now: Long, days: (String) -> Int?) = keep(Later.tidy(list, now, days))

    fun moved(programmes: (String) -> List<Programme>) = keep(Later.moved(list, programmes))

    private fun keep(now: List<Saved>) {
        if (now == list) return
        list = now
        prefs.later = Later.write(now)
    }
}
