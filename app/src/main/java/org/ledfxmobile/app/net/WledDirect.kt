package org.ledfxmobile.app.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import org.ledfxmobile.app.model.DeviceConfig

/**
 * Joins a WLED controller's own Wi-Fi for this app only, for homes without a router.
 *
 * A [WifiNetworkSpecifier] network never becomes the phone's default network, so every other app
 * keeps its internet connection. It also means nothing here uses it by accident: each socket has to
 * be bound to [networkFor] explicitly. Call the functions that change the link from the main thread.
 */
object WledDirect {
    private const val TAG = "WledDirect"

    /** WLED's factory access point settings. */
    const val DEFAULT_SSID = "WLED-AP"
    const val DEFAULT_PASSWORD = "wled1234"
    const val AP_HOST = "4.3.2.1"

    /** Long enough to find the light and answer Android's connection dialog. */
    private const val TIMEOUT_MS = 60_000
    private const val RECONNECT_DELAY_MS = 1500L

    enum class Status { OFF, CONNECTING, CONNECTED, FAILED }

    data class Link(
        val status: Status = Status.OFF,
        val ssid: String = "",
        val network: Network? = null,
        val problem: String? = null,
    )

    private lateinit var appContext: Context
    private lateinit var connectivity: ConnectivityManager
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var callback: ConnectivityManager.NetworkCallback? = null

    private val _link = MutableStateFlow(Link())
    val link: StateFlow<Link> = _link

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        connectivity = appContext.getSystemService(ConnectivityManager::class.java)
    }

    /** What's wrong with these access point details, or null if they can be used. */
    fun checkDetails(ssid: String, password: String): String? = when {
        ssid.isBlank() -> "Enter the light's Wi-Fi name"
        ssid.toByteArray().size > 32 -> "That Wi-Fi name is too long"
        password.isNotEmpty() && (password.length !in 8..63 || password.any { it.code !in 32..126 }) ->
            "The password must be 8 to 63 plain characters"
        else -> null
    }

    /** The private network to reach [device] through; null while it isn't connected. */
    fun networkFor(device: DeviceConfig): Network? =
        _link.value.takeIf { device.isDirect && it.ssid == device.apSsid }?.network

    /** Connects to [device] unless that's already done or in progress. */
    fun ensure(device: DeviceConfig) {
        if (!device.isDirect) return
        val now = _link.value
        val busy = now.status == Status.CONNECTING || now.status == Status.CONNECTED
        if (!(busy && now.ssid == device.apSsid)) connect(device.apSsid, device.apPassword)
    }

    /** Connects to the first enabled direct light. The phone can only hold one such link. */
    fun ensureAny(devices: List<DeviceConfig>) {
        val status = _link.value.status
        if (status == Status.CONNECTING || status == Status.CONNECTED) return
        devices.firstOrNull { it.isDirect && it.enabled }?.let { ensure(it) }
    }

    fun connect(ssid: String, password: String) {
        drop()
        val problem = checkDetails(ssid, password)
            ?: if (appContext.getSystemService(WifiManager::class.java)?.isWifiEnabled != true)
                "Turn on the phone's Wi-Fi first" else null
        if (problem != null) {
            _link.value = Link(Status.FAILED, ssid, problem = problem)
            return
        }

        val specifier = WifiNetworkSpecifier.Builder().setSsid(ssid)
            .apply { if (password.isNotEmpty()) setWpa2Passphrase(password) }
            .build()
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifier)
            .build()

        val cb = object : ConnectivityManager.NetworkCallback() {
            // Late calls from a link that has since been replaced are ignored.
            private val current get() = callback === this

            override fun onAvailable(network: Network) {
                if (current) _link.value = Link(Status.CONNECTED, ssid, network)
            }

            override fun onUnavailable() {
                if (!current) return
                drop()
                _link.value = Link(
                    Status.FAILED, ssid,
                    problem = "Couldn't connect to $ssid. Check that the light is on, nearby, and the password is right.",
                )
            }

            override fun onLost(network: Network) {
                if (!current) return
                _link.value = Link(Status.CONNECTING, ssid)
                main.postDelayed({ if (current) connect(ssid, password) }, RECONNECT_DELAY_MS)
            }
        }
        callback = cb
        _link.value = Link(Status.CONNECTING, ssid)
        try {
            connectivity.requestNetwork(request, cb, main, TIMEOUT_MS)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Network request refused", e)
            callback = null
            _link.value = Link(Status.FAILED, ssid, problem = "Android refused the connection. Try again.")
        }
    }

    /** Waits for the attempt started by [connect] to finish. */
    suspend fun awaitResult(ssid: String): Link =
        link.first { it.ssid != ssid || it.status == Status.CONNECTED || it.status == Status.FAILED }

    fun disconnect() {
        drop()
        _link.value = Link()
    }

    /** Disconnects when none of [devices] uses the current link. */
    fun releaseIfUnused(devices: List<DeviceConfig>) {
        val now = _link.value
        if (now.status != Status.OFF && devices.none { it.isDirect && it.apSsid == now.ssid }) disconnect()
    }

    /**
     * Routes the whole app through [network], or back to normal with null. Only for WebView, which
     * has no per-connection setting. The app itself has no internet while this is on.
     */
    fun routeApp(network: Network?): Boolean = connectivity.bindProcessToNetwork(network)

    private fun drop() {
        callback?.let { cb -> runCatching { connectivity.unregisterNetworkCallback(cb) } }
        callback = null
    }
}
