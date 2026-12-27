package com.nxredux.mobile.moonlight

import com.nxredux.mobile.skin.GlassScreen
import com.nxredux.mobile.skin.PieceSpec
import com.nxredux.mobile.skin.SkinPackManifest

/**
 * The pack as a stream draws it: the second screen of a fold board (the stream's trackpad and keys) without the band for a
 * game's touch shortcuts at its foot, which a stream never has. The screen reaches down to its frame's opening, the border
 * under it as deep as the frame's own; the frame keeps its size and place. The picture's screen stays as it is: a stream at
 * "This screen" is made for its size.
 */
fun SkinPackManifest.withWholePanel(): SkinPackManifest = copy(
    layouts = layouts.map { l ->
        if (l.pieces.none { it.hasPanelBand }) l
        else l.copy(pieces = l.pieces.map { p -> if (p.hasPanelBand) p.withoutPanelBand() else p })
    },
)

private val PieceSpec.hasPanelBand: Boolean get() = strip != null && glass?.screen == GlassScreen.PANEL

private fun PieceSpec.withoutPanelBand(): PieceSpec {
    val g = glass ?: return this
    val border = if (hole.size == 4) hole[3] else g.y
    return copy(strip = null, glass = g.copy(h = maxOf(g.h, h - g.y - border)))
}
