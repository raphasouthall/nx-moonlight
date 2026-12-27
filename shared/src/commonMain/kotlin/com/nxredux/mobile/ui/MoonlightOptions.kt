package com.nxredux.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.nxredux.mobile.moonlight.MoonlightOption
import com.nxredux.mobile.moonlight.MoonlightSettings
import com.nxredux.mobile.moonlight.byGroup
import com.nxredux.mobile.shared.res.Res
import com.nxredux.mobile.shared.res.nav_icon_layout
import com.nxredux.mobile.ui.components.Hint
import com.nxredux.mobile.ui.components.ListSelection
import com.nxredux.mobile.ui.components.NxDialog
import com.nxredux.mobile.ui.components.NxRichListBody
import com.nxredux.mobile.ui.components.NxRichRow
import com.nxredux.mobile.ui.pad.NxButton
import kotlinx.coroutines.flow.MutableStateFlow

/** A row of Moonlight's settings page. */
sealed interface MoonlightOptionRow {
    data class Option(val option: MoonlightOption) : MoonlightOptionRow
    data class Reset(val what: MoonlightReset) : MoonlightOptionRow
    data object Licenses : MoonlightOptionRow
}

/** Moonlight's titles too long for a row in the skin's lower screen, said shorter; X (Info) has the title in full. */
internal val MOONLIGHT_ROW_TITLES = mapOf(
    "checkbox_stretch_video" to "Stretch to full screen",
    "list_audio_config" to "Surround sound",
    "checkbox_enable_audiofx" to "System equalizer",
    "seekbar_deadzone" to "Analog stick deadzone",
    "checkbox_multi_controller" to "Detect gamepads",
    "checkbox_usb_driver" to "Xbox USB driver",
    "checkbox_usb_bind_all" to "Replace Xbox driver",
    "checkbox_mouse_emulation" to "Mouse with the gamepad",
    "analog_scrolling" to "Scroll with a stick",
    "checkbox_vibrate_fallback" to "Rumble with the phone",
    "seekbar_vibrate_fallback_strength" to "Phone rumble strength",
    "checkbox_gamepad_touchpad_as_mouse" to "Touchpad is the mouse",
    "checkbox_gamepad_motion_sensors" to "Gamepad motion sensors",
    "checkbox_gamepad_motion_fallback" to "Phone motion sensors",
    "checkbox_touchscreen_trackpad" to "Touchscreen trackpad",
    "checkbox_mouse_nav_buttons" to "Back and forward buttons",
    "checkbox_absolute_mouse_mode" to "Remote desktop mouse",
    "nx_stream_panel" to "Show the bottom screen",
    "seekbar_osc_opacity" to "Controls' opacity",
    "checkbox_enable_pip" to "Picture-in-Picture",
    "checkbox_unlock_fps" to "Unlock frame rates",
    "checkbox_reduce_refresh_rate" to "Lower refresh rate",
    "checkbox_full_range" to "Full range video (test)",
    "checkbox_enable_perf_overlay" to "Performance stats",
    "checkbox_enable_post_stream_toast" to "Latency after a stream",
)

/** The page's two resets, each asked first. */
enum class MoonlightReset(val label: String, val title: String, val ask: String) {
    STREAMING("Reset streaming", "Reset streaming settings?", "Resolution, frame rate, bitrate, video format, HDR, Unlock FPS and Full range go back to Moonlight's defaults."),
    ON_SCREEN("Reset controls layout", "Reset layout?", "Are you sure you want to delete your saved on-screen controls layout?"),
}

/** What lies over the page. */
sealed interface MoonlightOptionsModal {
    data class Confirm(val what: MoonlightReset) : MoonlightOptionsModal
}

/** The page's rows: the options in their groups' order, the resets and the licences last. */
internal fun moonlightOptionRows(settings: MoonlightSettings): List<MoonlightOptionRow> =
    settings.options().byGroup().flatMap { (_, options) -> options.map(MoonlightOptionRow::Option) } +
        MoonlightReset.entries.map(MoonlightOptionRow::Reset) + MoonlightOptionRow.Licenses

/**
 * Settings on the PC list: LEFT / RIGHT (and A) step a row through its values, stored at once; the rows are read again
 * after every change, since one option can change another's. X tells what the row does.
 */
