// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.player

import android.graphics.Bitmap

/**
 * The broadcaster's picture subtitles (DVB) made legible and smooth: the small SD picture (often 704 × 42) is scaled
 * up smoothly to the size it is shown at, then its letters are made crisp again. Light pixels become white text,
 * dark ones a soft black edge, the rest transparent: smooth white letters with a dark rim instead of enlarged, coloured
 * blocks.
 */
object SubtitlePicture {
    /** [src] at [width] × [height] pixels, crisp white with a dark edge. Takes some milliseconds: not on the main thread. */
    fun crisp(src: Bitmap, width: Int, height: Int): Bitmap {
        val w = width.coerceIn(1, MAX_W)
        val h = height.coerceIn(1, MAX_H)
        val up = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        up.getPixels(px, 0, w, 0, 0, w, h)
        if (up !== src) up.recycle()
        return Bitmap.createBitmap(outline(px, w, h), w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * The letters only (the channel's own thick black rim dropped), white, with a thin soft dark edge of our own around
     * them: the look of subtitles drawn as text. Pure, unit tested.
     */
    fun outline(px: IntArray, w: Int, h: Int): IntArray {
        val text = FloatArray(px.size) { i -> textAlpha(px[i]) }
        // The edge: the letters grown by a few pixels (a max filter, rows then columns).
        val r = maxOf(1, (h * EDGE_RADIUS).toInt())
        val rows = FloatArray(px.size)
        for (y in 0 until h) for (x in 0 until w) {
            var m = 0f
            for (dx in -r..r) { val xx = x + dx; if (xx in 0 until w) m = maxOf(m, text[y * w + xx]) }
            rows[y * w + x] = m
        }
        val out = IntArray(px.size)
        for (y in 0 until h) for (x in 0 until w) {
            var m = 0f
            for (dy in -r..r) { val yy = y + dy; if (yy in 0 until h) m = maxOf(m, rows[yy * w + x]) }
            val t = text[y * w + x]
            val edge = m * OUTLINE_STRENGTH
            val alpha = t + edge * (1f - t)
            if (alpha <= 0f) continue
            val v = (BYTE * t / alpha).toInt().coerceIn(0, BYTE)
            out[y * w + x] = ((alpha * BYTE).toInt() shl ALPHA_SHIFT) or (v shl RED_SHIFT) or (v shl GREEN_SHIFT) or v
        }
        return out
    }

    /** How much of a pixel is letter (light and opaque), 0–1. */
    private fun textAlpha(c: Int): Float {
        val a = (c ushr ALPHA_SHIFT and BYTE) / FULL
        if (a <= 0f) return 0f
        val lum = (LUM_R * (c shr RED_SHIFT and BYTE) + LUM_G * (c shr GREEN_SHIFT and BYTE) + LUM_B * (c and BYTE)) / FULL
        return a * smooth(TEXT_FROM, TEXT_TO, lum)
    }

    /**
     * Some channels (SBS) send teletext-style subtitles: every letter in a cell of the same width, so an "i" stands far
     * from its neighbours. When the gaps between letters show such a grid, they are brought back to normal letter and
     * word spacing; pictures with ordinary spacing (NPO) come back unchanged.
     */
    fun tighten(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val (out, nw) = tightenColumns(px, w, h)
        return if (nw == w) src else Bitmap.createBitmap(out, nw, h, Bitmap.Config.ARGB_8888)
    }

    /** [tighten] on the pixels: the new pixels and width (the same array and width when nothing changes). Pure, tested. */
    fun tightenColumns(px: IntArray, w: Int, h: Int): Pair<IntArray, Int> {
        // Columns with letter pixels (light ones: the channel's dark rim around letters is not a letter).
        val ink = BooleanArray(w) { x -> (0 until h).any { y -> textAlpha(px[y * w + x]) > INK_TEXT } }
        val first = ink.indexOfFirst { it }
        val last = ink.indexOfLast { it }
        if (first < 0) return px to w
        // The empty runs between the letters.
        val gaps = ArrayList<IntRange>()
        var x = first
        while (x <= last) {
            if (!ink[x]) {
                val start = x
                while (x <= last && !ink[x]) x++
                gaps += start until x
            } else {
                x++
            }
        }
        if (gaps.size < MIN_GAPS) return px to w
        val lengths = gaps.map { it.last - it.first + 1 }.sorted()
        val median = lengths[lengths.size / 2]
        // Ordinary letter spacing: leave the picture as the channel made it.
        if (median < h * GRID_GAP) return px to w
        val wordGap = median * WORD_TIMES
        val letter = maxOf(1, (h * LETTER_GAP).toInt())
        val word = maxOf(letter + 2, (h * WORD_GAP).toInt())
        // The columns kept: the letters, with a new gap between them, and a little margin left and right.
        val keep = ArrayList<Int>(w)
        repeat(letter) { keep += -1 }
        var g = 0
        x = first
        while (x <= last) {
            if (g < gaps.size && x == gaps[g].first) {
                val len = gaps[g].last - gaps[g].first + 1
                repeat(if (len >= wordGap) word else letter) { keep += -1 }
                x = gaps[g].last + 1
                g++
            } else {
                keep += x
                x++
            }
        }
        repeat(letter) { keep += -1 }
        val nw = keep.size
        val out = IntArray(nw * h)
        for (y in 0 until h) for (i in 0 until nw) {
            val c = keep[i]
            out[y * nw + i] = if (c < 0) 0 else px[y * w + c]
        }
        return out to nw
    }

    /** One pixel (non-premultiplied ARGB): its lightness decides text (white) or edge (black). Pure, unit tested. */
    fun pixel(c: Int): Int {
        val a = (c ushr ALPHA_SHIFT and BYTE) / FULL
        if (a <= 0f) return 0
        val lum = (LUM_R * (c shr RED_SHIFT and BYTE) + LUM_G * (c shr GREEN_SHIFT and BYTE) + LUM_B * (c and BYTE)) / FULL
        val text = a * smooth(TEXT_FROM, TEXT_TO, lum)
        val edge = a * (1f - smooth(EDGE_FROM, EDGE_TO, lum)) * EDGE_STRENGTH
        val alpha = maxOf(text, edge)
        if (alpha <= 0f) return 0
        val v = (BYTE * text / (text + edge)).toInt().coerceIn(0, BYTE)
        return ((alpha * BYTE).toInt() shl ALPHA_SHIFT) or (v shl RED_SHIFT) or (v shl GREEN_SHIFT) or v
    }

    private fun smooth(from: Float, to: Float, x: Float): Float {
        val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private const val MAX_W = 3840
    /** A column with a pixel at least this much letter holds part of a letter. */
    private const val INK_TEXT = 0.4f
    /** Our own edge around the letters: its width (share of the height) and darkness. */
    private const val EDGE_RADIUS = 0.05f
    /** Dark enough to read white letters on a white picture. */
    private const val OUTLINE_STRENGTH = 0.92f
    private const val MIN_GAPS = 3
    /** A typical gap between letters this wide (share of the picture's height) means a fixed grid. */
    private const val GRID_GAP = 0.10f
    /** A gap counts as a word space from this many times the typical gap between letters. */
    private const val WORD_TIMES = 1.6f
    /** The new spacing, as a share of the picture's height. */
    private const val LETTER_GAP = 0.06f
    private const val WORD_GAP = 0.20f
    private const val MAX_H = 1080
    private const val BYTE = 255
    private const val FULL = 255f
    private const val ALPHA_SHIFT = 24
    private const val RED_SHIFT = 16
    private const val GREEN_SHIFT = 8
    private const val LUM_R = 0.299f
    private const val LUM_G = 0.587f
    private const val LUM_B = 0.114f
    /** Lighter than this (0–1) is text; darker than the edge range is the rim; in between it fades. */
    private const val TEXT_FROM = 0.40f
    private const val TEXT_TO = 0.58f
    private const val EDGE_FROM = 0.22f
    private const val EDGE_TO = 0.42f
    private const val EDGE_STRENGTH = 0.7f
}
