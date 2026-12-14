package com.ducato.launcher.ui.service

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ducato.launcher.R
import com.ducato.launcher.model.ServicePartType
import com.ducato.launcher.model.ServiceRecord
import kotlin.math.abs

// Authentic BMW F06 640i / F10 iDrive NBT Palette
private val F10Bg = Color(0xFF0A0C10)
private val F10StageTop = Color(0xFF1E2229)
private val F10StageMid = Color(0xFF101318)
private val F10HeaderTop = Color(0xFF1D222B)
private val F10HeaderBot = Color(0xFF0E1117)
private val F10RailBg = Color(0xFF141820)
private val F10Panel = Color(0xFF13171F)
private val F10Surface = Color(0xFF1C222D)
private val F10CrimsonBright = Color(0xFFE23A24)
private val F10CrimsonMid = Color(0xFF9B1B18)
private val F10CrimsonDark = Color(0xFF231113)
private val F10CrimsonEdge = Color(0xFFFF8F82)
private val F10Green = Color(0xFF2EE056)
private val F10Yellow = Color(0xFFFACC15)
private val F10Amber = Color(0xFFFFB21A)
private val F10Pink = Color(0xFFFF4FA3)
private val F10Purple = Color(0xFFA855F7)
private val F10Red = Color(0xFFFF3E30)
private val F10Text = Color(0xFFF3F5F8)
private val F10Muted = Color(0xFF8C96A5)
private val F10Divider = Color(0x16FFFFFF)

private enum class XRayViewMode(val label: String) {
    BODY("Кузов"),
    ENGINE("Мотор 2.3 MultiJet")
}

private enum class HealthState(val label: String, val color: Color, val engineTint: Color) {
    OK("OK", F10Green, Color(0xFF34F062)),
    SOON("СКОРО ТО", F10Amber, Color(0xFFFFB824)),
    OVERDUE("ЗАМЕНА", F10Red, Color(0xFFFF4538)),
    UNKNOWN("НЕ ЗАДАНО", Color(0xFF7D8794), Color(0xFF34F062))
}

private data class XRayHotspot(
    val fx: Float,
    val fy: Float,
    val radiusScale: Float = 0.11f
)

private fun evaluateHealth(rec: ServiceRecord, currentOdoKm: Int): Pair<HealthState, Float> {
    if (rec.nextChangeMileageKm <= 0) return HealthState.UNKNOWN to 0.78f
    if (currentOdoKm <= 0) return HealthState.OK to 0.82f
    val remaining = rec.nextChangeMileageKm - currentOdoKm
    val interval = (rec.nextChangeMileageKm - rec.lastChangedMileageKm)
        .takeIf { it > 0 } ?: rec.part.defaultIntervalKm.takeIf { it > 0 } ?: 10_000
    val frac = (remaining.toFloat() / interval.toFloat()).coerceIn(0f, 1f)
    val state = when {
        remaining <= 0 -> HealthState.OVERDUE
        remaining <= (interval * 0.15f).coerceAtLeast(1000f) -> HealthState.SOON
        else -> HealthState.OK
    }
    return state to frac
}

private fun formatKm(km: Int): String {
    val s = abs(km).toString()
    val sb = StringBuilder(s.length + 2)
    for (i in s.indices) {
        if (i > 0 && (s.length - i) % 3 == 0) sb.append(' ')
        sb.append(s[i])
    }
    return if (km < 0) "-$sb" else sb.toString()
}

private fun diagnosticMessageFor(
    part: ServicePartType,
    record: ServiceRecord,
    currentOdoKm: Int,
    state: HealthState
): Pair<String, String> {
    val remKm = if (record.nextChangeMileageKm > 0 && currentOdoKm > 0) {
        record.nextChangeMileageKm - currentOdoKm
    } else null

    return when (state) {
        HealthState.OVERDUE -> {
            val over = if (remKm != null) "Превышение на ${formatKm(-remKm)} км." else "Срок замены истёк."
            "${part.title}: требуется замена!" to "$over Запланируйте обслуживание."
        }
        HealthState.SOON -> {
            val left = if (remKm != null) "Осталось ${formatKm(remKm)} км." else "Скоро срок замены."
            "${part.title} на минимуме ресурса." to "$left Рекомендуется скорая замена."
        }
        HealthState.OK -> {
            val detail = when {
                remKm != null -> "До следующей замены ${formatKm(remKm)} км."
                record.nextChangeMileageKm > 0 -> "Следующее ТО на ${formatKm(record.nextChangeMileageKm)} км."
                else -> "Система работает в штатном режиме."
            }
            "${part.title}: состояние в норме." to detail
        }
        HealthState.UNKNOWN -> {
            val hint = if (part.defaultIntervalKm > 0) {
                "Регламент ${formatKm(part.defaultIntervalKm)} км. Нажмите «ТО» для записи."
            } else {
                "Нажмите «ТО», чтобы указать дату или пробег."
            }
            "${part.title}: пробег не задан." to hint
        }
    }
}

private fun resolvePartGlowColor(part: ServicePartType, rec: ServiceRecord, currentOdoKm: Int, state: HealthState): Color {
    val drivenKm = if (currentOdoKm > 0 && rec.lastChangedMileageKm > 0) {
        (currentOdoKm - rec.lastChangedMileageKm).coerceAtLeast(0)
    } else null

    return when (part) {
        ServicePartType.ENGINE_OIL -> when {
            drivenKm == null -> F10Yellow
            drivenKm < 7_000 -> F10Green
            drivenKm <= 15_000 -> F10Yellow
            else -> F10Red
        }
        ServicePartType.GEARBOX_OIL -> when {
            drivenKm == null -> F10Yellow
            drivenKm < 50_000 -> F10Green
            drivenKm <= 150_000 -> F10Yellow
            else -> F10Red
        }
        ServicePartType.COOLANT -> when {
            drivenKm != null && drivenKm > 150_000 -> F10Red
            else -> F10Pink
        }
        ServicePartType.TIMING_BELT -> when {
            drivenKm != null && drivenKm > 100_000 -> F10Red
            else -> F10Yellow
        }
        ServicePartType.POWER_STEERING -> when {
            drivenKm != null && drivenKm > 80_000 -> F10Red
            else -> F10Yellow
        }
        ServicePartType.GLOW_PLUGS -> when {
            drivenKm != null && drivenKm > 100_000 -> F10Red
            else -> Color(0xFFF97316)
        }
        ServicePartType.TECH_INSPECTION -> F10Purple
        else -> if (state == HealthState.UNKNOWN) Color(part.highlightColorHex) else state.engineTint
    }
}

