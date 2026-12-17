package org.ledfxmobile.app

import android.app.Application
import org.ledfxmobile.app.engine.LightEngine
import org.ledfxmobile.app.overlay.FloatingControls

class LedApp : Application() {
    override fun onCreate() {
        super.onCreate()
        LightEngine.init(this)
        FloatingControls.init(this)
    }
}
