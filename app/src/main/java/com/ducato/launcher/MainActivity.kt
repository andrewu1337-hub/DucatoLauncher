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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.ducato.launcher.ui.scene.DucatoHeroPhotoView
import com.ducato.launcher.ui.service.BmwServiceScreen
import com.ducato.launcher.ui.settings.RivianSettingsScreen
import com.ducato.launcher.ui.tiles.LumiaTileGrid
import com.ducato.launcher.ui.tiles.TileEditorDialog
import com.ducato.launcher.ui.wallpapers.MinimalWallpaperCanvas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private enum class ActiveScreen { HOME, SERVICE, SETTINGS }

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
    private val activityResumedState = mutableStateOf(true)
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

        settingsState.value = repo.loadSettings()
        serviceState.value = repo.loadServiceRecords()
        // Load existing saved tiles immediately (non-blocking)
        tilesState.value = repo.loadTiles(emptyList())
        restartObdIfNeeded()

        // Load installed apps + pre-decoded bitmaps off the UI thread -> 0ms startup lag!
        refreshInstalledAppsAsync()

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFE8A838),
                    secondary = Color(0xFF34D399),
                    background = Color(0xFF0B0D10),
                    surface = Color(0xFF14181F)
                )
            ) {
                LauncherScreen()
            }
        }
    }

    private fun refreshInstalledAppsAsync() {
        lifecycleScope.launch {
            val apps = withContext(Dispatchers.IO) { repo.getInstalledApps() }
            installedAppsState.value = apps
            if (tilesState.value.isEmpty() && apps.isNotEmpty()) {
                tilesState.value = repo.loadTiles(apps)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        appWidgetHost.startListening()
    }

    override fun onResume() {
        super.onResume()
        activityResumedState.value = true
    }

    override fun onPause() {
        super.onPause()
        activityResumedState.value = false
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
            colorHex = 0xFFE8A838L,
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
        val isResumed by activityResumedState
        val obdValues by obdManager.values.collectAsState()
        val obdConnected by obdManager.connected.collectAsState()

        val sortedTiles = remember(rawTiles, settings.sortMode) { repo.sortTiles(rawTiles, settings.sortMode) }
        val appIcons = remember(apps) { apps.associate { it.packageName to it.iconBitmap } }
        val sceneController = remember { Ducato3DController() }

        var activeScreen by remember { mutableStateOf(ActiveScreen.HOME) }
        var editingTile by remember { mutableStateOf<MetroTile?>(null) }

        BackHandler(enabled = true) {
            if (activeScreen != ActiveScreen.HOME) {
                activeScreen = ActiveScreen.HOME
            }
        }

        var timeText by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
        LaunchedEffect(Unit) {
            val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            while (true) {
                timeText = fmt.format(Date())
                delay(15_000L)
            }
        }

        // Instant zero-lag screen switching (WebGL pauses immediately when leaving HOME!)
        when (activeScreen) {
            ActiveScreen.SERVICE -> {
                BmwServiceScreen(
                    records = records,
                    currentOdometerKm = settings.currentOdometerKm,
                    onUpdateOdometer = { km -> updateSettings(settings.copy(currentOdometerKm = km)) },
                    onUpdateRecord = { updated ->
                        val next = records.toMutableMap().apply { put(updated.part, updated) }
                        serviceState.value = next
                        repo.saveServiceRecords(next)
                    },
                    onClose = { activeScreen = ActiveScreen.HOME }
                )
            }

            ActiveScreen.SETTINGS -> {
                RivianSettingsScreen(
                    settings = settings,
                    installedApps = apps,
                    onUpdateSettings = ::updateSettings,
                    onAddApp = { app ->
                        val newTile = MetroTile(
                            id = UUID.randomUUID().toString(),
                            packageName = app.packageName,
                            customLabel = app.label,
                            size = TileSize.MEDIUM,
                            colorHex = 0xFFE8A838L,
                            orderIndex = rawTiles.size
                        )
                        updateTiles(rawTiles + newTile)
                    },
                    onRefreshApps = ::refreshInstalledAppsAsync,
                    onAddWidget = {
                        runCatching {
                            val id = appWidgetHost.allocateAppWidgetId()
                            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
                                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                            }
                            pickWidgetLauncher.launch(intent)
                        }
                    },
                    onPickWallpaperImage = { pickWallpaperLauncher.launch(arrayOf("image/*")) },
                    onRequestBtPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            btPermissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
                        }
                    },
                    onClose = { activeScreen = ActiveScreen.HOME }
                )
            }

            ActiveScreen.HOME -> {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0D10))) {
                    if (settings.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && settings.customWallpaperUri != null) {
                        AsyncImage(
                            model = settings.customWallpaperUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(modifier = Modifier.fillMaxSize().background(Color(0x880B0D10)))
                    } else {
                        MinimalWallpaperCanvas(style = settings.wallpaperStyle)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        // TOP ~46%: Seamless 120 FPS Studio Photo OR Optimized 3D Ducato
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.46f)
                        ) {
                            if (settings.vehicleViewMode == VehicleViewMode.STUDIO_PHOTO) {
                                DucatoHeroPhotoView(
                                    onOpenService = { activeScreen = ActiveScreen.SERVICE },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Ducato3DView(
                                    controller = sceneController,
                                    isPaused = !isResumed,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Feather bottom edge seamlessly into #0B0D10 desktop
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(26.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, Color(0xFF0B0D10))
                                        )
                                    )
                            )

                            // Top-Left: Ultra-clean Rivian Clock + Borderless OBD2 Readout
                            Column(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 18.dp, top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = timeText,
                                    color = Color(0xFFF3F4F6),
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Light,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = "FIAT DUCATO",
                                    color = Color(0xFF6B7280),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.8.sp
                                )

                                if (settings.obdEnabled) {
                                    Spacer(Modifier.height(6.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(if (obdConnected) Color(0xFF34D399) else Color(0xFF4B5563))
                                            )
                                            Text(
                                                text = "OBD2",
                                                color = if (obdConnected) Color(0xFF34D399) else Color(0xFF586069),
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 1.0.sp
                                            )
                                        }
                                        settings.activeObdPids.take(5).forEach { pid ->
                                            val v = obdValues[pid] ?: "--"
                                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                Text(pid.shortLabel, color = Color(0xFF6B7280), fontSize = 10.sp)
                                                Text("$v ${pid.unit}", color = Color(0xFFE5E7EB), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                }
                            }

                            // Top-Right: ONLY 2 minimalist circular icons (BMW F10 Service + Settings)
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 16.dp, top = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MinimalCircleIcon(
                                    icon = Icons.Default.Build,
                                    contentDescription = "Сервис и ТО",
                                    onClick = { activeScreen = ActiveScreen.SERVICE }
                                )
                                MinimalCircleIcon(
                                    icon = Icons.Default.Settings,
                                    contentDescription = "Настройки",
                                    onClick = { activeScreen = ActiveScreen.SETTINGS }
                                )
                            }
                        }

                        // BOTTOM ~54%: Pure Floating Rivian Tile & Widget Grid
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.54f)
                        )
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
    }
}

@Composable
private fun MinimalCircleIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0x9914181F))
            .border(1.dp, Color.White.copy(alpha = 0.09f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color(0xFFD1D5DB),
            modifier = Modifier.size(18.dp)
        )
    }
}