private fun isEngineBayPart(part: ServicePartType): Boolean = when (part) {
    ServicePartType.ENGINE_OIL,
    ServicePartType.TIMING_BELT,
    ServicePartType.COOLANT,
    ServicePartType.GEARBOX_OIL,
    ServicePartType.POWER_STEERING,
    ServicePartType.GLOW_PLUGS -> true
    else -> false
}

// Exact normalized coordinates verified on R.drawable.ducato_f10_body_base (BMW F06/F10 smoked Ducato L4H2)
private fun chassisHotspotsFor(part: ServicePartType): List<XRayHotspot> = when (part) {
    ServicePartType.SHOCKS -> listOf(
        XRayHotspot(0.448f, 0.785f, 0.115f),
        XRayHotspot(0.752f, 0.585f, 0.100f)
    )
    ServicePartType.SPRINGS -> listOf(
        XRayHotspot(0.448f, 0.725f, 0.110f),
        XRayHotspot(0.742f, 0.545f, 0.095f)
    )
    ServicePartType.LIGHTS -> listOf(
        XRayHotspot(0.372f, 0.655f, 0.105f),
        XRayHotspot(0.218f, 0.595f, 0.085f)
    )
    ServicePartType.TECH_INSPECTION -> listOf(XRayHotspot(0.500f, 0.520f, 0.230f))
    else -> emptyList()
}

// Exact normalized coordinates verified on R.drawable.ducato_f10_engine (Fiat 2.3 MultiJet F1A X-Ray)
private fun engineHotspotsFor(part: ServicePartType): List<XRayHotspot> = when (part) {
    ServicePartType.ENGINE_OIL -> listOf(
        XRayHotspot(0.535f, 0.760f, 0.195f), // Oil sump / crankcase
        XRayHotspot(0.505f, 0.585f, 0.155f)  // Pistons & crankshaft oil gallery
    )
    ServicePartType.TIMING_BELT -> listOf(
        XRayHotspot(0.640f, 0.355f, 0.130f), // Dual DOHC cam pulleys
        XRayHotspot(0.645f, 0.585f, 0.135f)  // Toothed timing belt & crank pulley
    )
    ServicePartType.COOLANT -> listOf(
        XRayHotspot(0.785f, 0.585f, 0.200f), // Front radiator core
        XRayHotspot(0.745f, 0.325f, 0.095f), // Upper coolant hose
        XRayHotspot(0.680f, 0.805f, 0.095f)  // Lower coolant hose
    )
    ServicePartType.GEARBOX_OIL -> listOf(
        XRayHotspot(0.265f, 0.580f, 0.215f)  // 6-speed transaxle gearbox
    )
    ServicePartType.POWER_STEERING -> listOf(
        XRayHotspot(0.680f, 0.585f, 0.120f)  // Accessory / steering pump pulley
    )
    else -> listOf(XRayHotspot(0.515f, 0.510f, 0.220f))
}

/**
 * Full-screen authentic BMW F06 640i / F10 iDrive NBT Vehicle Status & Service Screen
 * customized for Fiat Ducato X290 L4H2 2.3 MultiJet.
 *
 * Matches the real BMW 640i iDrive layout:
 * - Left slim BMW iDrive icon rail + red '<' back chevron
 * - Smoked dark metallic Ducato L4H2 with pixel-locked dynamic color-shifting 2.3 MultiJet engine
 *   (vivid BMW Amber on warning, Emerald Green on OK, Red on overdue)
 * - Horizontal BMW pointer line from the glowing engine directly to the right max/min vertical gauge
 * - Top-left clean diagnostic message + 1-tap toggle to close-up Fiat 2.3 MultiJet X-Ray engine
 * - Signature BMW F10 crimson gradient selection bar on the service list
 */
