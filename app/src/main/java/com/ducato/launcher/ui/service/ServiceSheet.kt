package com.ducato.launcher.ui.service

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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

// Authentic BMW F10 / F06 640i iDrive NBT Palette
private val F10Bg = Color(0xFF0A0C10)
private val F10HeaderTop = Color(0xFF1A1F28)
private val F10HeaderBot = Color(0xFF0E1117)
private val F10Panel = Color(0xFF13171F)
private val F10Surface = Color(0xFF1B212C)
private val F10CrimsonBright = Color(0xFFE23A24)
private val F10CrimsonMid = Color(0xFF9B1B18)
private val F10CrimsonDark = Color(0xFF231113)
private val F10CrimsonEdge = Color(0xFFFF8F82)
private val F10Green = Color(0xFF2ED54C)
private val F10Amber = Color(0xFFF5A623)
private val F10Red = Color(0xFFEF3B2D)
private val F10Text = Color(0xFFF3F5F8)
private val F10Muted = Color(0xFF8B95A3)
private val F10Divider = Color(0x14FFFFFF)

private enum class XRayViewMode(val label: String) {
    BODY("Кузов F10 X-Ray"),
    ENGINE("Мотор 2.3 MultiJet")
}

private enum class HealthState(val label: String, val color: Color) {
    OK("OK", F10Green),
    SOON("СКОРО", F10Amber),
    OVERDUE("ЗАМЕНА", F10Red),
    UNKNOWN("НЕ ЗАДАНО", Color(0xFF6B7685))
}

private data class XRayHotspot(
    val fx: Float,
    val fy: Float,
    val radiusScale: Float = 0.11f
)

