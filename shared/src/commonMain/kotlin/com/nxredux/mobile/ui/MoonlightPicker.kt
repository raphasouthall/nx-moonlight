package com.nxredux.mobile.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nxredux.mobile.moonlight.MoonlightOption
import com.nxredux.mobile.ui.components.ModalKind
import com.nxredux.mobile.ui.components.NxBar
import com.nxredux.mobile.ui.components.NxList
import com.nxredux.mobile.ui.components.NxModal
import com.nxredux.mobile.ui.components.NxRow
import com.nxredux.mobile.ui.components.nxMenuModalOverhead
import com.nxredux.mobile.ui.components.nxModalCaptionLine
import com.nxredux.mobile.ui.components.LocalNxTapOpens
import com.nxredux.mobile.ui.components.NX_SCROLL_FADE
import com.nxredux.mobile.ui.components.NxKeepSelectedInView
import com.nxredux.mobile.ui.components.NxPillLazyList
import com.nxredux.mobile.ui.components.NxTagPill
import com.nxredux.mobile.ui.components.nxPillSize
import com.nxredux.mobile.ui.components.nxRowTap
import com.nxredux.mobile.ui.components.nxScrollFade
import com.nxredux.mobile.ui.components.nxTagRowHeight
import com.nxredux.mobile.ui.components.nxTagSize
import com.nxredux.mobile.ui.components.nxWholeRows
import com.nxredux.mobile.ui.theme.nxHighlight
import com.nxredux.mobile.ui.pad.NxButton
import com.nxredux.mobile.ui.theme.LocalNxColors
import com.nxredux.mobile.ui.theme.LocalNxFont
import com.nxredux.mobile.ui.theme.nxModalSmall
import com.nxredux.mobile.ui.theme.nxModalText
import kotlin.math.roundToInt

/** A press in an open choice at [index] of [count] values: where it goes, null for a press that is not a move. */
internal fun moonlightPickMove(button: NxButton, index: Int, count: Int, slider: Boolean): Int? {
    val last = (count - 1).coerceAtLeast(0)
    return if (slider) when (button) {   // the ends hold: a bitrate one step past the most is not the least
        NxButton.RIGHT, NxButton.UP -> index + 1
        NxButton.LEFT, NxButton.DOWN -> index - 1
        NxButton.R1 -> index + SLIDER_LEAP
        NxButton.L1 -> index - SLIDER_LEAP
        else -> null
    }?.coerceIn(0, last)
    else when (button) {
        NxButton.DOWN -> if (index >= last) 0 else index + 1
        NxButton.UP -> if (index <= 0) last else index - 1
        NxButton.R1 -> (index + LIST_ROWS).coerceAtMost(last)
        NxButton.L1 -> (index - LIST_ROWS).coerceAtLeast(0)
        else -> null
    }
}

/** The value under a finger at [share] (0 to 1) of a slider with [count] values. */
internal fun moonlightSliderIndex(share: Float, count: Int): Int = (share.coerceIn(0f, 1f) * (count - 1).coerceAtLeast(0)).roundToInt()

/**
 * Every value of [option] in one list, the one in use tagged, opened on it: up and down (or a drag) go through them, A or a
 * tap takes one, B or a tap outside leaves it as it was. No taller than its room: the list scrolls, not the card.
 */
@Composable
internal fun MoonlightChoiceList(option: MoonlightOption, title: String, index: Int, onButton: (NxButton) -> Unit, onSelect: (Int) -> Unit) {
    val overhead = nxMenuModalOverhead(nxModalCaptionLine())
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val two = option.values.any { it.detail != null }
        val row = if (two) LIST_ROW_TWO else LIST_ROW
        val content = row * option.values.size
        val cap = minOf(row * LIST_ROWS, maxHeight - overhead).coerceAtLeast(row * 2)
        NxModal(caption = title, kind = ModalKind.MENU, onButton = onButton) {
            if (two) MoonlightTwoLineList(option, index, onSelect, { onButton(NxButton.A) }, Modifier.height(minOf(content, cap)), content > cap)
            else NxList(
                option.values.mapIndexed { i, v -> NxRow(v.label, tag = if (i == option.current) "NOW" else null) },
                index, onSelect = onSelect, onOpen = { onButton(NxButton.A) },
                modifier = Modifier.height(minOf(content, cap)), rowHeightOverride = LIST_ROW, pillPaddingOverride = 12.dp, textSizeOverride = nxModalText(),
                scrollFade = content > cap,
            )
        }
    }
}

