package com.nxredux.mobile

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import androidx.window.layout.WindowMetricsCalculator
import com.nxredux.mobile.layout.screenClass
import com.nxredux.mobile.moonlight.AndroidMoonlightLook
import com.nxredux.mobile.moonlight.MoonlightMenu
import com.nxredux.mobile.runner.PadKeymap
import com.nxredux.mobile.runner.PadSkinPack
import com.nxredux.mobile.runner.Posture
import com.nxredux.mobile.runner.PostureTracker
import com.nxredux.mobile.runner.SecondScreens
import com.nxredux.mobile.runner.SystemButtonKeys
import com.nxredux.mobile.runner.goImmersive
import com.nxredux.mobile.ui.MoonlightApp
import com.nxredux.mobile.ui.MoonlightFont
import com.nxredux.mobile.ui.MoonlightLicences
import com.nxredux.mobile.ui.MoonlightState
import com.nxredux.mobile.ui.components.LocalRestingBars
import com.nxredux.mobile.ui.games.DecodeUrgency
import com.nxredux.mobile.ui.pad.AxisDirections
import com.nxredux.mobile.ui.pad.InputRouter
import com.nxredux.mobile.ui.pad.LocalFoldInWindow
import com.nxredux.mobile.ui.pad.LocalPosture
import com.nxredux.mobile.ui.pad.LocalSkinPacks
import com.nxredux.mobile.ui.pad.PadEvent
import com.nxredux.mobile.ui.pad.SkinPackSlot
import com.nxredux.moonlight.BuildConfig
import com.nxredux.moonlight.R
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The app: opens on the PC list. A stream started from it opens in this activity's task, above it or beside it on a
 * half-folded phone ([MoonlightMenu]).
 */
class MoonlightActivity : ComponentActivity() {
    private lateinit var state: MoonlightState
    private lateinit var router: InputRouter
    private val menu = MoonlightMenu(this)
    private val frameRateBoost = FrameRateBoost(this)
    private val axes = AxisDirections(::pad)
    private val secondScreens by lazy { SecondScreens(this) }
    private val posture = mutableStateOf<Posture>(Posture.Flat)
    private val foldInWindow = mutableStateOf<Boolean?>(null)

    // The skin's pictures decode on one thread behind the frame; a frame waiting for one raises it.
    @Volatile private var decoderTid = 0
    private val decoder = lazy {
        Executors.newSingleThreadExecutor { r ->
            Thread({ decoderTid = Process.myTid(); decoderPriority(Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "menu-skin").apply { isDaemon = true }
        }
    }
    private val skins = SkinPackSlot { id ->
        PadSkinPack.builtIn(this, id)?.toSource(decoder.value, object : DecodeUrgency {
            override fun raise() = decoderPriority(Process.THREAD_PRIORITY_DISPLAY)
            override fun lower() = decoderPriority(Process.THREAD_PRIORITY_BACKGROUND)
        })
    }

    private fun decoderPriority(priority: Int) {
        if (decoderTid != 0) runCatching { Process.setThreadPriority(decoderTid, priority) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        state = MoonlightState(
            appName = getString(R.string.app_name),
            engine = menu.engine,
            look = AndroidMoonlightLook(this),
            licences = object : MoonlightLicences {
                override val version = BuildConfig.VERSION_NAME
                override fun text(file: String) = assets.open("licences/$file").use { it.readBytes().decodeToString() }
            },
            scope = lifecycleScope,
            secondDisplay = { secondScreens.current.value != null },
            openUrl = { url -> runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) } },
            clipboard = { getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString() },
        )
        // SELECT + START is MENU, for a pad with no MENU button.
        router = InputRouter(lifecycleScope, onPress = { state.onButton(it) }, onRepeat = { state.onButton(it, repeat = true) }, menuChord = true, repeatShoulders = true)
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        window.goImmersive()
        setContent {
            BackHandler { if (!state.back()) finish() }
            CompositionLocalProvider(
                LocalPosture provides posture.value, LocalFoldInWindow provides foldInWindow.value, LocalRestingBars provides true,
                LocalSkinPacks provides { id -> skins[id] },
            ) { MoonlightFont { KeyboardWithoutPage { MoonlightApp(state, ::pad, ::tabletWindow) } } }
        }
        keepKeyFocus()
        menu.start(state, lifecycleScope) { router.releaseAll() }
        PostureTracker(this, area = { windowBounds().height().takeIf { it > 0 }?.let { 0 to it } }, onFold = { foldInWindow.value = it }) { next, angle ->
            NxLog.i("NXAPP", "posture: $next angle=$angle")
            posture.value = next
            menu.posture(next)
        }.start()
    }

    private fun windowBounds() = WindowMetricsCalculator.getOrCreate().computeCurrentWindowMetrics(this).bounds

    private fun tabletWindow(): Boolean = windowBounds().let {
        screenClass(it.width(), it.height(), (minOf(it.width(), it.height()) / resources.displayMetrics.density).toInt()).isTablet
    }

    /** Every pad event (the drawn pad, a controller's keys, its hat and stick): the running stream's, else the pages'. */
    private fun pad(event: PadEvent) {
        if (menu.pad(event)) return
        frameRateBoost.onPad(event)
        router.onEvent(event)
    }

    /** The content view keeps the focus, so a controller's first press after a touch is not lost to leaving touch mode. */
    private fun keepKeyFocus() {
        val root = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) ?: return
        root.isFocusableInTouchMode = true
        root.requestFocus()
        root.viewTreeObserver.addOnGlobalFocusChangeListener { _, now ->
            if (now == null) root.post { if (window.decorView.findFocus() == null) root.requestFocus() }
        }
    }

