package com.nxredux.mobile.moonlight

/** A group of the settings page's rows, as Moonlight's own settings screen groups them. */
enum class MoonlightGroup(val label: String) {
    VIDEO("Video"), AUDIO("Audio"), GAMEPAD("Gamepad"), INPUT("Input"), BOTTOM_SCREEN("Bottom screen"), ON_SCREEN("On-screen controls"),
    HOST("Host"), INTERFACE("Interface"), ADVANCED("Advanced"), LOOK("App"),
}

/**
 * One value of an option: its [id] and [label]. [detail]: a second line under it in the list of values (then every value has
 * one); [summary]: what the settings row says instead of the label.
 */
data class MoonlightValue(val id: String, val label: String, val detail: String? = null, val summary: String = label)

/**
 * A Moonlight setting with every value it can have ([values]): on and off switch at once, the rest are chosen from a list, or
 * on a slider for a number ([range]). [current]: the index of the value in force (-1: none of them). [info]: what the option does, for the row's Info popup. [enabled]: false while an option it
 * depends on is off (the on-screen controls' rows with the controls off): shown dimmed, A does nothing.
 */
data class MoonlightOption(
    val key: String,
    val group: MoonlightGroup,
    val title: String,
    val info: String,
    val values: List<MoonlightValue>,
    val current: Int,
    val enabled: Boolean = true,
    /** The values are a number's steps from least to most. */
    val range: Boolean = false,
) {
    /** Off and on: nothing to choose from. */
    val isSwitch: Boolean get() = values.map { it.id } == listOf("false", "true")
}

/**
 * Moonlight's streaming settings. [options] is rebuilt on every call, so what depends on another option, or on the
 * display, follows a change: a resolution or frame rate resets the bitrate to its default, a missing display feature
 * drops its row, the native resolutions appear.
 */
interface MoonlightSettings {
    /** Every option in page order (grouped by [MoonlightOption.group]); options the device cannot use are left out. */
    fun options(): List<MoonlightOption>

    /** Stores [valueId] (one of the option's [MoonlightOption.values]) under [key], with what that change implies. */
    fun set(key: String, valueId: String)

    /** Deletes the on-screen controls' saved layout (Moonlight's Reset on-screen controls layout). */
    fun resetOnScreenControls()

    /** Back to Moonlight's defaults for resolution, frame rate, bitrate, video format, HDR, unlock FPS and full range. */
    fun resetStreaming()
}

/** The groups of [options] in their order, each with its rows; a group with none is dropped. */
fun List<MoonlightOption>.byGroup(): List<Pair<MoonlightGroup, List<MoonlightOption>>> =
    MoonlightGroup.entries.mapNotNull { g -> filter { it.group == g }.takeIf { it.isNotEmpty() }?.let { g to it } }