private fun evaluateHealth(rec: ServiceRecord, currentOdoKm: Int): Pair<HealthState, Float> {
    if (rec.nextChangeMileageKm <= 0) return HealthState.UNKNOWN to 0.72f
    if (currentOdoKm <= 0) return HealthState.OK to 0.80f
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

// Exact normalized coordinates verified on R.drawable.ducato_f10_xray (BMW F10 ghosted L4H2)
private fun bodyHotspotsFor(part: ServicePartType): List<XRayHotspot> = when (part) {
    ServicePartType.ENGINE_OIL -> listOf(XRayHotspot(0.285f, 0.650f, 0.155f))
    ServicePartType.TIMING_BELT -> listOf(XRayHotspot(0.308f, 0.612f, 0.105f))
    ServicePartType.COOLANT -> listOf(XRayHotspot(0.242f, 0.692f, 0.115f))
    ServicePartType.GEARBOX_OIL -> listOf(XRayHotspot(0.345f, 0.725f, 0.115f))
    ServicePartType.POWER_STEERING -> listOf(XRayHotspot(0.375f, 0.750f, 0.095f))
    ServicePartType.SHOCKS -> listOf(
        XRayHotspot(0.445f, 0.742f, 0.110f),
        XRayHotspot(0.765f, 0.578f, 0.095f)
    )
    ServicePartType.SPRINGS -> listOf(
        XRayHotspot(0.445f, 0.690f, 0.105f),
        XRayHotspot(0.745f, 0.602f, 0.095f)
    )
    ServicePartType.LIGHTS -> listOf(
        XRayHotspot(0.365f, 0.612f, 0.095f),
        XRayHotspot(0.205f, 0.562f, 0.080f)
    )
    ServicePartType.TECH_INSPECTION -> listOf(XRayHotspot(0.500f, 0.500f, 0.240f))
}

// Exact normalized coordinates verified on R.drawable.ducato_f10_engine (Fiat 2.3 MultiJet F1A X-Ray)
private fun engineHotspotsFor(part: ServicePartType): List<XRayHotspot> = when (part) {
    ServicePartType.ENGINE_OIL -> listOf(
        XRayHotspot(0.535f, 0.760f, 0.185f), // Oil sump / crankcase
        XRayHotspot(0.505f, 0.585f, 0.150f)  // Pistons & crankshaft lubrication zone
    )
    ServicePartType.TIMING_BELT -> listOf(
        XRayHotspot(0.640f, 0.355f, 0.125f), // Dual DOHC cam pulleys
        XRayHotspot(0.645f, 0.585f, 0.130f)  // Toothed belt & crank pulley
    )
    ServicePartType.COOLANT -> listOf(
        XRayHotspot(0.785f, 0.585f, 0.195f), // Front radiator core
        XRayHotspot(0.745f, 0.325f, 0.090f), // Upper coolant hose
        XRayHotspot(0.680f, 0.805f, 0.095f)  // Lower coolant hose
    )
    ServicePartType.GEARBOX_OIL -> listOf(
        XRayHotspot(0.265f, 0.580f, 0.205f)  // 6-speed transaxle gearbox
    )
    ServicePartType.POWER_STEERING -> listOf(
        XRayHotspot(0.680f, 0.585f, 0.115f)  // Front accessory / hydraulic drive pulley
    )
    else -> listOf(XRayHotspot(0.515f, 0.510f, 0.220f))
}

private fun isPowertrainDetailPart(part: ServicePartType): Boolean = when (part) {
    ServicePartType.TIMING_BELT,
    ServicePartType.COOLANT,
    ServicePartType.GEARBOX_OIL,
    ServicePartType.POWER_STEERING -> true
    else -> false
}

/**
 * Full-screen authentic BMW F10 / 640i iDrive NBT Vehicle Status & Service Screen
 * for Fiat Ducato X290 L4H2 2.3 MultiJet.
 * - Supports both Portrait (Pixel 10a) and Landscape (Head Unit 1:1 F10 split-screen)
 * - Features ghosted F10 Ducato L4H2 X-Ray + Fiat 2.3 MultiJet cutaway X-Ray engine
 * - Authentic BMW F10 vertical max/min level gauge + crimson iDrive selection bar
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
    val glowColor = if (healthState == HealthState.UNKNOWN) {
        Color(selectedPart.highlightColorHex)
    } else {
        healthState.color
    }

    val alertCount = remember(records, currentOdometerKm) {
        ServicePartType.entries.count { part ->
            val (st, _) = evaluateHealth(records[part] ?: ServiceRecord(part), currentOdometerKm)
            st == HealthState.OVERDUE || st == HealthState.SOON
        }
    }

    // Subtle refined BMW F10 pulsing glow (zero WebGL overhead, 120 FPS smooth)
    val infinite = rememberInfiniteTransition(label = "f10Glow")
    val pulse by infinite.animateFloat(
        initialValue = 0.62f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val onSelectPart: (ServicePartType) -> Unit = { part ->
        if (part == selectedPart && part == ServicePartType.ENGINE_OIL) {
            // Re-tapping Engine Oil smoothly flips Body X-Ray <-> 2.3 MultiJet Engine cutaway
            viewMode = if (viewMode == XRayViewMode.BODY) XRayViewMode.ENGINE else XRayViewMode.BODY
        } else {
            selectedPart = part
            viewMode = when {
                isPowertrainDetailPart(part) -> XRayViewMode.ENGINE
                part == ServicePartType.ENGINE_OIL -> viewMode // keep user's current view
                else -> XRayViewMode.BODY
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
        // 1. BMW F10 iDrive NBT Brushed Metallic Top Header + Signature Crimson Accent Line
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(F10HeaderTop, F10HeaderBot)))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(F10Panel)
                            .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                            tint = F10Text,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Сервис и ТО",
                            color = F10Text,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp
                        )
                        Text(
                            text = "FIAT DUCATO X290 • 2.3 MULTIJET",
                            color = F10Muted,
                            fontSize = 9.5.sp,
                            letterSpacing = 1.1.sp
                        )
                    }
                }

                // Tappable Odometer Pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(F10Panel)
                        .border(
                            1.dp,
                            if (currentOdometerKm > 0) Color.White.copy(alpha = 0.11f) else F10Amber.copy(alpha = 0.45f),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { editingOdometer = !editingOdometer }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (currentOdometerKm > 0) "${formatKm(currentOdometerKm)} км" else "Пробег",
                        color = if (currentOdometerKm > 0) F10Text else F10Amber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Изменить пробег",
                        tint = F10CrimsonBright,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            // Iconic BMW F10 iDrive red-orange horizontal accent underline
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                F10CrimsonBright,
                                F10CrimsonMid,
                                Color(0x22E23A24)
                            )
                        )
                    )
            )
        }

        // Optional inline odometer input bar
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

        // 2. Adaptive Body: Split-screen (Landscape head unit) OR Stacked (Portrait Pixel 10a)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val isLandscape = maxWidth > maxHeight && maxWidth >= 600.dp

            if (isLandscape) {
                // True 1:1 BMW F10 iDrive NBT Split Screen (List Left | X-Ray + Gauge Right)
                Row(modifier = Modifier.fillMaxSize()) {
                    BmwServiceList(
                        records = records,
                        selectedPart = selectedPart,
                        currentOdometerKm = currentOdometerKm,
                        alertCount = alertCount,
                        onSelectPart = onSelectPart,
                        onEditSelected = { editingRecord = !editingRecord },
                        modifier = Modifier
                            .weight(0.44f)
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
                            .weight(0.56f)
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
                                    .padding(14.dp)
                            )
                        } else {
                            BmwXRayStage(
                                selectedPart = selectedPart,
                                record = currentRecord,
                                currentOdometerKm = currentOdometerKm,
                                healthState = healthState,
                                healthProgress = healthProgress,
                                glowColor = glowColor,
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
                // Portrait Pixel 10a Layout: X-Ray + Vertical Gauge on Top, F10 Service List Below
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
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    } else {
                        BmwXRayStage(
                            selectedPart = selectedPart,
                            record = currentRecord,
                            currentOdometerKm = currentOdometerKm,
                            healthState = healthState,
                            healthProgress = healthProgress,
                            glowColor = glowColor,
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

@Composable
private fun BmwXRayStage(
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
    val remKm = if (record.nextChangeMileageKm > 0 && currentOdometerKm > 0) {
        record.nextChangeMileageKm - currentOdometerKm
    } else null

    Column(
        modifier = modifier
            .background(F10Bg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Segmented BMW iDrive View Mode Switcher: Кузов F10 X-Ray | Мотор 2.3 MultiJet
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(F10Panel)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                XRayViewMode.entries.forEach { mode ->
                    val active = mode == viewMode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (active) {
                                    Brush.horizontalGradient(listOf(F10CrimsonBright, F10CrimsonMid))
                                } else {
                                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                }
                            )
                            .clickable { onChangeViewMode(mode) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = mode.label,
                            color = if (active) Color.White else F10Muted,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }

            // BMW Status Pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(healthState.color.copy(alpha = 0.14f))
                    .border(1.dp, healthState.color.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(healthState.color)
                )
                Text(
                    text = healthState.label,
                    color = healthState.color,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
        }

        // Main BMW F10 X-Ray Visual + Vertical max/min Resource Gauge
        Row(
            modifier = if (isLandscape) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 8.8f)
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: High-res X-Ray Image (Body or 2.3 MultiJet Engine) + Dynamic Semantic Highlight
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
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
                    label = "xrayViewCrossfade"
                ) { mode ->
                    // Guarantee exact 16:9 box so Image and Canvas hotspots align 1:1 on every screen ratio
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
                            Image(
                                painter = painterResource(
                                    id = if (mode == XRayViewMode.BODY) {
                                        R.drawable.ducato_f10_xray
                                    } else {
                                        R.drawable.ducato_f10_engine
                                    }
                                ),
                                contentDescription = mode.label,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Soft edge vignette blending seamlessly into #0A0C10
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0f to F10Bg.copy(alpha = 0.50f),
                                            0.12f to Color.Transparent,
                                            0.88f to Color.Transparent,
                                            1f to F10Bg.copy(alpha = 0.85f)
                                        )
                                    )
                            )

                            // BMW F10 Volumetric Component Highlight Overlay
                            val hotspots = if (mode == XRayViewMode.BODY) {
                                bodyHotspotsFor(selectedPart)
                            } else {
                                engineHotspotsFor(selectedPart)
                            }

                            Canvas(modifier = Modifier.fillMaxSize()) {
                                hotspots.forEach { spot ->
                                    val center = Offset(size.width * spot.fx, size.height * spot.fy)
                                    val outerR = size.minDimension * spot.radiusScale * (0.94f + 0.14f * pulse)
                                    val innerR = outerR * 0.48f

                                    // Wide volumetric BMW X-Ray glow illuminating the metallic assembly
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                glowColor.copy(alpha = 0.42f * pulse),
                                                glowColor.copy(alpha = 0.18f * pulse),
                                                Color.Transparent
                                            ),
                                            center = center,
                                            radius = outerR
                                        ),
                                        radius = outerR,
                                        center = center
                                    )

                                    // Focused luminous core glow
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                glowColor.copy(alpha = 0.55f * pulse),
                                                glowColor.copy(alpha = 0.14f * pulse),
                                                Color.Transparent
                                            ),
                                            center = center,
                                            radius = innerR
                                        ),
                                        radius = innerR,
                                        center = center
                                    )

                                    // Crisp thin technical ring (OEM diagnostic look)
                                    drawCircle(
                                        color = glowColor.copy(alpha = 0.72f * pulse),
                                        radius = 9.dp.toPx() + 3.dp.toPx() * pulse,
                                        center = center,
                                        style = Stroke(width = 1.4.dp.toPx())
                                    )
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.92f),
                                        radius = 2.6.dp.toPx(),
                                        center = center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Right: Authentic BMW F10 Vertical max / min Resource Level Bar
            BmwVerticalLevelGauge(
                progress = healthProgress,
                fillColor = if (healthState == HealthState.UNKNOWN) Color(0xFF475569) else healthState.color,
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp, horizontal = 2.dp)
            )
        }

        // Bottom BMW F10 Readout Strip (matches "07/2037 • in 8000 mi" below vehicle in iDrive)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(F10Panel)
                .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = selectedPart.title,
                        color = F10Text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (remKm != null) {
                        Text(
                            text = if (remKm > 0) "через ${formatKm(remKm)} км" else "просрочено ${formatKm(-remKm)} км",
                            color = if (remKm <= 0) F10Red else healthState.color,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                val subInfo = buildString {
                    if (record.lastChangedDate != "Не указано") {
                        append("Замена: ${record.lastChangedDate}")
                        if (record.lastChangedMileageKm > 0) {
                            append(" (${formatKm(record.lastChangedMileageKm)} км)")
                        }
                    } else if (selectedPart.defaultIntervalKm > 0) {
                        append("Регламент: каждые ${formatKm(selectedPart.defaultIntervalKm)} км")
                    } else {
                        append("Проверка по состоянию / сроку")
                    }
                    if (record.notes.isNotBlank()) {
                        append(" • ${record.notes}")
                    }
                }
                Text(
                    text = subInfo,
                    color = F10Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            // Compact BMW Edit Action Pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(F10Surface)
                    .border(1.dp, F10CrimsonBright.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                    .clickable(onClick = onEditClick)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Изменить ТО",
                    tint = F10CrimsonEdge,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "ТО",
                    color = F10Text,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Iconic BMW F10 640i iDrive vertical max/min bar gauge placed right next to the X-Ray render.
 */
@Composable
private fun BmwVerticalLevelGauge(
    progress: Float,
    fillColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedFill by animateFloatAsState(
        targetValue = progress.coerceIn(0.05f, 1f),
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "bmwGaugeFill"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "max",
            color = F10Muted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.4.sp
        )

        Canvas(
            modifier = Modifier
                .weight(1f)
                .width(24.dp)
                .padding(vertical = 5.dp)
        ) {
            val barWidth = 9.dp.toPx()
            val barLeft = (size.width - barWidth) / 2f
            val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())

            // Dark metallic recessed gauge tube
            drawRoundRect(
                color = Color(0xFF1A202B),
                topLeft = Offset(barLeft, 0f),
                size = Size(barWidth, size.height),
                cornerRadius = corner
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.16f),
                topLeft = Offset(barLeft, 0f),
                size = Size(barWidth, size.height),
                cornerRadius = corner,
                style = Stroke(width = 1.dp.toPx())
            )

            // Semantic glowing resource level fill rising from bottom (min -> max)
            val fillH = (size.height * animatedFill).coerceAtLeast(5.dp.toPx())
            val fillTop = size.height - fillH
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(fillColor, fillColor.copy(alpha = 0.65f)),
                    startY = fillTop,
                    endY = size.height
                ),
                topLeft = Offset(barLeft + 1.dp.toPx(), fillTop),
                size = Size(barWidth - 2.dp.toPx(), fillH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )

            // Subtle BMW tick marks on left side of gauge tube
            val ticks = listOf(0.02f, 0.25f, 0.5f, 0.75f, 0.98f)
            ticks.forEach { frac ->
                val y = size.height * frac
                drawLine(
                    color = Color.White.copy(alpha = if (frac == 0.02f || frac == 0.98f) 0.55f else 0.24f),
                    start = Offset(barLeft - 5.dp.toPx(), y),
                    end = Offset(barLeft - 1.5.dp.toPx(), y),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }

        Text(
            text = "min",
            color = F10Muted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.4.sp
        )
    }
}

