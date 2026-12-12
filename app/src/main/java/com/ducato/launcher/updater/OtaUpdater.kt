package com.ducato.launcher.updater

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(val versionName: String, val apkUrl: String, val notes: String)

object OtaUpdater {
    suspend fun checkLatestRelease(githubRepo: String): ReleaseInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://api.github.com/repos/$githubRepo/releases/latest")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DucatoLauncher")
                connectTimeout = 7000
                readTimeout = 7000
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val tag = json.optString("tag_name")
                val body = json.optString("body")
                val assets = json.optJSONArray("assets") ?: return@runCatching null
                var apkUrl = ""
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        break
                    }
                }
                if (apkUrl.isNotEmpty()) ReleaseInfo(tag, apkUrl, body) else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        val target = File(context.cacheDir, "ducato_launcher_update.apk")
        val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
            setRequestProperty("User-Agent", "DucatoLauncher")
            connectTimeout = 10000
            readTimeout = 20000
            instanceFollowRedirects = true
        }
        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            val total = conn.contentLengthLong
            var lastReported = -2
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buf = ByteArray(8192)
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
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", target)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        withContext(Dispatchers.Main) { context.startActivity(intent) }
    }
}
