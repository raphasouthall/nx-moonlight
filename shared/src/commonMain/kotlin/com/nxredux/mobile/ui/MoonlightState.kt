package com.nxredux.mobile.ui

import com.nxredux.mobile.moonlight.MoonlightController
import com.nxredux.mobile.moonlight.MoonlightLook
import com.nxredux.mobile.moonlight.MoonlightLookSettings
import com.nxredux.mobile.ui.components.DialogFocus
import com.nxredux.mobile.ui.components.ListSelection
import com.nxredux.mobile.ui.keyboard.KeyPos
import com.nxredux.mobile.ui.keyboard.TextEntry
import com.nxredux.mobile.ui.keyboard.TextEntryController
import com.nxredux.mobile.ui.pad.NxButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The Moonlight app: the page showing, its selection and what lies over it, and where a press goes. It is all the state
 * there is; the pages' own logic is in their controllers ([pages]). It opens on the PC list. Main thread only.
 */
class MoonlightState(
    /** The app's name as Android shows it: the PC list's title. */
    val appName: String,
    engine: MoonlightController,
    val look: MoonlightLook,
    licences: MoonlightLicences,
    private val scope: CoroutineScope,
    secondDisplay: () -> Boolean = { false },
    openUrl: (String) -> Unit = {},
    clipboard: () -> String? = { null },
) {
    private val _page = MutableStateFlow<MoonlightPage>(MoonlightHomePage(emptyList()))
    val page: StateFlow<MoonlightPage> = _page.asStateFlow()
    private val _selection = MutableStateFlow(ListSelection(0, 0))
    val selection: StateFlow<ListSelection> = _selection.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _message = MutableStateFlow<Pair<String, String>?>(null)
    /** A title and its text, until OK. */
    val message: StateFlow<Pair<String, String>?> = _message.asStateFlow()
    private val _notice = MutableStateFlow<String?>(null)
    /** One line, gone with the next press or after [NOTICE_MS]. */
    val notice: StateFlow<String?> = _notice.asStateFlow()
    private var noticeJob: Job? = null

    /** The pad's place in an open dialog's buttons; every press runs through it first. */
    val dialogFocus = DialogFocus()

    val pages = MoonlightPages(
        scope, _page, _selection, _error, ::showNotice, { title, text -> _message.value = title to text }, openUrl, engine,
        MoonlightLookSettings(engine.settings, look, secondDisplay), licences,
    )

    private val keyboard = TextEntryController({ pages.prompt(_page.value) }, clipboard)
    /** What the NX keyboard types into; null with no prompt open. */
    val textEntry: StateFlow<TextEntry?> get() = keyboard.entry
    val confirmLabel: String get() = keyboard.confirmLabel
    private var answering = false

    init {
        pages.open()
        scope.launch { _page.collect { keyboard.sync() } }
    }

    fun select(index: Int) { _selection.value = _selection.value.copy(index = index).clampedTo(_selection.value.count) }

    /** A tap on the row the selection is on. */
    fun openSelected() = onButton(NxButton.A)

    /** A press, from the drawn pad, a controller, a hint or a keyboard. [repeat]: a held button's. */
    fun onButton(pressed: NxButton, repeat: Boolean = false) {
        if (repeat && pressed.isShoulder) return
        var button = dialogFocus.press(pressed) ?: return
        val closes = button == NxButton.A || button == NxButton.B
        if (_error.value != null) { if (closes) dismissError(); return }
        if (_message.value != null) { if (closes) dismissMessage(); return }
        if (!answering && keyboard.entry.value != null) button = keyboard.press(button, repeat) ?: return
        dismissNotice()
        pages.onButton(_page.value, button)
    }

    /** Android's Back: what lies over the page, else a level up; false on the PC list with nothing open (the app may close). */
    fun back(): Boolean = when {
        _error.value != null -> { dismissError(); true }
        _message.value != null -> { dismissMessage(); true }
        else -> pages.back(_page.value)
    }

    fun dismissError() { _error.value = null }
    fun dismissMessage() { _message.value = null }

    private fun dismissNotice() { noticeJob?.cancel(); _notice.value = null }

    private fun showNotice(text: String) {
        noticeJob?.cancel()
        _notice.value = text
        noticeJob = scope.launch { delay(NOTICE_MS); _notice.value = null }
    }

    // --- The NX keyboard; an error over the prompt has the input until it is dismissed ---

    fun tapKey(at: KeyPos) { if (_error.value == null) keyboard.tapKeyAt(at)?.let(::promptAnswer) }
    fun tapField(index: Int) { if (_error.value == null) keyboard.tapField(index) }
    fun toggleReveal() { if (_error.value == null) keyboard.toggleReveal() }
    fun type(text: String) { if (_error.value == null) keyboard.type(text)?.let(::promptAnswer) }
    fun paste() { if (_error.value == null) keyboard.paste()?.let(::promptAnswer) }

    /** The prompt hears [button] (A confirm, B cancel) past the keyboard. */
    fun promptAnswer(button: NxButton) {
        answering = true
        try { onButton(button) } finally { answering = false }
    }

    private companion object { const val NOTICE_MS = 3_000L }
}
