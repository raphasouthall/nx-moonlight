package com.nxredux.mobile.moonlight

import com.nxredux.mobile.skin.FrameSpec
import com.nxredux.mobile.skin.GlassScreen
import com.nxredux.mobile.skin.GlassSpec
import com.nxredux.mobile.skin.PieceSpec
import com.nxredux.mobile.skin.SkinPackManifest

/**
 * The pack as a stream draws it: the second screen of a fold board (the stream's trackpad and keys) without the band for a
 * game's touch shortcuts at its foot, which a stream never has. The screen reaches down to its frame's opening, the border
 * under it as deep as the frame's own; the frame keeps its size and place. The same for the picture's own frame where it has
 * such a band (the front screen, and the inner one held sideways). A picture's frame without one stays as it is: a stream
 * made for its size still fits.
 */
fun SkinPackManifest.withWholePanel(): SkinPackManifest = copy(
    layouts = layouts.map { l ->
        val frame = l.frame?.takeIf { it.strip != null && it.glass.screen == GlassScreen.PICTURE }
        if (frame == null && l.pieces.none { it.hasPanelBand }) l
        else l.copy(
            frame = if (frame != null) frame.withoutBand() else l.frame,
            pieces = l.pieces.map { p -> if (p.hasPanelBand) p.withoutPanelBand() else p },
        )
    },
)

private fun FrameSpec.withoutBand(): FrameSpec = copy(strip = null, glass = glass.copy(h = whole(h, hole, glass)))

/** [g]'s height down to the opening of a frame [h] tall. */
private fun whole(h: Int, hole: List<Int>, g: GlassSpec): Int = maxOf(g.h, h - g.y - (if (hole.size == 4) hole[3] else g.y))

private val PieceSpec.hasPanelBand: Boolean get() = strip != null && glass?.screen == GlassScreen.PANEL

private fun PieceSpec.withoutPanelBand(): PieceSpec {
    val g = glass ?: return this
    return copy(strip = null, glass = g.copy(h = whole(h, hole, g)))
}
