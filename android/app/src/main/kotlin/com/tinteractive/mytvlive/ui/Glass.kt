// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Text styles and colours shared with MyTV: white text, the glass gives the contrast. */
object T {
    val white = Color.White
    val dim: Color get() = soft(0.78f)
    val faint: Color get() = soft(0.55f)

    /** White, faded to [alpha]: quieter text. The high-contrast theme keeps it bright. */
    fun soft(alpha: Float): Color = Color.White.copy(alpha = maxOf(alpha, Look.theme.soft))

    fun style(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = white) =
        TextStyle(color = color, fontSize = (size * scale).sp, fontWeight = weight)

    /**
     * Text on the watching screens, at the mockups' sizes (given as 1 cqw = 9.6) made [UI_SCALE] larger: the mockups'
     * smallest text is too small to read from the sofa.
     */
    fun ui(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = white) =
        TextStyle(color = color, fontSize = (maxOf(size * UI_SCALE, MIN_UI_SP) * scale).sp, fontWeight = weight)

    private val scale: Float get() = Look.scale
}

/** The TV's safe area: nothing important closer to the edge (TVs and boxes that overscan cut off the rest). */
internal val SAFE_X = 48.dp
internal val SAFE_Y = 27.dp

/** The smallest text on the watching screens: still legible from the sofa (3 m). */
private const val MIN_UI_SP = 14f

/** How much larger than the mockups the watching screens are (text and the panels around it). */
internal const val UI_SCALE = 1.25f

/** Behind screens without a picture (no playlist yet, settings without video): solid, no gradients. */
internal val SCREEN_BG: Color get() = Look.theme.screen
/** Behind a channel logo while it loads, and around letter tiles (MyTV's tile colour). */
internal val TILE_DARK: Color get() = Look.theme.tile
/** Behind a dark logo, so it stays visible. */
internal val LOGO_LIGHT = Color(0xFFE4E7EB)
/**
 * White text right on the picture (subtitles), legible on any scene: drawn twice, with a wide soft dark halo and a
 * tight dark edge (as MyTV's text on photos).
 */
@Composable
fun PhotoText(text: String, size: Int, weight: FontWeight, modifier: Modifier = Modifier, align: androidx.compose.ui.text.style.TextAlign? = null) {
    val base = TextStyle(fontSize = size.sp, fontWeight = weight, color = Color.White).let { s -> align?.let { s.copy(textAlign = it) } ?: s }
    Box(modifier) {
        androidx.compose.foundation.text.BasicText(text, style = base.copy(shadow = WIDE_HALO))
        androidx.compose.foundation.text.BasicText(text, style = base.copy(shadow = TIGHT_HALO))
    }
}

private val WIDE_HALO = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.6f), androidx.compose.ui.geometry.Offset(0f, 3f), 18f)
private val TIGHT_HALO = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.9f), androidx.compose.ui.geometry.Offset(0f, 0f), 4f)

/** Dark text and icons on a white (focused) surface. */
internal val INK_ON_WHITE = Color(0xFF14171B)
/** A warning or a problem (amber). */
internal val WARN = Color(0xFFFFD58A)
/** Catch-up available (blue). */
internal val CATCH_UP = Color(0xFF8CCBFF)
/** Live, the now-line in the guide (red). */
internal val LIVE_RED = Color(0xFFFF453A)
/** Playing, connected (green). */
internal val OK_GREEN = Color(0xFF30D158)

/** The line around a card. */
internal val EDGE: Color get() = Color.White.copy(alpha = Look.theme.edge)

/**
 * "Smoked" glass, as MyTV's simple glass: Android 11 cannot blur live video cheaply, so panels over the picture are a
 * dark tint with a faint top sheen and a top-lit hairline. Same radius and edge as MyTV's frosted glass.
 */
@Composable
fun Glass(modifier: Modifier = Modifier, radius: Dp = 28.dp, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .drawBehind {
                val r = radius.toPx()
                // Nearly opaque: over a bright picture (a green snooker table) lighter glass made text hard to read.
                // Solid: bright video behind a panel (it is a separate layer under the screen) otherwise shows through the text.
                val look = Look.theme
                drawRect(look.glass)
                if (look.sheen > 0f) drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.015f))))
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = maxOf(0.30f, look.edge)), Color.White.copy(alpha = if (look.edge > 0.5f) look.edge else 0.05f))),
                    cornerRadius = CornerRadius(r, r), style = Stroke(width = 2.5f),
                )
            },
        content = content,
    )
}
