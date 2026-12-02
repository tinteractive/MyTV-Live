// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Compact binary form of a channel list, so a list of thousands of channels is back in a fraction of a second at
 * start-up (no re-download). The caller adds gzip and buffering.
 */
object ChannelCodec {
    private const val VERSION = 1

    fun write(channels: List<Channel>, out: OutputStream) {
        val d = DataOutputStream(out)
        d.writeInt(VERSION)
        d.writeInt(channels.size)
        for (c in channels) {
            d.writeUTF(c.key); d.writeUTF(c.name); d.writeUTF(c.group); d.writeUTF(c.stream)
            d.writeUTF(c.logo); d.writeUTF(c.epgId); d.writeInt(c.number)
            val cu = c.catchUp
            d.writeBoolean(cu != null)
            if (cu != null) { d.writeInt(cu.days); d.writeUTF(cu.mode); d.writeUTF(cu.source) }
        }
        d.flush()
    }

    /** The list, or null when the data is from another version (it is then simply loaded again). */
    fun read(input: InputStream): List<Channel>? {
        val d = DataInputStream(input)
        if (d.readInt() != VERSION) return null
        val n = d.readInt()
        if (n < 0) throw IOException("bad count")
        val out = ArrayList<Channel>(n)
        repeat(n) {
            val key = d.readUTF(); val name = d.readUTF(); val group = d.readUTF(); val stream = d.readUTF()
            val logo = d.readUTF(); val epgId = d.readUTF(); val number = d.readInt()
            val cu = if (d.readBoolean()) CatchUp(d.readInt(), d.readUTF(), d.readUTF()) else null
            out += Channel(key, name, group, stream, logo, epgId, number, cu)
        }
        return out
    }
}