/** The values with their second lines: the name, and under it what it stands for; the one in use tagged. */
@Composable
private fun MoonlightTwoLineList(option: MoonlightOption, index: Int, onSelect: (Int) -> Unit, onOpen: () -> Unit, modifier: Modifier, scrolls: Boolean) {
    val colors = LocalNxColors.current
    val font = LocalNxFont.current
    val state = rememberLazyListState()
    val tapOpens = LocalNxTapOpens.current
    val density = LocalDensity.current
    BoxWithConstraints(if (scrolls) modifier.nxScrollFade(state) else modifier) {
        NxPillLazyList(
            option.values, remember(option.values) { option.values.map { it.id } }, { index }, state, Modifier.fillMaxSize(),
            with(density) { LIST_ROW_TWO.roundToPx() }, nxWholeRows(maxHeight, LIST_ROW_TWO, pxSlack = 1f / density.density), pill = nxHighlight(), pillRows = option.values.size,
        ) { i, v, selected, lit, glide ->
            Box(Modifier.fillMaxWidth().height(LIST_ROW_TWO).nxRowTap(i, { selected.value }, tapOpens, onSelect, { onOpen() }, null), contentAlignment = Alignment.CenterStart) {
                Column(Modifier.nxPillSize(glide, i).padding(horizontal = 14.dp, vertical = 5.dp)) {
                    // the tag beside the name only: the second line has the row's whole width
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(v.label, Modifier.weight(1f, fill = false), color = if (lit.value) colors.onAccent else colors.listText, fontFamily = font, fontWeight = FontWeight.SemiBold, fontSize = nxModalText(), lineHeight = nxModalText() * 1.2f, maxLines = 1)
                        if (i == option.current) {
                            val tag = nxTagRowHeight(nxModalText(), density, TextUnit.Unspecified)
                            Spacer(Modifier.width(nxTagSize(tag).gap))
                            NxTagPill("NOW", onAccentPill = lit.value, colors = colors, rowHeight = tag)
                        }
                    }
                    if (v.detail != null) Text(v.detail, color = if (lit.value) colors.onAccentMuted else colors.hint, fontFamily = font, fontSize = nxModalSmall(), lineHeight = nxModalSmall() * 1.2f, maxLines = 1)
                }
            }
        }
        if (scrolls) NxKeepSelectedInView(state, { index }, option.values.size, fade = with(density) { NX_SCROLL_FADE.roundToPx() })
    }
}

/** A number of [option]'s as a slider with its value over it: left and right (or a finger) move it, Set stores it, Cancel leaves it. */
@Composable
internal fun MoonlightSlider(option: MoonlightOption, title: String, index: Int, onButton: (NxButton) -> Unit, onSelect: (Int) -> Unit) {
    val colors = LocalNxColors.current
    val font = LocalNxFont.current
    val count = option.values.size
    val share = if (count > 1) index.toFloat() / (count - 1) else 0f
    val latest by rememberUpdatedState(onSelect)
    NxModal(caption = title, kind = ModalKind.CONFIRM, onButton = onButton, confirmLabel = "Set") {
        Text(
            option.values.getOrNull(index)?.label.orEmpty(), Modifier.fillMaxWidth(), color = colors.listText, fontFamily = font, fontWeight = FontWeight.SemiBold,
            fontSize = nxModalText() * 1.6f, textAlign = TextAlign.Center, maxLines = 1,
        )
        Box(
            Modifier.fillMaxWidth().height(48.dp)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..1f); setProgress { latest(moonlightSliderIndex(it, count)); true } }
                .pointerInput(count) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        latest(moonlightSliderIndex(down.position.x / size.width, count))
                        down.consume()
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            latest(moonlightSliderIndex(c.position.x / size.width, count))
                            c.consume()
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) { NxBar({ share }, height = 16.dp) }
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
            Text(option.values.firstOrNull()?.label.orEmpty(), color = colors.hint, fontFamily = font, fontSize = nxModalSmall(), maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text(option.values.lastOrNull()?.label.orEmpty(), color = colors.hint, fontFamily = font, fontSize = nxModalSmall(), maxLines = 1)
        }
    }
}

private val LIST_ROW = 36.dp       // a finger's, taller than a menu's
private val LIST_ROW_TWO = 48.dp   // with a second line
private const val LIST_ROWS = 7    // at most this many show; L and R go as far
private const val SLIDER_LEAP = 5  // L and R on a slider
