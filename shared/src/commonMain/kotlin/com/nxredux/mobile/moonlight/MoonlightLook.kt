package com.nxredux.mobile.moonlight

import com.nxredux.mobile.runner.BottomScreen
import com.nxredux.mobile.settings.AccentPreset
import com.nxredux.mobile.settings.PadTheme
import com.nxredux.mobile.settings.PadVibration
import com.nxredux.mobile.settings.SecondaryAccent

/** What the app itself is set to beside Moonlight's streaming settings: its pad skin, colours and screens. Stored by the platform. */
interface MoonlightLook {
    /** The menu's pad skin; off, the pages have the whole screen and no buttons. */
    var padSkin: Boolean
    var padTheme: PadTheme
    var padVibration: PadVibration
    var accent: AccentPreset
    var secondaryAccent: SecondaryAccent
    /** The hint bar under the pages. */
    var buttonHints: Boolean
    /** A second display carries the trackpad and keys while a stream runs. */
    var secondScreen: Boolean
    var bottomScreen: BottomScreen
}

/**
 * Moonlight's own settings ([stream]) with the app's ([look]) as two more groups under them, so one page has them all.
 * [secondDisplay]: a second display is there now; without one its two rows are left out.
 */
class MoonlightLookSettings(private val stream: MoonlightSettings, private val look: MoonlightLook, private val secondDisplay: () -> Boolean) : MoonlightSettings by stream {
    override fun options(): List<MoonlightOption> = stream.options() + listOfNotNull(
        choice(PAD_SKIN, "Menu skin", "The handheld drawn round the menu, and round the stream while it shares the screen with the menu. Off: the pages have the whole screen.",
            listOf(MoonlightValue(OFF, "Off")) + PadTheme.entries.map { MoonlightValue(it.name, themeLabel(it)) }, if (look.padSkin) look.padTheme.name else OFF),
        choice(VIBRATION, "Button vibration", "How strongly the drawn buttons tick under a finger.",
            PadVibration.entries.map { MoonlightValue(it.name, it.label) }, look.padVibration.name),
        choice(ACCENT, "Accent", "The colour of the selected row and of what matters on a page.",
            AccentPreset.entries.map { MoonlightValue(it.id, it.label) }, look.accent.id),
        choice(ACCENT2, "Secondary accent", "The darker colour beside the accent. Auto follows the accent.",
            SecondaryAccent.entries.map { MoonlightValue(it.id, it.label) }, look.secondaryAccent.id),
        choice(HINTS, "Button hints", "The line under each page that says what the buttons do.", ON_OFF, look.buttonHints.toString()),
        if (secondDisplay()) choice(SECOND_SCREEN, "Second display", "Put the trackpad and the key buttons on the other display while a stream runs.",
            ON_OFF, look.secondScreen.toString(), MoonlightGroup.BOTTOM_SCREEN) else null,
        if (secondDisplay()) choice(BOTTOM_SCREEN, "Trackpad goes on", "Which display has the trackpad and keys. Auto: the one that is less wide.",
            BottomScreen.entries.map { MoonlightValue(it.value, bottomLabel(it)) }, look.bottomScreen.value, MoonlightGroup.BOTTOM_SCREEN) else null,
    )

    override fun set(key: String, valueId: String) {
        when (key) {
            PAD_SKIN -> {
                look.padSkin = valueId != OFF
                PadTheme.entries.firstOrNull { it.name == valueId }?.let { look.padTheme = it }
            }
            VIBRATION -> look.padVibration = PadVibration.fromStored(valueId)
            ACCENT -> look.accent = AccentPreset.fromId(valueId)
            ACCENT2 -> look.secondaryAccent = SecondaryAccent.fromId(valueId)
            HINTS -> look.buttonHints = valueId.toBoolean()
            SECOND_SCREEN -> look.secondScreen = valueId.toBoolean()
            BOTTOM_SCREEN -> look.bottomScreen = BottomScreen.parse(valueId)
            else -> stream.set(key, valueId)
        }
    }

    private fun choice(key: String, title: String, info: String, values: List<MoonlightValue>, current: String, group: MoonlightGroup = MoonlightGroup.LOOK) =
        MoonlightOption(key, group, title, info, values, values.indexOfFirst { it.id == current })

    private fun themeLabel(t: PadTheme) = t.name.removePrefix("NX_").lowercase().replaceFirstChar { it.uppercase() }

    private fun bottomLabel(b: BottomScreen) = when (b) {
        BottomScreen.AUTO -> "Auto"
        BottomScreen.MAIN -> "Main display"
        BottomScreen.SECOND -> "Second display"
    }

    companion object {
        const val PAD_SKIN = "look_pad_skin"
        const val VIBRATION = "look_vibration"
        const val ACCENT = "look_accent"
        const val ACCENT2 = "look_accent2"
        const val HINTS = "look_hints"
        const val SECOND_SCREEN = "look_second_screen"
        const val BOTTOM_SCREEN = "look_bottom_screen"
        const val OFF = "off"
        private val ON_OFF = listOf(MoonlightValue("false", "Off"), MoonlightValue("true", "On"))
    }
}

/**
 * The values an option offers, with the [stored] one always among them. A resolution or frame rate chosen on one
 * display may not be offered on the next (a Fold's cover screen does 60 Hz where its inner one does 120): the stream still
 * uses what was chosen, so the page says so ([label] and [why]) and never stores another in its place.
 */
fun List<MoonlightValue>.keepingStored(stored: String, why: String = "other screen", label: (String) -> String): List<MoonlightValue> =
    if (any { it.id == stored }) this else this + MoonlightValue(stored, label(stored) + " ($why)")
