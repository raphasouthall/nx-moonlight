package com.nxredux.mobile.ui

import com.nxredux.mobile.moonlight.MoonlightApps
import com.nxredux.mobile.moonlight.MoonlightController
import com.nxredux.mobile.moonlight.MoonlightHost
import com.nxredux.mobile.moonlight.MoonlightSettings
import com.nxredux.mobile.moonlight.PadButton
import com.nxredux.mobile.moonlight.StreamMenuAction
import com.nxredux.mobile.ui.components.ListSelection
import com.nxredux.mobile.ui.keyboard.EntryField
import com.nxredux.mobile.ui.keyboard.PromptSpec
import com.nxredux.mobile.ui.pad.NxButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Every page of the Moonlight app ([MoonlightState] holds the one showing). Its own type, not one of NX Redux's [Screen]s:
 * NX's menu knows nothing of it.
 */
sealed interface MoonlightPage {
    /** A text field is up. */
    val typing: Boolean get() = false
}

/** The PCs ([host] null) or [host]'s [apps] ([showHidden]: hidden ones too); [modal] lies over either ([MoonlightScreenController]). */
data class MoonlightHomePage(
    val hosts: List<MoonlightHost>,
    val host: MoonlightHost? = null,
    val apps: MoonlightApps? = null,
    val showHidden: Boolean = false,
    val modal: MoonlightModal? = null,
) : MoonlightPage {
    override val typing: Boolean get() = modal is MoonlightModal.Add
}

/** The buttons of a stream's bottom screen; [modal] is a menu, a prompt, a confirm or the help over them ([MoonlightKeysController]). */
data class MoonlightKeysPage(val buttons: List<PadButton>, val modal: MoonlightKeysModal? = null) : MoonlightPage {
    override val typing: Boolean get() = modal is MoonlightKeysModal.Edit
}

/** Moonlight's own settings, one row each ([MoonlightOptionsController]). */
data class MoonlightOptionsPage(val rows: List<MoonlightOptionRow>, val modal: MoonlightOptionsModal? = null) : MoonlightPage

/** A stream runs: its trackpad and key buttons in the menu's own window. */
data object MoonlightStreamPage : MoonlightPage

/** Who made what is in the app ([MoonlightLicence]); [reading] is the one whose text is open ([MoonlightLicencesController]). */
data class MoonlightLicencesPage(val list: List<MoonlightLicence>, val reading: MoonlightLicenceText? = null) : MoonlightPage

/** The pages' controllers and which of them a press, Back or a prompt belongs to; [MoonlightState] has one. */
class MoonlightPages internal constructor(
    scope: CoroutineScope,
    private val screen: MutableStateFlow<MoonlightPage>,
    selection: MutableStateFlow<ListSelection>,
    error: MutableStateFlow<String?>,
    notice: (String) -> Unit,
    message: (String, String) -> Unit,
    openUrl: (String) -> Unit,
    val engine: MoonlightController,
    settings: MoonlightSettings,
    licences: MoonlightLicences,
) {
    internal val home: MoonlightScreenController = MoonlightScreenController(
        scope, screen, selection, error, notice, message, openUrl, engine, openKeys = ::openKeys, openOptions = ::openOptions,
    )
    internal val keys = MoonlightKeysController(screen, selection, error, notice, engine.pad)
    internal val options: MoonlightOptionsController = MoonlightOptionsController(screen, selection, settings, message, openLicences = ::openLicences)
    internal val licences = MoonlightLicencesController(screen, selection, licences)

    /**
     * The pad is the stream's, not the menu's: the stream's page shows and a stream is connected. MENU stays the menu's: it
     * opens the stream's own menu, which has the pad until it shuts.
     */
    val streamOwnsPad: Boolean
        get() = screen.value is MoonlightStreamPage && engine.input.streaming.value && !home.streamMenu.open

    /** The PC list. */
    fun open() = home.open()

    private fun openKeys() = keys.open(leave = ::open)
    private fun openOptions() = options.open(leave = ::open)
    private fun openLicences() = licences.open(leave = { options.reopen() })

    /** [button] on [p]. */
    internal fun onButton(p: MoonlightPage, button: NxButton) {
        when (p) {
            is MoonlightHomePage, MoonlightStreamPage -> home.onButton(p, button)
            is MoonlightKeysPage -> keys.onButton(p, button)
            is MoonlightOptionsPage -> options.onButton(p, button)
            is MoonlightLicencesPage -> licences.onButton(p, button)
        }
    }

    /** Back on [page]: its modal first, else a level up; false on the PC list with nothing to close and no stream to go back to. */
    internal fun back(page: MoonlightPage): Boolean {
        when (page) {
            is MoonlightHomePage -> return home.back(page)
            is MoonlightKeysPage -> keys.back(page)
            is MoonlightOptionsPage -> options.onButton(page, NxButton.B)
            is MoonlightLicencesPage -> licences.onButton(page, NxButton.B)
            MoonlightStreamPage -> if (home.streamMenu.open) home.streamMenu.close() else home.leaveControls()
        }
        return true
    }

    /** The menu came to the front, or left it: PCs are looked for only while one of these pages shows. */
    fun onForeground() = home.onForeground()
    fun onBackground() = home.onBackground()

    /** A stream running above the PC list gets its controls again. False with no stream. */
    fun backToStream(): Boolean = home.backToStream()

    /** A row of the stream's menu chosen in the stream's own window. */
    fun onStreamAction(action: StreamMenuAction) = home.onStreamAction(action)

    /** The prompt [page] has open, for the NX keyboard; null with none. */
    internal fun prompt(page: MoonlightPage): PromptSpec? {
        fun one(id: Any, label: String, value: String, set: (String) -> Unit, confirm: String) = PromptSpec(id, listOf(EntryField(label, value)), listOf(set), confirm)
        return when (page) {
            is MoonlightHomePage -> (page.modal as? MoonlightModal.Add)?.let { one("moonlight-add", "PC address", it.draft, home::draft, "Add") }
            is MoonlightKeysPage -> (page.modal as? MoonlightKeysModal.Edit)?.let {
                one("moonlight-key-${it.step}", it.title, it.draft, keys::draft, if (it.step == MoonlightKeysModal.Edit.Field.LABEL) "Next" else "Save")
            }
            is MoonlightOptionsPage, is MoonlightLicencesPage, MoonlightStreamPage -> null
        }
    }
}
