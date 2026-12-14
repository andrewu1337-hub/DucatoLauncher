package com.ducato.launcher.ui.settings

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ducato.launcher.data.InstalledApp
import com.ducato.launcher.model.*
import com.ducato.launcher.updater.OtaUpdater

private val RivianBg = Color(0xFF0B0D10)
private val RivianCard = Color(0xFF14181F)
private val RivianSurface = Color(0xFF1C222B)
private val RivianAmber = Color(0xFFE8A838)
private val RivianMint = Color(0xFF34D399)
private val RivianText = Color(0xFFF3F4F6)
private val RivianMuted = Color(0xFF8B949E)

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("MissingPermission")
@Composable
fun RivianSettingsScreen(
    settings: LauncherSettings,
    installedApps: List<InstalledApp>,
    pinnedApps: List<MetroTile>,
    pinnedWidgets: List<MetroTile>,
    onUpdateSettings: (LauncherSettings) -> Unit,
    onAddApp: (InstalledApp) -> Unit,
    onMoveApp: (MetroTile, Int) -> Unit,
    onDeleteApp: (MetroTile) -> Unit,
    onRefreshApps: () -> Unit,
    onAddWidget: () -> Unit,
    onDeleteWidget: (MetroTile) -> Unit,
    onPickWallpaperImage: () -> Unit,
    onRequestBtPermission: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val currentVer = remember { OtaUpdater.getInstalledVersion(context) }
    val otaState by OtaUpdater.state.collectAsState()

    var showAppPicker by remember { mutableStateOf(false) }
    var appSearch by remember { mutableStateOf("") }
    var btRefreshTick by remember { mutableStateOf(0) }

    // Android 14-16 BAL fallback: if PackageInstaller returned a confirmation intent while backgrounded, launch it cleanly from foreground Activity
    LaunchedEffect(otaState.pendingConfirmIntent) {
        val confirm = OtaUpdater.consumePendingConfirmIntent() ?: return@LaunchedEffect
        runCatching { context.startActivity(confirm) }
            .onFailure { err -> OtaUpdater.reportError("Не удалось открыть окно установки: ${err.message}") }
    }

    val pairedDevices = remember(btRefreshTick) {
        runCatching {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            bm?.adapter?.bondedDevices?.toList().orEmpty()
        }.getOrDefault(emptyList())
    }

    if (showAppPicker) {
        // Full-screen Rivian Searchable App Picker
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(RivianBg)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RivianCircleBackButton { showAppPicker = false }
                Text("Добавить приложение", color = RivianText, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            }

            OutlinedTextField(
                value = appSearch,
                onValueChange = { appSearch = it },
                placeholder = { Text("Поиск приложения...", color = RivianMuted, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = RivianMuted, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RivianAmber,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.08f),
                    focusedContainerColor = RivianCard,
                    unfocusedContainerColor = RivianCard,
                    focusedTextColor = RivianText,
                    unfocusedTextColor = RivianText
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(12.dp))

            val filtered = remember(installedApps, appSearch) {
                if (appSearch.isBlank()) installedApps
                else installedApps.filter { it.label.contains(appSearch, ignoreCase = true) }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(RivianCard)
                            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp))
                            .clickable {
                                onAddApp(app)
                                showAppPicker = false
                                onClose()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Image(
                            bitmap = app.iconBitmap,
                            contentDescription = app.label,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                        )
                        Text(
                            text = app.label,
                            color = RivianText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Default.Add, null, tint = RivianAmber, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
        return
    }

    // Main Full-Screen Rivian OS Settings
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RivianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Sticky Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RivianCircleBackButton(onClick = onClose)
                Column {
                    Text("Настройки", color = RivianText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text("FIAT DUCATO L4H2", color = RivianMuted, fontSize = 10.sp, letterSpacing = 1.4.sp)
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(RivianCard)
                    .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text("v$currentVer", color = RivianAmber, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 0. VEHICLE VIEW MODE (360° Textureless 3D vs Seamless Transparent Semi-3D Studio)
            RivianSettingsGroup("ОТОБРАЖЕНИЕ АВТОМОБИЛЯ") {
                FlowRow(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VehicleViewMode.entries.forEach { mode ->
                        RivianSelectPill(
                            label = mode.title,
                            selected = settings.vehicleViewMode == mode,
                            onClick = { onUpdateSettings(settings.copy(vehicleViewMode = mode)) }
                        )
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Панель управления авто", color = RivianText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Кнопки «Старт 2.3», фар, ПТФ и дверей над доком", color = RivianMuted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = settings.showQuickControls,
                        onCheckedChange = { onUpdateSettings(settings.copy(showQuickControls = it)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = RivianBg,
                            checkedTrackColor = RivianAmber
                        )
                    )
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    var customText by remember(settings.customHeaderText) { mutableStateOf(settings.customHeaderText) }
                    OutlinedTextField(
                        value = customText,
                        onValueChange = {
                            customText = it
                            onUpdateSettings(settings.copy(customHeaderText = it))
                        },
                        label = { Text("Подпись под OBD (на главном экране)") },
                        placeholder = { Text("Sofim Multijet") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 1. DESKTOP & TILES (All Add App / Add Widget / Sort controls live cleanly here!)
            RivianSettingsGroup("РАБОЧИЙ СТОЛ") {
                RivianActionRow(
                    icon = Icons.Default.Apps,
                    title = "Добавить приложение в док",
                    subtitle = "Выбрать приложение (Google Maps и др.) на главный экран",
                    onClick = {
                        onRefreshApps()
                        appSearch = ""
                        showAppPicker = true
                    }
                )
                if (pinnedApps.isNotEmpty()) {
                    val iconByPkg = remember(installedApps) { installedApps.associate { it.packageName to it.iconBitmap } }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Иконки главного экрана (первые 5 в доке)",
                            color = RivianMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        pinnedApps.forEachIndexed { idx, appTile ->
                            val inDock = idx < 5
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = if (inDock) 0.055f else 0.025f))
                                    .border(
                                        1.dp,
                                        if (inDock) RivianAmber.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val bmp = iconByPkg[appTile.packageName]
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = appTile.customLabel,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Apps,
                                        contentDescription = null,
                                        tint = RivianAmber,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = appTile.customLabel,
                                        color = RivianText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = if (inDock) "В доке • позиция ${idx + 1}" else "В списке • поднимите ▲ в док",
                                        color = if (inDock) RivianMint else RivianMuted,
                                        fontSize = 10.5.sp
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveApp(appTile, -1) },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowUp,
                                        contentDescription = "Выше",
                                        tint = if (idx > 0) RivianText else RivianMuted.copy(alpha = 0.3f),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveApp(appTile, 1) },
                                    enabled = idx < pinnedApps.lastIndex,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Ниже",
                                        tint = if (idx < pinnedApps.lastIndex) RivianText else RivianMuted.copy(alpha = 0.3f),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteApp(appTile) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Удалить",
                                        tint = Color(0xFFF87171),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                RivianActionRow(
                    icon = Icons.Default.Widgets,
                    title = "Добавить виджет",
                    subtitle = "Разместить системный виджет Android",
                    onClick = {
                        onClose()
                        onAddWidget()
                    }
                )
                if (pinnedWidgets.isNotEmpty()) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Добавленные виджеты (${pinnedWidgets.size})",
                            color = RivianMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        pinnedWidgets.forEachIndexed { idx, widget ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.04f))
                                    .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Widgets,
                                        contentDescription = null,
                                        tint = RivianAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = widget.customLabel.ifBlank { "Виджет #${idx + 1}" },
                                        color = RivianText,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteWidget(widget) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Удалить виджет",
                                        tint = Color(0xFFF87171),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.05f))

                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Сортировка плиток", color = RivianText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TileSortMode.entries.forEach { mode ->
                            RivianSelectPill(
                                label = mode.title,
                                selected = settings.sortMode == mode,
                                onClick = { onUpdateSettings(settings.copy(sortMode = mode)) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.05f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Цветовой оттенок плиток", color = RivianText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Мягкий градиент на карточках", color = RivianMuted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = settings.tileBlurEnabled,
                        onCheckedChange = { onUpdateSettings(settings.copy(tileBlurEnabled = it)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = RivianBg,
                            checkedTrackColor = RivianAmber
                        )
                    )
                }

                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Непрозрачность стекла и дока", color = RivianMuted, fontSize = 12.sp)
                        Text("${(settings.tileOpacity * 100).toInt()}%", color = RivianText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(
                        value = settings.tileOpacity,
                        onValueChange = { onUpdateSettings(settings.copy(tileOpacity = it)) },
                        valueRange = 0.25f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = RivianAmber, activeTrackColor = RivianAmber)
                    )
                }
            }

            // 2. WALLPAPERS
            RivianSettingsGroup("ОБОИ РАБОЧЕГО СТОЛА") {
                FlowRow(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WallpaperStyle.entries.forEach { style ->
                        RivianSelectPill(
                            label = style.title,
                            selected = settings.wallpaperStyle == style,
                            onClick = {
                                if (style == WallpaperStyle.CUSTOM_IMAGE) onPickWallpaperImage()
                                onUpdateSettings(settings.copy(wallpaperStyle = style))
                            }
                        )
                    }
                }

                if (settings.wallpaperStyle == WallpaperStyle.CUSTOM_GRADIENT) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                    val gradientSwatches = remember {
                        listOf(
                            0xFF0A1428L, // Полуночный синий (как на превью)
                            0xFFFFFFFFL, // Белый
                            0xFFE2E8F0L, // Светло-серебристый
                            0xFFDC2626L, // Красный
                            0xFF754233L, // Медный закат (как на превью)
                            0xFFE8A838L, // Янтарный
                            0xFF10B981L, // Изумрудный
                            0xFF2563EBL, // Синий
                            0xFF7C3AEDL, // Фиолетовый
                            0xFF080A0FL  // Глубокий чёрный
                        )
                    }
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Live preview bar of the 3-stop gradient with exact user percentages!
                        val pTop = settings.gradientTopPct.coerceIn(0.05f, 0.80f)
                        val pMid = settings.gradientMidPct.coerceIn(pTop + 0.05f, 0.92f)
                        val pBot = settings.gradientBotPct.coerceIn(pMid + 0.04f, 0.99f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color(settings.gradientTopHex),
                                        pTop to Color(settings.gradientTopHex),
                                        pMid to Color(settings.gradientMidHex),
                                        pBot to Color(settings.gradientBotHex),
                                        1.0f to Color(settings.gradientBotHex)
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        )
                        GradientColorRow(
                            label = "Верх (${(pTop * 100).toInt()}%)",
                            selectedHex = settings.gradientTopHex,
                            swatches = gradientSwatches,
                            onSelect = { onUpdateSettings(settings.copy(gradientTopHex = it)) }
                        )
                        Slider(
                            value = pTop,
                            onValueChange = { v ->
                                val nextMid = settings.gradientMidPct.coerceAtLeast(v + 0.08f).coerceAtMost(0.92f)
                                val nextBot = settings.gradientBotPct.coerceAtLeast(nextMid + 0.06f).coerceAtMost(1.0f)
                                onUpdateSettings(settings.copy(gradientTopPct = v, gradientMidPct = nextMid, gradientBotPct = nextBot))
                            },
                            valueRange = 0.05f..0.75f,
                            colors = SliderDefaults.colors(thumbColor = RivianAmber, activeTrackColor = RivianAmber)
                        )
                        GradientColorRow(
                            label = "Середина / горизонт (${(pMid * 100).toInt()}%)",
                            selectedHex = settings.gradientMidHex,
                            swatches = gradientSwatches,
                            onSelect = { onUpdateSettings(settings.copy(gradientMidHex = it)) }
                        )
                        Slider(
                            value = pMid,
                            onValueChange = { v ->
                                val clamped = v.coerceIn(pTop + 0.06f, 0.92f)
                                val nextBot = settings.gradientBotPct.coerceAtLeast(clamped + 0.05f).coerceAtMost(1.0f)
                                onUpdateSettings(settings.copy(gradientMidPct = clamped, gradientBotPct = nextBot))
                            },
                            valueRange = 0.12f..0.92f,
                            colors = SliderDefaults.colors(thumbColor = RivianAmber, activeTrackColor = RivianAmber)
                        )
                        GradientColorRow(
                            label = "Низ / пол (${(pBot * 100).toInt()}%)",
                            selectedHex = settings.gradientBotHex,
                            swatches = gradientSwatches,
                            onSelect = { onUpdateSettings(settings.copy(gradientBotHex = it)) }
                        )
                        Slider(
                            value = pBot,
                            onValueChange = { v ->
                                val clamped = v.coerceIn(pMid + 0.05f, 1.0f)
                                onUpdateSettings(settings.copy(gradientBotPct = clamped))
                            },
                            valueRange = 0.20f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = RivianAmber, activeTrackColor = RivianAmber)
                        )
                    }
                }
            }

            // 3. OBD2 TELEMETRY
            RivianSettingsGroup("ТЕЛЕМЕТРИЯ OBD2 (ELM327)") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Показывать датчики на экране", color = RivianText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Тонкая строка в левом верхнем углу", color = RivianMuted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = settings.obdEnabled,
                        onCheckedChange = { onUpdateSettings(settings.copy(obdEnabled = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = RivianBg, checkedTrackColor = RivianAmber)
                    )
                }

                if (settings.obdEnabled) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        var tankStr by remember { mutableStateOf(settings.fuelTankCapacityLiters.toInt().toString()) }
                        OutlinedTextField(
                            value = tankStr,
                            onValueChange = { v ->
                                tankStr = v.filter { it.isDigit() }
                                tankStr.toFloatOrNull()?.let { onUpdateSettings(settings.copy(fuelTankCapacityLiters = it)) }
                            },
                            label = { Text("Объём бака (литры)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("Показатели на экране (выберите до 5)", color = RivianMuted, fontSize = 12.sp)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ObdPid.entries.forEach { pid ->
                                val active = settings.activeObdPids.contains(pid)
                                RivianSelectPill(
                                    label = "${pid.shortLabel} (${pid.unit})",
                                    selected = active,
                                    onClick = {
                                        val next = settings.activeObdPids.toMutableList()
                                        if (!active && next.size < 5) next.add(pid)
                                        else if (active) next.remove(pid)
                                        onUpdateSettings(settings.copy(activeObdPids = next))
                                    }
                                )
                            }
                        }

                        Text("Bluetooth-адаптер ELM327", color = RivianMuted, fontSize = 12.sp)
                        if (pairedDevices.isEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onRequestBtPermission()
                                        btRefreshTick++
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text("Разрешить Bluetooth", fontSize = 12.sp, color = RivianText) }
                                OutlinedButton(
                                    onClick = { btRefreshTick++ },
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text("Обновить", fontSize = 12.sp, color = RivianMuted) }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                pairedDevices.forEach { dev ->
                                    val selected = settings.obdDeviceAddress == dev.address
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) RivianAmber.copy(alpha = 0.14f) else RivianSurface)
                                            .border(
                                                1.dp,
                                                if (selected) RivianAmber.copy(alpha = 0.7f) else Color.Transparent,
                                                RoundedCornerShape(12.dp)
                                            )
                                            .clickable { onUpdateSettings(settings.copy(obdDeviceAddress = dev.address)) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(dev.name ?: "OBD2 Adapter", color = RivianText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            Text(dev.address, color = RivianMuted, fontSize = 11.sp)
                                        }
                                        if (selected) {
                                            Icon(Icons.Default.Check, null, tint = RivianAmber, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. OTA UPDATES (Native Android PackageInstaller.Session + Zero-Rate-Limit GitHub Redirect)
            RivianSettingsGroup("ОБНОВЛЕНИЯ (OTA)") {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    var repo by remember { mutableStateOf(settings.githubRepoForOta) }
                    OutlinedTextField(
                        value = repo,
                        onValueChange = {
                            repo = it
                            onUpdateSettings(settings.copy(githubRepoForOta = it.trim()))
                        },
                        label = { Text("GitHub репозиторий (user/repo)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { OtaUpdater.checkForUpdates(context, repo.ifBlank { settings.githubRepoForOta }) },
                        enabled = !otaState.busy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RivianSurface, contentColor = RivianText),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Text(
                            if (otaState.busy && otaState.downloadProgress == null) "Проверка..." else "Проверить обновления",
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (otaState.statusText.isNotEmpty()) {
                        Text(
                            text = otaState.statusText,
                            fontSize = 12.sp,
                            color = if (otaState.isError) Color(0xFFFF6B6B) else RivianAmber
                        )
                    }

                    otaState.downloadProgress?.let { p ->
                        if (p in 0..100) {
                            LinearProgressIndicator(
                                progress = { p / 100f },
                                color = RivianMint,
                                trackColor = RivianSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            LinearProgressIndicator(
                                color = RivianMint,
                                trackColor = RivianSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }

                    otaState.releaseInfo?.let { info ->
                        val isSameVersion = info.versionName.removePrefix("v") == currentVer.removePrefix("v")
                        Button(
                            onClick = {
                                if (!OtaUpdater.canInstallPackages(context)) {
                                    OtaUpdater.reportError("Включите разрешение «Установка неизвестных приложений» и нажмите снова")
                                    OtaUpdater.openInstallPermissionSettings(context)
                                    return@Button
                                }
                                OtaUpdater.startDownloadAndInstall(context, info)
                            },
                            enabled = !otaState.busy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RivianMint, contentColor = RivianBg),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Text(
                                when (val p = otaState.downloadProgress) {
                                    null -> if (isSameVersion) "Переустановить ${info.versionName}" else "Установить ${info.versionName}"
                                    in 0..99 -> "Скачивание $p%..."
                                    100 -> "Запуск установщика..."
                                    else -> "Скачивание..."
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        OutlinedButton(
                            onClick = { OtaUpdater.openApkInBrowser(context, info.apkUrl) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                        ) {
                            Text("Скачать APK через браузер", color = RivianMuted, fontSize = 12.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun RivianCircleBackButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(RivianCard)
            .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = RivianText, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun RivianSettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = RivianMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.3.sp,
            modifier = Modifier.padding(start = 6.dp)
        )
        val shape = RoundedCornerShape(20.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(RivianCard)
                .border(1.dp, Color.White.copy(alpha = 0.06f), shape)
        ) {
            content()
        }
    }
}

@Composable
private fun RivianActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(RivianSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = RivianAmber, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = RivianText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = RivianMuted, fontSize = 12.sp)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = RivianMuted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun RivianSelectPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) RivianAmber else RivianSurface)
            .border(
                width = 1.dp,
                color = if (selected) RivianAmber else Color.White.copy(alpha = 0.06f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (selected) RivianBg else Color(0xFFD1D5DB),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GradientColorRow(
    label: String,
    selectedHex: Long,
    swatches: List<Long>,
    onSelect: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = RivianMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            swatches.forEach { hex ->
                val isSel = selectedHex == hex
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (isSel) 2.5.dp else 1.dp,
                            color = if (isSel) RivianAmber else Color.White.copy(alpha = 0.25f),
                            shape = CircleShape
                        )
                        .clickable { onSelect(hex) }
                )
            }
        }
    }
}
