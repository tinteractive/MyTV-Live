// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tinteractive.mytvlive.ChannelLock
import com.tinteractive.mytvlive.R
import com.tinteractive.mytvlive.quietly
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay

/**
 * The PIN, over what is on screen: with the remote's digits, or with the arrows on the digits here (many remotes have
 * none). The fourth digit finishes it; Back goes away without it.
 */
@Composable
fun PinPad(lock: ChannelLock) {
    val ask = lock.ask ?: return
    val first = remember { FocusRequester() }
    val shape = RoundedCornerShape(28.dp)
    var blocked by remember { mutableStateOf(false) }
    LaunchedEffect(ask) {
        do { blocked = lock.blocked; delay(BLOCK_CHECK_MS) } while (blocked)
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(380.dp).clip(shape).background(TILE_DARK).border(1.dp, Color.White.copy(alpha = 0.10f), shape)
                .padding(horizontal = 24.dp, vertical = 22.dp)
                .onPreviewKeyEvent { e ->
                    val d = digitOf(e.key) ?: return@onPreviewKeyEvent false
                    if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) lock.digit(d)
                    true
                }
                .focusProperties { onExit = { cancelFocusChange() } }.focusGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                stringResource(when (ask.step) {
                    ChannelLock.Step.ENTER -> R.string.pin_enter
                    ChannelLock.Step.NEW -> R.string.pin_new
                    ChannelLock.Step.REPEAT -> R.string.pin_again
                }),
                style = T.style(20, FontWeight.Bold), maxLines = 1,
            )
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(ChannelLock.LENGTH) { i ->
                    Box(Modifier.size(13.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i < lock.typed.length) 1f else 0.2f)))
                }
            }
            // Always there, so the card does not jump when something is said.
            BasicText(
                when {
                    ask.step == ChannelLock.Step.ENTER && blocked -> stringResource(R.string.pin_blocked)
                    ask.wrong -> stringResource(if (ask.step == ChannelLock.Step.ENTER) R.string.pin_wrong else R.string.pin_differs)
                    else -> ""
                },
                Modifier.padding(top = 9.dp).height(20.dp), style = T.style(14, FontWeight.Medium, WARN), maxLines = 1,
            )
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(1..3, 4..6, 7..9).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        for (d in row) PadKey(d.toString(), if (d == 5) first else null) { lock.digit(d) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Spacer(Modifier.width(KEY_W))
                    PadKey("0") { lock.digit(0) }
                    PadKey(null) { lock.erase() }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        awaitFrame()
        quietly { first.requestFocus() }
    }
}

/** A digit; without a text the key that takes the last one back. */
@Composable
private fun PadKey(text: String?, focus: FocusRequester? = null, onClick: () -> Unit) {
    FocusRow(onClick, Modifier.width(KEY_W), radius = 14.dp, focusRequester = focus, idle = Color.White.copy(alpha = 0.10f)) { f ->
        Box(Modifier.width(KEY_W).height(42.dp), contentAlignment = Alignment.Center) {
            val color = if (f) INK_ON_WHITE else Color.White
            if (text != null) BasicText(text, style = T.style(20, FontWeight.Medium, color)) else LineIcon("erase", 20.dp, color)
        }
    }
}

private val KEY_W = 92.dp
private const val BLOCK_CHECK_MS = 500L
