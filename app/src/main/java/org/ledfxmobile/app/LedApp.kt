package org.ledfxmobile.app

import android.app.Application
import org.ledfxmobile.app.engine.LightEngine
import org.ledfxmobile.app.net.WledDirect
import org.ledfxmobile.app.overlay.FloatingControls

class LedApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WledDirect.init(this)
        LightEngine.init(this)
        FloatingControls.init(this)
    }
}