/**
 * Signature BMW F10 iDrive NBT "Service required" vertical list
 * featuring neon green OK / amber ⚠ / red ! status marks and crimson gradient active highlight bar.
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
        // Section header strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E1218))
                .padding(horizontal = 14.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ТРЕБУЕМОЕ ОБСЛУЖИВАНИЕ",
                color = F10Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.0.sp
            )
            Text(
                text = if (alertCount == 0) "ВСЕ СИСТЕМЫ OK" else "ВНИМАНИЕ: $alertCount",
                color = if (alertCount == 0) F10Green else F10Amber,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp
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
            contentPadding = PaddingValues(bottom = 10.dp)
        ) {
            items(
                items = ServicePartType.entries,
                key = { it.id }
            ) { part ->
                val rec = records[part] ?: ServiceRecord(part)
                val (state, _) = evaluateHealth(rec, currentOdometerKm)
                val isSelected = part == selectedPart

                BmwServiceListRow(
                    part = part,
                    record = rec,
                    state = state,
                    currentOdometerKm = currentOdometerKm,
                    selected = isSelected,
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
        remKm != null && remKm > 0 -> "${formatKm(remKm)} км"
        remKm != null && remKm <= 0 -> "${formatKm(remKm)} км"
        record.nextChangeMileageKm > 0 -> "до ${formatKm(record.nextChangeMileageKm)}"
        record.lastChangedDate != "Не указано" -> record.lastChangedDate
        else -> "—"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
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
        // Signature BMW F10 glowing top & bottom hairline borders on active row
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
            // Left bright accent bar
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
                    .padding(horizontal = 14.dp)
                    .height(0.6.dp)
                    .background(F10Divider)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left BMW F10 Status Mark: OK (neon green) / Warning triangle (amber/red) / —
            Box(
                modifier = Modifier.width(34.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                when (state) {
                    HealthState.OK -> Text(
                        text = "OK",
                        color = if (selected) Color(0xFF7BFF8F) else F10Green,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.3.sp
                    )
                    HealthState.SOON -> Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Скоро ТО",
                        tint = F10Amber,
                        modifier = Modifier.size(17.dp)
                    )
                    HealthState.OVERDUE -> Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Просрочено",
                        tint = if (selected) Color(0xFFFFD4CE) else F10Red,
                        modifier = Modifier.size(17.dp)
                    )
                    HealthState.UNKNOWN -> Text(
                        text = "—",
                        color = if (selected) Color.White.copy(alpha = 0.7f) else F10Muted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Center: Part Title + compact subtitle
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = part.title,
                    color = if (selected) Color.White else F10Text,
                    fontSize = 14.sp,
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
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right: Remaining km / due readout + quick edit icon when selected
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = rightLabel,
                    color = when {
                        remKm != null && remKm <= 0 -> if (selected) Color(0xFFFFE4E0) else F10Red
                        selected -> Color.White
                        else -> F10Muted
                    },
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable(onClick = onEditClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Редактировать",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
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
            .padding(horizontal = 14.dp, vertical = 10.dp),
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

    val cardShape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(cardShape)
            .background(F10Panel)
            .border(1.dp, F10CrimsonBright.copy(alpha = 0.45f), cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    fontSize = 18.sp,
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
            shape = RoundedCornerShape(12.dp),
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
                shape = RoundedCornerShape(12.dp),
                colors = f10FieldColors(),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = nextMileage,
                onValueChange = { nextMileage = it.filter { c -> c.isDigit() } },
                label = { Text("След. ТО (км)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = f10FieldColors(),
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Заметки (масло 5W-30, бренд, артикул)") },
            maxLines = 2,
            shape = RoundedCornerShape(12.dp),
            colors = f10FieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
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
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = F10CrimsonBright,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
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
