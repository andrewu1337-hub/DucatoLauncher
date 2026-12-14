package com.ducato.launcher.updater

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(val versionName: String, val apkUrl: String, val notes: String)

data class OtaState(
    val busy: Boolean = false,
    val statusText: String = "",
    val isError: Boolean = false,
    val downloadProgress: Int? = null, // 0..100 or -1 indeterminate
    val releaseInfo: ReleaseInfo? = null,
    val pendingConfirmIntent: Intent? = null
)

object OtaUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(OtaState())
    val state: StateFlow<OtaState> = _state.asStateFlow()

    fun getInstalledVersion(context: Context): String {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun openApkInBrowser(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { err ->
            reportError("Не удалось открыть браузер: ${err.message}")
        }
    }

    fun consumePendingConfirmIntent(): Intent? {
        val current = _state.value.pendingConfirmIntent ?: return null
        _state.value = _state.value.copy(pendingConfirmIntent = null)
        return current
    }

    internal fun reportPendingPrompt(msg: String) {
        _state.value = _state.value.copy(
            busy = false,
            downloadProgress = null,
            isError = false,
            statusText = msg,
            pendingConfirmIntent = null
        )
    }

    internal fun onPendingUserAction(confirmIntent: Intent) {
        _state.value = _state.value.copy(
            busy = false,
            downloadProgress = null,
            isError = false,
            statusText = "Нажмите для подтверждения установки в Android...",
            pendingConfirmIntent = confirmIntent
        )
    }

    internal fun reportSuccess(msg: String) {
        _state.value = _state.value.copy(
            busy = false,
            downloadProgress = null,
            isError = false,
            statusText = msg,
            pendingConfirmIntent = null
        )
    }

    internal fun reportError(msg: String) {
        _state.value = _state.value.copy(
            busy = false,
            downloadProgress = null,
            isError = true,
            statusText = msg,
            pendingConfirmIntent = null
        )
    }

    fun checkForUpdates(context: Context, githubRepo: String) {
        if (_state.value.busy) return
        val currentVer = getInstalledVersion(context)
        _state.value = _state.value.copy(
            busy = true,
            isError = false,
            downloadProgress = null,
            statusText = "Проверяю релизы на GitHub...",
            pendingConfirmIntent = null
        )
        scope.launch {
            val res = checkLatestRelease(githubRepo)
            res.onSuccess { info ->
                val same = info.versionName.removePrefix("v") == currentVer.removePrefix("v")
                _state.value = _state.value.copy(
                    busy = false,
                    isError = false,
                    releaseInfo = info,
                    statusText = if (same) {
                        "Установлена актуальная версия (${info.versionName})"
                    } else {
                        "Доступна новая версия ${info.versionName} (текущая v$currentVer)"
                    }
                )
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    busy = false,
                    isError = true,
                    releaseInfo = null,
                    statusText = "Ошибка проверки: ${err.message ?: "нет связи с GitHub"}"
                )
            }
        }
    }

    fun startDownloadAndInstall(context: Context, info: ReleaseInfo) {
        if (_state.value.busy) return
        val appCtx = context.applicationContext
        _state.value = _state.value.copy(
            busy = true,
            isError = false,
            downloadProgress = 0,
            statusText = "Подключение к GitHub (${info.versionName})...",
            pendingConfirmIntent = null
        )

        scope.launch {
            runCatching {
                val apkFile = downloadApk(appCtx, info.apkUrl) { percent, copiedBytes, totalBytes ->
                    val mbDone = String.format("%.1f", copiedBytes / 1_048_576.0)
                    val progressLabel = if (totalBytes > 0L) {
                        val mbTotal = String.format("%.1f", totalBytes / 1_048_576.0)
                        "Скачивание ${info.versionName}: $percent% ($mbDone / $mbTotal МБ)"
                    } else {
                        "Скачивание ${info.versionName}: $mbDone МБ..."
                    }
                    _state.value = _state.value.copy(
                        downloadProgress = percent,
                        statusText = progressLabel
                    )
                }

                _state.value = _state.value.copy(
                    downloadProgress = 100,
                    statusText = "Подготовка системного установщика Android..."
                )

                installWithPackageInstaller(appCtx, apkFile)
            }.onFailure { err ->
                reportError("Ошибка обновления: ${err.message ?: err.javaClass.simpleName}")
            }
        }
    }

    private fun parseReleaseJson(json: JSONObject): ReleaseInfo? {
        val tag = json.optString("tag_name")
        val body = json.optString("body")
        val assets = json.optJSONArray("assets") ?: return null
        var apkUrl = ""
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                apkUrl = asset.optString("browser_download_url")
                break
            }
        }
        return if (apkUrl.isNotEmpty()) ReleaseInfo(tag, apkUrl, body) else null
    }

    /**
     * Zero-rate-limit primary check via https://github.com/user/repo/releases/latest 302 redirect!
     * Immune to 4G/5G carrier IP GitHub API 403 rate limits. Falls back to GitHub REST API if needed.
     */
    suspend fun checkLatestRelease(githubRepo: String): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = githubRepo.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trim('/')
            require(cleanRepo.contains("/")) { "Неверный формат репозитория (нужно user/repo)" }

            // Method 1 (ZERO API rate limit): Direct HTML /releases/latest 302 redirect -> /releases/tag/vX.Y.Z
            val directInfo = runCatching {
                val conn = (URL("https://github.com/$cleanRepo/releases/latest").openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "DucatoLauncher-Android")
                    connectTimeout = 10000
                    readTimeout = 10000
                }
                val location = try {
                    val rc = conn.responseCode
                    if (rc in listOf(301, 302, 303, 307, 308)) conn.getHeaderField("Location") else null
                } finally {
                    conn.disconnect()
                }

                if (!location.isNullOrBlank() && location.contains("/releases/tag/")) {
                    val tag = location.substringAfter("/releases/tag/").substringBefore("?").trim('/')
                    if (tag.isNotBlank()) {
                        val candidateApk = "https://github.com/$cleanRepo/releases/download/$tag/app-release.apk"
                        // Verify candidate APK exists (returns 302 -> CDN)
                        val checkConn = (URL(candidateApk).openConnection() as HttpURLConnection).apply {
                            requestMethod = "HEAD"
                            instanceFollowRedirects = false
                            setRequestProperty("User-Agent", "DucatoLauncher-Android")
                            connectTimeout = 8000
                            readTimeout = 8000
                        }
                        val ok = try {
                            checkConn.responseCode in listOf(200, 301, 302, 303, 307, 308)
                        } finally {
                            checkConn.disconnect()
                        }
                        if (ok) ReleaseInfo(tag, candidateApk, "") else null
                    } else null
                } else null
            }.getOrNull()

            if (directInfo != null) return@runCatching directInfo

            // Method 2: GitHub REST API /releases/latest
            val latestUrl = URL("https://api.github.com/repos/$cleanRepo/releases/latest")
            val conn = (latestUrl.openConnection() as HttpURLConnection).apply {
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DucatoLauncher-Android")
                connectTimeout = 10000
                readTimeout = 10000
            }
            val apiLatest = try {
                if (conn.responseCode in 200..299) {
                    parseReleaseJson(JSONObject(conn.inputStream.bufferedReader().readText()))
                } else null
            } finally {
                conn.disconnect()
            }
            if (apiLatest != null) return@runCatching apiLatest

            // Method 3: GitHub REST API /releases list fallback
            val listUrl = URL("https://api.github.com/repos/$cleanRepo/releases?per_page=5")
            val conn2 = (listUrl.openConnection() as HttpURLConnection).apply {
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DucatoLauncher-Android")
                connectTimeout = 10000
                readTimeout = 10000
            }
            try {
                val rc2 = conn2.responseCode
                if (rc2 !in 200..299) error("GitHub вернул HTTP $rc2")
                val arr = JSONArray(conn2.inputStream.bufferedReader().readText())
                for (i in 0 until arr.length()) {
                    val info = parseReleaseJson(arr.getJSONObject(i))
                    if (info != null) return@runCatching info
                }
                error("Релизы с APK не найдены")
            } finally {
                conn2.disconnect()
            }
        }
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(10) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "DucatoLauncher-Android")
                setRequestProperty("Accept", "*/*")
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = false
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) error("Пустой редирект (HTTP $code)")
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        error("Слишком много редиректов при скачивании APK")
    }

    private fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (percent: Int, copiedBytes: Long, totalBytes: Long) -> Unit
    ): File {
        val tmpFile = File(context.cacheDir, "ducato_ota_${System.currentTimeMillis()}.tmp")
        val target = File(context.cacheDir, "ducato_launcher_update.apk")
        val conn = openFollowingRedirects(apkUrl)
        try {
            if (conn.responseCode !in 200..299) {
                error("HTTP ${conn.responseCode} при скачивании APK")
            }
            val total = conn.contentLengthLong
            var lastReportedPercent = -2
            var lastReportedTime = 0L
            conn.inputStream.use { input ->
                tmpFile.outputStream().use { output ->
                    val buf = ByteArray(32768)
                    var copied = 0L
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read)
                        copied += read
                        val percent = if (total > 0L) ((copied * 100L) / total).toInt().coerceIn(0, 100) else -1
                        val now = System.currentTimeMillis()
                        if (percent != lastReportedPercent || now - lastReportedTime >= 400L) {
                            lastReportedPercent = percent
                            lastReportedTime = now
                            onProgress(percent, copied, total)
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }

        // Verify valid APK/ZIP header ("PK") and reasonable size (> 500 KB)
        if (!tmpFile.exists() || tmpFile.length() < 500_000L) {
            val sz = tmpFile.length()
            tmpFile.delete()
            error("Скачанный APK слишком мал ($sz Б)")
        }
        val header = ByteArray(2)
        tmpFile.inputStream().use { it.read(header) }
        if (header[0] != 0x50.toByte() || header[1] != 0x4B.toByte()) {
            tmpFile.delete()
            error("Скачан не APK-файл (повреждён ответ сервера)")
        }

        if (target.exists()) target.delete()
        if (!tmpFile.renameTo(target)) {
            tmpFile.copyTo(target, overwrite = true)
            tmpFile.delete()
        }
        return target
    }

    /**
     * Installs the verified APK using Android's official PackageInstaller.Session API.
     * Fully compatible with Android 8 through Android 16 (Pixel 10a, targetSdk 35).
     */
    private fun installWithPackageInstaller(context: Context, apkFile: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apkFile.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }

        var sessionId = -1
        var session: PackageInstaller.Session? = null
        try {
            sessionId = installer.createSession(params)
            session = installer.openSession(sessionId)

            session.openWrite("ducato_launcher_update.apk", 0L, apkFile.length()).use { out ->
                apkFile.inputStream().use { input ->
                    val buf = ByteArray(65536)
                    var n: Int
                    while (input.read(buf).also { n = it } != -1) {
                        out.write(buf, 0, n)
                    }
                }
                session.fsync(out)
            }

            // Explicit BroadcastReceiver intent required for FLAG_MUTABLE on Android 14+ (API 34+)
            val callbackIntent = Intent(context, OtaInstallReceiver::class.java).apply {
                action = OtaInstallReceiver.ACTION_INSTALL_STATUS
            }
            val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, piFlags)

            _state.value = _state.value.copy(
                statusText = "Передаю пакет установщику Android..."
            )
            session.commit(pendingIntent.intentSender)
        } catch (t: Throwable) {
            runCatching { session?.abandon() }
            if (sessionId != -1) runCatching { installer.abandonSession(sessionId) }
            throw t
        } finally {
            runCatching { session?.close() }
        }
    }
}
