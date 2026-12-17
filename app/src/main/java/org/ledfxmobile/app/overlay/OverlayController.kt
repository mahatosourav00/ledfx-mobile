package org.ledfxmobile.app.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.ledfxmobile.app.engine.LightEngine
import org.ledfxmobile.app.ui.LedTheme
import kotlin.math.hypot

enum class OverlayMode { DOCKED, BUBBLE, PANEL }

/**
 * Shows the floating bubble over other apps while the engine runs and the app itself is closed.
 * The window never takes focus, so the app underneath (YouTube, …) keeps playing.
 */
class OverlayController(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val density = context.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var params: WindowManager.LayoutParams? = null

    private var mode by mutableStateOf(OverlayMode.BUBBLE)
    private var dockLeft by mutableStateOf(false)
    private var bubbleX = 0
    private var bubbleY = 0
    private var dockJob: Job? = null

    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0
    private var dragged = false

    fun start() {
        scope.launch {
            combine(LightEngine.running, FloatingControls.enabled, AppVisibility.visible) { running, on, appOpen ->
                running && on && !appOpen
            }.distinctUntilChanged().collect { want ->
                if (want && FloatingControls.canDraw(context)) show() else hide()
            }
        }
    }

    fun release() {
        scope.cancel()
        hide()
    }

    // ---------------------------------------------------------------- window

    private fun screenW() = context.resources.displayMetrics.widthPixels
    private fun screenH() = context.resources.displayMetrics.heightPixels
    private fun dp(v: Int) = (v * density).toInt()
    private fun panelWidthDp() = minOf(PANEL_DP, (screenW() / density).toInt() - 16)
    private fun panelMaxHeightDp() = minOf(PANEL_MAX_HEIGHT_DP, (screenH() / density).toInt() - 96)

    private fun show() {
        if (view != null) return
        val (sx, sy) = FloatingControls.position()
        dockLeft = sx in 0 until screenW() / 2
        bubbleY = (if (sy >= 0) sy else screenH() / 3).coerceIn(0, screenH() - dp(BUBBLE_DP))
        bubbleX = edgeX(BUBBLE_DP)
        mode = OverlayMode.BUBBLE

        val o = OverlayOwner()
        val v = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            o.attachTo(this)
            setContent {
                LedTheme {
                    OverlayContent(
                        mode = mode,
                        dockLeft = dockLeft,
                        panelWidthDp = panelWidthDp(),
                        panelMaxHeightDp = panelMaxHeightDp(),
                        onBubbleTouch = ::onBubbleTouch,
                        onCollapse = { applyMode(OverlayMode.BUBBLE) },
                        onOpenApp = {
                            applyMode(OverlayMode.BUBBLE)
                            context.startActivity(
                                context.packageManager.getLaunchIntentForPackage(context.packageName)
                                    ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                    )
                }
            }
        }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = bubbleX
            y = bubbleY
        }
        try {
            wm.addView(v, p)
        } catch (e: Exception) {
            return   // permission revoked or window refused; stay hidden
        }
        o.start()
        view = v; owner = o; params = p
        scheduleDock()
        // Keep the opened panel fully on screen once its real height is known.
        v.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val lp = params ?: return@addOnLayoutChangeListener
            val h = bottom - top
            if (mode == OverlayMode.PANEL && h > 0 && lp.y + h > screenH()) {
                lp.y = (screenH() - h).coerceAtLeast(0)
                view?.let { runCatching { wm.updateViewLayout(it, lp) } }
            }
        }
    }

    private fun hide() {
        view?.let { runCatching { wm.removeView(it) } }
        owner?.destroy()
        dockJob?.cancel()
        view = null; owner = null; params = null
    }

    /** Left or right screen edge for a window [widthDp] wide. */
    private fun edgeX(widthDp: Int) = if (dockLeft) 0 else (screenW() - dp(widthDp)).coerceAtLeast(0)

    private fun widthDpOf(m: OverlayMode) = if (m == OverlayMode.DOCKED) TAB_DP else BUBBLE_DP

    private fun applyMode(newMode: OverlayMode) {
        val p = params ?: return
        mode = newMode
        bubbleX = edgeX(BUBBLE_DP)
        when (newMode) {
            OverlayMode.DOCKED -> { p.x = edgeX(TAB_DP); p.y = bubbleY }
            OverlayMode.BUBBLE -> { p.x = bubbleX; p.y = bubbleY }
            OverlayMode.PANEL -> {
                p.x = bubbleX.coerceIn(0, (screenW() - dp(panelWidthDp())).coerceAtLeast(0))
                p.y = bubbleY.coerceIn(0, (screenH() - dp(panelMaxHeightDp())).coerceAtLeast(0))
            }
        }
        view?.let { runCatching { wm.updateViewLayout(it, p) } }
        scheduleDock()
    }

    /** The bubble tucks itself away to a small edge arrow after a few idle seconds. */
    private fun scheduleDock() {
        dockJob?.cancel()
        if (mode != OverlayMode.BUBBLE) return
        dockJob = scope.launch {
            delay(DOCK_AFTER_MS)
            if (mode == OverlayMode.BUBBLE) applyMode(OverlayMode.DOCKED)
        }
    }

    /**
     * Drag moves the bubble (using screen coordinates, since the window moves with the finger).
     * A tap on the edge arrow brings the bubble out; a tap on the bubble opens the panel.
     */
    private fun onBubbleTouch(e: MotionEvent): Boolean {
        val p = params ?: return false
        val w = dp(widthDpOf(mode))
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dockJob?.cancel()
                downRawX = e.rawX; downRawY = e.rawY
                startX = p.x; startY = p.y
                dragged = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downRawX
                val dy = e.rawY - downRawY
                if (!dragged && hypot(dx, dy) > slop) dragged = true
                if (dragged) {
                    p.x = (startX + dx).toInt().coerceIn(0, screenW() - w)
                    p.y = (startY + dy).toInt().coerceIn(0, screenH() - dp(BUBBLE_DP))
                    view?.let { runCatching { wm.updateViewLayout(it, p) } }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (dragged) {
                    // Snap to the nearest side edge and remember where it is.
                    dockLeft = p.x + w / 2 < screenW() / 2
                    bubbleY = p.y
                    applyMode(mode)
                    FloatingControls.savePosition(bubbleX, bubbleY)
                } else if (mode == OverlayMode.DOCKED) {
                    applyMode(OverlayMode.BUBBLE)
                } else {
                    applyMode(OverlayMode.PANEL)
                }
            }
            MotionEvent.ACTION_CANCEL -> scheduleDock()
        }
        return true
    }

    companion object {
        const val BUBBLE_DP = 56
        const val TAB_DP = 22
        const val DOCK_AFTER_MS = 4000L
        const val PANEL_DP = 320
        const val PANEL_MAX_HEIGHT_DP = 560
    }
}
