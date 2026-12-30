// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.tinteractive.mytvlive.quietly
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Channel logos: fetched once, scaled down to what a row needs (light on the TV's memory), kept on disk for the next
 * start and in memory while in use. A logo that cannot be fetched is not tried again during this run.
 */
class Logos(context: Context) {
    private val dir = File(context.cacheDir, "logos").apply { mkdirs() }
    private val memory = object : LruCache<String, Bitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val failed = HashSet<String>()
    private val dark = HashSet<String>()

    /** The logo is dark (dark letters on a transparent background): it needs a light tile behind it. */
    fun isDark(url: String): Boolean = synchronized(dark) { url in dark }
    private val network = Semaphore(PARALLEL)

    fun cached(url: String): Bitmap? = memory.get(url)

    suspend fun load(url: String): Bitmap? {
        if (url.isBlank()) return null
        memory.get(url)?.let { return it }
        if (synchronized(failed) { url in failed }) return null
        return withContext(Dispatchers.IO) {
            val file = File(dir, hash(url))
            val bytes = if (file.isFile) file.readBytes() else network.withPermit {
                runCatching { Http.open(url, CONNECT_MS, READ_MS).use { it.readBytes() } }.getOrNull()?.also { b -> quietly { file.writeBytes(b) } }
            }
            val bmp = bytes?.let(::decode)
            if (bmp == null) {
                synchronized(failed) { failed += url }
            } else {
                if (darkLogo(bmp)) synchronized(dark) { dark += url }
                // To the graphics chip already, not in the frame its row is first drawn.
                bmp.prepareToDraw()
                memory.put(url, bmp)
            }
            bmp
        }
    }

    /** Decoded at most [MAX_SIDE] pixels on its longest side. */
    private fun decode(b: ByteArray): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val scale = MAX_SIDE.toFloat() / maxOf(bmp.width, bmp.height)
        return if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true) else bmp
    }

    /** Mostly dark visible pixels on a mostly transparent picture (a logo with its own background is left alone). */
    private fun darkLogo(b: Bitmap): Boolean = runCatching {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        var seen = 0
        var light = 0.0
        for (c in px) {
            if (c ushr 24 < HALF) continue
            seen++
            light += (0.299 * (c shr 16 and 255) + 0.587 * (c shr 8 and 255) + 0.114 * (c and 255)) / 255.0
        }
        seen > 0 && seen < px.size * OWN_BACKGROUND && light / seen < DARK
    }.getOrDefault(false)

    private fun hash(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val MEMORY_BYTES = 12 * 1024 * 1024
        const val MAX_SIDE = 160
        const val PARALLEL = 4
        const val HALF = 128
        /** More visible pixels than this share: the logo has its own background. */
        const val OWN_BACKGROUND = 0.92
        /** Average lightness (0–1) below this: a dark or grey logo, too little contrast on the dark tile. */
        const val DARK = 0.55
        const val CONNECT_MS = 5_000
        const val READ_MS = 8_000
    }
}
