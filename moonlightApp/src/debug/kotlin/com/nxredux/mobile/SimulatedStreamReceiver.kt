package com.nxredux.mobile

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.limelight.Game
import java.io.File

/**
 * Debug builds only. `adb shell am broadcast -n com.nxredux.moonlight.dev/com.nxredux.mobile.SimulatedStreamReceiver`: the
 * next streams never connect to the PC. Their window goes straight to the connected state with a test picture, so the skin,
 * the panel, the stream menu and the split can be looked at without a PC that sends video. Nothing is received or sent.
 */
class SimulatedStreamReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra("model")?.let {
            com.nxredux.mobile.moonlight.AndroidMoonlightSettings.modelForTest = it   // the emulator as another phone: its known screens
            if (intent.getBooleanExtra("only", false)) return
        }
        codec = intent.getStringExtra("codec")
        gl = intent.getBooleanExtra("gl", false)
        bars = intent.getStringExtra("bars")
        if (on) return
        on = true
        (context.applicationContext as Application).registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (activity !is Game) return
                // The surface's callback connects unless a connection was attempted already: said now, since the surface may
                // come before the posted part. That waits for the end of the onCreate this is called from, for its views.
                Game::class.java.getDeclaredField("attemptedConnection").apply { isAccessible = true }.setBoolean(activity, true)
                Handler(Looper.getMainLooper()).post { simulate(activity) }
            }
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        NxLog.i("NXAPP", "simulated stream: on")
    }

    private fun simulate(game: Game) {
        val view = Game::class.java.getDeclaredField("streamView").apply { isAccessible = true }.get(game) as SurfaceView? ?: return
        // A clip in the app's files is decoded into the surface, as a stream is ([ClipDecoder]); without one, a still picture.
        val clip = File(game.filesDir, "test-clip.mp4").takeIf { it.exists() }
        var decoder: ClipDecoder? = null
        var still: HdrPicture? = null
        fun picture(holder: SurfaceHolder) {
            if (bars != null) { if (bars != "sdr") sayHdr(game); if (still == null) still = HdrPicture(holder.surface, game.streamSize[0], game.streamSize[1], bars == "sdr").also { it.start() }; return }
            if (clip != null) { if (decoder == null) decoder = ClipDecoder(clip, holder.surface, gl, codec).also { it.start() }; return }
            val canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
            try { draw(canvas) } finally { holder.unlockCanvasAndPost(canvas) }
        }
        view.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) = Unit
            override fun surfaceDestroyed(holder: SurfaceHolder) { decoder?.stop(); decoder = null; still?.stop(); still = null }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = picture(holder)
        })
        if (view.holder.surface.isValid) picture(view.holder)
        view.post { game.connectionStarted() }
    }

    /** What a real HDR stream leaves in its decoder: the PC's word, and the decoder's on its frames. */
    private fun sayHdr(game: Game) {
        val d = game.decoderRenderer
        fun set(name: String, value: Any) = d.javaClass.getDeclaredField(name).apply { isAccessible = true }.set(d, value)
        set("videoFormat", com.limelight.nvstream.jni.MoonBridge.VIDEO_FORMAT_H265_MAIN10)
        set("hostHdr", true)
        set("currentHdrMetadata", ByteArray(26).also { it[16] = 0xE8.toByte(); it[17] = 3 })
        set("outputFormat", android.media.MediaFormat().apply {
            setInteger("color-transfer", 6); setInteger("color-standard", 6); setInteger("color-range", 2)
        })
    }

    /** Plainly a test picture: sky and ground, a frame at its edges (cut-off sides show), and the words. */
    private fun draw(c: Canvas) {
        val w = c.width.toFloat()
        val h = c.height.toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h, Color.rgb(24, 40, 84), Color.rgb(196, 120, 84), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = null
        p.color = Color.rgb(28, 44, 40)
        c.drawRect(0f, h * 0.72f, w, h, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = h / 90
        p.color = Color.WHITE
        c.drawRect(p.strokeWidth, p.strokeWidth, w - p.strokeWidth, h - p.strokeWidth, p)
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.textSize = minOf(h / 8, w / 14)
        c.drawText("TEST PICTURE", w / 2, h * 0.45f, p)
        p.textSize /= 2
        c.drawText("simulated stream, no PC", w / 2, h * 0.45f + p.textSize * 1.8f, p)
    }

    private companion object { var on = false; var gl = false; var codec: String? = null; var bars: String? = null }
}
