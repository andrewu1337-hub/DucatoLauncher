package com.ducato.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.ducato.launcher.media.DucatoMediaListenerService
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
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
import com.ducato.launcher.ui.scene.DucatoSemi3DView
import com.ducato.launcher.ui.service.BmwServiceScreen
import com.ducato.launcher.ui.settings.RivianSettingsScreen
import com.ducato.launcher.ui.tiles.FloatingHomeWidgetCard
import com.ducato.launcher.ui.tiles.FrostedAppWidgetDeck
import com.ducato.launcher.ui.tiles.FrostedMusicPlayer
import com.ducato.launcher.ui.tiles.LiquidGlassDock
import com.ducato.launcher.ui.tiles.TileEditorDialog
import com.ducato.launcher.ui.wallpapers.MinimalWallpaperCanvas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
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

    private val currentTrackState = mutableStateOf("")
    private val mediaPlayingState = mutableStateOf(false)
    private val mediaMutedState = mutableStateOf(false)
    private val mediaListenerGrantedState = mutableStateOf(false)
    private var mediaReceiverRegistered = false

    private val speedKmhState = mutableIntStateOf(0)
    private var locationListenerRegistered = false

    private val gpsSpeedListener = LocationListener { loc: Location ->
        val kmh = if (loc.hasSpeed()) (loc.speed * 3.6f).toInt().coerceAtLeast(0) else 0
        speedKmhState.intValue = if (kmh < 2) 0 else kmh
    }

    private val locationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        startGpsSpeedUpdates()
    }

    private val mediaMetadataReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            val artist = intent.getStringExtra("artist")?.trim().orEmpty()
            val track = intent.getStringExtra("track")?.trim().orEmpty()
            if (track.isNotEmpty()) {
                currentTrackState.value = if (artist.isNotEmpty()) "$artist — $track" else track
            }
            if (intent.hasExtra("playing")) {
                mediaPlayingState.value = intent.getBooleanExtra("playing", mediaPlayingState.value)
            }
        }
    }

    private val pickWallpaperLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            // Copy picked photo into private app storage so Android 14-16 never revokes wallpaper access!
            lifecycleScope.launch {
                val savedUri = withContext(Dispatchers.IO) {
                    runCatching {
                        filesDir.listFiles { f -> f.name.startsWith("custom_wallpaper_") }?.forEach { it.delete() }
                        val dest = File(filesDir, "custom_wallpaper_${System.currentTimeMillis()}.jpg")
                        contentResolver.openInputStream(uri)?.use { input ->
                            dest.outputStream().use { output -> input.copyTo(output) }
                        }
                        if (dest.exists() && dest.length() > 100L) android.net.Uri.fromFile(dest).toString() else uri.toString()
                    }.getOrDefault(uri.toString())
                }
                updateSettings(settingsState.value.copy(wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE, customWallpaperUri = savedUri))
            }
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
        tilesState.value = repo.loadTiles(emptyList())
        restartObdIfNeeded()
        refreshInstalledAppsAsync()

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFE8A838),
                    secondary = Color(0xFF34D399),
                    background = Color(0xFF0A0D12),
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
        registerMediaReceiver()
        syncAudioState()
        startGpsSpeedUpdates()
    }

    override fun onResume() {
        super.onResume()
        activityResumedState.value = true
        syncAudioState()
    }

    override fun onPause() {
        super.onPause()
        activityResumedState.value = false
    }

    override fun onStop() {
        super.onStop()
        appWidgetHost.stopListening()
        unregisterMediaReceiver()
        stopGpsSpeedUpdates()
    }

    @SuppressLint("MissingPermission")
    private fun startGpsSpeedUpdates() {
        if (locationListenerRegistered) return
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        runCatching {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, gpsSpeedListener)
                locationListenerRegistered = true
            }
        }
    }

    private fun stopGpsSpeedUpdates() {
        if (!locationListenerRegistered) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        runCatching { lm.removeUpdates(gpsSpeedListener) }
        locationListenerRegistered = false
    }

    private fun registerMediaReceiver() {
        if (mediaReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction("com.android.music.metachanged")
            addAction("com.android.music.playstatechanged")
            addAction("com.spotify.music.metadatachanged")
            addAction("com.spotify.music.playbackstatechanged")
            addAction("com.google.android.apps.youtube.music.metachanged")
            addAction("com.yandex.music.metachanged")
            addAction("com.maxmpz.audioplayer.TRACK_CHANGED")
            addAction("com.apple.android.music.metachanged")
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(mediaMetadataReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(mediaMetadataReceiver, filter)
            }
            mediaReceiverRegistered = true
        }
    }

    private fun unregisterMediaReceiver() {
        if (!mediaReceiverRegistered) return
        runCatching { unregisterReceiver(mediaMetadataReceiver) }
        mediaReceiverRegistered = false
    }

    private fun syncAudioState() {
        mediaListenerGrantedState.value = DucatoMediaListenerService.isPermissionGranted(this)
        DucatoMediaListenerService.refreshFromUi(this)
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        mediaPlayingState.value = am.isMusicActive || DucatoMediaListenerService.mediaState.value.isPlaying
        mediaMutedState.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.isStreamMute(AudioManager.STREAM_MUSIC) || am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
        } else {
            am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
        }
    }

    private fun openMediaNotificationAccessSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        val action = when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_NEXT -> "next"
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "prev"
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "play_pause"
            else -> null
        }
        val handled = action != null && DucatoMediaListenerService.dispatchTransport(action)
        if (!handled) {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val now = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        }
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            mediaPlayingState.value = !mediaPlayingState.value
        }
        lifecycleScope.launch {
            delay(320L)
            syncAudioState()
        }
    }

    private fun toggleMusicMute() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0)
        } else {
            val vol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, if (vol > 0) 0 else am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 2, 0)
        }
        syncAudioState()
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
        val bm = getSystemService(android.content.Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager ?: return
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

    private fun launchPackage(packageName: String) {
        runCatching {
            packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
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
        var showAppDeck by remember { mutableStateOf(false) }
        var editingTile by remember { mutableStateOf<MetroTile?>(null) }

        // Synchronized live vehicle states shared between Floating Control Capsule, 3D WebGL & Semi-3D Studio
        var engineRunning by remember { mutableStateOf(false) }
        var obdAutoStarted by remember { mutableStateOf(false) }
        var headlightsOn by remember { mutableStateOf(false) }
        var fogLightsOn by remember { mutableStateOf(false) }
        var hazardsOn by remember { mutableStateOf(false) }
        var hoodOpen by remember { mutableStateOf(false) }
        var rearDoorsOpen by remember { mutableStateOf(false) }

        val broadcastTrack by currentTrackState
        val liveMedia by DucatoMediaListenerService.mediaState.collectAsState()
        val mediaPermissionGranted by mediaListenerGrantedState
        val currentTrack = liveMedia.trackTitle.ifBlank { broadcastTrack }
        val isMediaPlaying = liveMedia.isPlaying || mediaPlayingState.value
        val isMediaMuted by mediaMutedState
        val speedKmh by speedKmhState

        // Automatic ignition start/stop when OBD2 connects & ignition turns on!
        LaunchedEffect(obdConnected, obdValues) {
            val rpm = obdValues[ObdPid.RPM]?.toIntOrNull()
            val ignitionActive = obdConnected && (rpm == null || rpm > 350)
            if (ignitionActive && !obdAutoStarted) {
                obdAutoStarted = true
                if (!engineRunning) {
                    engineRunning = true
                    if (settings.vehicleViewMode == VehicleViewMode.INTERACTIVE_3D) {
                        sceneController.toggleEngine()
                    }
                }
            } else if ((!obdConnected || (rpm != null && rpm == 0)) && obdAutoStarted) {
                obdAutoStarted = false
                if (engineRunning) {
                    engineRunning = false
                    if (settings.vehicleViewMode == VehicleViewMode.INTERACTIVE_3D) {
                        sceneController.syncState(
                            engine = false,
                            head = headlightsOn,
                            fog = fogLightsOn,
                            hazard = hazardsOn,
                            rear = rearDoorsOpen
                        )
                    }
                }
            }
        }

        BackHandler(enabled = true) {
            when {
                showAppDeck -> showAppDeck = false
                activeScreen != ActiveScreen.HOME -> activeScreen = ActiveScreen.HOME
            }
        }

        var timeText by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
        var dateText by remember { mutableStateOf(SimpleDateFormat("dd MM yyyy", Locale.getDefault()).format(Date())) }
        LaunchedEffect(Unit) {
            val tFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            val dFmt = SimpleDateFormat("dd MM yyyy", Locale.getDefault())
            while (true) {
                val now = Date()
                timeText = tFmt.format(now)
                dateText = dFmt.format(now)
                delay(15_000L)
            }
        }

        val pinInstalledApp: (InstalledApp) -> Unit = { app ->
            val currentSorted = repo.sortTiles(rawTiles, settings.sortMode)
            val existing = currentSorted.firstOrNull { !it.isWidget && it.packageName == app.packageName }
            val reordered = if (existing != null) {
                // Move existing app straight to slot #1 of the home dock so it immediately appears on the home screen!
                listOf(existing) + currentSorted.filterNot { it.id == existing.id }
            } else {
                val newTile = MetroTile(
                    id = UUID.randomUUID().toString(),
                    packageName = app.packageName,
                    customLabel = app.label,
                    size = TileSize.MEDIUM,
                    colorHex = 0xFFE8A838L,
                    orderIndex = 0
                )
                listOf(newTile) + currentSorted
            }
            updateTiles(reordered.mapIndexed { idx, t -> t.copy(orderIndex = idx) })
            if (settings.sortMode != TileSortMode.MANUAL) {
                updateSettings(settings.copy(sortMode = TileSortMode.MANUAL))
            }
        }

        val openWidgetPicker: () -> Unit = {
            runCatching {
                val id = appWidgetHost.allocateAppWidgetId()
                val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                }
                pickWidgetLauncher.launch(intent)
            }
        }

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
                val deleteAnyTile: (MetroTile) -> Unit = { tile ->
                    if (tile.isWidget && tile.appWidgetId != -1) {
                        appWidgetHost.deleteAppWidgetId(tile.appWidgetId)
                    }
                    val remaining = repo.sortTiles(rawTiles.filterNot { it.id == tile.id }, settings.sortMode)
                    updateTiles(remaining.mapIndexed { idx, t -> t.copy(orderIndex = idx) })
                }
                val moveAppTile: (MetroTile, Int) -> Unit = { tile, delta ->
                    val allSorted = repo.sortTiles(rawTiles, settings.sortMode)
                    val appList = allSorted.filterNot { it.isWidget }.toMutableList()
                    val widgets = allSorted.filter { it.isWidget }
                    val i = appList.indexOfFirst { it.id == tile.id }
                    val target = i + delta
                    if (i != -1 && target in appList.indices) {
                        val tmp = appList[target]
                        appList[target] = appList[i]
                        appList[i] = tmp
                        val merged = (appList + widgets).mapIndexed { idx, t -> t.copy(orderIndex = idx) }
                        updateTiles(merged)
                        if (settings.sortMode != TileSortMode.MANUAL) {
                            updateSettings(settings.copy(sortMode = TileSortMode.MANUAL))
                        }
                    }
                }
                RivianSettingsScreen(
                    settings = settings,
                    installedApps = apps,
                    pinnedApps = sortedTiles.filterNot { it.isWidget },
                    pinnedWidgets = sortedTiles.filter { it.isWidget && it.appWidgetId != -1 },
                    onUpdateSettings = ::updateSettings,
                    onAddApp = pinInstalledApp,
                    onMoveApp = moveAppTile,
                    onDeleteApp = deleteAnyTile,
                    onRefreshApps = ::refreshInstalledAppsAsync,
                    onAddWidget = openWidgetPicker,
                    onDeleteWidget = deleteAnyTile,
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
                // =========================================================================
                // 100% SEAMLESS FULL-BLEED TESLA V12 × RIVIAN GEN 2 SPATIAL HOME SCREEN
                // Zero split boxes, zero hard dividing lines, 100% working wallpapers!
                // =========================================================================
                Box(modifier = Modifier.fillMaxSize()) {
                    // LAYER 0: Full-Screen Atmospheric Wallpaper (100% visible behind car & dock!)
                    if (settings.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && settings.customWallpaperUri != null) {
                        AsyncImage(
                            model = settings.customWallpaperUri,
                            contentDescription = "Фон рабочего стола",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Subtle edge-only legibility scrim so photo shines vividly behind the 3D Ducato
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.00f to Color(0x6606080D),
                                        0.22f to Color.Transparent,
                                        0.72f to Color.Transparent,
                                        1.00f to Color(0x9906080D)
                                    )
                                )
                        )
                    } else {
                        MinimalWallpaperCanvas(
                            style = settings.wallpaperStyle,
                            gradientTopHex = settings.gradientTopHex,
                            gradientMidHex = settings.gradientMidHex,
                            gradientBotHex = settings.gradientBotHex,
                            gradientTopPct = settings.gradientTopPct,
                            gradientMidPct = settings.gradientMidPct,
                            gradientBotPct = settings.gradientBotPct,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // LAYER 1: Full-Screen Transparent 3D / Semi-3D Ducato L4H2 (0px seam!)
                    if (settings.vehicleViewMode == VehicleViewMode.INTERACTIVE_3D) {
                        Ducato3DView(
                            controller = sceneController,
                            isPaused = !isResumed || showAppDeck,
                            onReady = {
                                sceneController.syncState(
                                    engine = engineRunning,
                                    head = headlightsOn,
                                    fog = fogLightsOn,
                                    hazard = hazardsOn,
                                    rear = rearDoorsOpen
                                )
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        DucatoSemi3DView(
                            engineRunning = engineRunning,
                            headlightsOn = headlightsOn,
                            fogLightsOn = fogLightsOn,
                            hazardsOn = hazardsOn,
                            onToggleEngine = { engineRunning = !engineRunning },
                            onToggleHeadlights = { headlightsOn = !headlightsOn },
                            onOpenService = { activeScreen = ActiveScreen.SERVICE },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // LAYER 2: Whisper-Quiet Top Automotive HUD (Clock, Date, Micro-Glass OBD2 + 2 Icons)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = timeText,
                                color = Color(0xFFF8FAFC),
                                fontSize = 38.sp,
                                fontWeight = FontWeight.ExtraLight,
                                letterSpacing = (-0.5).sp
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = dateText,
                                    color = Color(0xCCF1F5F9),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 1.6.sp
                                )
                                if (engineRunning) {
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color(0x332EE056))
                                            .border(0.8.dp, Color(0x882EE056), CircleShape)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(Modifier.size(5.dp).clip(CircleShape).background(Color(0xFF2EE056)))
                                        Text("2.3 ON", color = Color(0xFF86EFAC), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            // Big Live Speed right under numeric date (tap to grant GPS if needed)
                            Row(
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .clickable {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    },
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "$speedKmh",
                                    color = Color(0xFFF8FAFC),
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.Light,
                                    lineHeight = 46.sp,
                                    letterSpacing = (-1.0).sp
                                )
                                Text(
                                    text = "КМ/Ч",
                                    color = Color(0xB3CBD5E1),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.0.sp,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }

                            if (settings.obdEnabled && settings.activeObdPids.isNotEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    settings.activeObdPids.take(5).forEach { pid ->
                                        val v = obdValues[pid] ?: "--"
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0x5510151E))
                                                .border(0.7.dp, Color.White.copy(alpha = 0.11f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(pid.shortLabel, color = Color(0xFF94A3B8), fontSize = 9.5.sp)
                                            Text("$v ${pid.unit}", color = Color(0xFFF1F5F9), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }

                            // Custom text (default "Sofim Multijet") + Transparent Black Scorpion Emblem BELOW OBD — ZERO background!
                            if (settings.customHeaderText.isNotBlank()) {
                                Row(
                                    modifier = Modifier.padding(top = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = settings.customHeaderText,
                                        color = Color(0xEEF8FAFC),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.6.sp
                                    )
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_scorpion_black),
                                        contentDescription = "Scorpion",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        // Top-Right: ONLY 2 minimalist floating frosted glass buttons
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FrostedCircleIcon(
                                icon = Icons.Default.Build,
                                contentDescription = "Сервис и ТО",
                                onClick = { activeScreen = ActiveScreen.SERVICE }
                            )
                            FrostedCircleIcon(
                                icon = Icons.Default.Settings,
                                contentDescription = "Настройки",
                                onClick = { activeScreen = ActiveScreen.SETTINGS }
                            )
                        }
                    }

                    // LAYER 3: Bottom Floating Stack (Optional Widget + Tesla Vehicle Controls + Liquid Glass Dock)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val firstWidget = remember(sortedTiles) {
                            sortedTiles.firstOrNull { it.isWidget && it.appWidgetId != -1 }
                        }
                        if (firstWidget != null) {
                            FloatingHomeWidgetCard(
                                widgetTile = firstWidget,
                                opacity = settings.tileOpacity,
                                appWidgetHost = appWidgetHost,
                                appWidgetManager = appWidgetManager,
                                onLongClick = { editingTile = firstWidget },
                                onDelete = {
                                    if (firstWidget.appWidgetId != -1) {
                                        appWidgetHost.deleteAppWidgetId(firstWidget.appWidgetId)
                                    }
                                    updateTiles(rawTiles.filterNot { it.id == firstWidget.id })
                                }
                            )
                        }

                        // Compact Tesla V12 Floating Vehicle Controls Pill (Start/Rev, Lights, Fog, Hazards, Hood, Front & Rear Doors)
                        if (settings.showQuickControls) {
                            FloatingVehicleControlPill(
                                engineRunning = engineRunning,
                                headlightsOn = headlightsOn,
                                fogLightsOn = fogLightsOn,
                                hazardsOn = hazardsOn,
                                hoodOpen = hoodOpen,
                                rearDoorsOpen = rearDoorsOpen,
                                showDoorsButton = settings.vehicleViewMode == VehicleViewMode.INTERACTIVE_3D,
                                onEngineClick = {
                                    engineRunning = !engineRunning
                                    if (settings.vehicleViewMode == VehicleViewMode.INTERACTIVE_3D) {
                                        sceneController.toggleEngine()
                                    }
                                },
                                onEngineLongClick = {
                                    engineRunning = true
                                    if (settings.vehicleViewMode == VehicleViewMode.INTERACTIVE_3D) {
                                        sceneController.revBurst()
                                    }
                                },
                                onHeadlightsClick = {
                                    headlightsOn = !headlightsOn
                                    if (settings.vehicleViewMode == VehicleViewMode.INTERACTIVE_3D) {
                                        sceneController.toggleLight("head")
                                    }
                                },
                                onFogClick = {
                                    fogLightsOn = !fogLightsOn
                                    if (settings.vehicleViewMode == VehicleViewMode.INTERACTIVE_3D) {
                                        sceneController.toggleLight("fog")
                                    }
                                },
                                onHazardsClick = {
                                    hazardsOn = !hazardsOn
                                    if (settings.vehicleViewMode == VehicleViewMode.INTERACTIVE_3D) {
                                        sceneController.toggleLight("hazard")
                                    }
                                },
                                onHoodClick = {
                                    hoodOpen = !hoodOpen
                                    sceneController.toggleDoor("hood")
                                },
                                onDoorsClick = {
                                    rearDoorsOpen = !rearDoorsOpen
                                    sceneController.toggleDoor("rear")
                                }
                            )
                        }

                        // Frosted Translucent Media Player between van and dock (Next | Play/Pause | Prev | Mute)
                        FrostedMusicPlayer(
                            trackTitle = currentTrack,
                            isPlaying = isMediaPlaying,
                            isMuted = isMediaMuted,
                            needsNotificationAccess = !mediaPermissionGranted && currentTrack.isBlank(),
                            onRequestNotificationAccess = ::openMediaNotificationAccessSettings,
                            onNext = { dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) },
                            onPlayPause = { dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) },
                            onPrev = { dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
                            onToggleMute = { toggleMusicMute() }
                        )

                        // Floating Rivian/Tesla Liquid Glass Dock (5 Favorite Apps + Swipe-Up All Apps Drawer)
                        LiquidGlassDock(
                            tiles = sortedTiles,
                            appIcons = appIcons,
                            dockOpacity = settings.tileOpacity,
                            onLaunchTile = { tile ->
                                launchPackage(tile.packageName)
                                updateTiles(rawTiles.map { if (it.id == tile.id) it.copy(launchCount = it.launchCount + 1) else it })
                            },
                            onEditTile = { editingTile = it },
                            onOpenDrawer = {
                                refreshInstalledAppsAsync()
                                showAppDeck = true
                            }
                        )
                    }

                    // LAYER 4: Animated Frosted-Glass App & Widget Deck Overlay
                    AnimatedVisibility(
                        visible = showAppDeck,
                        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 3 }),
                        exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 3 })
                    ) {
                        FrostedAppWidgetDeck(
                            tiles = sortedTiles,
                            installedApps = apps,
                            appIcons = appIcons,
                            tileOpacity = settings.tileOpacity,
                            blurEnabled = settings.tileBlurEnabled,
                            appWidgetHost = appWidgetHost,
                            appWidgetManager = appWidgetManager,
                            onLaunchTile = { tile ->
                                launchPackage(tile.packageName)
                                updateTiles(rawTiles.map { if (it.id == tile.id) it.copy(launchCount = it.launchCount + 1) else it })
                            },
                            onEditTile = { editingTile = it },
                            onLaunchApp = { app -> launchPackage(app.packageName) },
                            onPinApp = pinInstalledApp,
                            onAddWidget = openWidgetPicker,
                            onDeleteWidget = { widgetTile ->
                                if (widgetTile.isWidget && widgetTile.appWidgetId != -1) {
                                    appWidgetHost.deleteAppWidgetId(widgetTile.appWidgetId)
                                }
                                updateTiles(rawTiles.filterNot { it.id == widgetTile.id })
                            },
                            onDismiss = { showAppDeck = false }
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
private fun FrostedCircleIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color(0x88121824))
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f))),
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color(0xFFE5EAF2),
            modifier = Modifier.size(19.dp)
        )
    }
}

