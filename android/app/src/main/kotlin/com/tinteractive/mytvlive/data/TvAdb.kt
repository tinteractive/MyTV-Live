// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.tinteractive.mytvlive.quietly
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.RSAPublicKey

/**
 * A minimal ADB client for the TV's own debug bridge (Network debugging on 127.0.0.1:5555), as in MyTV. Used for one
 * thing: installing a verified update of this app without Android's question ([Updates]). Only when the viewer has
 * Network debugging on and allowed this app ("Allow debugging?" → Always allow); otherwise the update goes through
 * Android's installer. The RSA key lives in the Android Keystore (it cannot be exported).
 */
object TvAdb {
    /** Network debugging is off, or the port is closed. */
    open class NotAvailable(msg: String) : IOException(msg)

    /** The question was refused or not answered, or the app is not allowed yet (and no question was asked). */
    open class NotApproved(msg: String) : IOException(msg)

    private const val CNXN = 0x4e584e43
    private const val AUTH = 0x48545541
    private const val OPEN = 0x4e45504f
    private const val OKAY = 0x59414b4f
    private const val CLSE = 0x45534c43
    private const val WRTE = 0x45545257
    private const val VERSION = 0x01000001
    private const val MAX_DATA = 256 * 1024
    private const val AUTH_TOKEN = 1
    private const val AUTH_SIGNATURE = 2
    private const val AUTH_RSAPUBLICKEY = 3
    private const val ALIAS = "mytvlive-adb-key"
    private const val PORT = 5555
    private const val TOKEN_SIZE = 20
    private const val HEAD = 24
    private const val SYNC_CHUNK = 64 * 1024
    private const val SYNC_HEAD = 8
    private const val PROBE_MS = 300
    private const val CONNECT_MS = 3_000
    private const val AUTH_MS = 15_000
    private const val WORK_MS = 30_000
    private const val FILE_MODE = 0x81a4      // a plain file, rw-r--r--
    private const val KEY_BITS = 2048
    private const val KEY_WORDS = 64

    /** PKCS#1 DigestInfo prefix for SHA-1: adb signs the 20-byte token as if it were a SHA-1 digest. */
    private val SHA1_PREFIX = byteArrayOf(0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14)

    private class Msg(val cmd: Int, val a0: Int, val a1: Int, val data: ByteArray)

    /** Network debugging answers on this TV (blocking, about 0.3 s). */
    fun reachable(): Boolean = runCatching {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", PORT), PROBE_MS) }
        true
    }.getOrDefault(false)

    /**
     * Runs one shell command and returns its output. With [prompt] the TV may show "Allow debugging?" (the call then
     * waits up to [approvalTimeoutMs]); without it the TV is never asked and an app that is not allowed yet gets
     * [NotApproved] at once.
     */
    fun shell(command: String, prompt: Boolean = false, approvalTimeoutMs: Int = 90_000): String =
        session(prompt, approvalTimeoutMs) { it.shell(command) }

    /** Copies [file] to [remote] on the TV (what `adb push` does). Never asks the TV. A failure says "push failed: …". */
    fun push(file: File, remote: String) {
        session(prompt = false, approvalTimeoutMs = 0) { it.push(file, remote) }
    }

