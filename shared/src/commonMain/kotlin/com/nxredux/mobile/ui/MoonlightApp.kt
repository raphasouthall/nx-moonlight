package com.nxredux.mobile.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.setSingletonImageLoaderFactory
import com.nxredux.mobile.ui.components.FooterMode
import com.nxredux.mobile.ui.components.LocalControllerConnected
import com.nxredux.mobile.ui.components.LocalDialogFocus
import com.nxredux.mobile.ui.components.LocalFooterMode
import com.nxredux.mobile.ui.components.LocalHasTouchscreen
import com.nxredux.mobile.ui.components.LocalNxHintBarStart
import com.nxredux.mobile.ui.components.LocalNxPageTyping
import com.nxredux.mobile.ui.components.NxDialog
import com.nxredux.mobile.ui.components.NxOverlayExit
import com.nxredux.mobile.ui.components.footerModeFor
import com.nxredux.mobile.ui.components.inert
import com.nxredux.mobile.ui.components.nxKeyboardTop
import com.nxredux.mobile.ui.components.nxListInset
import com.nxredux.mobile.ui.components.nxScreenInsets
import com.nxredux.mobile.ui.components.overlayShown
import com.nxredux.mobile.ui.keyboard.LocalPromptKeyboard
import com.nxredux.mobile.ui.keyboard.NxKeyboard
import com.nxredux.mobile.ui.keyboard.PromptKeyboard
import com.nxredux.mobile.ui.keyboard.TextEntry
import com.nxredux.mobile.ui.keyboard.keyboardSlideY
import com.nxredux.mobile.ui.keyboard.keyboardTopFor
import com.nxredux.mobile.ui.layouts.LocalLauncherChrome
import com.nxredux.mobile.ui.layouts.LocalRowEdges
import com.nxredux.mobile.ui.layouts.RowEdges
import com.nxredux.mobile.ui.layouts.launcherChromeFor
import com.nxredux.mobile.ui.pad.HandheldShell
import com.nxredux.mobile.ui.pad.LocalPadBelow
import com.nxredux.mobile.ui.pad.LocalSkinPacks
import com.nxredux.mobile.ui.pad.PadEvent
import com.nxredux.mobile.ui.pad.PadVibrationProvider
import com.nxredux.mobile.ui.pad.SkinPad
import com.nxredux.mobile.ui.pad.rememberControllerConnected
import com.nxredux.mobile.ui.pad.rememberHasTouchscreen
import com.nxredux.mobile.ui.theme.LocalNxColors
import com.nxredux.mobile.ui.theme.LocalNxFont
import com.nxredux.mobile.ui.theme.NxDefaults
import com.nxredux.mobile.ui.theme.NxMotion
import com.nxredux.mobile.ui.theme.NxTextSizes
import com.nxredux.mobile.ui.theme.NxTheme
import com.nxredux.mobile.ui.theme.nxColorsFor
import org.jetbrains.compose.resources.painterResource

/**
 * The Moonlight app's one screen: the pad skin with [state]'s page in its glass, the dialogs over it and the NX keyboard.
 * [onPadEvent] gets the drawn pad's buttons; [tabletWindow] is asked whether the window is a tablet-class one (a Fold's inner
 * screen), again whenever its size changes.
 */
@Composable
fun MoonlightApp(state: MoonlightState, onPadEvent: (PadEvent) -> Unit, tabletWindow: () -> Boolean) {
    setSingletonImageLoaderFactory(::nxImageLoader)
    val page by state.page.collectAsState()
    val windowSize = LocalWindowInfo.current.containerSize
    val tablet = remember(windowSize) { tabletWindow() }
    val controller = rememberControllerConnected()
    val touchscreen = rememberHasTouchscreen()
    // The look is plain stored values: a change on the settings page republishes that page, so they are read again with it.
    val look = state.look
    val showPad = remember(page) { look.padSkin } && !controller
    val theme = remember(page) { look.padTheme }
    val vibration = remember(page) { look.padVibration }
    val hints = remember(page) { look.buttonHints }
    val accents = remember(page) { look.accent to look.secondaryAccent }
    val colors = remember(accents) { nxColorsFor(accents.first, accents.second) }
    val packs = LocalSkinPacks.current
    val skin = remember(theme, packs, showPad) { if (showPad) theme.skin?.let(packs) else null }
    Box(Modifier.fillMaxSize().background(NxDefaults.colors.background).windowInsetsPadding(nxScreenInsets())) {
        HandheldShell(
            controllerConnected = controller,
            showPad = showPad,
            skin = skin,
            skinPad = { m, placement, picture, parts -> PadVibrationProvider(vibration) { SkinPad(placement, picture, parts, onPadEvent, m) } },
            tablet = tablet,
            top = { m -> NxTheme(colors) { TopScreen(m) } },
            screen = { m ->
                NxTheme(colors) {
                    Locals(state, footerModeFor(controller, LocalPadBelow.current), hints, touchscreen, controller) {
                        Box(m.background(LocalNxColors.current.background).clipToBounds()) {
                            CompositionLocalProvider(LocalNxPageTyping provides page.typing) { PageInset { Page(state, page) } }
                            Overlays(state)
                            if (!showPad) KeyboardBar(state, Modifier.align(Alignment.BottomCenter))
                        }
                    }
                }
            },
        )
        // A drawn pad: the keyboard covers it while it types, and the page keeps its full height.
        if (showPad) Box(Modifier.align(Alignment.BottomCenter)) {
            NxTheme(colors) { Locals(state, footerModeFor(controller, false), hints, touchscreen, controller) { KeyboardBar(state) } }
        }
    }
}