    /** Keys before the views: Compose would move its own focus with a d-pad's. A prompt gets a keyboard's characters. */
    @Suppress("PARAMETER_NAME_CHANGED_ON_OVERRIDE")   // raw: the key as it came, before SystemButtonKeys.translate
    @SuppressLint("RestrictedApi")   // Activity's own method: only its override in androidx is marked as theirs
    override fun dispatchKeyEvent(raw: KeyEvent): Boolean {
        val event = SystemButtonKeys.translate(this, raw)
        val button = PadKeymap.buttonFor(event.keyCode)
        val down = event.action == KeyEvent.ACTION_DOWN
        if (button != null && (down || event.action == KeyEvent.ACTION_UP)) {
            if (!down) pad(PadEvent.Up(button)) else if (event.repeatCount == 0) pad(PadEvent.Down(button))   // the router repeats a held one
            return true
        }
        if (state.textEntry.value != null) {
            val action = keyboardKeyAction(event.keyCode, event.unicodeChar, chord = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed)
            if (action != KeyboardKeyAction.Pass) {
                if (down) when (action) {
                    is KeyboardKeyAction.Type -> state.type(action.text)
                    KeyboardKeyAction.Backspace -> state.onButton(com.nxredux.mobile.ui.pad.NxButton.B, repeat = event.repeatCount > 0)
                    KeyboardKeyAction.Paste -> state.paste()
                    is KeyboardKeyAction.Press -> state.onButton(action.button)
                    KeyboardKeyAction.Pass -> Unit
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK || event.action != MotionEvent.ACTION_MOVE) return super.onGenericMotionEvent(event)
        axes.update(
            event.getAxisValue(MotionEvent.AXIS_HAT_X), event.getAxisValue(MotionEvent.AXIS_HAT_Y),
            event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_Y),
        )
        return true
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        frameRateBoost.onTouch(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onStart() {
        super.onStart()
        skins.kept?.pictures?.resume()
        secondScreens.start()
    }

    override fun onStop() {
        secondScreens.stop()
        axes.release()
        router.releaseAll()
        frameRateBoost.reset()
        skins.kept?.pictures?.pause()
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.goImmersive()
    }

    override fun onDestroy() {
        if (decoder.isInitialized()) decoder.value.shutdownNow()
        super.onDestroy()
    }
}
