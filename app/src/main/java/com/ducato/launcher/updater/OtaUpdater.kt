package com.ducato.launcher.updater

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(val versionName: String, val apkUrl: String, val notes: String)

object OtaUpdater {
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

    suspend fun checkLatestRelease(githubRepo: String): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = githubRepo.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trim('/')
            require(cleanRepo.contains("/")) { "Неверный формат репозитория (нужно user/repo)" }

            // Try /releases/latest first, then fallback to /releases list
            val latestUrl = URL("https://api.github.com/repos/$cleanRepo/releases/latest")
            val conn = (latestUrl.openConnection() as HttpURLConnection).apply {
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DucatoLauncher-Android")
                connectTimeout = 10000
                readTimeout = 10000
            }
            val code = try {
                val rc = conn.responseCode
                if (rc in 200..299) {
                    val text = conn.inputStream.bufferedReader().readText()
                    parseReleaseJson(JSONObject(text))
                        ?: error("В релизе нет .apk файла")
                } else {
                    rc
                }
            } finally {
                conn.disconnect()
            }

            if (code is ReleaseInfo) return@runCatching code

            // Fallback to /releases (in case latest is pre-release or delayed)
            val listUrl = URL("https://api.github.com/repos/$cleanRepo/releases?per_page=5")
            val conn2 = (listUrl.openConnection() as HttpURLConnection).apply {
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DucatoLauncher-Android")
                connectTimeout = 10000
                readTimeout = 10000
            }
            try {
                val rc2 = conn2.responseCode
                if (rc2 !in 200..299) error("GitHub API вернул HTTP $rc2")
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
        repeat(8) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "DucatoLauncher-Android")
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

    suspend fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        val tmpFile = File(context.cacheDir, "ducato_launcher_update.tmp")
        val target = File(context.cacheDir, "ducato_launcher_update.apk")
        val conn = openFollowingRedirects(apkUrl)
        try {
            if (conn.responseCode !in 200..299) {
                error("Ошибка скачивания HTTP ${conn.responseCode}")
            }
            val total = conn.contentLengthLong
            var lastReported = -2
            conn.inputStream.use { input ->
                tmpFile.outputStream().use { output ->
                    val buf = ByteArray(16384)
                    var copied = 0L
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read)
                        copied += read
                        val percent = if (total > 0L) ((copied * 100L) / total).toInt().coerceIn(0, 100) else -1
                        if (percent != lastReported) {
                            lastReported = percent
                            withContext(Dispatchers.Main) { onProgress(percent) }
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }

        if (!tmpFile.exists() || tmpFile.length() < 100_000L) {
            error("Скачанный APK повреждён (${tmpFile.length()} Б)")
        }
        if (target.exists()) target.delete()
        if (!tmpFile.renameTo(target)) {
            tmpFile.copyTo(target, overwrite = true)
            tmpFile.delete()
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", target)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            clipData = ClipData.newRawUri("DucatoLauncher APK", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        withContext(Dispatchers.Main) { context.startActivity(intent) }
    }
}
