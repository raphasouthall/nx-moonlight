package com.nxredux.mobile

import android.util.Log
import com.nxredux.moonlight.BuildConfig

/** The app's logger: a debug build prints every line, an optimised one warnings and errors only. */
object NxLog {
    fun i(tag: String, msg: String) { if (BuildConfig.DEBUG) Log.i(tag, msg) }
    fun w(tag: String, msg: String, tr: Throwable? = null) { Log.w(tag, msg, tr) }
    fun e(tag: String, msg: String, tr: Throwable? = null) { Log.e(tag, msg, tr) }
}
