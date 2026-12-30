// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import android.os.SystemClock
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.focus.FocusRequester
import com.tinteractive.mytvlive.quietly
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * The row the keys are on in a long list. Up and Down are counted here, and the list and the focus follow: left to
 * itself, a held key outruns the list (rows are made as they scroll in), so the focus stutters, runs out of view or
 * stops where no row is ready yet. Nothing here is drawn from, so a step redraws only the two rows it touches.
 */
internal class RowKeys(private val list: LazyListState) {
    /** The index of the row the keys are on; -1 = none yet. */
    var at = -1
    /** The row that has the focus (told by the rows themselves), to know whether a request for it arrived. */
    var focused: Any? = null
        private set
    private val handles = HashMap<Any, FocusRequester>()
    private val steps = Channel<Unit>(Channel.CONFLATED)
    /** The focus still has to catch up with [at]. */
    private var behind = false
    private var lastStep = 0L
    /** The last step came right after the one before it: a held key, or quick presses. */
    private var quick = false

    /** One focus handle per row, so the focus can return to it. */
    fun handle(key: Any): FocusRequester = handles.getOrPut(key) { FocusRequester() }

    fun onFocus(key: Any, index: Int, has: Boolean) {
        if (has) {
            focused = key
            if (!behind) at = index
        } else if (focused == key) {
            focused = null
        }
    }

    fun moveTo(index: Int) {
        val now = SystemClock.uptimeMillis()
        quick = now - lastStep < QUICK_MS
        lastStep = now
        at = index
        behind = true
        steps.trySend(Unit)
    }

    /** Asks for the focus once; true when the row has it. */
    fun tryFocus(key: Any): Boolean {
        quietly { handle(key).requestFocus() }
        return focused == key
    }

    /**
     * Puts the focus on a row: asked again for a few frames, because a row that just scrolled into view is not there
     * yet on a slow TV (asking once left the focus nowhere, and no key but Back worked).
     */
    suspend fun focus(key: Any): Boolean {
        repeat(FOCUS_TRIES) {
            if (tryFocus(key)) return true
            awaitFrame()
        }
        return focused == key
    }

    /** Runs as long as the list is open: after each step the list scrolls and the focus follows, then [arrived] (given up at the next step). */
    suspend fun follow(keyAt: (Int) -> Any?, arrived: suspend (quick: Boolean) -> Unit = {}) {
        steps.receiveAsFlow().collectLatest {
            list.keepInView(at)
            keyAt(at)?.let { focus(it) }
            behind = false
            arrived(quick)
        }
    }

    private companion object {
        const val QUICK_MS = 300L
    }
}
