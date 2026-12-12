package com.ducato.launcher.ui.settings

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
        containerColor = Color(0xFF10141E),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFCBD5E1),
        title = { Text("Настройки Ducato Launcher", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Плитки Lumia", color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Прозрачность + размытие (стекло)", fontSize = 13.sp)
                    Switch(
                        checked = settings.tileBlurEnabled,
                        onCheckedChange = { onUpdateSettings(settings.copy(tileBlurEnabled = it)) }
                    )
                }
                Text("Непрозрачность: ${(settings.tileOpacity * 100).toInt()}%", fontSize = 12.sp)
                Slider(
                    value = settings.tileOpacity,
                    onValueChange = { onUpdateSettings(settings.copy(tileOpacity = it)) },
                    valueRange = 0.15f..1.0f
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                Text("Обои (минимализм)", color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                WallpaperStyle.entries.forEach { style ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        RadioButton(
                            selected = settings.wallpaperStyle == style,
                            onClick = {
                                if (style == WallpaperStyle.CUSTOM_IMAGE) onPickWallpaperImage()
                                onUpdateSettings(settings.copy(wallpaperStyle = style))
                            }
                        )
                        Text(style.title, fontSize = 13.sp)
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                Text("OBD2 Сканер (левый верхний угол)", color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Показывать датчики OBD2", fontSize = 13.sp)
                    Switch(
                        checked = settings.obdEnabled,
                        onCheckedChange = { onUpdateSettings(settings.copy(obdEnabled = it)) }
                    )
                }

                if (settings.obdEnabled) {
                    Text("Объём бака (л) для расчёта остатка:", fontSize = 12.sp)
                    var tankStr by remember { mutableStateOf(settings.fuelTankCapacityLiters.toInt().toString()) }
                    OutlinedTextField(
                        value = tankStr,
                        onValueChange = { v ->
                            tankStr = v.filter { it.isDigit() }
                            tankStr.toFloatOrNull()?.let { onUpdateSettings(settings.copy(fuelTankCapacityLiters = it)) }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Выбери до 5 показателей на экран:", fontSize = 12.sp)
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
                            Text("${pid.shortLabel} (${pid.unit}) [${pid.command}]", fontSize = 12.sp)
                        }
                    }

                    Text("Bluetooth-устройство ELM327:", fontSize = 12.sp)
                    if (pairedDevices.isEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                onRequestBtPermission()
                                btRefreshTick++
                            }) {
                                Text("Разрешить Bluetooth", fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = { btRefreshTick++ }) {
                                Text("Обновить", fontSize = 12.sp)
                            }
                        }
                    } else {
                        pairedDevices.forEach { dev ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = settings.obdDeviceAddress == dev.address,
                                    onClick = { onUpdateSettings(settings.copy(obdDeviceAddress = dev.address)) }
                                )
                                Text("${dev.name ?: "OBD"} (${dev.address})", fontSize = 12.sp)
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                Text("Обновление лаунчера", color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                var repo by remember { mutableStateOf(settings.githubRepoForOta) }
                OutlinedTextField(
                    value = repo,
                    onValueChange = {
                        repo = it
                        onUpdateSettings(settings.copy(githubRepoForOta = it.trim()))
                    },
                    label = { Text("GitHub репо (user/repo)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        scope.launch {
                            otaStatus = "Проверяю релизы..."
                            val info = OtaUpdater.checkLatestRelease(settings.githubRepoForOta)
                            releaseInfo = info
                            otaStatus = if (info != null) "Доступна версия ${info.versionName}" else "Релиз не найден"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Проверить обновления") }

                if (otaStatus.isNotEmpty()) Text(otaStatus, fontSize = 12.sp, color = Color(0xFF38BDF8))
                releaseInfo?.let { info ->
                    Button(
                        onClick = {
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
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            when (val p = downloadProgress) {
                                null -> "Установить ${info.versionName}"
                                in 0..100 -> "Скачивание $p%..."
                                else -> "Скачивание..."
                            }
                        )
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Готово") } }
    )
}
