package com.nxredux.mobile.moonlight

/**
 * Where HDR stands on its way from the PC to this screen, each step as the device itself says it: for the stream's Menu tab,
 * to read out when the colours are wrong. Nothing in it names the PC, its address or the app.
 */
data class StreamHdr(
    /** Settings, HDR. */
    val set: Boolean,
    /** The stream was agreed on with 10-bit video, as HDR needs. */
    val tenBit: Boolean,
    /** What the PC said: null nothing yet, else whether its display is in HDR now. */
    val pc: Boolean?,
    /** The brightest the PC's display says it goes; 0 unknown. */
    val pcNits: Int = 0,
    /** The video's kind, "HEVC"; null before the stream has one. */
    val codec: String? = null,
    /** The colours the decoder says its frames are in, [HDR_PQ] for HDR10; null before the first frame. */
    val transfer: String? = null,
    val standard: String? = null,
    val fullRange: Boolean = false,
    /** The screen the stream is on can show HDR10. */
    val screen: Boolean,
    /** How much brighter than white the screen goes at this moment; null: it doesn't say. */
    val boost: Float? = null,
    /** The picture's corners are rounded for the skin. */
    val rounded: Boolean = false,
) {
    /** The first step that is not HDR, or that all are. */
    val verdict: String get() = when {
        !set -> "off in Settings"
        !screen -> "this screen has no HDR10"
        !tenBit -> "not agreed: the PC or this phone can't, normal colours"
        pc == null -> "waiting for the PC"
        !pc -> "the PC's display is not in HDR"
        transfer == null -> "waiting for the picture"
        transfer != HDR_PQ -> "the PC says HDR, the video is $transfer"
        else -> "on, all the way to the screen"
    }

    val lines: List<String> get() = buildList {
        add("HDR: $verdict")
        if (!set) return@buildList
        add("PC: " + when (pc) { null -> "not said"; true -> if (pcNits > 0) "HDR, up to $pcNits nits" else "HDR"; false -> "SDR" })
        add("Video: " + listOfNotNull(codec, if (tenBit) "10 bit" else "8 bit", standard, transfer, if (fullRange) "full range" else "limited range").joinToString(", "))
        add("Screen: " + (if (screen) "HDR10" else "no HDR10") + (boost?.let { ", now ${times(it)}x white" } ?: "") + if (rounded) ", rounded picture" else "")
    }

    private fun times(v: Float): String = ((v * 10 + 0.5f).toInt()).let { "${it / 10}.${it % 10}" }

    companion object { const val HDR_PQ = "PQ" }
}
