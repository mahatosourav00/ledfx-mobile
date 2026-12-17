package org.ledfxmobile.app.overlay

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Whether LedFx Mobile's own screen is showing. The floating bubble only appears when it isn't. */
object AppVisibility {
    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible
    fun set(visible: Boolean) { _visible.value = visible }
}

/** User setting and saved position for the floating control bubble. */
object FloatingControls {
    private lateinit var appContext: Context
    private val prefs get() = appContext.getSharedPreferences("overlay", Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        _enabled.value = prefs.getBoolean("enabled", false)
    }

    fun setEnabled(value: Boolean) {
        _enabled.value = value
        prefs.edit().putBoolean("enabled", value).apply()
    }

    fun canDraw(context: Context) = Settings.canDrawOverlays(context)

    /** Opens Android's "Display over other apps" page for this app. */
    fun openPermissionSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Saved bubble position in pixels; x < 0 means "not placed yet". */
    fun position(): Pair<Int, Int> = prefs.getInt("x", -1) to prefs.getInt("y", -1)

    fun savePosition(x: Int, y: Int) {
        prefs.edit().putInt("x", x).putInt("y", y).apply()
    }
}