    @Synchronized
    private fun <T> session(prompt: Boolean, approvalTimeoutMs: Int, work: (Conn) -> T): T {
        val socket = Socket()
        var keySent = false
        try {
            try {
                socket.connect(InetSocketAddress("127.0.0.1", PORT), CONNECT_MS)
            } catch (e: IOException) {
                throw NotAvailable("adb port closed")
            }
            socket.soTimeout = AUTH_MS
            val inp = DataInputStream(socket.getInputStream().buffered())
            val out = socket.getOutputStream()
            send(out, CNXN, VERSION, MAX_DATA, "host::\u0000".toByteArray())
            var signed = false
            val maxData: Int
            while (true) {
                val m = read(inp)
                if (m.cmd == CNXN) {
                    maxData = m.a1.coerceIn(4096, MAX_DATA)
                    break
                }
                if (m.cmd != AUTH || m.a0 != AUTH_TOKEN) throw IOException("unexpected answer")
                when {
                    // A real adb token is 20 bytes; anything else (another app on this port) is not signed.
                    !signed && m.data.size == TOKEN_SIZE -> {
                        signed = true
                        send(out, AUTH, AUTH_SIGNATURE, 0, sign(m.data))
                    }
                    !prompt -> throw NotApproved("not approved yet")
                    !keySent -> {
                        keySent = true
                        send(out, AUTH, AUTH_RSAPUBLICKEY, 0, publicKey())
                        socket.soTimeout = approvalTimeoutMs
                    }
                    else -> throw NotApproved("key refused")
                }
            }
            socket.soTimeout = WORK_MS
            return work(Conn(inp, out, maxData))
        } catch (e: SocketTimeoutException) {
            throw NotApproved(if (keySent) "no answer to the debugging question" else "timeout")
        } catch (e: EOFException) {
            // adbd closes the connection when the viewer chose Deny (on some TVs) or debugging was switched off.
            throw if (keySent) NotApproved("refused") else NotAvailable("closed")
        } finally {
            quietly { socket.close() }
        }
    }

    /** One approved connection; its streams are used one at a time. */
    private class Conn(val inp: DataInputStream, val out: OutputStream, val maxData: Int) {
        private var nextLocal = 1

        /** Opens [service]; returns (local id, remote id). */
        fun open(service: String): Pair<Int, Int> {
            val local = nextLocal++
            send(out, OPEN, local, 0, "$service\u0000".toByteArray())
            while (true) {
                val m = read(inp)
                if (m.a1 != local) continue
                if (m.cmd == OKAY) return local to m.a0
                if (m.cmd == CLSE) throw IOException("$service refused")
            }
        }

        fun shell(command: String): String {
            val (local, remote) = open("shell:$command")
            val result = ByteArrayOutputStream()
            while (true) {
                val m = read(inp)
                if (m.a1 != local) continue
                if (m.cmd == WRTE) {
                    result.write(m.data)
                    send(out, OKAY, local, remote, ByteArray(0))
                } else if (m.cmd == CLSE) {
                    send(out, CLSE, local, remote, ByteArray(0))
                    return String(result.toByteArray(), Charsets.UTF_8)
                }
            }
        }

        /** Writes [bytes] to the stream in pieces the TV accepts, each acknowledged before the next. */
        private fun write(local: Int, remote: Int, bytes: ByteArray) {
            var at = 0
            while (at < bytes.size) {
                val n = minOf(maxData, bytes.size - at)
                send(out, WRTE, local, remote, bytes.copyOfRange(at, at + n))
                at += n
                while (true) {
                    val m = read(inp)
                    if (m.a1 != local) continue
                    if (m.cmd == OKAY) break
                    if (m.cmd == CLSE) throw IOException("push failed: closed")
                    // The TV only writes to a sync stream before DONE to say it failed.
                    if (m.cmd == WRTE) throw IOException("push failed: " + syncError(m.data))
                }
            }
        }

        fun push(file: File, path: String) {
            require(path.startsWith("/") && !path.contains(',')) { "bad path" }
            val (local, remote) = open("sync:")
            val spec = "$path,$FILE_MODE".toByteArray()
            write(local, remote, syncHead("SEND", spec.size) + spec)
            file.inputStream().use { input ->
                val buf = ByteArray(SYNC_CHUNK)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    write(local, remote, syncHead("DATA", n) + buf.copyOf(n))
                }
            }
            write(local, remote, syncHead("DONE", (System.currentTimeMillis() / 1000).toInt()))
            // The answer: "OKAY" + 0, or "FAIL" + length + why.
            val answer = ByteArrayOutputStream()
            while (!syncAnswerComplete(answer.toByteArray())) {
                val m = read(inp)
                if (m.a1 != local) continue
                if (m.cmd == WRTE) {
                    answer.write(m.data)
                    send(out, OKAY, local, remote, ByteArray(0))
                } else if (m.cmd == CLSE) {
                    throw IOException("push failed: closed")
                }
            }
            send(out, CLSE, local, remote, ByteArray(0))
            val a = answer.toByteArray()
            if (String(a, 0, 4, Charsets.US_ASCII) != "OKAY") throw IOException("push failed: " + syncError(a))
        }

