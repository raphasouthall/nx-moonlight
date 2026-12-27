package com.nxredux.mobile.runner

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.nxredux.mobile.NxLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Fold posture detection for [activity] (a pad skin's hinge): follows WindowManager's folding feature while started and, while a feature is
 * present, the hinge angle sensor (for foldables that report the feature flat at a laptop angle, [postureFromHinge]).
 * [area] gives the laid-out area's top in window px and its height (null: not laid out yet); [onChange] gets each
 * posture change, debounced by [DEBOUNCE_MS], with the hinge angle it was decided at.
 *
 * Construction touches no system service (safe as an activity field, before onCreate); call [start] from onCreate.
 */
class PostureTracker(
    private val activity: ComponentActivity,
    private val area: () -> Pair<Int, Int>?,
    /** Each window layout report: whether a fold runs through the window (flat or not). */
    private val onFold: (Boolean) -> Unit = {},
    private val onChange: (posture: Posture, angle: Float?) -> Unit,
) {
    var posture: Posture = Posture.Flat
        private set
    private var fold: FoldingFeature? = null
    private var angle: Float? = null
    private var pending: Posture? = null
    private var pendingJob: Job? = null

    /**
     * The hinge angle sensor, registered only while started and a folding feature is present. Lazy: an activity's
     * system services are not there before onCreate, and the tracker may be a field.
     */
    private val sensors by lazy { activity.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    private val hingeSensor: Sensor? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) sensors?.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE) else null
    }
    private var listening = false
    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            angle = event.values.firstOrNull()
            update()
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun start() {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).collect { info ->
                        fold = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
                        fold?.let { NxLog.i("NXAPP", "fold: state=${it.state} orientation=${it.orientation} bounds=${it.bounds}") }
                        onFold(fold != null)
                        listen(fold != null)
                        update()
                    }
                } finally {
                    listen(false)
                }
            }
        }
    }

    /** Re-decides from the last feature and angle (also when the area's size changes). */
    fun update() {
        val f = fold
        val (top, height) = area() ?: return
        val next = if (f == null) Posture.Flat else postureFromHinge(
            halfOpened = f.state == FoldingFeature.State.HALF_OPENED,
            horizontal = f.orientation == FoldingFeature.Orientation.HORIZONTAL,
            top = f.bounds.top - top, bottom = f.bounds.bottom - top, windowH = height,
            hingeAngle = angle, previous = posture,
        )
        if (next == posture) {
            pendingJob?.cancel(); pendingJob = null; pending = null
            return
        }
        if (next == pending) return   // already waiting to commit it: the sensor's stream must not keep restarting the wait
        pending = next
        pendingJob?.cancel()
        pendingJob = activity.lifecycleScope.launch {
            delay(DEBOUNCE_MS)
            pending = null
            posture = next
            onChange(next, angle)
        }
    }

    private fun listen(on: Boolean) {
        val s = hingeSensor ?: return
        if (on == listening) return
        listening = on
        if (on) sensors?.registerListener(listener, s, SensorManager.SENSOR_DELAY_NORMAL)
        else {
            sensors?.unregisterListener(listener)
            angle = null
        }
    }

    companion object {
        const val DEBOUNCE_MS = 200L
    }
}
