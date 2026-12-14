package com.ducato.launcher.ui.settings

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ducato.launcher.model.*
import com.ducato.launcher.updater.OtaUpdater
import com.ducato.launcher.updater.ReleaseInfo
import kotlinx.coroutines.launch

@SuppressLint("MissingPermission")
@Composable
fun SettingsDialog(
    settings: LauncherSettings,
    onUpdateSettings: (LauncherSettings) -> Unit,
    onPickWallpaperImage: () -> Unit,
    onRequestBtPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var otaStatus by remember { mutableStateOf("") }
    var releaseInfo by remember { mutableStateOf<ReleaseInfo?>(null) }
    var downloadProgress by remember { mutableStateOf<Int?>(null) }
    var btRefreshTick by remember { mutableStateOf(0) }

    val pairedDevices = remember(btRefreshTick) {
        runCatching {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            bm?.adapter?.bondedDevices?.toList().orEmpty()
        }.getOrDefault(emptyList())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = Color(0xFF0C111A),
        titleContentColor = Color(0xFFF8FAFC),
        textContentColor = Color(0xFFCBD5E1),
        title = {
            Column {
                Text("НАСТРОЙКИ", fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 1.4.sp)
                Text("Ducato OS • Fiat Ducato L4H2", color = Color(0xFF64748B), fontSize = 11.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsSectionCard("КАРТОЧКИ ПРИЛОЖЕНИЙ") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Стеклянное свечение", fontSize = 13.sp, color = Color(0xFFE2E8F0))
                        Switch(
                            checked = settings.tileBlurEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(tileBlurEnabled = it)) }
                        )
                    }
                    Text("Непрозрачность: ${(settings.tileOpacity * 100).toInt()}%", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    Slider(
                        value = settings.tileOpacity,
                        onValueChange = { onUpdateSettings(settings.copy(tileOpacity = it)) },
                        valueRange = 0.25f..1.0f
                    )
                }

                SettingsSectionCard("ФОН И СТУДИЯ") {
                    WallpaperStyle.entries.forEach { style ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            RadioButton(
                                selected = settings.wallpaperStyle == style,
                                onClick = {
                                    if (style == WallpaperStyle.CUSTOM_IMAGE) onPickWallpaperImage()
                                    onUpdateSettings(settings.copy(wallpaperStyle = style))
                                }
                            )
                            Text(style.title, fontSize = 13.sp, color = Color(0xFFE2E8F0))
                        }
                    }
                }

                SettingsSectionCard("ТЕЛЕМЕТРИЯ OBD2 (ELM327)") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Показывать HUD датчиков", fontSize = 13.sp, color = Color(0xFFE2E8F0))
                        Switch(
                            checked = settings.obdEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(obdEnabled = it)) }
                        )
                    }

                    if (settings.obdEnabled) {
                        Spacer(Modifier.height(4.dp))
                        var tankStr by remember { mutableStateOf(settings.fuelTankCapacityLiters.toInt().toString()) }
                        OutlinedTextField(
                            value = tankStr,
                            onValueChange = { v ->
                                tankStr = v.filter { it.isDigit() }
                                tankStr.toFloatOrNull()?.let { onUpdateSettings(settings.copy(fuelTankCapacityLiters = it)) }
                            },
                            label = { Text("Объём бака (л)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(6.dp))
                        Text("Датчики на экране (до 5):", fontSize = 12.sp, color = Color(0xFF94A3B8))
                        ObdPid.entries.forEach { pid ->
                            val active = settings.activeObdPids.contains(pid)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = active,
                                    onCheckedChange = { checked ->
                                        val next = settings.activeObdPids.toMutableList()
                                        if (checked && next.size < 5) next.add(pid) else if (!checked) next.remove(pid)
                                        onUpdateSettings(settings.copy(activeObdPids = next))
                                    }
                                )
                                Text("${pid.shortLabel} (${pid.unit}) [${pid.command}]", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Text("Bluetooth ELM327:", fontSize = 12.sp, color = Color(0xFF94A3B8))
                        if (pairedDevices.isEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onRequestBtPermission()
                                        btRefreshTick++
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text("Разрешить BT", fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = { btRefreshTick++ },
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text("Обновить", fontSize = 12.sp) }
                            }
                        } else {
                            pairedDevices.forEach { dev ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(
                                        selected = settings.obdDeviceAddress == dev.address,
                                        onClick = { onUpdateSettings(settings.copy(obdDeviceAddress = dev.address)) }
                                    )
                                    Text("${dev.name ?: "OBD"} (${dev.address})", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                                }
                            }
                        }
                    }
                }

                SettingsSectionCard("ОБНОВЛЕНИЯ ПО ВОЗДУХУ (OTA)") {
                    val currentVer = remember { OtaUpdater.getInstalledVersion(context) }
                    Text("Текущая версия: v$currentVer", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    var repo by remember { mutableStateOf(settings.githubRepoForOta) }
                    OutlinedTextField(
                        value = repo,
                        onValueChange = {
                            repo = it
                            onUpdateSettings(settings.copy(githubRepoForOta = it.trim()))
                        },
                        label = { Text("GitHub (user/repo)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                otaStatus = "Проверяю релизы..."
                                val info = OtaUpdater.checkLatestRelease(settings.githubRepoForOta)
                                releaseInfo = info
                                otaStatus = when {
                                    info == null -> "Релиз не найден (проверьте GitHub Releases)"
                                    info.versionName.removePrefix("v") == currentVer.removePrefix("v") ->
                                        "Установлена актуальная версия (${info.versionName})"
                                    else -> "Доступна версия ${info.versionName}"
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B), contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Проверить обновления") }

                    if (otaStatus.isNotEmpty()) {
                        Text(otaStatus, fontSize = 12.sp, color = Color(0xFF38BDF8))
                    }
                    releaseInfo?.let { info ->
                        Button(
                            onClick = {
                                if (!OtaUpdater.canInstallPackages(context)) {
                                    otaStatus = "Разрешите установку APK и нажмите снова"
                                    OtaUpdater.openInstallPermissionSettings(context)
                                    return@Button
                                }
                                scope.launch {
                                    downloadProgress = 0
                                    runCatching {
                                        OtaUpdater.downloadAndInstall(context, info.apkUrl) { p -> downloadProgress = p }
                                    }.onFailure { err ->
                                        otaStatus = "Ошибка загрузки: ${err.message ?: "неизвестно"}"
                                    }
                                    downloadProgress = null
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981), contentColor = Color(0xFF070A10)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                when (val p = downloadProgress) {
                                    null -> "Установить ${info.versionName}"
                                    in 0..100 -> "Скачивание $p%..."
                                    else -> "Скачивание..."
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color(0xFF070A10))
            ) { Text("Готово", fontWeight = FontWeight.SemiBold) }
        }
    )
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF131A26))
            .border(1.dp, Color.White.copy(alpha = 0.06f), shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            color = Color(0xFF38BDF8),
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 1.1.sp
        )
        content()
    }
}
