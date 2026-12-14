package com.ducato.launcher.ui.service

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ducato.launcher.R
import com.ducato.launcher.model.ServicePartType
import com.ducato.launcher.model.ServiceRecord

private val BmwBg = Color(0xFF0B0D10)
private val BmwCard = Color(0xFF14181F)
private val BmwSurface = Color(0xFF1C222B)
private val BmwAmber = Color(0xFFE8A838)
private val BmwGreen = Color(0xFF22C55E)
private val BmwRed = Color(0xFFEF4444)
private val BmwText = Color(0xFFF3F4F6)
private val BmwMuted = Color(0xFF8B949E)

private enum class HealthState(val label: String, val color: Color) {
    OK("OK", Color(0xFF22C55E)),
    SOON("СКОРО ТО", Color(0xFFE8A838)),
    OVERDUE("ЗАМЕНА", Color(0xFFEF4444)),
    UNKNOWN("НЕ ЗАДАНО", Color(0xFF64748B))
}

private fun evaluateHealth(rec: ServiceRecord, currentOdoKm: Int): Pair<HealthState, Float> {
    if (rec.nextChangeMileageKm <= 0) return HealthState.UNKNOWN to 0f
    if (currentOdoKm <= 0) return HealthState.OK to 0.78f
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

// Exact normalized (x, y) pin coordinates matched directly to R.drawable.ducato_xray_studio!
private fun xrayPinsFor(part: ServicePartType): List<Pair<Float, Float>> = when (part) {
    ServicePartType.ENGINE_OIL -> listOf(0.715f to 0.745f)
    ServicePartType.TIMING_BELT -> listOf(0.695f to 0.705f)
    ServicePartType.COOLANT -> listOf(0.790f to 0.600f)
    ServicePartType.GEARBOX_OIL -> listOf(0.665f to 0.760f)
    ServicePartType.POWER_STEERING -> listOf(0.655f to 0.675f)
    ServicePartType.SHOCKS -> listOf(0.620f to 0.710f, 0.245f to 0.545f)
    ServicePartType.SPRINGS -> listOf(0.625f to 0.630f, 0.770f to 0.575f)
    ServicePartType.LIGHTS -> listOf(0.705f to 0.600f)
    ServicePartType.TECH_INSPECTION -> listOf(0.500f to 0.500f)
}

/**
 * Full-screen BMW F10 iDrive / Rivian Vehicle Maintenance & X-Ray Cutaway Screen.
 * Zero WebGL lag — uses crisp high-res studio X-Ray image with animated target hotspots,
 * live odometer tracking, color-coded health progress bars, and clean inline editing.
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
    var editingRecord by remember { mutableStateOf(false) }
    var editingOdometer by remember { mutableStateOf(false) }

    val currentRecord = records[selectedPart] ?: ServiceRecord(selectedPart)
    val (healthState, healthProgress) = evaluateHealth(currentRecord, currentOdometerKm)
    val partAccent = Color(selectedPart.highlightColorHex)

    // Smooth pulsing animation for active X-Ray component hotspot
    val infinite = rememberInfiniteTransition(label = "xrayPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BmwBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header Bar (BMW F10 / Rivian style)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(BmwCard)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = BmwText, modifier = Modifier.size(18.dp))
                }
                Column {
                    Text("СЕРВИС И ТО", color = BmwText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
                    Text("FIAT DUCATO L4H2 • X-RAY", color = BmwMuted, fontSize = 10.sp, letterSpacing = 1.2.sp)
                }
            }

            // Tappable Odometer Pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(BmwCard)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                    .clickable { editingOdometer = !editingOdometer }
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (currentOdometerKm > 0) "$currentOdometerKm км" else "Пробег",
                    color = if (currentOdometerKm > 0) BmwText else BmwAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(Icons.Default.Edit, null, tint = BmwAmber, modifier = Modifier.size(13.dp))
            }
        }

        // Optional inline odometer input bar
        if (editingOdometer) {
            var odoInput by remember(currentOdometerKm) {
                mutableStateOf(if (currentOdometerKm > 0) currentOdometerKm.toString() else "")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(BmwCard)
                    .border(1.dp, BmwAmber.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = odoInput,
                    onValueChange = { odoInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Текущий пробег (км)", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onUpdateOdometer(odoInput.toIntOrNull() ?: 0)
                        editingOdometer = false
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BmwAmber, contentColor = BmwBg)
                ) { Text("ОК", fontWeight = FontWeight.Bold) }
            }
        }

        // BMW F10 iDrive Technical X-Ray Cutaway Visual with Animated Glowing Component Pins
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(BmwBg)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ducato_xray_studio),
                contentDescription = "Ducato X-Ray",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Soft vignette top/bottom blend into #0B0D10
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to BmwBg.copy(alpha = 0.6f),
                            0.14f to Color.Transparent,
                            0.84f to Color.Transparent,
                            1f to BmwBg
                        )
                    )
            )

            // Animated BMW iDrive target hotspots over the exact selected component
            val pins = xrayPinsFor(selectedPart)
            Canvas(modifier = Modifier.fillMaxSize()) {
                pins.forEach { (fx, fy) ->
                    val center = Offset(size.width * fx, size.height * fy)
                    val outerR = size.minDimension * (0.085f + 0.055f * pulse)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                partAccent.copy(alpha = 0.55f * pulse),
                                partAccent.copy(alpha = 0.16f * pulse),
                                Color.Transparent
                            ),
                            center = center,
                            radius = outerR
                        ),
                        radius = outerR,
                        center = center
                    )
                    drawCircle(
                        color = partAccent.copy(alpha = 0.90f),
                        radius = 7.dp.toPx(),
                        center = center
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.dp.toPx(),
                        center = center
                    )
                }
            }

            // Floating active part badge in bottom-left of X-Ray viewport
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xCC14181F))
                    .border(1.dp, partAccent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(partAccent))
                Text(selectedPart.title, color = BmwText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Scrollable BMW F10 Service Selector Strip (clean pills with live green/amber/red status dots)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ServicePartType.entries.forEach { part ->
                val rec = records[part] ?: ServiceRecord(part)
                val (st, _) = evaluateHealth(rec, currentOdometerKm)
                val selected = part == selectedPart
                val pillShape = RoundedCornerShape(14.dp)

                Row(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(if (selected) BmwAmber else BmwCard)
                        .border(
                            1.dp,
                            if (selected) BmwAmber else Color.White.copy(alpha = 0.07f),
                            pillShape
                        )
                        .clickable {
                            selectedPart = part
                            editingRecord = false
                        }
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (selected) BmwBg else st.color)
                    )
                    Text(
                        text = part.title,
                        color = if (selected) BmwBg else BmwText,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        // Main Detail Card or Clean Inline Editor (BMW F10 Vehicle Status Style)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!editingRecord) {
                val cardShape = RoundedCornerShape(22.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(BmwCard)
                        .border(1.dp, Color.White.copy(alpha = 0.07f), cardShape)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header row: Part title + BMW Status Pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(selectedPart.title, color = BmwText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            if (selectedPart.defaultIntervalKm > 0) {
                                Text("Регламент: каждые ${selectedPart.defaultIntervalKm} км", color = BmwMuted, fontSize = 11.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(healthState.color.copy(alpha = 0.16f))
                                .border(1.dp, healthState.color.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(healthState.label, color = healthState.color, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                        }
                    }

                    // BMW iDrive Resource Progress Bar
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val remKm = if (currentRecord.nextChangeMileageKm > 0 && currentOdometerKm > 0) {
                            currentRecord.nextChangeMileageKm - currentOdometerKm
                        } else null

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Остаточный ресурс", color = BmwMuted, fontSize = 11.sp)
                            Text(
                                text = when {
                                    remKm == null -> "Укажите пробег и след. ТО"
                                    remKm > 0 -> "осталось $remKm км"
                                    else -> "просрочено на ${-remKm} км"
                                },
                                color = if (remKm != null && remKm <= 0) BmwRed else BmwText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(BmwSurface)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(healthProgress.coerceIn(0.03f, 1f))
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(healthState.color)
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                    // Two clean metric tiles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BmwMetricBox(
                            title = "ПОСЛЕДНЯЯ ЗАМЕНА",
                            primary = currentRecord.lastChangedDate,
                            secondary = if (currentRecord.lastChangedMileageKm > 0) "${currentRecord.lastChangedMileageKm} км" else "пробег не указан",
                            modifier = Modifier.weight(1f)
                        )
                        BmwMetricBox(
                            title = "СЛЕДУЮЩЕЕ ТО",
                            primary = if (currentRecord.nextChangeMileageKm > 0) "${currentRecord.nextChangeMileageKm} км" else "Не задано",
                            secondary = if (selectedPart.defaultIntervalKm > 0) "интервал ${selectedPart.defaultIntervalKm} км" else "по состоянию",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (currentRecord.notes.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(BmwSurface)
                                .padding(12.dp)
                        ) {
                            Text("ЗАМЕТКИ", color = BmwMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Spacer(Modifier.height(3.dp))
                            Text(currentRecord.notes, color = BmwText, fontSize = 13.sp)
                        }
                    }

                    Button(
                        onClick = { editingRecord = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BmwAmber, contentColor = BmwBg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Записать / изменить ТО", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                }
            } else {
                // Clean Full-Width Inline Editor Card (replaces cramped ugly AlertDialog!)
                var date by remember(selectedPart) {
                    mutableStateOf(if (currentRecord.lastChangedDate == "Не указано") "" else currentRecord.lastChangedDate)
                }
                var mileage by remember(selectedPart) {
                    mutableStateOf(
                        when {
                            currentRecord.lastChangedMileageKm > 0 -> currentRecord.lastChangedMileageKm.toString()
                            currentOdometerKm > 0 -> currentOdometerKm.toString()
                            else -> ""
                        }
                    )
                }
                var nextMileage by remember(selectedPart) {
                    mutableStateOf(if (currentRecord.nextChangeMileageKm > 0) currentRecord.nextChangeMileageKm.toString() else "")
                }
                var notes by remember(selectedPart) { mutableStateOf(currentRecord.notes) }

                val cardShape = RoundedCornerShape(22.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(BmwCard)
                        .border(1.dp, BmwAmber.copy(alpha = 0.35f), cardShape)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Запись ТО • ${selectedPart.title}", color = BmwText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)

                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text("Дата замены (напр. 14.12.2026)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = mileage,
                            onValueChange = { v ->
                                mileage = v.filter { it.isDigit() }
                                val km = mileage.toIntOrNull()
                                if (km != null && selectedPart.defaultIntervalKm > 0 && nextMileage.isBlank()) {
                                    nextMileage = (km + selectedPart.defaultIntervalKm).toString()
                                }
                            },
                            label = { Text("Пробег (км)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = nextMileage,
                            onValueChange = { nextMileage = it.filter { c -> c.isDigit() } },
                            label = { Text("След. ТО (км)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Заметки (масло, бренд, артикул)") },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { editingRecord = false },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(46.dp)
                        ) { Text("Отмена", color = BmwMuted) }

                        Button(
                            onClick = {
                                onUpdateRecord(
                                    ServiceRecord(
                                        part = selectedPart,
                                        lastChangedDate = date.ifBlank { "Не указано" },
                                        lastChangedMileageKm = mileage.toIntOrNull() ?: 0,
                                        nextChangeMileageKm = nextMileage.toIntOrNull() ?: 0,
                                        notes = notes.trim()
                                    )
                                )
                                editingRecord = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BmwAmber, contentColor = BmwBg),
                            modifier = Modifier.weight(1f).height(46.dp)
                        ) { Text("Сохранить", fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun BmwMetricBox(
    title: String,
    primary: String,
    secondary: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(BmwSurface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(title, color = BmwMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
        Text(primary, color = BmwText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(secondary, color = BmwMuted, fontSize = 11.sp)
    }
}
