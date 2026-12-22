package com.nopethedev.riftsolo.updater

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.nopethedev.riftsolo.core.updater.GithubUpdater
import com.nopethedev.riftsolo.core.updater.UpdateCandidate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val candidate: UpdateCandidate) : UpdateState
    data class NeedsPermission(val candidate: UpdateCandidate) : UpdateState
    data class Downloading(val candidate: UpdateCandidate, val progress: Float?) : UpdateState
    data class Failed(val candidate: UpdateCandidate, val message: String) : UpdateState
}

/**
 * In-app updater for Android and Android TV: checks the latest GitHub release in the background, offers it once per
 * version per day, downloads the `-android.apk` asset to the cache and hands it to the system installer.
 */
class UpdateManager(private val app: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http: OkHttpClient = GithubUpdater.http().newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).callTimeout(10, TimeUnit.MINUTES).build()
    private val prefs = app.getSharedPreferences("updater", Application.MODE_PRIVATE)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var started = false

    private fun installedVersion(): String =
        runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "0"

    /** Call once at launch. Never blocks: the check runs on a background thread and failures are ignored. */
    fun checkOnLaunch() {
        if (started) return
        started = true
        val current = installedVersion()
        scope.launch {
            val candidate = GithubUpdater.checkLatest(current, http) ?: return@launch
            if (deferred(candidate.version)) return@launch
            _state.value = UpdateState.Available(candidate)
        }
    }

    /** True when the user chose "Later" for this version less than a day ago. */
    private fun deferred(version: String): Boolean {
        if (prefs.getString(KEY_LATER_VERSION, null) != version) return false
        val at = prefs.getLong(KEY_LATER_AT, 0L)
        val now = System.currentTimeMillis()
        return now >= at && now - at < DAY_MS
    }

    fun later() {
        val c = (_state.value as? UpdateState.Available)?.candidate
            ?: (_state.value as? UpdateState.NeedsPermission)?.candidate
            ?: (_state.value as? UpdateState.Failed)?.candidate
        if (c != null) prefs.edit().putString(KEY_LATER_VERSION, c.version).putLong(KEY_LATER_AT, System.currentTimeMillis()).apply()
        _state.value = UpdateState.None
    }

    private fun canInstall(): Boolean = runCatching { app.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

    private fun openInstallPermissionSettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(intent)
        }
    }

    /** Called when the user taps Update (or Try again). Checks the install permission first, then downloads. */
    fun update() {
        val c = when (val s = _state.value) {
            is UpdateState.Available -> s.candidate
            is UpdateState.NeedsPermission -> s.candidate
            is UpdateState.Failed -> s.candidate
            else -> return
        }
        if (!canInstall()) {
            _state.value = UpdateState.NeedsPermission(c)
            openInstallPermissionSettings()
            return
        }
        download(c)
    }

    /** Re-check the permission when the user comes back from system settings; does not start a download by itself. */
    fun refreshPermission() {
        val s = _state.value
        if (s is UpdateState.NeedsPermission && canInstall()) _state.value = UpdateState.Available(s.candidate)
    }

    private fun download(c: UpdateCandidate) {
        _state.value = UpdateState.Downloading(c, 0f)
        scope.launch {
            try {
                val dir = File(app.cacheDir, "updates").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val file = File(dir, c.apk.name.ifBlank { "update.apk" })
                val req = Request.Builder().url(c.apk.url).header("User-Agent", "RiftSolo-Updater").build()
                http.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throw IllegalStateException("Download failed (HTTP ${res.code}).")
                    val body = res.body ?: throw IllegalStateException("Download failed.")
                    val total = body.contentLength()
                    var read = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(file).use { out ->
                            val buf = ByteArray(64 * 1024)
                            var lastPct = -1
                            var lastMb = -1L
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                                read += n
                                if (total > 0) {
                                    val pct = ((read * 100L) / total).toInt().coerceIn(0, 100)
                                    if (pct != lastPct) { lastPct = pct; _state.value = UpdateState.Downloading(c, read.toFloat() / total) }
                                } else {
                                    val mb = read / (1024 * 1024)
                                    if (mb != lastMb) { lastMb = mb; _state.value = UpdateState.Downloading(c, null) }
                                }
                            }
                        }
                    }
                }
                if (file.length() <= 0L) throw IllegalStateException("The downloaded file is empty.")
                installApk(file)
                _state.value = UpdateState.None
            } catch (e: Exception) {
                _state.value = UpdateState.Failed(c, e.message ?: "Could not download the update.")
            }
        }
    }

    private fun installApk(file: File) {
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(intent)
    }

    private companion object {
        const val KEY_LATER_VERSION = "later_version"
        const val KEY_LATER_AT = "later_at"
        const val DAY_MS = 24L * 60L * 60L * 1000L
    }
}
