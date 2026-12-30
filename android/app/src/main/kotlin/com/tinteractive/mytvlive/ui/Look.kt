// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tinteractive.mytvlive.R
import com.tinteractive.mytvlive.WatchState
import com.tinteractive.mytvlive.data.Prefs

/**
 * How the app looks: the theme and the size of the text, chosen in Settings and the same on every screen. Every theme
 * has white text on dark panels: they lie over the picture, in a living room in the evening.
 */
object Look {
    /**
     * [glass]: panels over the picture; [screen]: behind screens without a picture; [tile]: cards and logos. [soft] is
     * the least any quieter text may be faded, [edge] how clear the line around a panel is, [sheen] its light at the top.
     */
    enum class Theme(val label: Int, val glass: Color, val screen: Color, val tile: Color, val soft: Float, val edge: Float, val sheen: Float) {
        DARK(R.string.theme_dark, Color(0xFF12151B), Color(0xFF0E1014), Color(0xFF1C1F24), soft = 0f, edge = 0.10f, sheen = 1f),
        BLACK(R.string.theme_black, Color.Black, Color.Black, Color(0xFF111214), soft = 0f, edge = 0.14f, sheen = 0f),
        BLUE(R.string.theme_blue, Color(0xFF0F2038), Color(0xFF0A1729), Color(0xFF19304F), soft = 0f, edge = 0.12f, sheen = 1f),
        CONTRAST(R.string.theme_contrast, Color.Black, Color.Black, Color(0xFF111214), soft = 0.92f, edge = 0.75f, sheen = 0f),
    }

    enum class Size(val label: Int, val factor: Float) {
        NORMAL(R.string.size_normal, 1f),
        LARGE(R.string.size_large, 1.15f),
        EXTRA(R.string.size_extra, 1.3f),
    }

    var theme by mutableStateOf(Theme.DARK)
        private set
    var size by mutableStateOf(Size.NORMAL)
        private set

    fun read(prefs: Prefs) {
        theme = Theme.entries.firstOrNull { it.name == prefs.theme } ?: Theme.DARK
        size = Size.entries.firstOrNull { it.name == prefs.textSize } ?: Size.NORMAL
    }

    fun choose(prefs: Prefs, t: Theme) { theme = t; prefs.theme = t.name }

    fun choose(prefs: Prefs, s: Size) { size = s; prefs.textSize = s.name }

    /** The setup wizard is on screen: its pages are made to fit, a QR code beside the form, so its text keeps its size. */
    var inWizard: () -> Boolean = { false }

    /** How much larger than usual the text is on the screen shown now. */
    val scale: Float get() = if (inWizard()) 1f else size.factor

    /** Whether the text is larger than usual: there is less room for extras. */
    val large: Boolean get() = scale > 1f
}

/** This size, grown with the text: for boxes that hold a fixed number of letters or lines. */
internal val Dp.withText: Dp get() = this * Look.scale

/** Settings → Appearance: the themes as small pictures of a panel, and the text sizes as letters. OK changes it at once. */
@Composable
internal fun LookPage(w: WatchState, first: FocusRequester, label: @Composable (String) -> Unit) {
    label(stringResource(R.string.look_theme))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Look.Theme.entries.forEach { t ->
            LookCard(stringResource(t.label), t == Look.theme, Modifier.weight(1f), if (t == Look.theme) first else null, { w.chooseLook(t) }) { ThemePicture(t) }
        }
    }
    label(stringResource(R.string.look_size))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Look.Size.entries.forEach { s ->
            LookCard(stringResource(s.label), s == Look.size, Modifier.weight(1f), null, { w.chooseLook(s) }) { f ->
                Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.Center) {
                    // Each at its own size, whatever the size in use.
                    val base = T.style(LETTERS_SP, FontWeight.Bold, if (f) INK_ON_WHITE else T.white)
                    BasicText("Aa", style = base.copy(fontSize = base.fontSize * (s.factor * s.factor / Look.scale)), maxLines = 1)
                }
            }
        }
    }
}

private const val LETTERS_SP = 24

@Composable
private fun LookCard(
    name: String, selected: Boolean, modifier: Modifier, focus: FocusRequester?, onClick: () -> Unit, picture: @Composable (Boolean) -> Unit,
) {
    FocusRow(onClick, modifier, radius = 16.dp, focusRequester = focus) { f ->
        Column(Modifier.fillMaxWidth().padding(9.dp)) {
            picture(f)
            Row(Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                // A name that does not fit scrolls past while its card has the focus.
                BasicText(name, Modifier.weight(1f).let { if (f) it.basicMarquee(iterations = Int.MAX_VALUE) else it },
                    style = T.style(15, FontWeight.Medium, if (f) INK_ON_WHITE else T.white), maxLines = 1, overflow = if (f) TextOverflow.Clip else TextOverflow.Ellipsis)
                if (selected) LineIcon("check", 17.dp, if (f) INK_ON_WHITE else OK_GREEN)
            }
        }
    }
}

/** A panel in [t]'s colours with a few lines of text, one of them in focus. */
@Composable
private fun ThemePicture(t: Look.Theme) {
    val shape = RoundedCornerShape(9.dp)
    Column(
        Modifier.fillMaxWidth().height(74.dp).clip(shape).background(t.glass).border(1.dp, Color.White.copy(alpha = maxOf(t.edge, 0.2f)), shape).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(17.dp).clip(RoundedCornerShape(5.dp)).background(Color.White).padding(start = 7.dp), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.width(44.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(INK_ON_WHITE))
        }
        listOf(60.dp, 38.dp).forEach { w ->
            Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(5.dp)).background(t.tile).padding(start = 7.dp), contentAlignment = Alignment.CenterStart) {
                Box(Modifier.width(w).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = maxOf(0.6f, t.soft))))
            }
        }
    }
}
