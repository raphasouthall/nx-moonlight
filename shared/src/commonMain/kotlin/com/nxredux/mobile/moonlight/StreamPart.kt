package com.nxredux.mobile.moonlight

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A part of the streamed picture (a game's map) that the View tab shows: its edges as shares of the picture's width and
 * height, so it stays the same part at another resolution.
 */
data class StreamPart(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    /** Its shape on a picture of [pictureAspect]: width over height. */
    fun aspect(pictureAspect: Float): Float = width * pictureAspect / height

    /** As stored: ten-thousandths, `left,top,right,bottom`. */
    fun stored(): String = listOf(left, top, right, bottom).joinToString(",") { (it * UNITS).roundToInt().toString() }

    /** Its edges in a picture of [w] x [h] px, at least one px each way. */
    fun pixels(w: Int, h: Int): List<Int> {
        val l = (left * w).roundToInt().coerceIn(0, w - 1)
        val t = (top * h).roundToInt().coerceIn(0, h - 1)
        return listOf(l, t, (right * w).roundToInt().coerceIn(l + 1, w), (bottom * h).roundToInt().coerceIn(t + 1, h))
    }

    /**
     * What a finger at [x], [y] (shares of the picture) takes hold of: a corner or an edge within [reachX], [reachY], else the
     * whole frame from inside it; null: nothing. A small frame keeps its middle third for moving it.
     */
    fun gripAt(x: Float, y: Float, reachX: Float, reachY: Float): PartGrip? {
        if (x < left - reachX || x > right + reachX || y < top - reachY || y > bottom + reachY) return null
        fun near(at: Float, edge: Float, inward: Float, reach: Float, size: Float): Boolean =
            abs(at - edge) <= if ((at - edge) * inward > 0) minOf(reach, size / 3) else reach
        val grip = PartGrip(near(x, left, 1f, reachX, width), near(y, top, 1f, reachY, height), near(x, right, -1f, reachX, width), near(y, bottom, -1f, reachY, height))
        return if (grip == PartGrip.NONE) PartGrip.ALL else grip
    }

    /** The frame after [grip] moved by [dx], [dy]: inside the picture, no side shorter than [MIN]. */
    fun dragged(grip: PartGrip, dx: Float, dy: Float): StreamPart {
        if (grip == PartGrip.ALL) {
            val x = dx.coerceIn(-left, 1f - right)
            val y = dy.coerceIn(-top, 1f - bottom)
            return StreamPart(left + x, top + y, right + x, bottom + y)
        }
        return StreamPart(
            if (grip.left) (left + dx).coerceIn(0f, right - MIN) else left,
            if (grip.top) (top + dy).coerceIn(0f, bottom - MIN) else top,
            if (grip.right) (right + dx).coerceIn(left + MIN, 1f) else right,
            if (grip.bottom) (bottom + dy).coerceIn(top + MIN, 1f) else bottom,
        )
    }

    companion object {
        /** The shortest side of a part, as a share of the picture's. */
        const val MIN = 0.06f
        private const val UNITS = 10_000

        /** Where the frame is before one was ever chosen. */
        val FIRST = StreamPart(0.3f, 0.3f, 0.7f, 0.7f)

        /** [stored] read back; null for nothing, or anything that is no part of a picture. */
        fun parse(stored: String?): StreamPart? {
            val v = stored?.split(",")?.map { it.toIntOrNull() ?: return null } ?: return null
            if (v.size != 4 || v.any { it !in 0..UNITS }) return null
            val (l, t, r, b) = v.map { it / UNITS.toFloat() }
            return StreamPart(l, t, r, b).takeIf { it.width >= MIN - 0.001f && it.height >= MIN - 0.001f }
        }
    }
}

/** The sides of a part's frame a finger holds; [ALL]: the frame as it is, to move it. */
data class PartGrip(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean) {
    companion object {
        val ALL = PartGrip(true, true, true, true)
        val NONE = PartGrip(false, false, false, false)
    }
}

/** The running stream's picture as the View tab reads it: copies of what is on screen, taken only while asked. */
interface StreamPicture {
    /** The whole picture's width over its height. */
    val aspect: Float

    /** The part kept for this PC and app; null: none chosen. */
    var part: StreamPart?

    /**
     * [part] as it is on screen now, no larger than [maxWidth] x [maxHeight] px or than the stream's own pixels; null while there
     * is no picture. The bitmap is good until the copy after the next.
     */
    suspend fun copy(part: StreamPart, maxWidth: Int, maxHeight: Int): ImageBitmap?

    /** Draws [copy] at [width] x [height] px in this window's colours, where the bitmap holds HDR's; null: it is drawn as it is. */
    fun brush(copy: ImageBitmap, width: Float, height: Float): Brush? = null
}