@Composable
fun BmwServiceScreen(
    records: Map<ServicePartType, ServiceRecord>,
    currentOdometerKm: Int,
    onUpdateOdometer: (Int) -> Unit,
    onUpdateRecord: (ServiceRecord) -> Unit,
    onClose: () -> Unit
) {
    var selectedPart by remember { mutableStateOf(ServicePartType.ENGINE_OIL) }
    var viewMode by remember { mutableStateOf(XRayViewMode.BODY) }
    var editingRecord by remember { mutableStateOf(false) }
    var editingOdometer by remember { mutableStateOf(false) }

    val currentRecord = records[selectedPart] ?: ServiceRecord(selectedPart)
    val (healthState, healthProgress) = evaluateHealth(currentRecord, currentOdometerKm)

    // Smoothly animate semantic glow color using exact mileage thresholds per component
    val targetGlowColor = resolvePartGlowColor(selectedPart, currentRecord, currentOdometerKm, healthState)
    val animatedGlowColor by animateColorAsState(
        targetValue = targetGlowColor,
        animationSpec = tween(320),
        label = "f06EngineGlowColor"
    )

    val alertCount = remember(records, currentOdometerKm) {
        ServicePartType.entries.count { part ->
            val (st, _) = evaluateHealth(records[part] ?: ServiceRecord(part), currentOdometerKm)
            st == HealthState.OVERDUE || st == HealthState.SOON
        }
    }

    // Refined breathing luminescence on the glowing engine / hotspot (120 FPS smooth)
    val infinite = rememberInfiniteTransition(label = "f06Pulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val onSelectPart: (ServicePartType) -> Unit = { part ->
        if (part == selectedPart && isEngineBayPart(part)) {
            // Re-tapping an engine item toggles smoothly between Smoked Body X-Ray <-> 2.3 MultiJet cutaway
            viewMode = if (viewMode == XRayViewMode.BODY) XRayViewMode.ENGINE else XRayViewMode.BODY
        } else {
            selectedPart = part
            viewMode = when {
                !isEngineBayPart(part) -> XRayViewMode.BODY
                part == ServicePartType.ENGINE_OIL -> viewMode // stays in current mode (BODY on open!)
                else -> XRayViewMode.ENGINE // zooms into 2.3 MultiJet for Timing Belt / Coolant / Gearbox / Steering
            }
        }
        editingRecord = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(F10Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // 1. BMW F06/F10 Top Header Bar with recessed status pill & crimson iDrive underline
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(F10HeaderTop, F10HeaderBot)))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = selectedPart.title,
                        color = F10Text,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp
                    )
                    Text(
                        text = "• DUCATO 2.3",
                        color = F10Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.8.sp
                    )
                }

                // BMW F06 top-right recessed status bar (Alert badge + Odometer)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (alertCount > 0) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(F10Amber.copy(alpha = 0.16f))
                                .border(1.dp, F10Amber.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = F10Amber,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "$alertCount",
                                color = F10Amber,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF10131A))
                            .border(
                                1.dp,
                                if (currentOdometerKm > 0) Color.White.copy(alpha = 0.12f) else F10Amber.copy(alpha = 0.50f),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { editingOdometer = !editingOdometer }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = if (currentOdometerKm > 0) "${formatKm(currentOdometerKm)} км" else "Пробег",
                            color = if (currentOdometerKm > 0) F10Text else F10Amber,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Пробег",
                            tint = F10CrimsonBright,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }

            // Iconic BMW F06/F10 thin red-orange header accent line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(F10CrimsonBright, F10CrimsonMid, Color(0x22E23A24))
                        )
                    )
            )
        }

        if (editingOdometer) {
            OdometerEditBar(
                currentOdometerKm = currentOdometerKm,
                onSave = { km ->
                    onUpdateOdometer(km)
                    editingOdometer = false
                },
                onCancel = { editingOdometer = false }
            )
        }

        // 2. Main Body with Left Authentic BMW iDrive Vertical Icon Rail
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // Left BMW F06 640i Slim Vertical Icon Sidebar (matching user's reference photo!)
            BmwLeftIconRail(
                viewMode = viewMode,
                selectedPart = selectedPart,
                alertCount = alertCount,
                onBackClick = onClose,
                onBodyClick = {
                    viewMode = XRayViewMode.BODY
                    editingRecord = false
                },
                onEngineClick = {
                    viewMode = XRayViewMode.ENGINE
                    if (!isEngineBayPart(selectedPart)) {
                        selectedPart = ServicePartType.ENGINE_OIL
                    }
                    editingRecord = false
                },
                onOilClick = {
                    selectedPart = ServicePartType.ENGINE_OIL
                    editingRecord = false
                },
                onAlertsClick = {
                    val urgent = ServicePartType.entries.firstOrNull { part ->
                        val (st, _) = evaluateHealth(records[part] ?: ServiceRecord(part), currentOdometerKm)
                        st == HealthState.OVERDUE || st == HealthState.SOON
                    } ?: ServicePartType.TECH_INSPECTION
                    onSelectPart(urgent)
                }
            )

            // Main Adaptive Content Area (Landscape 1:1 BMW split-screen OR Portrait stacked)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val isLandscape = maxWidth > maxHeight && maxWidth >= 540.dp

                if (isLandscape) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        BmwServiceList(
                            records = records,
                            selectedPart = selectedPart,
                            currentOdometerKm = currentOdometerKm,
                            alertCount = alertCount,
                            onSelectPart = onSelectPart,
                            onEditSelected = { editingRecord = !editingRecord },
                            modifier = Modifier
                                .weight(0.42f)
                                .fillMaxHeight()
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(F10Divider)
                        )
                        Box(
                            modifier = Modifier
                                .weight(0.58f)
                                .fillMaxHeight()
                        ) {
                            if (editingRecord) {
                                BmwRecordEditor(
                                    part = selectedPart,
                                    record = currentRecord,
                                    currentOdometerKm = currentOdometerKm,
                                    onSave = {
                                        onUpdateRecord(it)
                                        editingRecord = false
                                    },
                                    onCancel = { editingRecord = false },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(12.dp)
                                )
                            } else {
                                Bmw640iXRayStage(
                                    selectedPart = selectedPart,
                                    record = currentRecord,
                                    currentOdometerKm = currentOdometerKm,
                                    healthState = healthState,
                                    healthProgress = healthProgress,
                                    glowColor = animatedGlowColor,
                                    pulse = pulse,
                                    viewMode = viewMode,
                                    isLandscape = true,
                                    onChangeViewMode = { viewMode = it },
                                    onEditClick = { editingRecord = true },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (editingRecord) {
                            BmwRecordEditor(
                                part = selectedPart,
                                record = currentRecord,
                                currentOdometerKm = currentOdometerKm,
                                onSave = {
                                    onUpdateRecord(it)
                                    editingRecord = false
                                },
                                onCancel = { editingRecord = false },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp)
                            )
                        } else {
                            Bmw640iXRayStage(
                                selectedPart = selectedPart,
                                record = currentRecord,
                                currentOdometerKm = currentOdometerKm,
                                healthState = healthState,
                                healthProgress = healthProgress,
                                glowColor = animatedGlowColor,
                                pulse = pulse,
                                viewMode = viewMode,
                                isLandscape = false,
                                onChangeViewMode = { viewMode = it },
                                onEditClick = { editingRecord = true },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(F10Divider)
                            )

                            BmwServiceList(
                                records = records,
                                selectedPart = selectedPart,
                                currentOdometerKm = currentOdometerKm,
                                alertCount = alertCount,
                                onSelectPart = onSelectPart,
                                onEditSelected = { editingRecord = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Slim left vertical BMW F06/F10 iDrive Vehicle Status icon sidebar
 * with the signature red '<' back chevron on its inner edge.
 */
@Composable
private fun BmwLeftIconRail(
    viewMode: XRayViewMode,
    selectedPart: ServicePartType,
    alertCount: Int,
    onBackClick: () -> Unit,
    onBodyClick: () -> Unit,
    onEngineClick: () -> Unit,
    onOilClick: () -> Unit,
    onAlertsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .background(F10RailBg)
    ) {
        Column(
            modifier = Modifier
                .width(40.dp)
                .fillMaxHeight()
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Iconic BMW red '<' back chevron (from the user's 640i photo!)
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(F10CrimsonBright.copy(alpha = 0.14f))
                    .clickable(onClick = onBackClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Назад",
                    tint = F10CrimsonBright,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box(
                modifier = Modifier
                    .width(22.dp)
                    .height(1.dp)
                    .background(F10Divider)
            )

            BmwRailIcon(
                icon = Icons.Default.DirectionsCar,
                label = "Кузов X-Ray",
                active = viewMode == XRayViewMode.BODY,
                onClick = onBodyClick
            )
            BmwRailIcon(
                icon = Icons.Default.Build,
                label = "Мотор 2.3",
                active = viewMode == XRayViewMode.ENGINE,
                onClick = onEngineClick
            )
            BmwRailIcon(
                icon = Icons.Default.Opacity,
                label = "Масло ДВС",
                active = selectedPart == ServicePartType.ENGINE_OIL,
                onClick = onOilClick
            )
            BmwRailIcon(
                icon = if (alertCount > 0) Icons.Default.Warning else Icons.Default.Speed,
                label = "Статус",
                active = false,
                tintOverride = if (alertCount > 0) F10Amber else null,
                onClick = onAlertsClick
            )
        }

        // Thin vertical metallic chrome separator
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.09f))
        )
    }
}

@Composable
private fun BmwRailIcon(
    icon: ImageVector,
    label: String,
    active: Boolean,
    tintOverride: Color? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) F10CrimsonBright.copy(alpha = 0.22f) else Color.Transparent)
            .then(
                if (active) Modifier.border(1.dp, F10CrimsonBright.copy(alpha = 0.70f), RoundedCornerShape(8.dp))
                else Modifier
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tintOverride ?: if (active) Color.White else F10Muted,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Exact BMW F06 640i iDrive NBT X-Ray Stage:
 * - Brushed charcoal studio backdrop
 * - Top-left clean white BMW diagnostic sentence
 * - Smoked Ducato L4H2 with pixel-locked dynamic color-shifting 3D Fiat 2.3 MultiJet engine
 *   (or close-up Fiat 2.3 MultiJet cutaway X-Ray)
 * - Horizontal BMW pointer beam from the glowing engine directly to the right max/min gauge
 */
@Composable
private fun Bmw640iXRayStage(
    selectedPart: ServicePartType,
    record: ServiceRecord,
    currentOdometerKm: Int,
    healthState: HealthState,
    healthProgress: Float,
    glowColor: Color,
    pulse: Float,
    viewMode: XRayViewMode,
    isLandscape: Boolean,
    onChangeViewMode: (XRayViewMode) -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (diagLine1, diagLine2) = diagnosticMessageFor(selectedPart, record, currentOdometerKm, healthState)
    val engineBayActive = isEngineBayPart(selectedPart)

    Column(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    0f to F10StageTop,
                    0.42f to F10StageMid,
                    1f to F10Bg
                )
            )
            .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Top Row inside Stage: BMW 640i Diagnostic Text (left) + View Switcher / Edit (right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = diagLine1,
                    color = F10Text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = diagLine2,
                    color = when (healthState) {
                        HealthState.OVERDUE -> F10Red
                        HealthState.SOON -> F10Amber
                        else -> F10Muted
                    },
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Compact BMW View Toggle + Edit TO chip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(F10Panel)
                        .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(8.dp))
                        .padding(2.dp)
                ) {
                    XRayViewMode.entries.forEach { mode ->
                        val active = mode == viewMode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (active) Brush.horizontalGradient(listOf(F10CrimsonBright, F10CrimsonMid))
                                    else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                )
                                .clickable { onChangeViewMode(mode) }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (mode == XRayViewMode.BODY) "Кузов" else "2.3",
                                color = if (active) Color.White else F10Muted,
                                fontSize = 10.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(F10Surface)
                        .border(1.dp, F10CrimsonBright.copy(alpha = 0.50f), RoundedCornerShape(8.dp))
                        .clickable(onClick = onEditClick)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Изменить ТО",
                        tint = F10CrimsonEdge,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "ТО",
                        color = F10Text,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Main Full-Width X-Ray Viewport (100% width — right max/min oil bar removed & replaced with per-part remaining km!)
        Box(
            modifier = if (isLandscape) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 8.8f)
            }
                .clickable {
                    onChangeViewMode(
                        if (viewMode == XRayViewMode.BODY) XRayViewMode.ENGINE else XRayViewMode.BODY
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Crossfade(
                targetState = viewMode,
                animationSpec = tween(260),
                label = "f06ViewCrossfade"
            ) { mode ->
                // Exact 16:9 fitted box so Base, Engine Mask, and Anatomical Canvas align 1:1 on every screen ratio
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val targetRatio = 16f / 9f
                    val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else targetRatio
                    val fitModifier = if (containerRatio > targetRatio) {
                        Modifier
                            .fillMaxHeight()
                            .aspectRatio(targetRatio)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(targetRatio)
                    }

                    Box(modifier = fitModifier) {
                        if (mode == XRayViewMode.BODY) {
                            // Layer 1: Dark smoked metallic Ducato L4H2 X-Ray
                            Image(
                                painter = painterResource(id = R.drawable.ducato_f10_body_base),
                                contentDescription = "Ducato L4H2 X-Ray",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Layer 2: Pixel-locked 3D Fiat 2.3 MultiJet Engine glowing vividly in part's mileage color
                            if (engineBayActive) {
                                Image(
                                    painter = painterResource(id = R.drawable.ducato_f10_engine_mask),
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    colorFilter = ColorFilter.tint(glowColor, BlendMode.Modulate),
                                    alpha = 0.88f + 0.12f * pulse,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Soft blend edge vignette
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0f to F10StageMid.copy(alpha = 0.45f),
                                            0.12f to Color.Transparent,
                                            0.88f to Color.Transparent,
                                            1f to F10Bg.copy(alpha = 0.82f)
                                        )
                                    )
                            )

                            // Layer 3: Chassis / Tech Inspection Purple Lower-Half Sweep / Engine aura
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                when {
                                    selectedPart == ServicePartType.TECH_INSPECTION -> {
                                        // Purple X-Ray highlight covering the lower half of the van along the engine line
                                        val lineY = size.height * 0.56f
                                        val botY = size.height * 0.90f
                                        val leftX = size.width * 0.14f
                                        val rightX = size.width * 0.86f
                                        drawRoundRect(
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    F10Purple.copy(alpha = 0.36f * pulse),
                                                    F10Purple.copy(alpha = 0.18f * pulse),
                                                    Color.Transparent
                                                ),
                                                startY = lineY,
                                                endY = botY
                                            ),
                                            topLeft = Offset(leftX, lineY),
                                            size = Size(rightX - leftX, botY - lineY),
                                            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                                        )
                                        drawLine(
                                            brush = Brush.horizontalGradient(
                                                listOf(
                                                    Color.Transparent,
                                                    F10Purple.copy(alpha = 0.92f),
                                                    Color(0xFFE9D5FF),
                                                    F10Purple.copy(alpha = 0.92f),
                                                    Color.Transparent
                                                )
                                            ),
                                            start = Offset(leftX, lineY),
                                            end = Offset(rightX, lineY),
                                            strokeWidth = 2.0.dp.toPx()
                                        )
                                    }
                                    engineBayActive -> {
                                        val softR = size.minDimension * 0.21f
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    glowColor.copy(alpha = 0.26f * pulse),
                                                    glowColor.copy(alpha = 0.08f * pulse),
                                                    Color.Transparent
                                                ),
                                                center = Offset(size.width * 0.295f, size.height * 0.675f),
                                                radius = softR
                                            ),
                                            radius = softR,
                                            center = Offset(size.width * 0.295f, size.height * 0.675f)
                                        )
                                    }
                                    else -> {
                                        chassisHotspotsFor(selectedPart).forEach { spot ->
                                            val c = Offset(size.width * spot.fx, size.height * spot.fy)
                                            val r = size.minDimension * spot.radiusScale * (0.94f + 0.12f * pulse)
                                            drawCircle(
                                                brush = Brush.radialGradient(
                                                    colors = listOf(
                                                        glowColor.copy(alpha = 0.55f * pulse),
                                                        glowColor.copy(alpha = 0.20f * pulse),
                                                        Color.Transparent
                                                    ),
                                                    center = c,
                                                    radius = r
                                                ),
                                                radius = r,
                                                center = c
                                            )
                                            drawCircle(
                                                color = glowColor.copy(alpha = 0.85f),
                                                radius = 8.dp.toPx(),
                                                center = c,
                                                style = Stroke(width = 1.4.dp.toPx())
                                            )
                                            drawCircle(color = Color.White, radius = 2.4.dp.toPx(), center = c)
                                        }
                                    }
                                }
                            }
                        } else {
                            // Close-up Fiat Ducato 2.3 MultiJet (Iveco F1A) X-Ray Cutaway Engine
                            Image(
                                painter = painterResource(id = R.drawable.ducato_f10_engine),
                                contentDescription = "Fiat 2.3 MultiJet X-Ray",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0f to F10StageMid.copy(alpha = 0.40f),
                                            0.12f to Color.Transparent,
                                            0.88f to Color.Transparent,
                                            1f to F10Bg.copy(alpha = 0.82f)
                                        )
                                    )
                            )

                            // Precision Anatomical Engine Bay Overlays (channels, belt, radiator, gearbox, PAS, reservoirs, glow plugs)
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawEngineAnatomicalOverlay(
                                    part = selectedPart,
                                    glowColor = glowColor,
                                    pulse = pulse
                                )
                            }
                        }
                    }
                }
            }

            // Per-Component Remaining Mileage Badge (replaces old vertical oil bar!)
            val remKm = if (record.nextChangeMileageKm > 0 && currentOdometerKm > 0) {
                record.nextChangeMileageKm - currentOdometerKm
            } else null
            val badgeText = when {
                remKm != null && remKm > 0 -> "Осталось ${formatKm(remKm)} км"
                remKm != null && remKm <= 0 -> "Просрочено ${formatKm(-remKm)} км"
                selectedPart.defaultIntervalKm > 0 -> "Интервал ${formatKm(selectedPart.defaultIntervalKm)} км"
                else -> "По дате / состоянию"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 4.dp, bottom = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xC810141C))
                    .border(1.dp, glowColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = badgeText,
                    color = if (remKm != null && remKm <= 0) F10Red else glowColor,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Always-Visible Quick Notes Bar so the user can immediately see & log what was replaced
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF12161E))
                .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                .clickable(onClick = onEditClick)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Заметки",
                tint = glowColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = if (record.notes.isNotBlank()) "Заметка: ${record.notes}"
                else "Заметки: нажмите, чтобы записать, что меняли (бренд, артикул)...",
                color = if (record.notes.isNotBlank()) F10Text else F10Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Precision Anatomical Overlays calibrated 1:1 to R.drawable.ducato_f10_engine (Fiat 2.3 MultiJet):
 * - Always renders subtle translucent Coolant (ОЖ) & Power Steering (ГУР) reservoirs in the bay
 * - ENGINE_OIL: glowing oil sump + pickup tube + crankshaft gallery + 4 vertical cylinder channels + cam gallery
 * - TIMING_BELT: continuous toothed timing belt loop wrapping both DOHC cam pulleys & crank pulley
 * - COOLANT: full glowing pink/red radiator core + upper/lower hoses + lit expansion reservoir
 * - GEARBOX_OIL: full 6-speed transaxle gearbox casing bath + internal gear rings
 * - POWER_STEERING: lit PAS reservoir + twin hydraulic pressure/return pipes + PAS pump pulley
 * - GLOW_PLUGS: 4 glowing diesel glow-plug points on the 4 cylinder head ports
 */
