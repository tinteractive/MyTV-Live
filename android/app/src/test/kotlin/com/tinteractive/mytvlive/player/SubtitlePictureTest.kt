// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitlePictureTest {
    private fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b
    private fun alpha(c: Int) = c ushr 24 and 255
    private fun grey(c: Int) = c and 255

    @Test fun lightTextBecomesWhite() {
        // DVB's yellow and cyan text: white, opaque.
        listOf(argb(255, 255, 255, 0), argb(255, 0, 255, 255), argb(255, 240, 240, 240)).forEach { c ->
            val p = SubtitlePicture.pixel(c)
            assertEquals(255, grey(p))
            assertTrue(alpha(p) > 240)
        }
    }

    @Test fun darkRimBecomesSoftBlack() {
        val p = SubtitlePicture.pixel(argb(255, 10, 10, 10))
        assertEquals(0, grey(p))
        assertTrue(alpha(p) in 160..200)
    }

    @Test fun transparentStaysTransparent() {
        assertEquals(0, SubtitlePicture.pixel(0))
        assertEquals(0, SubtitlePicture.pixel(argb(0, 255, 255, 255)))
    }

    /** A picture of [h] rows with ink in the given columns (by run: start until end). */
    private fun picture(w: Int, h: Int, inked: List<IntRange>): IntArray {
        val px = IntArray(w * h)
        for (r in inked) for (x in r) for (y in 0 until h) px[y * w + x] = argb(255, 255, 255, 255)
        return px
    }

    @Test fun gridSpacingIsTightened() {
        // 40 rows high; letters 6 wide in cells of 20 (gaps of 14), one word space of 34.
        val letters = listOf(10 until 16, 30 until 36, 50 until 56, 90 until 96, 110 until 116)
        val (out, w) = SubtitlePicture.tightenColumns(picture(130, 40, letters), 130, 40)
        // 5 letters of 6, 3 letter gaps of 2, one word gap of 8, margins of 2 on each side.
        assertEquals(30 + 3 * 2 + 8 + 4, w)
        assertEquals(argb(255, 255, 255, 255), out[2])
        assertEquals(0, out[1])
    }

    @Test fun ordinarySpacingStaysAsItIs() {
        // Gaps of 2 in a picture 40 high: ordinary letter spacing.
        val letters = listOf(10 until 16, 18 until 24, 26 until 32, 34 until 40, 50 until 56)
        val px = picture(70, 40, letters)
        val (out, w) = SubtitlePicture.tightenColumns(px, 70, 40)
        assertEquals(70, w)
        assertTrue(out === px)
    }

    @Test fun lettersGetAThinEdgeOfTheirOwn() {
        // One white column in a black (rim) field: the rim is dropped, a thin edge appears beside the letter.
        val w = 21
        val h = 25
        val px = IntArray(w * h) { argb(255, 0, 0, 0) }
        for (y in 0 until h) px[y * w + 10] = argb(255, 255, 255, 255)
        val out = SubtitlePicture.outline(px, w, h)
        assertEquals(255, alpha(out[10]))
        assertEquals(255, grey(out[10]))
        assertEquals(0, grey(out[11]))
        assertTrue(alpha(out[11]) in 220..245)
        assertEquals(0, out[0])
    }

    @Test fun halfwayPixelsAreGreyAndHalfSeen() {
        // A smoothed edge pixel between text and rim: in between, not a hard step.
        val p = SubtitlePicture.pixel(argb(255, 105, 105, 105))
        assertTrue(grey(p) in 1..254)
    }
}
