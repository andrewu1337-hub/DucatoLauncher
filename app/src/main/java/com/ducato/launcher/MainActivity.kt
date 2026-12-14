package com.ducato.launcher

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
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
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF38BDF8),
                    secondary = Color(0xFF10B981),
                    background = Color(0xFF070A10),
                    surface = Color(0xFF0E131D)
                )
            ) {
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
            colorHex = 0xFF38BDF8L,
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

        // Track active door & light states for Tesla/Rivian glowing pills
        var activeDoors by remember { mutableStateOf(setOf<String>()) }
        var activeLights by remember { mutableStateOf(setOf<String>()) }

        // Live automotive clock
        var timeText by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
        LaunchedEffect(Unit) {
            val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            while (true) {
                timeText = fmt.format(Date())
                delay(15_000L)
            }
        }

        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF070A10))) {
            if (settings.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && settings.customWallpaperUri != null) {
                AsyncImage(
                    model = settings.customWallpaperUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0x88070A10), Color(0xBB070A10))
                            )
                        )
                )
            } else {
                MinimalWallpaperCanvas(style = settings.wallpaperStyle)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // =============================================================
                // TOP STAGE — TESLA / RIVIAN 3D VEHICLE VIEWER & TELEMETRY HUD
                // =============================================================
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.47f)
                ) {
                    Ducato3DView(
                        controller = sceneController,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top-Left: Vehicle Badge + Live Clock + OBD2 Telemetry HUD
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 14.dp, top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = timeText,
                                    color = Color(0xFFF8FAFC),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Light,
                                    letterSpacing = 0.5.sp
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "L4H2",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    )
                                }
                            }
                            Text(
                                text = "FIAT DUCATO",
                                color = Color(0xFF64748B),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.6.sp
                            )
                        }

                        if (settings.obdEnabled) {
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xB80B1018))
                                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (obdConnected) Color(0xFF10B981) else Color(0xFF475569))
                                    )
                                    Text(
                                        text = if (obdConnected) "OBD2 LIVE" else "OBD2",
                                        color = if (obdConnected) Color(0xFF10B981) else Color(0xFF64748B),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    )
                                }
                                settings.activeObdPids.take(5).forEach { pid ->
                                    val v = obdValues[pid] ?: "--"
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(pid.shortLabel, color = Color(0xFF94A3B8), fontSize = 10.sp)
                                        Text(
                                            "$v ${pid.unit}",
                                            color = Color(0xFFF8FAFC),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Top-Right: Frosted Circular Action Buttons (X-Ray Diagnostics, Reset View, Settings)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 14.dp, top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassCircleButton(
                            icon = Icons.Default.CenterFocusStrong,
                            contentDescription = "Сброс камеры",
                            active = false,
                            onClick = { sceneController.resetCamera() }
                        )
                        GlassCircleButton(
                            icon = Icons.Default.Build,
                            contentDescription = "ТО и X-Ray скелет",
                            active = xrayMode,
                            activeColor = Color(0xFF38BDF8),
                            onClick = {
                                xrayMode = !xrayMode
                                if (!xrayMode) selectedPart = null
                                sceneController.setXRayMode(xrayMode)
                            }
                        )
                        GlassCircleButton(
                            icon = Icons.Default.Settings,
                            contentDescription = "Настройки",
                            active = false,
                            onClick = { showSettings = true }
                        )
                    }

                    // Bottom of 3D Stage: Tesla-style Floating Vehicle Controls Bar
                    if (!xrayMode) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            fun toggleDoor(key: String) {
                                activeDoors = if (key in activeDoors) activeDoors - key else activeDoors + key
                                sceneController.toggleDoor(key)
                            }
                            fun toggleLight(key: String) {
                                activeLights = if (key in activeLights) activeLights - key else activeLights + key
                                sceneController.toggleLight(key)
                            }

                            VehicleControlPill("Капот", Icons.Default.DirectionsCar, "hood" in activeDoors, Color(0xFF38BDF8)) { toggleDoor("hood") }
                            VehicleControlPill("Лев.", Icons.Default.SensorDoor, "left" in activeDoors, Color(0xFF38BDF8)) { toggleDoor("left") }
                            VehicleControlPill("Прав.", Icons.Default.SensorDoor, "right" in activeDoors, Color(0xFF38BDF8)) { toggleDoor("right") }
                            VehicleControlPill("Сдвиж.", Icons.Default.MeetingRoom, "sliding" in activeDoors, Color(0xFF38BDF8)) { toggleDoor("sliding") }
                            VehicleControlPill("Задн.", Icons.Default.DoorSliding, "rear" in activeDoors, Color(0xFF38BDF8)) { toggleDoor("rear") }
                            VehicleControlPill("Фары", Icons.Default.LightMode, "head" in activeLights, Color(0xFFF59E0B)) { toggleLight("head") }
                            VehicleControlPill("ПТФ", Icons.Default.WbSunny, "fog" in activeLights, Color(0xFFFACC15)) { toggleLight("fog") }
                            VehicleControlPill("Стоп", Icons.Default.StopCircle, "brake" in activeLights, Color(0xFFEF4444)) { toggleLight("brake") }
                            VehicleControlPill("Аварийка", Icons.Default.WarningAmber, "hazard" in activeLights, Color(0xFFF97316)) { toggleLight("hazard") }
                        }
                    }
                }

                // =============================================================
                // BOTTOM DASHBOARD SHEET — FROSTED GLASS CONTAINER
                // =============================================================
                val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.53f)
                        .clip(sheetShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xE80D121B),
                                    Color(0xF5080B12)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.14f),
                                    Color.White.copy(alpha = 0.02f)
                                )
                            ),
                            shape = sheetShape
                        )
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Subtle Tesla/Rivian top handle pill
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(top = 8.dp, bottom = 4.dp)
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                        )

                        Crossfade(targetState = xrayMode, label = "bottomMode", modifier = Modifier.weight(1f)) { isXRay ->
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
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            DashboardToolbarPill("+ Приложение") {
                                                installedAppsState.value = repo.getInstalledApps()
                                                showAppPicker = true
                                            }
                                            DashboardToolbarPill("+ Виджет") {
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
                                            DashboardToolbarPill("Сорт: ${settings.sortMode.title.substringBefore(" ")}") {
                                                showSortMenu = true
                                            }
                                            DropdownMenu(
                                                expanded = showSortMenu,
                                                onDismissRequest = { showSortMenu = false },
                                                containerColor = Color(0xFF131A26)
                                            ) {
                                                TileSortMode.entries.forEach { mode ->
                                                    DropdownMenuItem(
                                                        text = { Text(mode.title, color = Color(0xFFE2E8F0), fontSize = 13.sp) },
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
                shape = RoundedCornerShape(24.dp),
                containerColor = Color(0xFF0C111A),
                titleContentColor = Color(0xFFF8FAFC),
                title = { Text("Добавить приложение", fontWeight = FontWeight.SemiBold, fontSize = 18.sp) },
                text = {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(apps, key = { it.packageName }) { app ->
                            val bmp = remember(app.packageName) { app.icon.toBitmap(72, 72).asImageBitmap() }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF131A26))
                                    .clickable {
                                        val newTile = MetroTile(
                                            id = UUID.randomUUID().toString(),
                                            packageName = app.packageName,
                                            customLabel = app.label,
                                            size = TileSize.MEDIUM,
                                            colorHex = 0xFF38BDF8L,
                                            orderIndex = rawTiles.size
                                        )
                                        updateTiles(rawTiles + newTile)
                                        showAppPicker = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = app.label,
                                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Text(
                                    text = app.label,
                                    color = Color(0xFFF1F5F9),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAppPicker = false }) {
                        Text("Закрыть", color = Color(0xFF94A3B8))
                    }
                }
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
private fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    activeColor: Color = Color(0xFF38BDF8),
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (active) activeColor else Color(0xB80E141F))
            .border(
                width = 1.dp,
                color = if (active) activeColor else Color.White.copy(alpha = 0.12f),
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) Color(0xFF070A10) else Color(0xFFE2E8F0),
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun VehicleControlPill(
    text: String,
    icon: ImageVector,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(if (active) activeColor.copy(alpha = 0.22f) else Color(0xC20C111B))
            .border(
                width = 1.dp,
                color = if (active) activeColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.11f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) activeColor else Color(0xFF94A3B8),
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            color = if (active) Color.White else Color(0xFFCBD5E1),
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun DashboardToolbarPill(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(Color(0xFF141B27))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(text, color = Color(0xFFCBD5E1), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}