private fun DrawScope.drawEngineAnatomicalOverlay(
    part: ServicePartType,
    glowColor: Color,
    pulse: Float
) {
    val w = size.width
    val h = size.height
    fun pt(fx: Float, fy: Float) = Offset(w * fx, h * fy)

    // Helper: draw glowing fluid channel / pipe with soft outer aura + crisp inner core
    fun drawGlowChannel(path: Path, coreWidthDp: Float, color: Color, alphaScale: Float = 1f) {
        drawPath(
            path = path,
            color = color.copy(alpha = 0.24f * pulse * alphaScale),
            style = Stroke(width = (coreWidthDp * 3.0f).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = path,
            color = color.copy(alpha = 0.62f * pulse * alphaScale),
            style = Stroke(width = (coreWidthDp * 1.5f).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = path,
            color = Color.White.copy(alpha = 0.72f * alphaScale),
            style = Stroke(width = (coreWidthDp * 0.45f).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    // 0. Always draw subtle Coolant Expansion Reservoir (top-right) & PAS Reservoir (top-left) in engine bay
    val coolantActive = part == ServicePartType.COOLANT
    val pasActive = part == ServicePartType.POWER_STEERING

    // Coolant Expansion Tank (top-right, connected to radiator cap)
    val coolTankCol = if (coolantActive) glowColor else F10Pink.copy(alpha = 0.32f)
    val coolRectTop = pt(0.865f, 0.165f)
    val coolTankSize = Size(w * 0.085f, h * 0.155f)
    drawRoundRect(
        color = Color(0xFF141922).copy(alpha = if (coolantActive) 0.85f else 0.55f),
        topLeft = coolRectTop,
        size = coolTankSize,
        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
    )
    // Liquid level inside coolant reservoir
    drawRoundRect(
        color = coolTankCol.copy(alpha = if (coolantActive) 0.72f * pulse else 0.24f),
        topLeft = Offset(coolRectTop.x + 2.dp.toPx(), coolRectTop.y + coolTankSize.height * 0.34f),
        size = Size(coolTankSize.width - 4.dp.toPx(), coolTankSize.height * 0.62f),
        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
    )
    drawRoundRect(
        color = if (coolantActive) glowColor else Color.White.copy(alpha = 0.22f),
        topLeft = coolRectTop,
        size = coolTankSize,
        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
        style = Stroke(width = if (coolantActive) 1.6.dp.toPx() else 1.dp.toPx())
    )
    // Cap on top of coolant tank
    drawRoundRect(
        color = if (coolantActive) glowColor else Color(0xFF334155),
        topLeft = Offset(coolRectTop.x + coolTankSize.width * 0.28f, coolRectTop.y - 5.dp.toPx()),
        size = Size(coolTankSize.width * 0.44f, 5.dp.toPx()),
        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
    )

    // Power Steering Reservoir Tank (top-left)
    val pasTankCol = if (pasActive) glowColor else F10Yellow.copy(alpha = 0.28f)
    val pasRectTop = pt(0.055f, 0.175f)
    val pasTankSize = Size(w * 0.075f, h * 0.155f)
    drawRoundRect(
        color = Color(0xFF141922).copy(alpha = if (pasActive) 0.85f else 0.55f),
        topLeft = pasRectTop,
        size = pasTankSize,
        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
    )
    drawRoundRect(
        color = pasTankCol.copy(alpha = if (pasActive) 0.72f * pulse else 0.22f),
        topLeft = Offset(pasRectTop.x + 2.dp.toPx(), pasRectTop.y + pasTankSize.height * 0.36f),
        size = Size(pasTankSize.width - 4.dp.toPx(), pasTankSize.height * 0.60f),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )
    drawRoundRect(
        color = if (pasActive) glowColor else Color.White.copy(alpha = 0.22f),
        topLeft = pasRectTop,
        size = pasTankSize,
        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
        style = Stroke(width = if (pasActive) 1.6.dp.toPx() else 1.dp.toPx())
    )
    drawRoundRect(
        color = if (pasActive) glowColor else Color(0xFF334155),
        topLeft = Offset(pasRectTop.x + pasTankSize.width * 0.26f, pasRectTop.y - 5.dp.toPx()),
        size = Size(pasTankSize.width * 0.48f, 5.dp.toPx()),
        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
    )

    when (part) {
        ServicePartType.ENGINE_OIL -> {
            // Filled glowing Oil Sump / Pan at bottom of engine block
            val sump = Path().apply {
                moveTo(w * 0.435f, h * 0.725f)
                lineTo(w * 0.605f, h * 0.735f)
                lineTo(w * 0.595f, h * 0.845f)
                lineTo(w * 0.555f, h * 0.865f)
                lineTo(w * 0.470f, h * 0.835f)
                lineTo(w * 0.440f, h * 0.780f)
                close()
            }
            drawPath(
                path = sump,
                brush = Brush.verticalGradient(
                    colors = listOf(glowColor.copy(alpha = 0.42f * pulse), glowColor.copy(alpha = 0.68f * pulse)),
                    startY = h * 0.72f,
                    endY = h * 0.87f
                )
            )
            drawPath(sump, color = glowColor.copy(alpha = 0.90f), style = Stroke(width = 1.8.dp.toPx()))

            // Main horizontal crankshaft oil gallery + upper camshaft oil gallery + 4 vertical cylinder channels
            val channels = Path().apply {
                // Pickup tube from sump
                moveTo(w * 0.525f, h * 0.830f)
                lineTo(w * 0.525f, h * 0.655f)
                // Main crankshaft gallery
                moveTo(w * 0.375f, h * 0.610f)
                lineTo(w * 0.585f, h * 0.665f)
                // Upper DOHC camshaft oil gallery
                moveTo(w * 0.385f, h * 0.265f)
                lineTo(w * 0.590f, h * 0.335f)
                // 4 vertical oil feeds along the 4 cylinders
                listOf(
                    0.422f to (0.620f to 0.278f),
                    0.472f to (0.635f to 0.295f),
                    0.522f to (0.648f to 0.312f),
                    0.572f to (0.662f to 0.328f)
                ).forEach { (fx, ys) ->
                    moveTo(w * fx, h * ys.first)
                    lineTo(w * fx, h * ys.second)
                }
            }
            drawGlowChannel(channels, coreWidthDp = 2.6f, color = glowColor)
        }

        ServicePartType.TIMING_BELT -> {
            // Exact closed toothed timing belt loop wrapping DOHC cam pulleys, tensioner, and crank pulley
            val beltLoop = Path().apply {
                moveTo(w * 0.618f, h * 0.305f)
                lineTo(w * 0.662f, h * 0.252f)
                lineTo(w * 0.678f, h * 0.315f)
                lineTo(w * 0.656f, h * 0.495f)
                lineTo(w * 0.666f, h * 0.675f)
                lineTo(w * 0.642f, h * 0.735f)
                lineTo(w * 0.620f, h * 0.660f)
                lineTo(w * 0.625f, h * 0.490f)
                lineTo(w * 0.602f, h * 0.375f)
                close()
            }
            // Outer belt glow + solid belt band + toothed dashed inner line
            drawPath(
                path = beltLoop,
                color = glowColor.copy(alpha = 0.28f * pulse),
                style = Stroke(width = 11.dp.toPx(), join = StrokeJoin.Round)
            )
            drawPath(
                path = beltLoop,
                color = glowColor.copy(alpha = 0.88f * pulse),
                style = Stroke(width = 4.6.dp.toPx(), join = StrokeJoin.Round)
            )
            drawPath(
                path = beltLoop,
                color = Color.White.copy(alpha = 0.85f),
                style = Stroke(
                    width = 1.8.dp.toPx(),
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            )
            // Highlight cam & crank pulley rings
            listOf(
                pt(0.625f, 0.355f) to (h * 0.052f),
                pt(0.662f, 0.305f) to (h * 0.048f),
                pt(0.646f, 0.668f) to (h * 0.056f)
            ).forEach { (center, rad) ->
                drawCircle(color = glowColor.copy(alpha = 0.65f * pulse), radius = rad, center = center, style = Stroke(width = 2.2.dp.toPx()))
            }
        }

        ServicePartType.COOLANT -> {
            // Entire Front Radiator Core filled with glowing translucent Paraflu UP Pink (or Red if overdue!)
            val radiator = Path().apply {
                moveTo(w * 0.715f, h * 0.505f)
                lineTo(w * 0.842f, h * 0.315f)
                lineTo(w * 0.848f, h * 0.672f)
                lineTo(w * 0.725f, h * 0.865f)
                close()
            }
            drawPath(
                path = radiator,
                brush = Brush.verticalGradient(
                    colors = listOf(glowColor.copy(alpha = 0.56f * pulse), glowColor.copy(alpha = 0.36f * pulse)),
                    startY = h * 0.31f,
                    endY = h * 0.87f
                )
            )
            drawPath(radiator, color = glowColor.copy(alpha = 0.92f), style = Stroke(width = 2.2.dp.toPx(), join = StrokeJoin.Round))

            // Vertical glowing radiator cooling channels
            for (i in 1..6) {
                val frac = i / 7f
                val topX = w * (0.715f + (0.842f - 0.715f) * frac)
                val topY = h * (0.505f + (0.315f - 0.505f) * frac)
                val botX = w * (0.725f + (0.848f - 0.725f) * frac)
                val botY = h * (0.865f + (0.672f - 0.865f) * frac)
                drawLine(
                    color = glowColor.copy(alpha = 0.45f * pulse),
                    start = Offset(topX, topY),
                    end = Offset(botX, botY),
                    strokeWidth = 1.3.dp.toPx()
                )
            }

            // Upper & lower radiator hoses + overflow hose to expansion reservoir
            val hoses = Path().apply {
                // Upper hose
                moveTo(w * 0.670f, h * 0.330f)
                quadraticTo(w * 0.745f, h * 0.300f, w * 0.818f, h * 0.320f)
                // Lower hose
                moveTo(w * 0.605f, h * 0.748f)
                quadraticTo(w * 0.665f, h * 0.838f, w * 0.735f, h * 0.865f)
                // Overflow line to coolant tank
                moveTo(w * 0.835f, h * 0.305f)
                quadraticTo(w * 0.855f, h * 0.285f, w * 0.865f, h * 0.275f)
            }
            drawGlowChannel(hoses, coreWidthDp = 3.2f, color = glowColor)
        }

        ServicePartType.GEARBOX_OIL -> {
            // Full 6-speed transaxle gearbox casing highlight on the left
            val gearbox = Path().apply {
                moveTo(w * 0.215f, h * 0.395f)
                lineTo(w * 0.350f, h * 0.425f)
                lineTo(w * 0.365f, h * 0.680f)
                lineTo(w * 0.280f, h * 0.758f)
                lineTo(w * 0.210f, h * 0.725f)
                lineTo(w * 0.168f, h * 0.585f)
                lineTo(w * 0.162f, h * 0.470f)
                close()
            }
            drawPath(
                path = gearbox,
                brush = Brush.verticalGradient(
                    colors = listOf(glowColor.copy(alpha = 0.28f * pulse), glowColor.copy(alpha = 0.58f * pulse)),
                    startY = h * 0.40f,
                    endY = h * 0.76f
                )
            )
            drawPath(gearbox, color = glowColor.copy(alpha = 0.90f), style = Stroke(width = 2.2.dp.toPx(), join = StrokeJoin.Round))
            // Internal gear set rings inside gearbox
            drawCircle(color = glowColor.copy(alpha = 0.72f * pulse), radius = h * 0.062f, center = pt(0.242f, 0.510f), style = Stroke(width = 2.dp.toPx()))
            drawCircle(color = glowColor.copy(alpha = 0.72f * pulse), radius = h * 0.072f, center = pt(0.278f, 0.635f), style = Stroke(width = 2.dp.toPx()))
        }

        ServicePartType.POWER_STEERING -> {
            // Twin hydraulic pressure & return pipes from PAS Reservoir (left) across to PAS Pump Pulley (right)
            val pasPipes = Path().apply {
                // High-pressure supply line
                moveTo(w * 0.130f, h * 0.265f)
                quadraticTo(w * 0.260f, h * 0.310f, w * 0.410f, h * 0.440f)
                quadraticTo(w * 0.560f, h * 0.545f, w * 0.688f, h * 0.605f)
                // Return line
                moveTo(w * 0.130f, h * 0.305f)
                quadraticTo(w * 0.250f, h * 0.360f, w * 0.400f, h * 0.485f)
                quadraticTo(w * 0.550f, h * 0.588f, w * 0.682f, h * 0.635f)
            }
            drawGlowChannel(pasPipes, coreWidthDp = 2.4f, color = glowColor)
            // PAS Pump pulley glow
            val pumpPt = pt(0.688f, 0.612f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = 0.55f * pulse), Color.Transparent),
                    center = pumpPt,
                    radius = h * 0.085f
                ),
                radius = h * 0.085f,
                center = pumpPt
            )
            drawCircle(color = glowColor.copy(alpha = 0.90f), radius = h * 0.044f, center = pumpPt, style = Stroke(width = 2.2.dp.toPx()))
        }

        ServicePartType.GLOW_PLUGS -> {
            // 4 glowing diesel glow-plug points right on the 4 cylinder head ports!
            val plugs = listOf(
                pt(0.422f, 0.205f),
                pt(0.472f, 0.218f),
                pt(0.522f, 0.232f),
                pt(0.574f, 0.248f)
            )
            plugs.forEach { c ->
                val outerR = h * 0.068f * (0.92f + 0.12f * pulse)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = 0.72f * pulse),
                            glowColor.copy(alpha = 0.24f * pulse),
                            Color.Transparent
                        ),
                        center = c,
                        radius = outerR
                    ),
                    radius = outerR,
                    center = c
                )
                drawCircle(color = glowColor, radius = 6.dp.toPx(), center = c, style = Stroke(width = 1.6.dp.toPx()))
                drawCircle(color = Color.White, radius = 2.6.dp.toPx(), center = c)
            }
        }

        else -> Unit
    }
}

