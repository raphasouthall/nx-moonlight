package com.nxredux.mobile.moonlight

import android.media.MediaFormat
import android.os.Build
import android.view.Display
import com.limelight.Game
import com.limelight.nvstream.jni.MoonBridge

/** The stream's video is 10 bit: HDR when the PC's display is, and the same kind of frames when it is not. */
internal val Game.tenBit: Boolean get() = (decoderRenderer?.activeVideoFormat ?: 0) and MoonBridge.VIDEO_FORMAT_MASK_10BIT != 0

/** Where HDR stands in [game] now ([StreamHdr]); [display]: the one its window is on. */
internal fun streamHdr(game: Game, display: Display?): StreamHdr {
    val decoder = game.decoderRenderer
    val shown = decoder?.shownFormat
    fun key(name: String): Int? = shown?.let { f -> if (f.containsKey(name)) runCatching { f.getInteger(name) }.getOrNull() else null }
    val format = decoder?.activeVideoFormat ?: 0
    return StreamHdr(
        set = game.isHdrSet,
        tenBit = game.tenBit,
        pc = decoder?.hostHdr,
        pcNits = decoder?.hostHdrNits ?: 0,
        codec = when {
            format and MoonBridge.VIDEO_FORMAT_MASK_AV1 != 0 -> "AV1"
            format and MoonBridge.VIDEO_FORMAT_MASK_H265 != 0 -> "HEVC"
            format and MoonBridge.VIDEO_FORMAT_MASK_H264 != 0 -> "H.264"
            else -> null
        },
        transfer = if (shown == null) null else when (val t = key(MediaFormat.KEY_COLOR_TRANSFER)) {
            MediaFormat.COLOR_TRANSFER_ST2084 -> StreamHdr.HDR_PQ
            MediaFormat.COLOR_TRANSFER_HLG -> "HLG"
            MediaFormat.COLOR_TRANSFER_SDR_VIDEO -> "SDR"
            null -> "of no named kind"
            else -> "of kind $t"
        },
        standard = when (key(MediaFormat.KEY_COLOR_STANDARD)) {
            MediaFormat.COLOR_STANDARD_BT2020 -> "BT.2020"
            MediaFormat.COLOR_STANDARD_BT709 -> "BT.709"
            MediaFormat.COLOR_STANDARD_BT601_NTSC, MediaFormat.COLOR_STANDARD_BT601_PAL -> "BT.601"
            else -> null
        },
        fullRange = key(MediaFormat.KEY_COLOR_RANGE) == MediaFormat.COLOR_RANGE_FULL,
        screen = display?.hdrCapabilities?.supportedHdrTypes?.contains(Display.HdrCapabilities.HDR_TYPE_HDR10) == true,
        boost = if (Build.VERSION.SDK_INT >= 34 && display?.isHdrSdrRatioAvailable == true) display.hdrSdrRatio else null,
        rounded = game.isStreamRounded,
    )
}
