package org.ledfxmobile.app.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Network
import android.webkit.WebResourceError
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.ledfxmobile.app.engine.LightEngine
import org.ledfxmobile.app.net.WledDirect

/**
 * In this WebView the viewport height used by `vh`/`vmin` units and media queries is 0 (innerHeight is
 * correct), so WLED's settings menu (buttons sized `9vh`, font `6vmin`) collapses to invisible. When that
 * is detected, rewrite those units in the page's <style> blocks into pixels from the real window size.
 */
private const val FIX_VIEWPORT_UNITS_JS = """
(function(){
  if (window.matchMedia('(min-height:1px)').matches) return;
  var h = window.innerHeight, w = window.innerWidth, m = Math.min(w, h), M = Math.max(w, h);
  var unit = {vh: h/100, dvh: h/100, svh: h/100, lvh: h/100, vw: w/100, vmin: m/100, vmax: M/100};
  var re = /(-?[0-9.]+)(dvh|svh|lvh|vh|vw|vmin|vmax)\b/g;
  Array.prototype.forEach.call(document.querySelectorAll('style'), function(s){
    var t = s.textContent.replace(re, function(_, n, u){ return (parseFloat(n) * unit[u]).toFixed(2) + 'px'; });
    if (t !== s.textContent) s.textContent = t;
  });
})();
"""

/**
 * WLED's own web interface, inside the app. While it's open, streaming to this device is paused
 * so WLED shows its normal state instead of "Live" (can be toggled).
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WledWebScreen(deviceId: String, onBack: () -> Unit) {
    val devices by LightEngine.devices.collectAsStateWithLifecycle()
    val paused by LightEngine.paused.collectAsStateWithLifecycle()
    val device = devices.firstOrNull { it.id == deviceId }
    if (device == null) { onBack(); return }

    var webView by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    DisposableEffect(deviceId) {
        LightEngine.setPaused(deviceId, true)
        onDispose { LightEngine.setPaused(deviceId, false) }
    }
    // A light on its own Wi-Fi: route the app through that link before the page starts loading.
    val link by WledDirect.link.collectAsStateWithLifecycle()
    val directNetwork = if (device.isDirect && link.ssid == device.apSsid) link.network else null
    var routed by remember { mutableStateOf<Network?>(null) }
    DisposableEffect(directNetwork) {
        if (directNetwork != null && WledDirect.routeApp(directNetwork)) {
            error = null
            routed = directNetwork
        }
        onDispose {
            if (directNetwork != null) WledDirect.routeApp(null)
            routed = null
        }
    }
    DisposableEffect(deviceId) {
        WledDirect.ensure(device)
        onDispose { }
    }
    BackHandler {
        val w = webView
        if (w != null && w.canGoBack()) w.goBack() else onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(device.name)
                        Text(if (device.isDirect) "WLED · direct · ${device.apSsid}" else "WLED · ${device.host}", style = MaterialTheme.typography.labelSmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { error = null; webView?.reload() }) { Icon(Icons.Rounded.Refresh, "Reload") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PauseCircle, null, tint = MaterialTheme.colorScheme.secondary)
                    Text(
                        if (deviceId in paused) "  Music effects paused while you're here"
                        else "  Music effects are streaming (WLED shows Live)",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = deviceId in paused,
                        onCheckedChange = { LightEngine.setPaused(deviceId, it) },
                    )
                }
            }
            if (device.isDirect && routed == null) {
                DirectLinkStatus(device, link, Modifier.padding(16.dp))
                return@Column
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Box(Modifier.fillMaxSize()) {
                key(routed) { AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            // WLED's settings pages use a fixed-width viewport (width=500) and tables;
                            // Android's text autosizing / narrow-column reflow and the system font scale
                            // distort that layout, so render them exactly as authored and allow pinch-zoom.
                            settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
                            settings.textZoom = 100
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            setBackgroundColor(0xFF111111.toInt())
                            // The app is dark-themed; stop the system from "force-darkening" WLED's own
                            // (already dark) pages, which can hide text/buttons on the settings pages.
                            @Suppress("DEPRECATION")
                            if (android.os.Build.VERSION.SDK_INT in 29..32) settings.forceDark = WebSettings.FORCE_DARK_OFF
                            if (android.os.Build.VERSION.SDK_INT >= 33) settings.isAlgorithmicDarkeningAllowed = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            webChromeClient = object : WebChromeClient() {
                                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                                    Log.d("WledWeb", "${m.messageLevel()} ${m.sourceId()}:${m.lineNumber()} ${m.message()}")
                                    return true
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, resp: android.webkit.WebResourceResponse?) {
                                    Log.d("WledWeb", "HTTP ${resp?.statusCode} ${request?.url}")
                                }
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) { loading = true }
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    loading = false
                                    view?.evaluateJavascript(FIX_VIEWPORT_UNITS_JS, null)
                                }
                                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, err: WebResourceError?) {
                                    if (request?.isForMainFrame == true) {
                                        loading = false
                                        error = "Couldn't reach ${device.host}. Is the controller on" +
                                            if (device.isDirect) "?" else " and on this Wi-Fi?"
                                    }
                                }
                            }
                            loadUrl("http://${device.host}/")
                            webView = this
                        }
                    },
                    onRelease = { it.destroy() },
                ) }
                error?.let {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(24.dp)) {
                            Text(it, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}
