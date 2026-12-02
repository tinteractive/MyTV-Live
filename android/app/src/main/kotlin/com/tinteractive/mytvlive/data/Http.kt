// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import com.tinteractive.mytvlive.data.LoadException.Reason
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * Plain HTTP for playlists and guides: redirects (also http ↔ https), gzip by header or by content (`.m3u.gz`),
 * and failures as [LoadException]. Never log a full address: it usually holds the user name and password; use [host].
 */
object Http {
    var userAgent = "MyTVLive (Android TV)"
    private const val MAX_REDIRECTS = 5
    private const val BUFFER = 64 * 1024

    fun open(url: String, connectTimeoutMs: Int = 15_000, readTimeoutMs: Int = 60_000): InputStream {
        var target = url
        repeat(MAX_REDIRECTS + 1) {
            val c = try {
                URL(target).openConnection() as HttpURLConnection
            } catch (e: MalformedURLException) {
                throw LoadException(Reason.NOT_FOUND, e)
            } catch (e: ClassCastException) {
                throw LoadException(Reason.NOT_FOUND, e)   // not http(s)
            }
            c.connectTimeout = connectTimeoutMs
            c.readTimeout = readTimeoutMs
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", userAgent)
            val code = try { c.responseCode } catch (e: IOException) { c.disconnect(); throw LoadException(Reason.NO_CONNECTION, e) }
            when (code) {
                in 300..399 -> {
                    val location = c.getHeaderField("Location")
                    c.disconnect()
                    target = try {
                        URL(URL(target), location ?: throw LoadException(Reason.NOT_FOUND)).toString()
                    } catch (e: MalformedURLException) {
                        throw LoadException(Reason.NOT_FOUND, e)
                    }
                }
                401, 403 -> { c.disconnect(); throw LoadException(Reason.LOGIN) }
                in 200..299 -> return try {
                    ungzip(BufferedInputStream(c.inputStream, BUFFER))
                } catch (e: IOException) {
                    c.disconnect(); throw LoadException(Reason.NO_CONNECTION, e)
                }
                else -> { c.disconnect(); throw LoadException(Reason.NOT_FOUND) }
            }
        }
        throw LoadException(Reason.NOT_FOUND)
    }

    /** The whole answer as text (small answers only); a broken connection while reading is NO_CONNECTION. */
    fun text(url: String): String = reading { open(url).use { it.readBytes().toString(Charsets.UTF_8) } }

    /** Runs a read: a connection that breaks or times out half-way is a [LoadException] like one that never came. */
    fun <T> reading(block: () -> T): T = try {
        block()
    } catch (e: java.io.IOException) {
        throw LoadException(Reason.NO_CONNECTION, e)
    }

    /** The stream itself, or a gzip reader when the content starts with gzip's magic bytes. */
    fun ungzip(input: InputStream): InputStream {
        val b = input as? BufferedInputStream ?: BufferedInputStream(input, BUFFER)
        b.mark(2)
        val first = b.read()
        val second = b.read()
        b.reset()
        return if (first == 0x1f && second == 0x8b) BufferedInputStream(GZIPInputStream(b, BUFFER), BUFFER) else b
    }

    /** Only the host of an address, for logs. */
    fun host(url: String): String = runCatching { URL(url).host }.getOrNull().orEmpty().ifEmpty { "?" }
}
