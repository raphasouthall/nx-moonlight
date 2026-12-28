package com.nxredux.mobile.moonlight

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nxredux.mobile.ui.components.NxPillButton
import com.nxredux.mobile.ui.components.NxPillWeight
import com.nxredux.mobile.ui.theme.LocalNxColors
import com.nxredux.mobile.ui.theme.LocalNxFont
import kotlinx.coroutines.delay
import kotlin.time.TimeSource

/**
 * The View tab: a part of the streamed picture, live and as large as fits, while the whole of it stays above. With none
 * chosen it says what it is for; Change shows the whole picture with a frame to move and pull into shape. A touch here only
 * brings or hides the buttons: nothing goes to the PC.
 */
@Composable
internal fun StreamPartTab(picture: StreamPicture) {
    var part by remember(picture) { mutableStateOf(picture.part) }
    var choosing by remember(picture) { mutableStateOf(false) }
    val shown = part
    Box(Modifier.fillMaxSize().padding(start = EDGE, end = EDGE, bottom = EDGE)) {
        when {
            choosing -> PartChooser(picture, shown ?: StreamPart.FIRST, onSave = { picture.part = it; part = it; choosing = false }, onCancel = { choosing = false })
            shown == null -> PartIntro { choosing = true }
            else -> PartView(picture, shown, onChange = { choosing = true }, onRemove = { picture.part = null; part = null })
        }
    }
}

@Composable
private fun PartIntro(onChoose: () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Keep a part of the game in view here, like its map.", Modifier.padding(horizontal = 12.dp),
            color = LocalNxColors.current.hint, fontFamily = LocalNxFont.current, fontSize = SP_SMALL_SIZE, textAlign = TextAlign.Center,
        )
        NxPillButton("Choose a part", NxPillWeight.MAIN, onClick = onChoose)
    }
}

@Composable
private fun PartView(picture: StreamPicture, part: StreamPart, onChange: () -> Unit, onRemove: () -> Unit) {
    var buttons by remember { mutableStateOf(true) }
    LaunchedEffect(buttons) { if (buttons) { delay(BUTTONS_MS); buttons = false } }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { buttons = !buttons } }, contentAlignment = Alignment.Center) {
        LivePart(picture, part, VIEW_RATE)
        AnimatedVisibility(buttons, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NxPillButton("Change", NxPillWeight.SECOND, under = LocalNxColors.current.background, onClick = onChange)
                NxPillButton("Remove", NxPillWeight.SECOND, under = LocalNxColors.current.background, onClick = onRemove)
            }
        }
    }
}

/** The whole picture, live, with the frame over it; nothing is kept until Save. */
@Composable
private fun PartChooser(picture: StreamPicture, from: StreamPart, onSave: (StreamPart) -> Unit, onCancel: () -> Unit) {
    val colors = LocalNxColors.current
    var frame by remember { mutableStateOf(from) }
    val now by rememberUpdatedState(frame)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(EDGE)) {
        LivePart(
            picture, WHOLE, CHOOSE_RATE, Modifier.weight(1f).fillMaxWidth(),
            Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val reach = GRIP.toPx()
                    val start = now
                    val grip = start.gripAt(down.position.x / w, down.position.y / h, reach / w, reach / h) ?: return@awaitEachGesture
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        frame = start.dragged(grip, (c.position.x - down.position.x) / w, (c.position.y - down.position.y) / h)
                        c.consume()
                    }
                }
            }.drawWithContent {
                drawContent()
                val at = Offset(frame.left * size.width, frame.top * size.height)
                val box = Size(frame.width * size.width, frame.height * size.height)
                val shade = Color.Black.copy(alpha = 0.55f)   // role: the picture outside the frame
                drawRect(shade, size = Size(size.width, at.y))
                drawRect(shade, Offset(0f, at.y + box.height), Size(size.width, size.height - at.y - box.height))
                drawRect(shade, Offset(0f, at.y), Size(at.x, box.height))
                drawRect(shade, Offset(at.x + box.width, at.y), Size(size.width - at.x - box.width, box.height))
                drawRect(colors.accent, at, box, style = Stroke(LINE.toPx()))
                for (x in listOf(at.x, at.x + box.width)) for (y in listOf(at.y, at.y + box.height)) drawCircle(colors.accent, KNOB.toPx(), Offset(x, y))
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Drag the frame or its edges", Modifier.weight(1f), color = colors.hint, fontFamily = LocalNxFont.current, fontSize = SP_SMALL_SIZE, maxLines = 2)
            NxPillButton("Cancel", NxPillWeight.SECOND, onClick = onCancel)
            NxPillButton("Save", NxPillWeight.MAIN, onClick = { onSave(frame) })
        }
    }
}

/**
 * [part] of the picture as large as fits, its shape kept, copied again [rate] times a second. It copies only while it is
 * drawn: another tab, the menu or a stopped window (whose frames stand still) end or hold it.
 */
@Composable
private fun LivePart(picture: StreamPicture, part: StreamPart, rate: Int, modifier: Modifier = Modifier.fillMaxSize(), over: Modifier = Modifier) {
    var image by remember(picture, part) { mutableStateOf<ImageBitmap?>(null, neverEqualPolicy()) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val (w, h) = streamPartSize(maxWidth, maxHeight, part.aspect(picture.aspect))
        val px = with(LocalDensity.current) { w.roundToPx() to h.roundToPx() }
        LaunchedEffect(picture, part, px, rate) {
            while (true) {
                withFrameNanos { }
                val began = TimeSource.Monotonic.markNow()
                val copy = picture.copy(part, px.first, px.second)
                if (copy != null) image = copy else delay(RETRY_MS)
                // up again a little before the frame it is due on: that frame, not the one after, starts the next copy
                delay((1000L / rate - FRAME_LEAD_MS - began.elapsedNow().inWholeMilliseconds).coerceAtLeast(0))
            }
        }
        val now = image
        Box(Modifier.size(w, h).then(over)) {
            if (now != null) {
                val brush = remember(now, image, px) { picture.brush(now, px.first.toFloat(), px.second.toFloat()) }
                if (brush != null) Canvas(Modifier.fillMaxSize()) { drawRect(brush) }
                else Image(now, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            }
        }
        if (now == null) Text("Waiting for the picture", color = LocalNxColors.current.inkDim, fontFamily = LocalNxFont.current, fontSize = SP_SMALL_SIZE)
    }
}

/** The largest [aspect]-shaped size in [width] x [height]. */
internal fun streamPartSize(width: Dp, height: Dp, aspect: Float): Pair<Dp, Dp> =
    if (width / height > aspect) height * aspect to height else width to width / aspect

private val WHOLE = StreamPart(0f, 0f, 1f, 1f)
private val EDGE = 8.dp
private val GRIP = 26.dp            // how far from an edge a finger still has it
private val LINE = 2.dp
private val KNOB = 5.dp
private const val VIEW_RATE = 30    // copies a second: a map's worth, half a 60 Hz stream's
private const val CHOOSE_RATE = 15
private const val FRAME_LEAD_MS = 6L
private const val RETRY_MS = 200L
private const val BUTTONS_MS = 4_000L
