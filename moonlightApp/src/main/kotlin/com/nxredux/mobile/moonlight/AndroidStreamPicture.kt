package com.nxredux.mobile.moonlight

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ColorSpace
import android.graphics.Rect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.limelight.Game
import com.limelight.R
import com.nxredux.mobile.NxLog
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * [game]'s picture, copied from its surface with [PixelCopy]: the last frame the decoder put there is read once more, cut and
 * scaled by the GPU. The decoder goes on writing straight to the screen, so the stream itself takes no other way than without
 * this. A source rectangle is in the stream's own pixels: a small part stays as sharp as the stream has it.
 */
internal class AndroidStreamPicture(private val game: Game) : StreamPicture {
    private val prefs = game.applicationContext.getSharedPreferences("nx_stream_pad", Context.MODE_PRIVATE)
    private val key by lazy { partKey(game.intent.getStringExtra(Game.EXTRA_PC_UUID), game.intent.getIntExtra(Game.EXTRA_APP_ID, 0)) }
    private val size: Pair<Int, Int> get() = game.streamSize.let { it[0].coerceAtLeast(1) to it[1].coerceAtLeast(1) }

    override val aspect: Float get() = size.let { (w, h) -> w.toFloat() / h }

    override var part: StreamPart?
        get() = StreamPart.parse(prefs.getString(key, null))
        set(value) { prefs.edit().apply { if (value == null) remove(key) else putString(key, value.stored()) }.apply() }

    // Two bitmaps in turn: the one on screen is never the one being written.
    private val pair = arrayOfNulls<Bitmap>(2)
    private var turn = 0

    override suspend fun copy(part: StreamPart, maxWidth: Int, maxHeight: Int): ImageBitmap? {
        val surface = game.findViewById<SurfaceView>(R.id.surfaceView)?.holder?.surface?.takeIf { it.isValid } ?: return null
        val (sw, sh) = size
        val (l, t, r, b) = part.pixels(sw, sh)
        val from = Rect(l, t, r, b)
        val scale = minOf(1f, maxWidth.toFloat() / from.width(), maxHeight.toFloat() / from.height())
        val w = (from.width() * scale).toInt().coerceAtLeast(1)
        val h = (from.height() * scale).toInt().coerceAtLeast(1)
        turn = 1 - turn
        val hdr = Build.VERSION.SDK_INT >= 34 && game.tenBit
        val to = pair[turn]?.takeIf { it.width == w && it.height == h && (it.config != Bitmap.Config.ARGB_8888) == hdr } ?: newBitmap(w, h, hdr).also { pair[turn] = it }
        val began = SystemClock.elapsedRealtimeNanos()
        val result = suspendCancellableCoroutine { c ->
            runCatching { PixelCopy.request(surface, from, to, { if (c.isActive) c.resume(it) }, answers) }
                .onFailure { if (c.isActive) c.resume(PixelCopy.ERROR_SOURCE_INVALID) }   // the surface went in between
        }
        count(result, (SystemClock.elapsedRealtimeNanos() - began) / 1e6, w, h)
        return if (result == PixelCopy.SUCCESS) to.asImageBitmap() else null
    }

    /** HDR's own numbers when [hdr]: a copy into an ordinary bitmap comes out at a fifth of the light. */
    private fun newBitmap(w: Int, h: Int, hdr: Boolean): Bitmap =
        if (hdr && Build.VERSION.SDK_INT >= 34) Bitmap.createBitmap(w, h, Bitmap.Config.RGBA_1010102, false, ColorSpace.get(ColorSpace.Named.BT2020_PQ))
        else Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

    private var program: Any? = null   // a RuntimeShader, which phones before Android 13 do not have

    override fun brush(copy: ImageBitmap, width: Float, height: Float): Brush? {
        val bitmap = copy.asAndroidBitmap()
        if (Build.VERSION.SDK_INT < 33 || bitmap.config != Bitmap.Config.RGBA_1010102) return null
        val shader = program as? RuntimeShader ?: RuntimeShader(HDR_SHADER).also { program = it }   // compiled once
        shader.setInputBuffer("picture", BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
        shader.setFloatUniform("scale", bitmap.width / width, bitmap.height / height)
        return ShaderBrush(shader)
    }

    private val measured = (game.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    private val costs = ArrayList<Double>()
    private var since = 0L
    private var lastError = PixelCopy.SUCCESS

    /** A copy that fails is said once per reason; debug builds say every five seconds what the copies cost. */
    private fun count(result: Int, ms: Double, w: Int, h: Int) {
        if (result != lastError) {
            lastError = result
            if (result != PixelCopy.SUCCESS) NxLog.w(TAG, "no copy of the picture: $result")
        }
        if (!measured) return
        val now = SystemClock.elapsedRealtime()
        if (now - since > 10_000) { costs.clear(); since = now }
        costs += ms
        if (now - since < 5_000) return
        costs.sort()
        NxLog.i(TAG, "%.1f copies/s of %dx%d, %.1f ms each (95%% %.1f)".format(costs.size * 1000.0 / (now - since), w, h, costs[costs.size / 2], costs[costs.size * 95 / 100]))
        costs.clear()
        since = now
    }

    internal companion object {
        private const val TAG = "NXPART"

        /** PQ's light over white's 203 nits, BT.2020's colours in sRGB's; what is brighter than white is white. */
        private const val HDR_SHADER = """
            uniform shader picture;
            uniform float2 scale;
            half4 main(float2 at) {
                float3 e = pow(clamp(float3(picture.eval(at * scale).rgb), 0.0, 1.0), float3(1.0 / 78.84375));
                float3 n = pow(max(e - 0.8359375, 0.0) / (18.8515625 - 18.6875 * e), float3(1.0 / 0.1593017578125)) * (10000.0 / 203.0);
                float3 c = float3(
                    dot(n, float3(1.6605, -0.5876, -0.0728)),
                    dot(n, float3(-0.1246, 1.1329, -0.0083)),
                    dot(n, float3(-0.0182, -0.1006, 1.1187)));
                return half4(fromLinearSrgb(half3(clamp(c, 0.0, 1.0))), 1.0);
            }
        """

        private val answers by lazy { Handler(HandlerThread("nx-picture").apply { start() }.looper) }

        /** The part of one app on one PC. */
        fun partKey(pc: String?, app: Int): String = "part:${pc.orEmpty()}:$app"
    }
}