/** What the pages and the components they are made of read of the window and the settings. */
@Composable
private fun Locals(state: MoonlightState, footer: FooterMode, hints: Boolean, touchscreen: Boolean, controller: Boolean, content: @Composable () -> Unit) {
    val entry by state.textEntry.collectAsState()
    val keyboard = remember(entry) { PromptKeyboard(entry, state::tapField, state::promptAnswer, state::toggleReveal, state.confirmLabel, nx = true) }
    CompositionLocalProvider(
        LocalRowEdges provides remember { RowEdges() },
        LocalPromptKeyboard provides keyboard,
        LocalFooterMode provides footer,
        LocalLauncherChrome provides remember(footer, hints) { launcherChromeFor(hints, footer) },
        LocalHasTouchscreen provides touchscreen,
        LocalControllerConnected provides controller,
        LocalDialogFocus provides state.dialogFocus,
        content = content,
    )
}

/** The pages' words stand on one edge on both sides, the hint bar's too, as on NX Redux's Settings. */
@Composable
private fun PageInset(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(start = settingsPlateStart(), end = settingsPlateEnd())) {
        CompositionLocalProvider(LocalNxHintBarStart provides nxListInset(), content = content)
    }
}

/** [page] drawn for its kind; every page there is has a branch here. */
@Composable
private fun Page(state: MoonlightState, page: MoonlightPage) {
    val index = state.selection.collectAsState().value.index
    val pages = state.pages
    val open: (Int) -> Unit = { state.openSelected() }
    when (page) {
        is MoonlightHomePage -> MoonlightScreen(
            page, index, state::select, open, pages.home::selectModal, pages.home::draft,
            streaming = pages.engine.input.streaming.collectAsState().value, appName = state.appName, onHint = state::onButton,
        )
        is MoonlightKeysPage -> MoonlightKeysScreen(page, index, state::select, open, pages.keys::selectModal, pages.keys::draft, onHint = state::onButton)
        is MoonlightOptionsPage -> MoonlightOptionsScreen(page, index, state::select, open, pages.options::selectModal, onHint = state::onButton)
        is MoonlightLicencesPage -> MoonlightLicencesScreen(page, pages.licences.version, pages.licences.scroll, index, state::select, open, onHint = state::onButton)
        MoonlightStreamPage -> MoonlightControlsPage(pages)
    }
}

/** An error, a message or a notice over the page. */
@Composable
private fun BoxScope.Overlays(state: MoonlightState) {
    val error by state.error.collectAsState()
    val message by state.message.collectAsState()
    val notice by state.notice.collectAsState()
    NxOverlayExit(error) { NxDialog("Problem", it, onConfirm = state::dismissError) }
    NxOverlayExit(message) { (title, text) -> NxDialog(title, text, onConfirm = state::dismissMessage) }
    val kept = remember { arrayOf("") }   // the words stay while they fade out
    notice?.let { kept[0] = it }
    val rise = with(LocalDensity.current) { 8.dp.roundToPx() }
    AnimatedVisibility(
        notice != null, Modifier.align(Alignment.TopCenter),
        enter = fadeIn(NxMotion.settle()) + slideInVertically(NxMotion.settle()) { -rise }, exit = fadeOut(NxMotion.quick()),
    ) {
        Text(
            kept[0], color = LocalNxColors.current.main, fontFamily = LocalNxFont.current, fontWeight = FontWeight.SemiBold, fontSize = NxTextSizes.notice, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp).background(LocalNxColors.current.modalPanel, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

/** The skin's upper glass while the menu has only the lower one to say something in: the app's mark, dim. */
@Composable
private fun TopScreen(modifier: Modifier) {
    Box(modifier.fillMaxSize().background(LocalNxColors.current.background), contentAlignment = Alignment.Center) {
        Image(
            painterResource(MoonlightBrand.LOGO), contentDescription = null, alpha = 0.6f,   // role: the idle logo
            colorFilter = ColorFilter.tint(LocalNxColors.current.listText), modifier = Modifier.size(96.dp),
        )
    }
}

/** The NX keyboard while a prompt types through it: slides up from the bottom of what it is placed on, and down again after. */
@Composable
private fun KeyboardBar(state: MoonlightState, modifier: Modifier = Modifier) {
    val entry by state.textEntry.collectAsState()
    var kept by remember { mutableStateOf<TextEntry?>(null) }
    val hidden = remember { Animatable(1f) }
    val restTop = remember { arrayOfNulls<Float>(1) }
    val up = entry != null
    LaunchedEffect(entry) { entry?.let { kept = it } }
    LaunchedEffect(up) {
        if (up) {
            nxKeyboardTop.value = keyboardTopFor(restTop[0], leaving = false)
            hidden.animateTo(0f, NxMotion.travel())
        } else if (kept != null) {
            nxKeyboardTop.value = null
            hidden.animateTo(1f, NxMotion.settle())
            kept = null
        }
    }
    DisposableEffect(Unit) { onDispose { nxKeyboardTop.value = null } }
    val (shown, leaving) = overlayShown(entry, kept) ?: return
    val confirm = remember { arrayOf("") }
    if (!leaving) confirm[0] = state.confirmLabel
    val leavingNow by rememberUpdatedState(leaving)
    Box(modifier.onGloballyPositioned { restTop[0] = it.positionInRoot().y; nxKeyboardTop.value = keyboardTopFor(restTop[0], leavingNow) }) {
        Box(Modifier.graphicsLayer { translationY = keyboardSlideY(hidden.value, size.height) }) {
            NxKeyboard(shown, onKey = state::tapKey, onHint = state::onButton, confirmLabel = confirm[0])
            if (leaving) Box(Modifier.matchParentSize().inert())
        }
    }
}
