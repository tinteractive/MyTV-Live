// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import android.util.Log
import com.tinteractive.mytvlive.quietly
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import kotlin.concurrent.thread

/**
 * A small web page on the home network, so a subscription can be typed on a phone instead of with the remote (same
 * approach as MyTV's photo inbox), or the channels organised. Only while adding a subscription or while the Organise
 * screen is open. Protection: a one-time 4-digit code (in the QR code), 5 wrong codes close it, only the TV's
 * home-network address, a Host check, limited bodies, one connection at a time. Nothing is logged except what
 * happened (never the values).
 */
class PhoneLink(
    private val page: () -> String,
    private val onLocked: () -> Unit,
    /** A filled-in form from the phone; called on the server thread. */
    private val onSubmit: (Submission) -> Unit = {},
    /** How loading goes, for the phone: phase (idle, loading, ready, failed), title and text. */
    private val status: () -> Triple<String, String, String> = { Triple("idle", "", "") },
    /** Organising instead of adding a subscription. */
    private val organise: Organise? = null,
) {
    data class Submission(val kind: Playlist.Kind, val server: String, val user: String, val password: String, val url: String)

    /** The channels for the phone (JSON), and the phone's new arrangement (true when taken over). Server thread. */
    interface Organise {
        fun data(): String
        fun save(json: String): Boolean
        /** Everything arranged, as a file for the phone ([Backup]), and putting such a file back (false = not one). */
        fun backup(): String
        fun restore(json: String): Boolean
    }

    val pin = (1000 + SecureRandom().nextInt(9000)).toString()
    @Volatile private var server: ServerSocket? = null
    @Volatile private var client: Socket? = null
    private var host = ""
    private var wrongPins = 0

    /** Starts serving; false without a home-network address (then there is no QR code). */
    fun start(): Boolean = runCatching {
        val here = InetAddress.getByName(address() ?: return@runCatching false)
        val s = runCatching { ServerSocket(PORT, BACKLOG, here) }.getOrElse { ServerSocket(0, BACKLOG, here) }
        server = s
        host = here.hostAddress.orEmpty() + ":" + s.localPort
        thread(name = "phone-link", isDaemon = true) {
            while (!s.isClosed) {
                val sock = runCatching { s.accept() }.getOrNull() ?: break
                client = sock
                runCatching { sock.use { handle(it) } }.onFailure { Log.w(TAG, "phone link: ${it.javaClass.simpleName}") }
                client = null
            }
        }
        true
    }.getOrDefault(false)

    fun stop() { quietly { server?.close() }; quietly { client?.close() }; server = null }

    /** "address:port" for typing by hand, or null when not running. */
    fun address(withPort: Boolean): String? = host.takeIf { it.isNotEmpty() && server != null }?.let { if (withPort) it else it.substringBefore(':') }

    fun url(): String? = address(true)?.let { "http://$it/?pin=$pin" }

    private fun handle(sock: Socket) {
        sock.soTimeout = READ_TIMEOUT_MS
        val inp = BufferedInputStream(sock.getInputStream())
        val head = readHead(inp, System.currentTimeMillis() + HEAD_TIMEOUT_MS) ?: return
        val lines = head.split("\r\n")
        val parts = lines[0].split(' ')
        val method = parts.getOrNull(0).orEmpty()
        val target = parts.getOrNull(1) ?: "/"
        val headers = lines.drop(1).mapNotNull { l ->
            l.indexOf(':').takeIf { it > 0 }?.let { l.substring(0, it).trim().lowercase() to l.substring(it + 1).trim() }
        }.toMap()
        val path = target.substringBefore('?')
        val query = target.substringAfter('?', "").split('&').mapNotNull { p ->
            p.indexOf('=').takeIf { it > 0 }?.let { URLDecoder.decode(p.substring(0, it), "UTF-8") to URLDecoder.decode(p.substring(it + 1), "UTF-8") }
        }.toMap()
        val out = sock.getOutputStream()
        // Only requests for this address: a web page elsewhere cannot reach the TV by another name.
        if (headers["host"] != host) return reply(out, BAD_REQUEST, "text/plain", "")
        when {
            method == "GET" && path == "/" -> reply(out, OK, "text/html; charset=utf-8", page())
            method == "GET" && path == "/status" -> {
                if (!pinOk(query["pin"], out)) return
                val (phase, title, text) = status()
                reply(out, OK, "application/json", JSONObject().put("phase", phase).put("title", title).put("text", text).toString())
            }
            method == "POST" && path == "/submit" && organise == null -> {
                if (!pinOk(query["pin"], out)) return
                val body = readBody(inp, headers, MAX_BODY, out) ?: return
                val sub = parse(body) ?: return reply(out, BAD_REQUEST, "text/plain", "")
                Log.i(TAG, "phone link: ${sub.kind} received")
                onSubmit(sub)
                reply(out, OK, "application/json", "{}")
            }
            method == "GET" && path == "/organise/data" && organise != null -> {
                if (!pinOk(query["pin"], out)) return
                reply(out, OK, "application/json; charset=utf-8", organise.data())
            }
            method == "POST" && path == "/organise/save" && organise != null -> {
                if (!pinOk(query["pin"], out)) return
                val body = readBody(inp, headers, MAX_ORGANISE_BODY, out) ?: return
                if (organise.save(body)) reply(out, OK, "application/json", "{}") else reply(out, BAD_REQUEST, "text/plain", "")
            }
            method == "GET" && path == "/" + Backup.FILE_NAME && organise != null -> {
                if (!pinOk(query["pin"], out)) return
                reply(out, OK, "application/json; charset=utf-8", organise.backup(), "Content-Disposition: attachment; filename=\"${Backup.FILE_NAME}\"\r\n")
            }
            method == "POST" && path == "/organise/restore" && organise != null -> {
                if (!pinOk(query["pin"], out)) return
                val body = readBody(inp, headers, MAX_ORGANISE_BODY, out) ?: return
                if (organise.restore(body)) reply(out, OK, "application/json", "{}") else reply(out, BAD_REQUEST, "text/plain", "")
            }
            else -> reply(out, NOT_FOUND, "text/plain", "")
        }
    }

    /** The request body (at most [max] bytes, as UTF-8); null after replying with an error. */
    private fun readBody(inp: BufferedInputStream, headers: Map<String, String>, max: Int, out: OutputStream): String? {
        val len = headers["content-length"]?.toIntOrNull()
        if (len == null) { reply(out, LENGTH_REQUIRED, "text/plain", ""); return null }
        if (len <= 0 || len > max) { reply(out, TOO_LARGE, "text/plain", ""); return null }
        val body = ByteArray(len)
        var got = 0
        while (got < len) {
            val n = inp.read(body, got, len - got)
            if (n < 0) break
            got += n
        }
        return String(body, 0, got, Charsets.UTF_8)
    }

    private fun pinOk(given: String?, out: OutputStream): Boolean {
        if (given == pin) return true
        wrongPins++
        reply(out, FORBIDDEN, "application/json", JSONObject().put("locked", wrongPins >= MAX_WRONG).toString())
        if (wrongPins >= MAX_WRONG) { Log.i(TAG, "phone link: closed after $MAX_WRONG wrong codes"); stop(); onLocked() }
        return false
    }

    private fun readHead(inp: BufferedInputStream, deadline: Long): String? {
        val sb = StringBuilder()
        while (sb.length < MAX_HEAD && System.currentTimeMillis() < deadline) {
            val ch = inp.read()
            if (ch < 0) return null
            sb.append(ch.toChar())
            if (sb.endsWith("\r\n\r\n")) return sb.toString().trimEnd()
        }
        return null
    }

    private fun reply(out: OutputStream, code: Int, type: String, body: String, extra: String = "") {
        val b = body.toByteArray(Charsets.UTF_8)
        out.write("HTTP/1.1 $code X\r\nContent-Type: $type\r\nContent-Length: ${b.size}\r\nCache-Control: no-store\r\n${extra}Connection: close\r\n\r\n".toByteArray())
        out.write(b)
        out.flush()
    }

    companion object {
        private const val TAG = "MyTVLive"
        /** MyTV's photo inbox uses 8765; this one 8766, so both can run. */
        const val PORT = 8766
        private const val BACKLOG = 4
        private const val READ_TIMEOUT_MS = 10_000
        private const val HEAD_TIMEOUT_MS = 30_000L
        private const val MAX_HEAD = 16_384
        private const val MAX_BODY = 8_192
        /** The phone's arrangement: every channel id of even a very large list. */
        private const val MAX_ORGANISE_BODY = 8 * 1024 * 1024
        private const val MAX_WRONG = 5
        private const val OK = 200
        private const val BAD_REQUEST = 400
        private const val FORBIDDEN = 403
        private const val NOT_FOUND = 404
        private const val LENGTH_REQUIRED = 411
        private const val TOO_LARGE = 413

        /** The phone's form: {"kind":"xtream"|"m3u", "server", "user", "password", "url"}; null when it is not that. */
        fun parse(json: String): Submission? = try {
            val o = JSONObject(json)
            val kind = when (o.optString("kind")) { "xtream" -> Playlist.Kind.XTREAM; "m3u" -> Playlist.Kind.M3U; else -> null }
            kind?.let { Submission(it, o.optString("server").trim(), o.optString("user").trim(), o.optString("password"), o.optString("url").trim()) }
        } catch (e: JSONException) {
            null
        }

        /** The TV's address on the home network. */
        fun address(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()
    }
}
