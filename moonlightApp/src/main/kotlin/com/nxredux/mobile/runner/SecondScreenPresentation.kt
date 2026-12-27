package com.nxredux.mobile.runner

import android.annotation.SuppressLint
import android.app.Presentation
import android.graphics.Color
import android.graphics.Point
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** The stream's window on the second display: its panel ([showPanel]) on black, on the [activity]'s lifecycle. */
class SecondScreenPresentation(private val activity: ComponentActivity, display: Display) : Presentation(activity, display) {
    /** Wraps the panel in the app's theme (colours, font); identity until set. */
    var theme: @Composable (@Composable () -> Unit) -> Unit = { it() }
    private var panel by mutableStateOf<(@Composable () -> Unit)?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setCancelable(false)
        window?.let { w ->
            // No key focus: a tap here must not move the buttons off the stream's window (nor Back close this one).
            w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
            w.goImmersive()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) w.attributes = w.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            w.decorView.setViewTreeLifecycleOwner(activity)
            w.decorView.setViewTreeSavedStateRegistryOwner(activity)
        }
        // A big monitor would lay out thousands of dp wide: scale up so its short side is 720 dp (handhelds unchanged).
        @Suppress("DEPRECATION")   // another display's whole size, which nothing else gives on API 26-29
        val size = Point().also { display.getRealSize(it) }
        val density = SecondScreenScale.density(size.x, size.y, context.resources.displayMetrics.density)
        val content = ComposeView(context).apply {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(density, LocalDensity.current.fontScale)) {
                    Box(Modifier.fillMaxSize()) { panel?.let { theme(it) } }
                }
            }
        }
        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.BLACK)
            // Keys are the activity's: a focused view here would only eat the first d-pad press after a tap.
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        // Bars that stay (DeX's taskbar may not hide) pad the panel in.
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(root)
    }

    // Should a key or a stick still arrive here, it is the stream's (the activity's).
    @SuppressLint("RestrictedApi")   // Activity's own method: only its override in androidx is marked as theirs
    override fun dispatchKeyEvent(event: KeyEvent): Boolean = activity.dispatchKeyEvent(event)
    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean = activity.dispatchGenericMotionEvent(ev)

    /** Shows [content] over the whole display, or null to take it away. */
    fun showPanel(content: (@Composable () -> Unit)?) { panel = content }
}
