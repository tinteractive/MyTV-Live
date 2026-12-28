// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

/** Runs [block] and lets a failure go: for tidying up and asking for focus, where nothing can be done about one. */
internal inline fun quietly(block: () -> Unit) {
    val _ = runCatching(block)
}
