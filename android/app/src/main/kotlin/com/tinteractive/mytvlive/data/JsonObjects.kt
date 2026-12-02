// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.json.JSONObject
import java.io.Reader

/**
 * Reads a JSON array of objects one object at a time, so a list of tens of thousands of channels never sits in memory
 * as one string (cheap TV boxes have a small heap). Only the top level is split; each object is parsed with
 * [JSONObject]. A top-level object instead of an array (some servers send {} for "none") gives nothing.
 */
object JsonObjects {
    /** Calls [each] for every object in the array; throws [org.json.JSONException] when it is not JSON. */
    fun forEach(reader: Reader, each: (JSONObject) -> Unit) {
        val r = if (reader is java.io.BufferedReader) reader else reader.buffered(BUFFER)
        var c = skipSpace(r)
        if (c == '{'.code) return
        if (c != '['.code) throw org.json.JSONException("not a JSON array")
        val sb = StringBuilder()
        while (true) {
            c = skipSpace(r)
            when (c) {
                ']'.code, -1 -> return
                ','.code -> continue
                '{'.code -> {
                    sb.setLength(0)
                    readObject(r, sb)
                    each(JSONObject(sb.toString()))
                }
                else -> skipValue(r, c)
            }
        }
    }

    private fun skipSpace(r: Reader): Int {
        while (true) {
            val c = r.read()
            if (c < 0 || !Character.isWhitespace(c)) return c
        }
    }

    /** Copies one object (its '{' already read) into [sb], braces included, minding strings and escapes. */
    private fun readObject(r: Reader, sb: StringBuilder) {
        sb.append('{')
        var depth = 1
        var inString = false
        var escaped = false
        while (depth > 0) {
            val c = r.read()
            if (c < 0) throw org.json.JSONException("unexpected end")
            val ch = c.toChar()
            sb.append(ch)
            when {
                escaped -> escaped = false
                inString && ch == '\\' -> escaped = true
                ch == '"' -> inString = !inString
                !inString && (ch == '{' || ch == '[') -> depth++
                !inString && (ch == '}' || ch == ']') -> depth--
            }
        }
    }

    /** Skips a value that is not an object (a stray number or string in the array). */
    private fun skipValue(r: Reader, first: Int) {
        if (first == '"'.code) {
            var escaped = false
            while (true) {
                val c = r.read()
                if (c < 0) return
                if (escaped) escaped = false else if (c == '\\'.code) escaped = true else if (c == '"'.code) return
            }
        }
        if (first == '['.code) {
            readObject(r, StringBuilder())
            return
        }
        // A number, true, false or null: up to the next separator.
        r.mark(1)
        while (true) {
            val c = r.read()
            if (c < 0) return
            if (c == ','.code || c == ']'.code) {
                r.reset()
                return
            }
            r.mark(1)
        }
    }

    private const val BUFFER = 64 * 1024
}
