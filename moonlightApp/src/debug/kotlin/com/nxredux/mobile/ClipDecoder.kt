package com.nxredux.mobile

import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Debug builds only: plays a video clip, over and over, into the stream's surface through a real MediaCodec decoder, as a
 * PC's stream is, and says once every five seconds how evenly its frames reached the screen (log tag `NXCLIP`). The clip is
 * not in the app: make one and copy it to the app's files as `test-clip.mp4`.
 *
 *     ffmpeg -f lavfi -i testsrc2=size=1920x1080:rate=60:duration=10 -c:v libx264 -pix_fmt yuv420p -bf 0 clip.mp4
 *
 * [decoder]: one by its name (a software one takes 10-bit HDR where the emulator's own does not). [gl]: the way the app does not go, for comparison: the decoder fills a texture, and a GL thread draws it to the stream's
 * surface and a part of it to a second one.
 */
internal class ClipDecoder(private val file: File, private val target: Surface, private val gl: Boolean, private val decoder: String?) {
    @Volatile private var stopped = false
    private val rendered = ArrayList<Long>()
    private val listener = HandlerThread("clip-times").apply { start() }
    private var split: GlSplit? = null

    fun start() { Thread({ runCatching(::play).onFailure { NxLog.w(TAG, "clip: $it") } }, "clip-decoder").start() }
    fun stop() { stopped = true }

    private fun play() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
        val extractor = MediaExtractor().apply { setDataSource(file.path); selectTrack(0) }
        val format = extractor.getTrackFormat(0)
        val codec = if (decoder != null) MediaCodec.createByCodecName(decoder) else MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        val w = format.getInteger(MediaFormat.KEY_WIDTH)
        val h = format.getInteger(MediaFormat.KEY_HEIGHT)
        val out = if (gl) GlSplit(target, w, h).also { split = it }.input else target
        codec.configure(format, out, null, 0)
        codec.setOnFrameRenderedListener({ _, _, nanos -> synchronized(rendered) { rendered += nanos } }, Handler(listener.looper))
        codec.start()
        NxLog.i(TAG, "clip ${w}x$h with ${codec.name} gl=$gl")
        val info = MediaCodec.BufferInfo()
        var next = System.nanoTime()
        var last = next
        var shown = 0
        while (!stopped) {
            val i = codec.dequeueInputBuffer(0)
            if (i >= 0) {
                val n = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                if (n < 0) { extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC); codec.queueInputBuffer(i, 0, 0, 0, 0) }
                else { codec.queueInputBuffer(i, 0, n, System.nanoTime() / 1000, 0); extractor.advance() }
            }
            val o = codec.dequeueOutputBuffer(info, 4_000)
            if (o >= 0) {
                next += FRAME
                val wait = next - System.nanoTime()
                if (wait > 0) Thread.sleep(wait / 1_000_000, (wait % 1_000_000).toInt()) else if (wait < -10 * FRAME) next = System.nanoTime()
                codec.releaseOutputBuffer(o, System.nanoTime())
                shown++
            }
            val now = System.nanoTime()
            if (now - last > 5_000_000_000L) { report(shown, (now - last) / 1e9); shown = 0; last = now }
        }
        codec.stop(); codec.release(); extractor.release(); split?.release(); listener.quitSafely()
    }

    private fun report(shown: Int, seconds: Double) {
        val times = synchronized(rendered) { rendered.toList().also { rendered.clear() } }.sorted()
        val gaps = times.zipWithNext { a, b -> (b - a) / 1e6 }
        val late = gaps.count { it > 25 }   // a frame of a 60 Hz stream that came a refresh late or not at all
        NxLog.i(TAG, "decoded %.1f/s, shown %.1f/s, late %d, longest gap %.1f ms%s".format(
            shown / seconds, times.size / seconds, late, gaps.maxOrNull() ?: 0.0, split?.said().orEmpty()))
    }

    /** The decoder's texture drawn twice: whole to [target], its middle ninth to a small surface nobody shows. */
    private class GlSplit(target: Surface, private val w: Int, private val h: Int) {
        private val thread = HandlerThread("clip-gl", Process.THREAD_PRIORITY_URGENT_DISPLAY).apply { start() }
        private val handler = Handler(thread.looper)
        lateinit var input: Surface
        private lateinit var texture: SurfaceTexture
        private lateinit var display: EGLDisplay
        private lateinit var context: EGLContext
        private lateinit var big: EGLSurface
        private lateinit var small: EGLSurface
        private var program = 0
        private val costs = ArrayList<Double>()

        init {
            val ready = java.util.concurrent.CountDownLatch(1)
            handler.post { setUp(target); ready.countDown() }
            ready.await()
        }

        private fun setUp(target: Surface) {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0)
            val configs = arrayOfNulls<EGLConfig>(1)
            EGL14.eglChooseConfig(display, intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE), 0, configs, 0, 1, IntArray(1), 0)
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            big = EGL14.eglCreateWindowSurface(display, configs[0], target, intArrayOf(EGL14.EGL_NONE), 0)
            small = EGL14.eglCreatePbufferSurface(display, configs[0], intArrayOf(EGL14.EGL_WIDTH, w / 3, EGL14.EGL_HEIGHT, h / 3, EGL14.EGL_NONE), 0)
            EGL14.eglMakeCurrent(display, big, big, context)
            EGL14.eglSwapInterval(display, 0)
            fun shader(type: Int, src: String) = GLES20.glCreateShader(type).also { GLES20.glShaderSource(it, src); GLES20.glCompileShader(it) }
            program = GLES20.glCreateProgram().also {
                GLES20.glAttachShader(it, shader(GLES20.GL_VERTEX_SHADER, "attribute vec4 p; uniform mat4 m; uniform float s; varying vec2 t; void main(){ gl_Position=p; t=(m*vec4(p.xy*0.5*s+0.5,0.,1.)).xy; }"))
                GLES20.glAttachShader(it, shader(GLES20.GL_FRAGMENT_SHADER, "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 t; uniform samplerExternalOES x; void main(){ gl_FragColor=texture2D(x,t); }"))
                GLES20.glLinkProgram(it); GLES20.glUseProgram(it)
            }
            val ids = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).apply { position(0) }
            val p = GLES20.glGetAttribLocation(program, "p")
            GLES20.glEnableVertexAttribArray(p)
            GLES20.glVertexAttribPointer(p, 2, GLES20.GL_FLOAT, false, 0, quad)
            texture = SurfaceTexture(ids[0]).apply { setDefaultBufferSize(w, h); setOnFrameAvailableListener({ draw() }, handler) }
            input = Surface(texture)
        }

        private fun draw() {
            val m = FloatArray(16)
            texture.updateTexImage()
            texture.getTransformMatrix(m)
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "m"), 1, false, m, 0)
            val scale = GLES20.glGetUniformLocation(program, "s")
            for ((surface, s) in listOf(big to 1f, small to 1f / 3)) {
                EGL14.eglMakeCurrent(display, surface, surface, context)
                val size = IntArray(2).also { EGL14.eglQuerySurface(display, surface, EGL14.EGL_WIDTH, it, 0); EGL14.eglQuerySurface(display, surface, EGL14.EGL_HEIGHT, it, 1) }
                GLES20.glViewport(0, 0, size[0], size[1])
                GLES20.glUniform1f(scale, s)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GLES20.glFinish()
                if (surface === big) synchronized(costs) { costs += (System.nanoTime() - texture.timestamp) / 1e6 }
                EGL14.eglSwapBuffers(display, surface)
            }
        }

        /** How long after its release a frame was drawn and could be handed to the screen. */
        fun said(): String = synchronized(costs) { costs.sorted().also { costs.clear() } }.let {
            if (it.isEmpty()) "" else ", drawn after %.1f ms (95%% %.1f)".format(it[it.size / 2], it[it.size * 95 / 100])
        }

        fun release() { handler.post { EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); texture.release(); EGL14.eglDestroyContext(display, context) }; thread.quitSafely() }
    }

    private companion object {
        const val TAG = "NXCLIP"
        const val FRAME = 1_000_000_000L / 60
    }
}
