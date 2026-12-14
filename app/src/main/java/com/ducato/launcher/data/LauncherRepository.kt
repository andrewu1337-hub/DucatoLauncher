package com.ducato.launcher.data

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import com.ducato.launcher.model.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: Drawable
)

class LauncherRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("ducato_launcher_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun loadSettings(): LauncherSettings {
        val json = prefs.getString("settings", null) ?: return LauncherSettings()
        return runCatching { gson.fromJson(json, LauncherSettings::class.java) }
            .getOrDefault(LauncherSettings())
    }

    fun saveSettings(settings: LauncherSettings) {
        prefs.edit().putString("settings", gson.toJson(settings)).apply()
    }

    fun loadTiles(installedApps: List<InstalledApp>): List<MetroTile> {
        val json = prefs.getString("tiles", null)
        if (json != null) {
            val type = object : TypeToken<List<MetroTile>>() {}.type
            val saved = runCatching { gson.fromJson<List<MetroTile>>(json, type) }.getOrNull()
            if (!saved.isNullOrEmpty()) return saved
        }
        val palette = listOf(0xFF38BDF8L, 0xFF10B981L, 0xFFF59E0BL, 0xFF6366F1L, 0xFF14B8A6L, 0xFFEC4899L)
        return installedApps.take(8).mapIndexed { idx, app ->
            MetroTile(
                id = UUID.randomUUID().toString(),
                packageName = app.packageName,
                customLabel = app.label,
                size = when (idx) {
                    0 -> TileSize.WIDE
                    1, 2 -> TileSize.MEDIUM
                    else -> TileSize.SMALL
                },
                colorHex = palette[idx % palette.size],
                orderIndex = idx
            )
        }
    }

    fun saveTiles(tiles: List<MetroTile>) {
        prefs.edit().putString("tiles", gson.toJson(tiles)).apply()
    }

    fun loadServiceRecords(): Map<ServicePartType, ServiceRecord> {
        val json = prefs.getString("service_records", null)
        val defaults = ServicePartType.entries.associateWith { ServiceRecord(part = it) }.toMutableMap()
        if (json != null) {
            val type = object : TypeToken<List<ServiceRecord>>() {}.type
            val list = runCatching { gson.fromJson<List<ServiceRecord>>(json, type) }.getOrNull()
            list?.forEach { defaults[it.part] = it }
        }
        return defaults
    }

    fun saveServiceRecords(records: Map<ServicePartType, ServiceRecord>) {
        prefs.edit().putString("service_records", gson.toJson(records.values.toList())).apply()
    }

    fun getInstalledApps(): List<InstalledApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .map { info ->
                InstalledApp(
                    packageName = info.activityInfo.packageName,
                    label = info.loadLabel(pm).toString(),
                    icon = info.loadIcon(pm)
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    fun sortTiles(tiles: List<MetroTile>, mode: TileSortMode): List<MetroTile> = when (mode) {
        TileSortMode.MANUAL -> tiles.sortedBy { it.orderIndex }
        TileSortMode.BY_SIZE -> tiles.sortedByDescending { it.size.colSpan * it.size.rowSpan }
        TileSortMode.BY_DATE_ADDED -> tiles.sortedByDescending { it.addedTimestamp }
        TileSortMode.ALPHABETICAL -> tiles.sortedBy { it.customLabel.lowercase() }
        TileSortMode.MOST_USED -> tiles.sortedByDescending { it.launchCount }
        TileSortMode.BY_COLOR -> tiles.sortedBy { it.colorHex }
    }
}
