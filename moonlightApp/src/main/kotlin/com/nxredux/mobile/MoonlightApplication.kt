package com.nxredux.mobile

import android.app.Application
import com.nxredux.mobile.moonlight.MoonlightService
import com.nxredux.mobile.ui.initComposeResources

/** Everything Moonlight needs at process start, before the PC list or a stream can open. */
class MoonlightApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initComposeResources(this)   // the second display's window reads fonts before any activity's composition
        MoonlightService.install(this)
    }
}