/**
 * Signature BMW F10 iDrive NBT "Service required" vertical list
 * with neon green OK / amber warning triangles and iconic crimson gradient active bar.
 */
@Composable
private fun BmwServiceList(
    records: Map<ServicePartType, ServiceRecord>,
    selectedPart: ServicePartType,
    currentOdometerKm: Int,
    alertCount: Int,
    onSelectPart: (ServicePartType) -> Unit,
    onEditSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.background(F10Bg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E1218))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ТРЕБУЕМОЕ ОБСЛУЖИВАНИЕ",
                color = F10Muted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.0.sp
            )
            Text(
                text = if (alertCount == 0) "ВСЕ СИСТЕМЫ OK" else "ВНИМАНИЕ: $alertCount",
                color = if (alertCount == 0) F10Green else F10Amber,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(F10Divider)
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            items(
                items = ServicePartType.entries,
                key = { it.id }
            ) { part ->
                val rec = records[part] ?: ServiceRecord(part)
                val (state, _) = evaluateHealth(rec, currentOdometerKm)
                BmwServiceListRow(
                    part = part,
                    record = rec,
                    state = state,
                    currentOdometerKm = currentOdometerKm,
                    selected = part == selectedPart,
                    onClick = { onSelectPart(part) },
                    onEditClick = onEditSelected
                )
            }
        }
    }
}

