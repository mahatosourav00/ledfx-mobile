package org.ledfxmobile.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** A newer release found on GitHub. */
data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    val pageUrl: String,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val current: String) : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    /** [progress] is 0..1, or negative when the size is unknown. */
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Downloaded(val info: UpdateInfo, val file: File) : UpdateState
    data class Failed(val message: String, val info: UpdateInfo? = null) : UpdateState
}

/**
 * Checks GitHub Releases for a newer version, downloads its APK and hands it to Android's package
 * installer. The update only installs if it is signed with the same key as the installed app.
 */
object Updater {
    private const val REPO = "mahatosourav00/ledfx-mobile"
    private const val CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    /** Version the user chose to hide the banner for. */
    private val _dismissed = MutableStateFlow<String?>(null)
    val dismissedVersion: StateFlow<String?> = _dismissed

    private var job: Job? = null

    fun currentVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    /** Automatic check: at most once every 12 hours, silent when there is nothing new or no network. */
    fun checkIfDue(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("updater", Context.MODE_PRIVATE)
        _dismissed.value = prefs.getString("dismissed", null)
        if (System.currentTimeMillis() - prefs.getLong("lastCheck", 0) < CHECK_INTERVAL_MS) {
            // Re-surface a newer version found by an earlier check.
            val known = prefs.getString("knownVersion", null)
            if (known != null && isNewer(known, currentVersion(app)) && _state.value is UpdateState.Idle) {
                check(app, silent = true)
            }
            return
        }
        check(app, silent = true)
    }

    /** Manual check, or the silent automatic one. */
    fun check(context: Context, silent: Boolean = false) {
        val s = _state.value
        if (s is UpdateState.Checking || s is UpdateState.Downloading) return
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("updater", Context.MODE_PRIVATE)
        if (!silent) _state.value = UpdateState.Checking
        job = scope.launch {
            try {
                val info = fetchLatest()
                prefs.edit().putLong("lastCheck", System.currentTimeMillis())
                    .putString("knownVersion", info?.version).apply()
                val current = currentVersion(app)
                _state.value =
                    if (info != null && isNewer(info.version, current)) UpdateState.Available(info)
                    else if (silent) UpdateState.Idle
                    else UpdateState.UpToDate(current)
            } catch (e: Exception) {
                _state.value =
                    if (silent) UpdateState.Idle
                    else UpdateState.Failed("Couldn't check for updates. Are you online?")
            }
        }
    }

    fun dismiss(context: Context, version: String) {
        _dismissed.value = version
        context.applicationContext.getSharedPreferences("updater", Context.MODE_PRIVATE)
            .edit().putString("dismissed", version).apply()
    }

    fun reset() {
        val s = _state.value
        if (s !is UpdateState.Downloading && s !is UpdateState.Checking) _state.value = UpdateState.Idle
    }

    fun cancelDownload() {
        val s = _state.value
        job?.cancel()
        if (s is UpdateState.Downloading) _state.value = UpdateState.Available(s.info)
    }

    fun download(context: Context, info: UpdateInfo) {
        if (_state.value is UpdateState.Downloading) return
        val app = context.applicationContext
        _state.value = UpdateState.Downloading(info, -1f)
        job = scope.launch {
            try {
                val dir = File(app.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
                val file = File(dir, "LedFxMobile-${info.version}.apk")
                val conn = open(info.apkUrl, 30_000)
                try {
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.apkSize
                    var done = 0L
                    conn.inputStream.use { input ->
                        file.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (isActive) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                _state.value = UpdateState.Downloading(
                                    info, if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f,
                                )
                            }
                        }
                    }
                    if (total > 0 && done != total) error("Incomplete download")
                } finally {
                    conn.disconnect()
                }
                _state.value = UpdateState.Downloaded(info, file)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = UpdateState.Failed("Download failed. Check your connection and try again.", info)
            }
        }
    }

    /**
     * Opens Android's installer for a downloaded APK. If this app isn't yet allowed to install
     * packages, opens that setting first; the user taps Install again afterwards.
     */
    fun install(context: Context, file: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    // ---------------------------------------------------------------- internals

    private fun open(url: String, readTimeout: Int): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            this.readTimeout = readTimeout
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "LedFxMobile-Updater")
        }

    private suspend fun fetchLatest(): UpdateInfo? = withContext(Dispatchers.IO) {
        val conn = open("https://api.github.com/repos/$REPO/releases/latest", 15_000)
        try {
            if (conn.responseCode == 404) return@withContext null   // no releases yet
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            if (json.optBoolean("draft") || json.optBoolean("prerelease")) return@withContext null
            val assets = json.getJSONArray("assets")
            var apk: JSONObject? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk", ignoreCase = true)) { apk = a; break }
            }
            apk ?: return@withContext null
            UpdateInfo(
                version = json.getString("tag_name").trimStart('v', 'V'),
                notes = json.optString("body").trim(),
                apkUrl = apk.getString("browser_download_url"),
                apkSize = apk.optLong("size"),
                pageUrl = json.optString("html_url"),
            )
        } finally {
            conn.disconnect()
        }
    }

    /** Compares dotted numeric versions such as 0.3.1 and 0.10. */
    fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.trimStart('v', 'V').split('.', '-', '+')
            .map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
