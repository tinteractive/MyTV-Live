// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp

/** Line icons on a 24×24 grid (SVG path data), drawn as 1.8-wide strokes like MyTV's icons. */
private val ICONS = mapOf(
    "server" to "M6 4h12a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z M6 13h12a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2z M7.5 7.5h0.01 M7.5 16.5h0.01",
    "link" to "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1 M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1",
    "refresh" to "M19.5 12a7.5 7.5 0 1 1-2.2-5.3 M19.5 4.5v4h-4",
    "bell" to "M6.5 16.5v-5.5a5.5 5.5 0 0 1 11 0v5.5l1.5 2h-14z M10 20.5a2.2 2.2 0 0 0 4 0",
    "palette" to "M12 3.5a8.5 8.5 0 1 0 0 17c1.5 0 2.1-1 1.7-2.2c-.5-1.5.4-2.8 2-2.8h1.9a2.9 2.9 0 0 0 2.9-2.9C20.5 7.4 16.7 3.5 12 3.5z M8 12h0.01 M9.7 8.2h0.01 M14.2 8h0.01",
    "bookmark" to "M7.5 4h9a1.5 1.5 0 0 1 1.5 1.5V20l-6-4.2L6 20V5.5a1.5 1.5 0 0 1 1.5-1.5z",
    "alert" to "M12 3.5l9 16H3z M12 10v4.5 M12 17.2h0.01",
    "check" to "M5 12.5l4.5 4.5L19 7.5",
    "left" to "M15 5l-7 7 7 7",
    "globe" to "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z M3 12h18 M12 3c2.5 2.5 3.8 5.6 3.8 9s-1.3 6.5-3.8 9 M12 3c-2.5 2.5-3.8 5.6-3.8 9s1.3 6.5 3.8 9",
    "tag" to "M3.5 12.5V5a1.5 1.5 0 0 1 1.5-1.5h7.5l8 8-9 9z M8 8h0.01",
    "more" to "M6 12h0.01 M12 12h0.01 M18 12h0.01",
    "right" to "M9 5l7 7-7 7",
    "speaker" to "M4 9.5h3.5L12 6v12l-4.5-3.5H4z M15.5 9a4.2 4.2 0 0 1 0 6 M18 6.5a7.8 7.8 0 0 1 0 11",
    "cc" to "M6 5.5h12a3 3 0 0 1 3 3v7a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3v-7a3 3 0 0 1 3-3z M10.5 10.3a2.3 2.3 0 1 0 0 3.4 M17 10.3a2.3 2.3 0 1 0 0 3.4",
    "aspect" to "M5 6h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z M7 11V9.5h2.5 M17 13v1.5h-2.5",
    "info" to "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17z M12 11v5.5 M12 7.8h0.01",
    "star" to "M12 3.8l2.5 5.2 5.7.7-4.2 3.9 1.1 5.6L12 16.4l-5.1 2.8L8 13.6 3.8 9.7l5.7-.7z",
    "clock" to "M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16z M12 8v4.2l2.8 1.8",
    "down" to "M5 9l7 7 7-7",
    "list" to "M9 6.5h11 M9 12h11 M9 17.5h11 M4.5 6.5h0.01 M4.5 12h0.01 M4.5 17.5h0.01",
    "updown" to "M12 4v16 M8 8l4-4 4 4 M8 16l4 4 4-4",
    "options" to "M4 7h10 M18 7h2 M4 17h4 M12 17h8 M14 5v4 M8 15v4",
    "guide" to "M5 4.5h14a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2z M3 9.5h18 M9.5 9.5v10",
    "eye_off" to "M3 12s3.5-6.5 9-6.5 9 6.5 9 6.5-3.5 6.5-9 6.5S3 12 3 12z M12 9.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z M4 4l16 16",
    "search" to "M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13z M15.3 15.3L20 20",
    "folder" to "M3.5 7.5a2 2 0 0 1 2-2h3.8l2 2h7.2a2 2 0 0 1 2 2v7.5a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z",
    "gear" to "M12 8.8a3.2 3.2 0 1 0 0 6.4a3.2 3.2 0 1 0 0-6.4z M12 3v2.5 M12 18.5V21 M3 12h2.5 M18.5 12H21 M5.6 5.6l1.8 1.8 M16.6 16.6l1.8 1.8 M5.6 18.4l1.8-1.8 M16.6 7.4l1.8-1.8",
    "restart" to "M4.5 12a7.5 7.5 0 1 0 2.4-5.5 M4.5 4.5v4h4",
    "back2" to "M11 6l-6 6 6 6 M19 6l-6 6 6 6",
    "fwd2" to "M13 6l6 6-6 6 M5 6l6 6-6 6",
    "pause" to "M8.5 5.5v13 M15.5 5.5v13",
    "play" to "M8 5.5l10.5 6.5L8 18.5z",
    "playlist" to "M4 6.5h12 M4 11.5h12 M4 16.5h7 M15 14.5v5l4-2.5z",
    "shield" to "M12 3.5l7 2.5v5.5c0 4.5-3 7.5-7 9-4-1.5-7-4.5-7-9V6z",
    "lock" to "M6.5 11h11a1.5 1.5 0 0 1 1.5 1.5v6a1.5 1.5 0 0 1-1.5 1.5h-11a1.5 1.5 0 0 1-1.5-1.5v-6a1.5 1.5 0 0 1 1.5-1.5z M8 11V8a4 4 0 0 1 8 0v3",
    "plus" to "M12 5v14 M5 12h14",
    "erase" to "M9 5.5h9.5a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H9L3.5 12z M11.5 9.5l5 5 M16.5 9.5l-5 5",
    "moon" to "M19.5 14.2A8 8 0 0 1 9.8 4.5a8 8 0 1 0 9.7 9.7z",
    "power" to "M12 3.5v8 M7.5 6.5a7.5 7.5 0 1 0 9 0",
    "trash" to "M4 7h16 M10 4h4 M6 7l1 13h10l1-13 M10 11v6 M14 11v6",
    "language" to "M3.5 5.5h10 M8.5 3.5v2 M6 5.5c.6 3 2.6 5.4 5.5 6.8 M11 5.5c-.7 3.3-3 6-6.5 7.8 M12.5 20.5l4.25-9 4.25 9 M14 17.5h5.5",
)

/** Each icon's path, read once: rows that scroll in draw the same few icons over and over. */
private val PATHS = HashMap<String, Path>()

private fun pathOf(name: String): Path = PATHS.getOrPut(name) { PathParser().parsePathString(ICONS[name].orEmpty()).toPath() }

@Composable
fun LineIcon(name: String, size: Dp, color: Color, modifier: Modifier = Modifier) {
    val path = remember(name) { pathOf(name) }
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / GRID
        scale(s, s, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, color, style = Stroke(width = STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private const val GRID = 24f
private const val STROKE = 1.8f