@Composable
private fun BmwServiceListRow(
    part: ServicePartType,
    record: ServiceRecord,
    state: HealthState,
    currentOdometerKm: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onEditClick: () -> Unit
) {
    val remKm = if (record.nextChangeMileageKm > 0 && currentOdometerKm > 0) {
        record.nextChangeMileageKm - currentOdometerKm
    } else null

    val rightLabel = when {
        remKm != null -> "${formatKm(remKm)} км"
        record.nextChangeMileageKm > 0 -> "до ${formatKm(record.nextChangeMileageKm)}"
        record.lastChangedDate != "Не указано" -> record.lastChangedDate
        else -> "—"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(
                if (selected) {
                    Brush.horizontalGradient(
                        0f to F10CrimsonBright.copy(alpha = 0.88f),
                        0.48f to F10CrimsonMid.copy(alpha = 0.72f),
                        1f to F10CrimsonDark.copy(alpha = 0.65f)
                    )
                } else {
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                }
            )
            .clickable(onClick = onClick)
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(F10CrimsonEdge.copy(alpha = 0.85f), F10CrimsonEdge.copy(alpha = 0.25f), Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(F10CrimsonEdge.copy(alpha = 0.85f), F10CrimsonEdge.copy(alpha = 0.25f), Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(Color(0xFFFFA599))
            )
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .height(0.6.dp)
                    .background(F10Divider)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.width(32.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                when (state) {
                    HealthState.OK -> Text(
                        text = "OK",
                        color = if (selected) Color(0xFF7BFF8F) else F10Green,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    HealthState.SOON -> Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Скоро ТО",
                        tint = F10Amber,
                        modifier = Modifier.size(16.dp)
                    )
                    HealthState.OVERDUE -> Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Просрочено",
                        tint = if (selected) Color(0xFFFFD4CE) else F10Red,
                        modifier = Modifier.size(16.dp)
                    )
                    HealthState.UNKNOWN -> Text(
                        text = "—",
                        color = if (selected) Color.White.copy(alpha = 0.75f) else F10Muted,
                        fontSize = 13.sp
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = part.title,
                    color = if (selected) Color.White else F10Text,
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val detail = when {
                    record.lastChangedDate != "Не указано" -> "Замена: ${record.lastChangedDate}"
                    part.defaultIntervalKm > 0 -> "Интервал ${formatKm(part.defaultIntervalKm)} км"
                    else -> null
                }
                if (detail != null) {
                    Text(
                        text = detail,
                        color = if (selected) Color.White.copy(alpha = 0.78f) else F10Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = rightLabel,
                    color = when {
                        remKm != null && remKm <= 0 -> if (selected) Color(0xFFFFE4E0) else F10Red
                        selected -> Color.White
                        else -> F10Muted
                    },
                    fontSize = 11.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable(onClick = onEditClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Редактировать",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OdometerEditBar(
    currentOdometerKm: Int,
    onSave: (Int) -> Unit,
    onCancel: () -> Unit
) {
    var odoInput by remember(currentOdometerKm) {
        mutableStateOf(if (currentOdometerKm > 0) currentOdometerKm.toString() else "")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(F10Panel)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = odoInput,
            onValueChange = { odoInput = it.filter { ch -> ch.isDigit() } },
            label = { Text("Текущий пробег (км)", fontSize = 12.sp) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = f10FieldColors(),
            modifier = Modifier.weight(1f)
        )
        Button(
            onClick = { onSave(odoInput.toIntOrNull() ?: 0) },
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = F10CrimsonBright, contentColor = Color.White)
        ) {
            Text("ОК", fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = onCancel) {
            Text("Отмена", color = F10Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun BmwRecordEditor(
    part: ServicePartType,
    record: ServiceRecord,
    currentOdometerKm: Int,
    onSave: (ServiceRecord) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var date by remember(part) {
        mutableStateOf(if (record.lastChangedDate == "Не указано") "" else record.lastChangedDate)
    }
    var mileage by remember(part) {
        mutableStateOf(
            when {
                record.lastChangedMileageKm > 0 -> record.lastChangedMileageKm.toString()
                currentOdometerKm > 0 -> currentOdometerKm.toString()
                else -> ""
            }
        )
    }
    var nextMileage by remember(part) {
        mutableStateOf(if (record.nextChangeMileageKm > 0) record.nextChangeMileageKm.toString() else "")
    }
    var notes by remember(part) { mutableStateOf(record.notes) }

    val cardShape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(cardShape)
            .background(F10Panel)
            .border(1.dp, F10CrimsonBright.copy(alpha = 0.45f), cardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "ЗАПИСЬ СЕРВИСА",
                    color = F10CrimsonEdge,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp
                )
                Text(
                    text = part.title,
                    color = F10Text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (part.defaultIntervalKm > 0) {
                Text(
                    text = "Регламент ${formatKm(part.defaultIntervalKm)} км",
                    color = F10Muted,
                    fontSize = 11.sp
                )
            }
        }

        OutlinedTextField(
            value = date,
            onValueChange = { date = it },
            label = { Text("Дата замены (напр. 14.12.2026)") },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = f10FieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = mileage,
                onValueChange = { v ->
                    mileage = v.filter { it.isDigit() }
                    val km = mileage.toIntOrNull()
                    if (km != null && part.defaultIntervalKm > 0 && nextMileage.isBlank()) {
                        nextMileage = (km + part.defaultIntervalKm).toString()
                    }
                },
                label = { Text("Пробег (км)") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = f10FieldColors(),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = nextMileage,
                onValueChange = { nextMileage = it.filter { c -> c.isDigit() } },
                label = { Text("След. ТО (км)") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = f10FieldColors(),
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Заметки (масло 5W-30, бренд, артикул)") },
            maxLines = 2,
            shape = RoundedCornerShape(10.dp),
            colors = f10FieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Text("Отмена", color = F10Muted)
            }

            Button(
                onClick = {
                    onSave(
                        ServiceRecord(
                            part = part,
                            lastChangedDate = date.ifBlank { "Не указано" },
                            lastChangedMileageKm = mileage.toIntOrNull() ?: 0,
                            nextChangeMileageKm = nextMileage.toIntOrNull() ?: 0,
                            notes = notes.trim()
                        )
                    )
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = F10CrimsonBright,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Text("Сохранить", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun f10FieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = F10Text,
    unfocusedTextColor = F10Text,
    focusedBorderColor = F10CrimsonBright,
    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
    focusedLabelColor = F10CrimsonEdge,
    unfocusedLabelColor = F10Muted,
    cursorColor = F10CrimsonBright
)
