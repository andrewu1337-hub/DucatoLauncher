package com.ducato.launcher.data

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.ducato.launcher.model.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

data class InstalledApp(
    val packageName: String,
    val label: String,
    val iconBitmap: ImageBitmap
)

class LauncherRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("ducato_launcher_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    @Suppress("USELESS_ELVIS")
    fun loadSettings(): LauncherSettings {
        val json = prefs.getString("settings", null) ?: return LauncherSettings()
        val loaded = runCatching { gson.fromJson(json, LauncherSettings::class.java) }
            .getOrDefault(LauncherSettings())
        // Guard against Gson setting null for newly added fields or old placeholder repo
        val fixedRepo = loaded.githubRepoForOta
            ?.takeIf { it.isNotBlank() && it != "username/ducato-launcher" }
            ?: "andrewu1337-hub/DucatoLauncher"
        val resolvedViewMode = if (!loaded.migratedToClay3d) {
            VehicleViewMode.INTERACTIVE_3D
        } else {
            loaded.vehicleViewMode ?: VehicleViewMode.INTERACTIVE_3D
        }
        val resolvedQuickControls = if (!loaded.quickControlsInitialized) true else loaded.showQuickControls
        val basePids = loaded.activeObdPids ?: LauncherSettings().activeObdPids
        val resolvedPids = if (!loaded.obdDefaultsV6) {
            listOf(ObdPid.COOLANT_TEMP, ObdPid.INTAKE_TEMP)
        } else {
            basePids
        }
        val fixed = loaded.copy(
            vehicleViewMode = resolvedViewMode,
            migratedToClay3d = true,
            showQuickControls = resolvedQuickControls,
            quickControlsInitialized = true,
            activeObdPids = resolvedPids,
            oilPidRemovedV5 = true,
            obdDefaultsV6 = true,
            customHeaderText = loaded.customHeaderText ?: "Sofim Multijet",
            wallpaperStyle = loaded.wallpaperStyle ?: WallpaperStyle.CUSTOM_GRADIENT,
            gradientTopHex = if (loaded.gradientTopHex == 0L) 0xFF0A1428L else loaded.gradientTopHex,
            gradientMidHex = if (loaded.gradientMidHex == 0L) 0xFF754233L else loaded.gradientMidHex,
            gradientBotHex = if (loaded.gradientBotHex == 0L) 0xFF080A0FL else loaded.gradientBotHex,
            gradientTopPct = if (loaded.gradientTopPct <= 0f) 0.34f else loaded.gradientTopPct.coerceIn(0.05f, 0.85f),
            gradientMidPct = if (loaded.gradientMidPct <= 0f) 0.68f else loaded.gradientMidPct.coerceIn(0.10f, 0.92f),
            gradientBotPct = if (loaded.gradientBotPct <= 0f) 0.90f else loaded.gradientBotPct.coerceIn(0.15f, 1.00f),
            sortMode = loaded.sortMode ?: TileSortMode.MANUAL,
            githubRepoForOta = fixedRepo
        )
        if (!loaded.migratedToClay3d || !loaded.quickControlsInitialized || !loaded.obdDefaultsV6) {
            saveSettings(fixed)
        }
        return fixed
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
        val palette = listOf(0xFFE8A838L, 0xFF34D399L, 0xFF60A5FAL, 0xFF818CF8L, 0xFF2DD4BFL, 0xFFF97316L)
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
            list?.forEach { if (it.part != null) defaults[it.part] = it }
        }
        return defaults
    }

    fun saveServiceRecords(records: Map<ServicePartType, ServiceRecord>) {
        prefs.edit().putString("service_records", gson.toJson(records.values.toList())).apply()
    }

    // Call from Dispatchers.IO — pre-decodes crisp 96px bitmaps off the UI thread for 120 FPS UI!
    fun getInstalledApps(): List<InstalledApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .mapNotNull { info ->
                runCatching {
                    InstalledApp(
                        packageName = info.activityInfo.packageName,
                        label = info.loadLabel(pm).toString(),
                        iconBitmap = info.loadIcon(pm).toBitmap(96, 96).asImageBitmap()
                    )
                }.getOrNull()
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
