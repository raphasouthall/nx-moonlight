package com.nxredux.mobile.moonlight

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20

private const val EGL_OPENGL_ES3_BIT_KHR = 0x40   // EGLExt's, which needs no more than EGL14

/** The GPU's name from a one-pixel GL surface; null when none can be made. Off the main thread. */
internal fun readRenderer(): String? {
    val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    if (display == EGL14.EGL_NO_DISPLAY) return null
    val version = IntArray(2)
    if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
    var surface = EGL14.EGL_NO_SURFACE
    var context = EGL14.EGL_NO_CONTEXT
    try {
        for ((renderable, clientVersion) in listOf(EGL_OPENGL_ES3_BIT_KHR to 3, EGL14.EGL_OPENGL_ES2_BIT to 2)) {
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            val attribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, renderable, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_NONE,
            )
            if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, count, 0) || count[0] < 1) continue
            val config = configs[0] ?: continue
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, clientVersion, EGL14.EGL_NONE), 0)
            if (context == EGL14.EGL_NO_CONTEXT) continue
            surface = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
            if (surface == EGL14.EGL_NO_SURFACE) { EGL14.eglDestroyContext(display, context); context = EGL14.EGL_NO_CONTEXT; continue }
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
                EGL14.eglDestroySurface(display, surface); surface = EGL14.EGL_NO_SURFACE
                EGL14.eglDestroyContext(display, context); context = EGL14.EGL_NO_CONTEXT
                continue
            }
            return GLES20.glGetString(GLES20.GL_RENDERER)?.trim()?.ifEmpty { null }
        }
        return null
    } catch (e: Exception) {
        return null
    } finally {
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread()
        EGL14.eglTerminate(display)
    }
}
