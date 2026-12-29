// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File
import java.io.FileNotFoundException

/**
 * The channel last watched in Android TV's "Watch Next" row (MyTV's "Continue watching", Google TV's row): one card
 * with the channel's logo on a dark tile. What it says and what opening it does are decided by [CardRules]: the
 * programme (where it was left, else from its start) on a channel with catch-up; otherwise the channel, live. One row of the app's own,
 * updated in place; nothing else in the TV's listings is read or changed.
 */
object WatchNextCard {
    private val WATCH_NEXT = Uri.parse("content://android.media.tv/watch_next_program")
    private const val TAG = "MyTVLive"
    // TvContract values (the platform's, no library needed).
    private const val TYPE_CHANNEL = 6
    private const val WATCH_NEXT_CONTINUE = 0
    private const val ASPECT_16_9 = 0
    private const val CARD_W = 640
    private const val CARD_H = 360
    private const val CARD_BG = 0xFF1C1F24.toInt()
    internal const val DIR = "cards"
    private const val MAX_REASON = 160

    /** Puts [e] at the front of Watch Next as [card]. Blocking (disk and the TV's provider). */
    fun publish(c: Context, e: Lineup.Entry, card: CardRules.Card, logo: Bitmap?) {
        runCatching {
            val image = writeCard(c, e.name, logo).toString()
            val v = ContentValues().apply {
                put("type", TYPE_CHANNEL)
                put("watch_next_type", WATCH_NEXT_CONTINUE)
                put("title", card.title)
                put("episode_title", card.sub)
                put("poster_art_uri", image)
                put("poster_art_aspect_ratio", ASPECT_16_9)
                put("thumbnail_uri", image)
                put("thumbnail_aspect_ratio", ASPECT_16_9)
                put("live", if (card.programme == null) 1 else 0)
                put("internal_provider_id", e.id)
                put("last_engagement_time_utc_millis", System.currentTimeMillis())
                c.packageManager.getLeanbackLaunchIntentForPackage(c.packageName)?.let { open ->
                    open.putExtra(CardRules.EXTRA_CHANNEL, e.id)
                    card.programme?.let { p ->
                        open.putExtra(CardRules.EXTRA_START, p.start).putExtra(CardRules.EXTRA_STOP, p.stop).putExtra(CardRules.EXTRA_TITLE, p.title)
                    }
                    put("intent_uri", open.toUri(Intent.URI_INTENT_SCHEME))
                }
            }
            val prefs = c.getSharedPreferences("watchnext", Context.MODE_PRIVATE)
            val row = prefs.getLong("row", -1L)
            val updated = row >= 0 && c.contentResolver.update(ContentUris.withAppendedId(WATCH_NEXT, row), v, null, null) > 0
            if (!updated) c.contentResolver.insert(WATCH_NEXT, v)?.let { prefs.edit().putLong("row", ContentUris.parseId(it)).apply() }
        }.onFailure { Log.w(TAG, "watch next: ${it.javaClass.simpleName}: ${it.message?.take(MAX_REASON)}") }
    }

    /**
     * The card picture: the logo (or the name) centred on the app's dark tile, 16:9. A new file name each time, so a
     * launcher that keeps pictures by address shows the new one; older cards are removed.
     */
    private fun writeCard(c: Context, name: String, logo: Bitmap?): Uri {
        val dir = File(c.filesDir, DIR).apply { mkdirs() }
        val bmp = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(CARD_BG)
        if (logo != null && logo.width > 0 && logo.height > 0) {
            val scale = minOf(CARD_W * 0.78f / logo.width, CARD_H * 0.72f / logo.height)
            val w = logo.width * scale
            val h = logo.height * scale
            canvas.drawBitmap(logo, null, RectF((CARD_W - w) / 2, (CARD_H - h) / 2, (CARD_W + w) / 2, (CARD_H + h) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = CARD_H * 0.16f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val text = if (p.measureText(name) > CARD_W * 0.9f) name.take(18) + "…" else name
            canvas.drawText(text, CARD_W / 2f, CARD_H / 2f - (p.ascent() + p.descent()) / 2, p)
        }
        val file = File(dir, "card-${System.currentTimeMillis()}.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        dir.listFiles()?.filter { it != file }?.forEach { it.delete() }
        return Uri.parse("content://${c.packageName}.cards/${file.name}")
    }
}

/** Serves the Watch Next card picture to the launcher, read-only; nothing but the card files (no listings, no data). */
class CardProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (mode != "r") throw SecurityException("read only")
        val ctx = context ?: return null
        val name = uri.lastPathSegment.orEmpty()
        if (!NAME.matches(name)) throw FileNotFoundException(name)
        val f = File(File(ctx.filesDir, WatchNextCard.DIR), name)
        if (!f.isFile) throw FileNotFoundException(name)
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/png"
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    private companion object {
        val NAME = Regex("""card-\d+\.png""")
    }
}