        private fun syncAnswerComplete(a: ByteArray): Boolean {
            if (a.size < SYNC_HEAD) return false
            if (String(a, 0, 4, Charsets.US_ASCII) != "FAIL") return true
            return a.size >= SYNC_HEAD + ByteBuffer.wrap(a, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
        }

        private fun syncHead(id: String, n: Int): ByteArray =
            ByteBuffer.allocate(SYNC_HEAD).order(ByteOrder.LITTLE_ENDIAN).put(id.toByteArray(Charsets.US_ASCII)).putInt(n).array()

        private fun syncError(a: ByteArray): String =
            if (a.size > SYNC_HEAD && String(a, 0, 4, Charsets.US_ASCII) == "FAIL") String(a, SYNC_HEAD, a.size - SYNC_HEAD, Charsets.UTF_8) else "unknown"
    }

    private fun send(out: OutputStream, cmd: Int, a0: Int, a1: Int, data: ByteArray) {
        val b = ByteBuffer.allocate(HEAD + data.size).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(cmd).putInt(a0).putInt(a1).putInt(data.size).putInt(data.sumOf { it.toInt() and 0xff }).putInt(cmd.inv())
        b.put(data)
        out.write(b.array())
        out.flush()
    }

    private fun read(inp: DataInputStream): Msg {
        val h = ByteArray(HEAD)
        inp.readFully(h)
        val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = b.int
        val a0 = b.int
        val a1 = b.int
        val len = b.int
        if (len < 0 || len > MAX_DATA * 4) throw IOException("bad length")
        val d = ByteArray(len)
        inp.readFully(d)
        return Msg(cmd, a0, a1, d)
    }

    // ---------------------------------------------------------------- key

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun ensureKey() {
        if (keyStore().containsAlias(ALIAS)) return
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore").apply {
            initialize(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setKeySize(KEY_BITS)
                    .setDigests(KeyProperties.DIGEST_NONE)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                    .build(),
            )
        }.generateKeyPair()
    }

    private fun sign(token: ByteArray): ByteArray {
        ensureKey()
        val key = keyStore().getKey(ALIAS, null) as PrivateKey
        return Signature.getInstance("NONEwithRSA").run {
            initSign(key)
            update(SHA1_PREFIX + token)
            sign()
        }
    }

    private fun publicKey(): ByteArray {
        ensureKey()
        return adbPublicKey(keyStore().getCertificate(ALIAS).publicKey as RSAPublicKey, "MyTVLive@tv")
    }

    /** A public key in adb's own format: little-endian {len, n0inv, n[], rr[], e}, base64, a space, the name, NUL. */
    internal fun adbPublicKey(pub: RSAPublicKey, name: String): ByteArray {
        val n = pub.modulus
        val r32 = BigInteger.ONE.shiftLeft(32)
        val n0inv = n.mod(r32).modInverse(r32).negate().mod(r32)
        val rr = BigInteger.ONE.shiftLeft(KEY_WORDS * 32 * 2).mod(n)
        val b = ByteBuffer.allocate(4 + 4 + KEY_WORDS * 4 * 2 + 4).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(KEY_WORDS).putInt(n0inv.toLong().toInt())
        for (i in 0 until KEY_WORDS) b.putInt(n.shiftRight(32 * i).mod(r32).toLong().toInt())
        for (i in 0 until KEY_WORDS) b.putInt(rr.shiftRight(32 * i).mod(r32).toLong().toInt())
        b.putInt(pub.publicExponent.toInt())
        return (Base64.encodeToString(b.array(), Base64.NO_WRAP) + " $name\u0000").toByteArray()
    }
}