internal class MoonlightOptionsController(
    private val screen: MutableStateFlow<MoonlightPage>,
    private val selection: MutableStateFlow<ListSelection>,
    private val settings: MoonlightSettings,
    private val message: (String, String) -> Unit,
    private val openLicences: () -> Unit,
) {
    private var leave: () -> Unit = {}

    /** The page again on its last row (Licences, which this comes back from). */
    fun reopen() {
        val rows = moonlightOptionRows(settings)
        screen.value = MoonlightOptionsPage(rows)
        selection.value = ListSelection(rows.lastIndex, rows.size)
    }

    fun open(leave: () -> Unit) {
        this.leave = leave
        val rows = moonlightOptionRows(settings)
        screen.value = MoonlightOptionsPage(rows)
        selection.value = ListSelection(0, rows.size)
    }

    private fun refresh() {
        val rows = moonlightOptionRows(settings)
        screen.value = MoonlightOptionsPage(rows)
        selection.value = selection.value.copy(count = rows.size).clampedTo(rows.size)
    }

    fun onButton(page: MoonlightOptionsPage, button: NxButton) {
        when (val m = page.modal) {
            is MoonlightOptionsModal.Confirm -> {
                if (button == NxButton.A) when (m.what) {
                    MoonlightReset.STREAMING -> settings.resetStreaming()
                    MoonlightReset.ON_SCREEN -> settings.resetOnScreenControls()
                }
                if (button == NxButton.A || button == NxButton.B) refresh()
                return
            }
            null -> Unit
        }
        val row = page.rows.getOrNull(selection.value.index)
        when (button) {
            NxButton.UP -> selection.value = selection.value.up(wrap = true)
            NxButton.DOWN -> selection.value = selection.value.down(wrap = true)
            NxButton.L1 -> toGroup(page.rows, -1)
            NxButton.R1 -> toGroup(page.rows, 1)
            NxButton.LEFT -> step(row, -1)
            NxButton.RIGHT -> step(row, 1)
            NxButton.A -> when (row) {
                is MoonlightOptionRow.Option -> step(row, 1)
                is MoonlightOptionRow.Reset -> screen.value = page.copy(modal = MoonlightOptionsModal.Confirm(row.what))
                MoonlightOptionRow.Licenses -> openLicences()
                null -> Unit
            }
            NxButton.X -> (row as? MoonlightOptionRow.Option)?.option?.let { if (it.info.isNotBlank()) message(it.title, it.info) }
            NxButton.B -> leave()
            else -> Unit
        }
    }

    /** L / R: the list is long, so they go to the first row of the group before or after. */
    private fun toGroup(rows: List<MoonlightOptionRow>, by: Int) {
        fun group(i: Int) = (rows[i] as? MoonlightOptionRow.Option)?.option?.group
        val starts = rows.indices.filter { it == 0 || group(it) != group(it - 1) }
        if (starts.isEmpty()) return
        val now = starts.indexOfLast { it <= selection.value.index }.coerceAtLeast(0)
        selection.value = selection.value.copy(index = starts[(now + by).mod(starts.size)])
    }

    private fun step(row: MoonlightOptionRow?, by: Int) {
        val o = (row as? MoonlightOptionRow.Option)?.option?.takeIf { it.enabled && it.values.isNotEmpty() } ?: return
        val from = o.current.coerceAtLeast(0)
        settings.set(o.key, o.values[(from + by).mod(o.values.size)].id)
        refresh()
    }
}

@Composable
internal fun MoonlightOptionsScreen(page: MoonlightOptionsPage, selectedIndex: Int, onSelect: (Int) -> Unit, onOpen: (Int) -> Unit, modifier: Modifier = Modifier, onHint: (NxButton) -> Unit) {
    val row = page.rows.getOrNull(selectedIndex)
    NxRichListBody(
        title = "Settings",
        rows = remember(page.rows) {
            page.rows.map { r ->
                when (r) {
                    is MoonlightOptionRow.Option -> NxRichRow(MOONLIGHT_ROW_TITLES[r.option.key] ?: r.option.title, "${r.option.group.label} · ${r.option.values.getOrNull(r.option.current)?.label ?: "—"}", enabled = r.option.enabled, placeholder = Res.drawable.nav_icon_layout)
                    is MoonlightOptionRow.Reset -> NxRichRow(r.what.label, "Asks first", placeholder = Res.drawable.nav_icon_layout)
                    MoonlightOptionRow.Licenses -> NxRichRow("Licences", "Version, credits and licence texts", placeholder = Res.drawable.nav_icon_layout)
                }
            }
        },
        selectedIndex = selectedIndex,
        hints = buildList {
            add(Hint(NxButton.A, when (row) { is MoonlightOptionRow.Option -> "Change"; is MoonlightOptionRow.Reset -> "Reset"; else -> "Open" }))
            if (row is MoonlightOptionRow.Option) add(Hint(NxButton.X, "Info"))
            add(Hint(NxButton.B, "Back"))
        },
        onSelect = onSelect, onOpen = onOpen, modifier = modifier, onHint = onHint,
    )
    when (val m = page.modal) {
        is MoonlightOptionsModal.Confirm -> NxDialog(m.what.title, m.what.ask, onConfirm = { onHint(NxButton.A) }, confirmLabel = "Reset", onCancel = { onHint(NxButton.B) })
        null -> Unit
    }
}
