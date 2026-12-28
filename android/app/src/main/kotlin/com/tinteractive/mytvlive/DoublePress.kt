// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

/**
 * Tells a quick second press from a separate one. The first press does its own thing at once (nothing waits for a
 * second one); times are the key events' own, so a slow screen in between does not matter.
 */
class DoublePress(private val withinMs: Long) {
    private var firstAt: Long? = null

    fun first(at: Long) { firstAt = at }

    /** Whether [at] is the second of two quick presses. Either way the first one is used up. */
    fun isSecond(at: Long): Boolean {
        val first = firstAt ?: return false
        firstAt = null
        return at - first in 0..withinMs
    }
}