/**
 * Compact Floating Tesla V12 Vehicle Controls Capsule.
 * Minimal uniform-stroke icon toggles with soft active illumination — tap Start to ignite 2.3 MultiJet,
 * long-press Start for diesel rev smoke burst!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FloatingVehicleControlPill(
    engineRunning: Boolean,
    headlightsOn: Boolean,
    fogLightsOn: Boolean,
    hazardsOn: Boolean,
    hoodOpen: Boolean,
    rearDoorsOpen: Boolean,
    showDoorsButton: Boolean,
    onEngineClick: () -> Unit,
    onEngineLongClick: () -> Unit,
    onHeadlightsClick: () -> Unit,
    onFogClick: () -> Unit,
    onHazardsClick: () -> Unit,
    onHoodClick: () -> Unit,
    onDoorsClick: () -> Unit
) {
    val pillShape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .clip(pillShape)
            .background(Color(0x8A101620))
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f))),
                shape = pillShape
            )
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Engine Ignition Start / Rev (long-press revs & rolls exhaust smoke!)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(if (engineRunning) Color(0x382EE056) else Color.Transparent)
                .then(
                    if (engineRunning) Modifier.border(0.8.dp, Color(0x882EE056), RoundedCornerShape(16.dp))
                    else Modifier
                )
                .combinedClickable(
                    onClick = onEngineClick,
                    onLongClick = onEngineLongClick
                )
                .padding(horizontal = 11.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PowerSettingsNew,
                    contentDescription = "Запуск 2.3",
                    tint = if (engineRunning) Color(0xFF4ADE80) else Color(0xFFCBD5E1),
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = if (engineRunning) "2.3" else "Старт",
                    color = if (engineRunning) Color(0xFF86EFAC) else Color(0xFFCBD5E1),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Box(Modifier.width(1.dp).height(18.dp).background(Color.White.copy(alpha = 0.12f)))

        VehicleActionIcon(
            icon = Icons.Default.WbSunny,
            contentDescription = "Фары",
            active = headlightsOn,
            activeColor = Color(0xFF93C5FD),
            onClick = onHeadlightsClick
        )
        VehicleActionIcon(
            icon = Icons.Default.Flare,
            contentDescription = "ПТФ",
            active = fogLightsOn,
            activeColor = Color(0xFFFDE047),
            onClick = onFogClick
        )
        VehicleActionIcon(
            icon = Icons.Default.WarningAmber,
            contentDescription = "Аварийка",
            active = hazardsOn,
            activeColor = Color(0xFFFF9F0A),
            onClick = onHazardsClick
        )
        if (showDoorsButton) {
            VehicleActionIcon(
                icon = Icons.Default.DirectionsCar,
                contentDescription = "Капот",
                active = hoodOpen,
                activeColor = Color(0xFF38BDF8),
                onClick = onHoodClick
            )
            VehicleActionIcon(
                icon = Icons.Default.SensorDoor,
                contentDescription = "Задние двери",
                active = rearDoorsOpen,
                activeColor = Color(0xFFE8A838),
                onClick = onDoorsClick
            )
        }
    }
}

@Composable
private fun VehicleActionIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (active) activeColor.copy(alpha = 0.22f) else Color.Transparent)
            .then(
                if (active) Modifier.border(0.8.dp, activeColor.copy(alpha = 0.65f), CircleShape)
                else Modifier
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) activeColor else Color(0xFFCBD5E1),
            modifier = Modifier.size(17.dp)
        )
    }
}
