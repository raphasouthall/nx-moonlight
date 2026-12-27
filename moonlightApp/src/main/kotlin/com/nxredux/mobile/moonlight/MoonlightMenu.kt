package com.nxredux.mobile.moonlight

import android.view.InputDevice
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.Menu
import android.view.MotionEvent
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.nxredux.mobile.runner.PadKeymap
import com.nxredux.mobile.runner.Posture
import com.nxredux.mobile.runner.SystemButtonKeys
import com.nxredux.mobile.ui.MoonlightPages
import com.nxredux.mobile.ui.MoonlightState
import com.nxredux.mobile.ui.MoonlightStreamPage
import com.nxredux.mobile.ui.pad.NxButton
import com.nxredux.mobile.ui.pad.PadEvent
import java.lang.ref.WeakReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Moonlight's side of the menu's activity: it hands the pad and controllers to a running stream, keeps the stream's window
 * and the menu's in step, and stops looking for PCs while the menu is away. The activity makes one, gives its [engine] to
 * [MoonlightState] and calls [start] once that is built.
 */
internal class MoonlightMenu(private val activity: ComponentActivity) {
    val engine: MoonlightController get() = MoonlightService.get(activity)

    private var pages: MoonlightPages? = null
    private var releasePad: () -> Unit = {}
    private var padIsStreams = false

    /** [releasePad] lets go of what the menu's own router holds: the pad is about to be the stream's. */
    fun start(state: MoonlightState, scope: CoroutineScope, releasePad: () -> Unit) {
        val pages = state.pages
        this.pages = pages
        this.releasePad = releasePad
        MoonlightService.menuActivity = WeakReference(activity)   // a stream starts from it: in its task, beside it
        MoonlightSplits.track(activity)
        MoonlightService.streamAction = { action -> activity.runOnUiThread { pages.onStreamAction(action) } }
        MoonlightService.backToStream = { activity.runOnUiThread { pages.backToStream() } }
        // The stream's page up: the stream has the whole window; any other page: the menu shares the window with it.
        scope.launch { state.page.collect { MoonlightSplits.setMenuShown(it !is MoonlightStreamPage) } }
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) = pages.onForeground()
            override fun onStop(owner: LifecycleOwner) = pages.onBackground()
        })
        activity.window.callback = StreamKeys(activity.window.callback)
    }

    /** An on-screen pad press or a controller's, on its way to the menu: true when the stream took it. MENU is always the menu's. */
    fun pad(event: PadEvent): Boolean {
        val stream = pages?.streamOwnsPad == true
        if (stream != padIsStreams) {   // nothing held stays held
            padIsStreams = stream
            if (stream) releasePad() else MoonlightService.gamepad.release()
        }
        if (!stream || event.button == NxButton.MENU) return false
        MoonlightService.gamepad.onPad(event)
        return true
    }

    /** The whole window's fold, for the device a stream shares with the menu (a split's lower part does not hold it). */
    fun posture(now: Posture) {
        if (MoonlightSplits.geometry == null) MoonlightSplits.setHinge((now as? Posture.Tabletop)?.let { (it.hingeTop + it.hingeBottom) / 2f })
    }

    /** A real controller's own events go to the stream whole, sticks and triggers too, before the menu's activity sees them. */
    private inner class StreamKeys(private val menu: Window.Callback) : Window.Callback by menu {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean = toStream(event) || menu.dispatchKeyEvent(event)

        override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
            if (pages?.streamOwnsPad == true && event.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK) {
                MoonlightService.sinkInput.motionEvent(event)
                return true
            }
            return menu.dispatchGenericMotionEvent(event)
        }

        // Java default methods: `by` leaves them at their (empty) defaults.
        override fun onProvideKeyboardShortcuts(data: MutableList<KeyboardShortcutGroup>?, m: Menu?, deviceId: Int) = menu.onProvideKeyboardShortcuts(data, m, deviceId)
        override fun onPointerCaptureChanged(hasCapture: Boolean) = menu.onPointerCaptureChanged(hasCapture)

        private fun toStream(event: KeyEvent): Boolean {
            if (pages?.streamOwnsPad != true) return false
            if (event.source and (InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK) == 0) return false
            if (PadKeymap.buttonFor(SystemButtonKeys.translate(activity, event).keyCode) == NxButton.MENU) return false
            MoonlightService.sinkInput.keyEvent(event)
            return true
        }
    }
}
