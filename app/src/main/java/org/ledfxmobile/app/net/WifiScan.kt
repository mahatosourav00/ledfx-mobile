package org.ledfxmobile.app.net

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat

/** A Wi-Fi network in range. [level] is the signal strength in dBm (closer to 0 is stronger). */
data class NearbyNetwork(val ssid: String, val level: Int, val secured: Boolean, val frequency: Int) {
    val looksLikeWled get() = ssid.startsWith("WLED", ignoreCase = true)
}

/**
 * Lists nearby Wi-Fi names, so a light's network can be picked instead of typed.
 * Android only shows them with the location permission and location switched on.
 */
object WifiScan {
    /**
     * The networks a WLED light could be: named, on 2.4 GHz (all its chips support), one entry per
     * name, with the ones called "WLED…" first and then by signal strength.
     */
    fun rank(all: List<NearbyNetwork>): List<NearbyNetwork> = all
        .filter { it.ssid.isNotBlank() && it.frequency < 3000 }
        .groupBy { it.ssid }
        .map { (_, same) -> same.maxBy { it.level } }
        .sortedWith(compareByDescending<NearbyNetwork> { it.looksLikeWled }.thenByDescending { it.level })

    fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun isLocationOn(context: Context) =
        context.getSystemService(LocationManager::class.java)?.isLocationEnabled == true

    /** The most recent results Android has. Empty without the permission. */
    @SuppressLint("MissingPermission")
    fun results(context: Context): List<NearbyNetwork> {
        if (!hasPermission(context)) return emptyList()
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java) ?: return emptyList()
        return rank(wifi.scanResults.map { it.toNearby() })
    }

    /**
     * Asks for a fresh scan and calls [onDone] when new results arrive. Returns a function that
     * stops listening. Android limits how often apps may scan, so [onDone] can be called at once.
     */
    @Suppress("DEPRECATION")
    fun scan(context: Context, onDone: () -> Unit): () -> Unit {
        val app = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) = onDone()
        }
        ContextCompat.registerReceiver(
            app, receiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val started = app.getSystemService(WifiManager::class.java)?.startScan() == true
        if (!started) onDone()
        return { runCatching { app.unregisterReceiver(receiver) } }
    }

    @Suppress("DEPRECATION")
    private fun ScanResult.toNearby() = NearbyNetwork(
        ssid = SSID.orEmpty(),
        level = level,
        secured = listOf("WPA", "WEP", "SAE", "PSK").any { it in capabilities },
        frequency = frequency,
    )
}
