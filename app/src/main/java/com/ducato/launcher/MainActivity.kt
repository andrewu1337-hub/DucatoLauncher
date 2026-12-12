package com.ducato.launcher

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import coil.compose.AsyncImage
import com.ducato.launcher.data.InstalledApp
import com.ducato.launcher.data.LauncherRepository
import com.ducato.launcher.model.*
import com.ducato.launcher.obd.ObdBluetoothManager
import com.ducato.launcher.ui.scene.Ducato3DController
import com.ducato.launcher.ui.scene.Ducato3DView
import com.ducato.launcher.ui.service.ServiceXRayPanel
import com.ducato.launcher.ui.settings.SettingsDialog
import com.ducato.launcher.ui.tiles.LumiaTileGrid
import com.ducato.launcher.ui.tiles.TileEditorDialog
import com.ducato.launcher.ui.wallpapers.MinimalWallpaperCanvas
import java.util.UUID

class MainActivity : ComponentActivity() {
    companion object {
        private const val WIDGET_HOST_ID = 2015
    }

    private lateinit var repo: LauncherRepository
    private lateinit var appWidgetManager: AppWidgetManager
    private lateinit var appWidgetHost: AppWidgetHost
    private lateinit var obdManager: ObdBluetoothManager

    private val settingsState = mutableStateOf(LauncherSettings())
    private val tilesState = mutableStateOf<List<MetroTile>>(emptyList())
    private val serviceState = mutableStateOf<Map<ServicePartType, ServiceRecord>>(emptyMap())
    private val installedAppsState = mutableStateOf<List<InstalledApp>>(emptyList())
    private var pendingIconTileId: String? = null

