package com.nxredux.mobile.moonlight

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalWindowInfo

/**
 * This window is the lower part of a taller one that two activities share (a half-folded phone's activity embedding: the
 * stream above, the menu below): the skin is laid out for the whole [totalHeightPx] and this window shows it from [offsetYPx]
 * down, so the two halves read as one device with its top screen above and the menu's screen below.
 */
class SplitSkin(val totalHeightPx: Int, val offsetYPx: Int, val hingeYPx: Float? = null)

/** Where the host says whether a window of some height is such a lower part. Its answer reads snapshot state, so a change lays out again. */
object SplitSkins {
    var of: (windowHeightPx: Int) -> SplitSkin? = { null }
}

/** This window's [SplitSkin]; null when it is whole. */
@Composable
internal fun splitSkin(): SplitSkin? = SplitSkins.of(LocalWindowInfo.current.containerSize.height)
