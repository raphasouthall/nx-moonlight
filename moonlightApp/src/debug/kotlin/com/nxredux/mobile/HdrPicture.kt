package com.nxredux.mobile

import android.hardware.DataSpace
import android.hardware.HardwareBuffer
import android.media.ImageWriter
import android.os.Build
import android.view.Surface
import kotlin.math.pow

/**
 * Debug builds only: eight bars in HDR10 (BT.2020, PQ; 8 bit, as the emulator can't fill 10-bit buffers) put into the stream's surface as a decoder's frames are, for a
 * machine whose decoders cannot give HDR frames. White is 203 nits, HDR's white of a page. [sdr]: the same bars as ordinary sRGB.
 */
internal class HdrPicture(private val target: Surface, private val w: Int, private val h: Int, private val sdr: Boolean) {
    @Volatile private var stopped = false
    fun start() { if (Build.VERSION.SDK_INT >= 34) Thread({ runCatching(::play).onFailure { NxLog.w("NXCLIP", "hdr picture: $it") } }, "hdr-picture").start() }
    fun stop() { stopped = true }

    @androidx.annotation.RequiresApi(34)
    private fun play() {
        val writer = ImageWriter.Builder(target).setWidthAndHeight(w, h).setMaxImages(3)
            .setHardwareBufferFormat(HardwareBuffer.RGBA_8888)
            .setDataSpace(if (sdr) DataSpace.DATASPACE_SRGB else DataSpace.DATASPACE_BT2020_PQ).build()
        NxLog.i("NXCLIP", "hdr picture ${w}x$h sdr=$sdr")
        val row = IntArray(w) { bgr(BARS[it * BARS.size / w].let { c -> if (sdr) c else pq(c) }) }
        var n = 0
        while (!stopped) {
            val image = writer.dequeueInputImage()
            val p = image.planes[0]
            val b = p.buffer.order(java.nio.ByteOrder.LITTLE_ENDIAN)
            for (y in 0 until h) { b.position(y * p.rowStride); b.asIntBuffer().put(row) }
            image.dataSpace = if (sdr) DataSpace.DATASPACE_SRGB else DataSpace.DATASPACE_BT2020_PQ
            writer.queueInputImage(image)
            Thread.sleep(100)
            if (n++ == 20) copies()
        }
        writer.close()
    }

    /** What a copy of the surface gives, by the kind of bitmap: sRGB values of the bars. */
    @androidx.annotation.RequiresApi(34)
    private fun copies() {
        val t = android.os.HandlerThread("copy-test").apply { start() }
        for ((name, config, space) in listOf(
            Triple("8888 srgb", android.graphics.Bitmap.Config.ARGB_8888, android.graphics.ColorSpace.Named.SRGB),
            Triple("F16 srgb", android.graphics.Bitmap.Config.RGBA_F16, android.graphics.ColorSpace.Named.EXTENDED_SRGB),
            Triple("F16 pq", android.graphics.Bitmap.Config.RGBA_F16, android.graphics.ColorSpace.Named.BT2020_PQ),
            Triple("1010102 pq", android.graphics.Bitmap.Config.RGBA_1010102, android.graphics.ColorSpace.Named.BT2020_PQ))) {
            val to = android.graphics.Bitmap.createBitmap(160, 90, config, true, android.graphics.ColorSpace.get(space))
            val done = java.util.concurrent.CountDownLatch(1)
            var result = -1
            runCatching { android.view.PixelCopy.request(target, null, to, { result = it; done.countDown() }, android.os.Handler(t.looper)) }.onFailure { NxLog.w("NXCLIP", "$name $it") }
            done.await(2, java.util.concurrent.TimeUnit.SECONDS)
            NxLog.i("NXCLIP", "copy $name r=$result " + (0..7).joinToString(" ") { i -> to.getColor(10 + 20 * i, 45).let { c -> "%.2f/%.2f/%.2f".format(c.red(), c.green(), c.blue()) } })
        }
        t.quitSafely()
    }

    private fun bgr(c: DoubleArray): Int = c.map { it.coerceAtMost(1.0) }.foldIndexed(255 shl 24) { i, a, v -> a or ((v * 255 + 0.5).toInt() shl (8 * i)) }

    /** BT.2020 PQ. */
    private fun pq(c: DoubleArray): DoubleArray {
        val lin = c.map { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return DoubleArray(3) { i ->
            val y = ((0..2).sumOf { TO_2020[i][it] * lin[it] } * 203 / 10_000).coerceAtLeast(0.0).pow(0.1593017578125)
            ((0.8359375 + 18.8515625 * y) / (1 + 18.6875 * y)).pow(78.84375)
        }
    }

    private companion object {
        const val BRIGHT = 2.06   // about 1000 nits
        val BARS = listOf(doubleArrayOf(1.0, 1.0, 1.0), doubleArrayOf(.5, .5, .5), doubleArrayOf(.1, .1, .1), doubleArrayOf(1.0, 0.0, 0.0),
            doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(0.0, 0.0, 1.0), doubleArrayOf(.8, .45, .35), doubleArrayOf(BRIGHT, BRIGHT, BRIGHT))
        val TO_2020 = listOf(doubleArrayOf(.6274, .3293, .0433), doubleArrayOf(.0691, .9195, .0114), doubleArrayOf(.0164, .0880, .8956))
    }
}
