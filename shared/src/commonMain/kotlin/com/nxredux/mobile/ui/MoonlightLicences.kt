package com.nxredux.mobile.ui

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nxredux.mobile.shared.res.Res
import com.nxredux.mobile.shared.res.nav_icon_info
import com.nxredux.mobile.ui.components.Hint
import com.nxredux.mobile.ui.components.ListSelection
import com.nxredux.mobile.ui.components.NxHintBar
import com.nxredux.mobile.ui.components.NxRichListBody
import com.nxredux.mobile.ui.components.NxRichRow
import com.nxredux.mobile.ui.components.NxTitledBody
import com.nxredux.mobile.ui.components.ScrollPresses
import com.nxredux.mobile.ui.components.nxListInset
import com.nxredux.mobile.ui.components.nxScrollFade
import com.nxredux.mobile.ui.pad.NxButton
import com.nxredux.mobile.ui.theme.LocalNxColors
import com.nxredux.mobile.ui.theme.LocalNxFont
import com.nxredux.mobile.ui.theme.nxDialogBody
import kotlinx.coroutines.flow.MutableStateFlow

/** One part of the app and its licence: [title], who made it and under what ([credit]), and the [file] with the whole text. */
data class MoonlightLicence(val title: String, val credit: String, val file: String)

/** A licence's text while it is read. */
data class MoonlightLicenceText(val licence: MoonlightLicence, val paragraphs: List<String>)

/** The app's version and the licence texts packed into it. */
interface MoonlightLicences {
    val version: String
    fun text(file: String): String
}

/** What the app is made of, each with a text packed into it (`moonlightApp`'s stageLicences; its test opens every file). */
val MOONLIGHT_LICENCES: List<MoonlightLicence> = listOf(
    MoonlightLicence("This app", "NX Redux Mobile · GPL-3.0", "app-gpl-3.0.txt"),
    MoonlightLicence("Moonlight", "Cameron Gutman · GPL-3.0", "moonlight-android.txt"),
    MoonlightLicence("Java libraries", "Bouncy Castle, OkHttp, …", "java-libraries.txt"),
    MoonlightLicence("Android libraries", "Apache License 2.0", "apache-2.0.txt"),
    MoonlightLicence("Pictures", "NX Redux skins, icons", "pictures.txt"),
    MoonlightLicence("Kenney input prompts", "The button pictures · CC0", "kenney-input-prompts.txt"),
)

/** Settings → Licences: the list, and a text over it that UP and DOWN scroll. */
internal class MoonlightLicencesController(
    private val screen: MutableStateFlow<MoonlightPage>,
    private val selection: MutableStateFlow<ListSelection>,
    private val source: MoonlightLicences,
) {
    private var leave: () -> Unit = {}
    val scroll = ScrollPresses()
    val version: String get() = source.version

    fun open(leave: () -> Unit) {
        this.leave = leave
        selection.value = ListSelection(0, MOONLIGHT_LICENCES.size)
        screen.value = MoonlightLicencesPage(MOONLIGHT_LICENCES)
    }

    fun onButton(page: MoonlightLicencesPage, button: NxButton) {
        if (page.reading != null) {
            if (!scroll.press(button) && button == NxButton.B) screen.value = page.copy(reading = null)
            return
        }
        when (button) {
            NxButton.UP -> selection.value = selection.value.up(wrap = true)
            NxButton.DOWN -> selection.value = selection.value.down(wrap = true)
            NxButton.A -> page.list.getOrNull(selection.value.index)?.let { screen.value = page.copy(reading = MoonlightLicenceText(it, licenceParagraphs(source.text(it.file)))) }
            NxButton.B -> leave()
            else -> Unit
        }
    }
}

/** [text] in the pieces the page draws: its paragraphs, a licence's own line breaks inside one joined so it fits any width. */
internal fun licenceParagraphs(text: String): List<String> =
    text.replace("\r\n", "\n").split(Regex("\n[ \t]*\n+")).map { p -> p.trim('\n').lines().joinToString(" ") { it.trim() }.trim() }.filter { it.isNotEmpty() }

@Composable
internal fun MoonlightLicencesScreen(
    page: MoonlightLicencesPage, version: String, scroll: ScrollPresses, selectedIndex: Int,
    onSelect: (Int) -> Unit, onOpen: (Int) -> Unit, modifier: Modifier = Modifier, onHint: (NxButton) -> Unit,
) {
    val reading = page.reading
    if (reading == null) {
        NxRichListBody(
            title = "Licences", titleSuffix = version,
            rows = remember(page.list) { page.list.map { NxRichRow(it.title, it.credit, placeholder = Res.drawable.nav_icon_info) } },
            selectedIndex = selectedIndex,
            hints = listOf(Hint(NxButton.A, "Read"), Hint(NxButton.B, "Back")),
            onSelect = onSelect, onOpen = onOpen, modifier = modifier, onHint = onHint,
        )
        return
    }
    val list = rememberLazyListState()
    val step = with(LocalDensity.current) { 160.dp.toPx() }
    LaunchedEffect(scroll) { scroll.steps.collect { list.animateScrollBy(it * step) } }
    Column(modifier.fillMaxSize()) {
        NxTitledBody(reading.licence.title, Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize().nxScrollFade(list).padding(horizontal = nxListInset()), list) {
                items(reading.paragraphs) {
                    Text(it, color = LocalNxColors.current.listText, fontFamily = LocalNxFont.current, fontSize = nxDialogBody(), modifier = Modifier.padding(vertical = 5.dp))
                }
            }
        }
        NxHintBar(listOf(Hint(NxButton.DOWN, "Scroll"), Hint(NxButton.B, "Back")), onHint = onHint)
    }
}
