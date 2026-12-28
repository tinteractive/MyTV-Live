// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.player

/**
 * Notices a picture that stands still while the stream plays on. A TV's video decoder can hang: the sound goes on, the
 * connection is fine and the player reports nothing, so only the count of pictures shown tells.
 */
class PictureWatch {
    private var shown = 0
    private var since = 0L

    /**
     * Asked every few seconds: [frames] shown since the stream started, [playing] whether a moving picture is expected
     * now. True once it has stood still for [LIMIT_MS]. Streams that never showed more than a few pictures (radio with
     * a cover) are left alone.
     */
    fun stopped(frames: Int, playing: Boolean, now: Long): Boolean {
        if (!playing || frames != shown) {
            shown = frames
            since = now
            return false
        }
        return frames >= MIN_FRAMES && now - since >= LIMIT_MS
    }

    companion object {
        const val LIMIT_MS = 8_000L
        const val CHECK_MS = 2_000L
        const val MIN_FRAMES = 100
    }
}
