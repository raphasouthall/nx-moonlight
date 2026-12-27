package com.nxredux.mobile.moonlight

import android.content.Context
import androidx.core.content.edit
import com.nxredux.mobile.runner.BottomScreen
import com.nxredux.mobile.settings.AccentPreset
import com.nxredux.mobile.settings.PadTheme
import com.nxredux.mobile.settings.PadVibration
import com.nxredux.mobile.settings.SecondaryAccent

/**
 * [MoonlightLook] in the file and under the names the app's emulator versions (up to 0.1.11) used, so an update keeps the
 * skin, colours and screens that were set. Whatever else is in that file is left alone.
 */
internal class AndroidMoonlightLook(context: Context) : MoonlightLook {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override var padSkin: Boolean
        get() = prefs.getBoolean("pad_skin", true)
        set(value) = prefs.edit { putBoolean("pad_skin", value) }
    override var padTheme: PadTheme
        get() = PadTheme.entries.firstOrNull { it.name == prefs.getString("pad_theme", null) } ?: PadTheme.DEFAULT
        set(value) = prefs.edit { putString("pad_theme", value.name) }
    override var padVibration: PadVibration
        get() = PadVibration.fromStored(prefs.getString("pad_vibration", null))
        set(value) = prefs.edit { putString("pad_vibration", value.name) }
    override var accent: AccentPreset
        get() = AccentPreset.fromId(prefs.getString("menu_accent", null))
        set(value) = prefs.edit { putString("menu_accent", value.id) }
    override var secondaryAccent: SecondaryAccent
        get() = SecondaryAccent.fromId(prefs.getString("menu_accent2", null))
        set(value) = prefs.edit { putString("menu_accent2", value.id) }
    override var buttonHints: Boolean
        get() = prefs.getBoolean("menu_button_hints", true)
        set(value) = prefs.edit { putBoolean("menu_button_hints", value) }
    override var secondScreen: Boolean
        get() = prefs.getBoolean("second_screen", true)
        set(value) = prefs.edit { putBoolean("second_screen", value) }
    override var bottomScreen: BottomScreen
        get() = BottomScreen.parse(prefs.getString("bottom_screen", null))
        set(value) = prefs.edit { putString("bottom_screen", value.value) }

    /** A controller's buttons as an emulator version was told to read them; the app has no page to change it. */
    val systemButtons: String get() = prefs.getString("system_buttons", null).orEmpty()

    companion object { const val PREFS_NAME = "nx-mobile" }
}