    private val pickWallpaperLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            updateSettings(settingsState.value.copy(wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE, customWallpaperUri = uri.toString()))
        }
    }

    private val pickTileIconLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val tileId = pendingIconTileId
        if (uri != null && tileId != null) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            updateTiles(tilesState.value.map { if (it.id == tileId) it.copy(customIconUri = uri.toString()) else it })
        }
    }

    private val btPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        restartObdIfNeeded()
    }

    private val pickWidgetLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val id = res.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
        if (res.resultCode == Activity.RESULT_OK && id != -1) {
            val info = appWidgetManager.getAppWidgetInfo(id)
            if (info?.configure != null) {
                val cfgIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                    component = info.configure
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                }
                configureWidgetLauncher.launch(cfgIntent)
            } else {
                addWidgetTile(id)
            }
        } else if (id != -1) {
            appWidgetHost.deleteAppWidgetId(id)
        }
    }

    private val configureWidgetLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val id = res.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
        if (res.resultCode == Activity.RESULT_OK && id != -1) addWidgetTile(id)
        else if (id != -1) appWidgetHost.deleteAppWidgetId(id)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = LauncherRepository(this)
        appWidgetManager = AppWidgetManager.getInstance(this)
        appWidgetHost = AppWidgetHost(this, WIDGET_HOST_ID)
        obdManager = ObdBluetoothManager { settingsState.value.fuelTankCapacityLiters }

        val apps = repo.getInstalledApps()
        installedAppsState.value = apps
        settingsState.value = repo.loadSettings()
        tilesState.value = repo.loadTiles(apps)
        serviceState.value = repo.loadServiceRecords()
        restartObdIfNeeded()

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF38BDF8), background = Color(0xFF090B10))) {
                LauncherScreen()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        appWidgetHost.startListening()
    }

    override fun onStop() {
        super.onStop()
        appWidgetHost.stopListening()
    }

    override fun onDestroy() {
        super.onDestroy()
        obdManager.stop()
    }

    private fun updateSettings(next: LauncherSettings) {
        settingsState.value = next
        repo.saveSettings(next)
        restartObdIfNeeded()
    }

    private fun updateTiles(next: List<MetroTile>) {
        tilesState.value = next
        repo.saveTiles(next)
    }

    private fun restartObdIfNeeded() {
        val s = settingsState.value
        val mac = s.obdDeviceAddress
        if (!s.obdEnabled || mac.isNullOrBlank()) {
            obdManager.stop()
            return
        }
        val bm = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return
        obdManager.startPolling(bm.adapter, mac, { settingsState.value.activeObdPids }, lifecycleScope)
    }

    private fun addWidgetTile(widgetId: Int) {
        val tile = MetroTile(
            id = UUID.randomUUID().toString(),
            packageName = "widget:$widgetId",
            customLabel = "Виджет",
            size = TileSize.WIDE,
            colorHex = 0xFF141B29,
            orderIndex = tilesState.value.size,
            isWidget = true,
            appWidgetId = widgetId
        )
        updateTiles(tilesState.value + tile)
    }

    @Composable
    private fun LauncherScreen() {
        val settings by settingsState
        val rawTiles by tilesState
        val records by serviceState
        val apps by installedAppsState
        val obdValues by obdManager.values.collectAsState()
        val obdConnected by obdManager.connected.collectAsState()

        val sortedTiles = remember(rawTiles, settings.sortMode) { repo.sortTiles(rawTiles, settings.sortMode) }
        val appIcons = remember(apps) { apps.associate { it.packageName to it.icon } }
        val sceneController = remember { Ducato3DController() }

        var xrayMode by remember { mutableStateOf(false) }
        var selectedPart by remember { mutableStateOf<ServicePartType?>(null) }
        var showSettings by remember { mutableStateOf(false) }
        var showAppPicker by remember { mutableStateOf(false) }
        var showSortMenu by remember { mutableStateOf(false) }
        var editingTile by remember { mutableStateOf<MetroTile?>(null) }

        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF090B10))) {
            if (settings.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && settings.customWallpaperUri != null) {
                AsyncImage(
                    model = settings.customWallpaperUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                MinimalWallpaperCanvas(style = settings.wallpaperStyle)
            }

            Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Box(modifier = Modifier.fillMaxWidth().weight(0.46f)) {
                    Ducato3DView(controller = sceneController, modifier = Modifier.fillMaxSize())

                    if (settings.obdEnabled) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xAA0B0F17))
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(if (obdConnected) Color(0xFF22C55E) else Color(0xFF64748B)))
                                Text("OBD2", color = Color(0xFF94A3B8), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                            settings.activeObdPids.take(5).forEach { pid ->
                                val v = obdValues[pid] ?: "--"
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(pid.shortLabel, color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    Text("$v ${pid.unit}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                xrayMode = !xrayMode
                                if (!xrayMode) selectedPart = null
                                sceneController.setXRayMode(xrayMode)
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (xrayMode) Color(0xFF38BDF8) else Color(0xAA111827))
                        ) {
                            Icon(
                                Icons.Default.Build,
                                contentDescription = "ТО и скелет авто",
                                tint = if (xrayMode) Color.Black else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0xAA111827))
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Настройки", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }

                    if (!xrayMode) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Quick3DPill("Капот") { sceneController.toggleDoor("hood") }
                            Quick3DPill("Лев. дв.") { sceneController.toggleDoor("left") }
                            Quick3DPill("Прав. дв.") { sceneController.toggleDoor("right") }
                            Quick3DPill("Боковая") { sceneController.toggleDoor("sliding") }
                            Quick3DPill("Задние") { sceneController.toggleDoor("rear") }
                            Quick3DPill("Фары") { sceneController.toggleLight("head") }
                            Quick3DPill("ПТФ") { sceneController.toggleLight("fog") }
                            Quick3DPill("Стоп") { sceneController.toggleLight("brake") }
                            Quick3DPill("Аварийка") { sceneController.toggleLight("hazard") }
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().weight(0.54f)) {
                    Crossfade(targetState = xrayMode, label = "bottomMode") { isXRay ->
                        if (isXRay) {
                            ServiceXRayPanel(
                                records = records,
                                selectedPart = selectedPart,
                                onSelectPart = { part ->
                                    selectedPart = part
                                    sceneController.highlightPart(part.id)
                                },
                                onUpdateRecord = { updated ->
                                    val next = records.toMutableMap().apply { put(updated.part, updated) }
                                    serviceState.value = next
                                    repo.saveServiceRecords(next)
                                },
                                onCloseXRay = {
                                    xrayMode = false
                                    selectedPart = null
                                    sceneController.setXRayMode(false)
                                }
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        SmallActionChip("+ Приложение") {
                                            installedAppsState.value = repo.getInstalledApps()
                                            showAppPicker = true
                                        }
                                        SmallActionChip("+ Виджет") {
                                            runCatching {
                                                val id = appWidgetHost.allocateAppWidgetId()
                                                val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
                                                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                                                }
                                                pickWidgetLauncher.launch(intent)
                                            }
                                        }
                                    }
                                    Box {
                                        SmallActionChip("Сорт: ${settings.sortMode.title.substringBefore(" ")}") { showSortMenu = true }
                                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                            TileSortMode.entries.forEach { mode ->
                                                DropdownMenuItem(
                                                    text = { Text(mode.title) },
                                                    onClick = {
                                                        updateSettings(settings.copy(sortMode = mode))
                                                        showSortMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                LumiaTileGrid(
                                    tiles = sortedTiles,
                                    appIcons = appIcons,
                                    tileOpacity = settings.tileOpacity,
                                    blurEnabled = settings.tileBlurEnabled,
                                    appWidgetHost = appWidgetHost,
                                    appWidgetManager = appWidgetManager,
                                    onTileClick = { tile ->
                                        runCatching {
                                            packageManager.getLaunchIntentForPackage(tile.packageName)?.let { startActivity(it) }
                                        }
                                        updateTiles(rawTiles.map { if (it.id == tile.id) it.copy(launchCount = it.launchCount + 1) else it })
                                    },
                                    onTileLongClick = { editingTile = it },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        editingTile?.let { tile ->
            TileEditorDialog(
                tile = tile,
                onDismiss = { editingTile = null },
                onSave = { updated ->
                    updateTiles(rawTiles.map { if (it.id == updated.id) updated else it })
                    editingTile = null
                },
                onMoveUp = {
                    val list = rawTiles.sortedBy { it.orderIndex }.toMutableList()
                    val i = list.indexOfFirst { it.id == tile.id }
                    if (i > 0) {
                        val tmp = list[i - 1]; list[i - 1] = list[i]; list[i] = tmp
                        updateTiles(list.mapIndexed { idx, t -> t.copy(orderIndex = idx) })
                        updateSettings(settings.copy(sortMode = TileSortMode.MANUAL))
                    }
                },
                onMoveDown = {
                    val list = rawTiles.sortedBy { it.orderIndex }.toMutableList()
                    val i = list.indexOfFirst { it.id == tile.id }
                    if (i in 0 until list.lastIndex) {
                        val tmp = list[i + 1]; list[i + 1] = list[i]; list[i] = tmp
                        updateTiles(list.mapIndexed { idx, t -> t.copy(orderIndex = idx) })
                        updateSettings(settings.copy(sortMode = TileSortMode.MANUAL))
                    }
                },
                onPickCustomIcon = {
                    pendingIconTileId = tile.id
                    pickTileIconLauncher.launch(arrayOf("image/*"))
                },
                onDelete = {
                    if (tile.isWidget && tile.appWidgetId != -1) appWidgetHost.deleteAppWidgetId(tile.appWidgetId)
                    updateTiles(rawTiles.filterNot { it.id == tile.id })
                    editingTile = null
                }
            )
        }

        if (showAppPicker) {
            AlertDialog(
                onDismissRequest = { showAppPicker = false },
                containerColor = Color(0xFF121620),
                titleContentColor = Color.White,
                title = { Text("Добавить приложение") },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                        items(apps) { app ->
                            Text(
                                text = app.label,
                                color = Color.White,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val newTile = MetroTile(
                                            id = UUID.randomUUID().toString(),
                                            packageName = app.packageName,
                                            customLabel = app.label,
                                            size = TileSize.MEDIUM,
                                            colorHex = 0xFF0078D7,
                                            orderIndex = rawTiles.size
                                        )
                                        updateTiles(rawTiles + newTile)
                                        showAppPicker = false
                                    }
                                    .padding(vertical = 11.dp, horizontal = 4.dp)
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showAppPicker = false }) { Text("Закрыть") } }
            )
        }

        if (showSettings) {
            SettingsDialog(
                settings = settings,
                onUpdateSettings = ::updateSettings,
                onPickWallpaperImage = { pickWallpaperLauncher.launch(arrayOf("image/*")) },
                onRequestBtPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        btPermissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
                    }
                },
                onDismiss = { showSettings = false }
            )
        }
    }
}

@Composable
private fun Quick3DPill(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xB3111827))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SmallActionChip(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0x991E293B))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(text, color = Color(0xFFE2E8F0), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}
