package com.ducato.launcher.ui.service

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ducato.launcher.model.ServicePartType
import com.ducato.launcher.model.ServiceRecord

@Composable
fun ServiceXRayPanel(
    records: Map<ServicePartType, ServiceRecord>,
    selectedPart: ServicePartType?,
    onSelectPart: (ServicePartType) -> Unit,
    onUpdateRecord: (ServiceRecord) -> Unit,
    onCloseXRay: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingPart by remember { mutableStateOf<ServicePartType?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "СЕРВИС И ТО",
                    color = Color(0xFFF3F4F6),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    letterSpacing = 1.4.sp
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFE8A838).copy(alpha = 0.16f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text("X-RAY", color = Color(0xFFE8A838), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF161B23))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                    .clickable(onClick = onCloseXRay),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = Color(0xFFE5E7EB), modifier = Modifier.size(17.dp))
            }
        }
        Spacer(Modifier.height(10.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ServicePartType.entries) { part ->
                val rec = records[part] ?: ServiceRecord(part)
                val isSelected = selectedPart == part
                val accent = Color(part.highlightColorHex)
                val cardShape = RoundedCornerShape(16.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(if (isSelected) accent.copy(alpha = 0.12f) else Color(0xFF14181F))
                        .border(
                            width = 1.dp,
                            color = if (isSelected) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.06f),
                            shape = cardShape
                        )
                        .clickable { onSelectPart(part) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (part == ServicePartType.TIMING_BELT) Color(0xFF475569) else accent)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(part.title, color = Color(0xFFF3F4F6), fontWeight = FontWeight.Medium, fontSize = 14.sp)
                        val kmText = if (rec.lastChangedMileageKm > 0) "${rec.lastChangedMileageKm} км" else "пробег не указан"
                        val nextText = if (rec.nextChangeMileageKm > 0) " → ${rec.nextChangeMileageKm} км" else ""
                        Text("${rec.lastChangedDate} • $kmText$nextText", color = Color(0xFF8B949E), fontSize = 11.sp)
                        if (rec.notes.isNotBlank()) {
                            Text(rec.notes, color = Color(0xFFD1D5DB), fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .clickable {
                                onSelectPart(part)
                                editingPart = part
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Редактировать", tint = Color(0xFFE8A838), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }

    editingPart?.let { part ->
        val current = records[part] ?: ServiceRecord(part)
        var date by remember(part) { mutableStateOf(if (current.lastChangedDate == "Не указано") "" else current.lastChangedDate) }
        var mileage by remember(part) { mutableStateOf(if (current.lastChangedMileageKm == 0) "" else current.lastChangedMileageKm.toString()) }
        var nextMileage by remember(part) { mutableStateOf(if (current.nextChangeMileageKm == 0) "" else current.nextChangeMileageKm.toString()) }
        var notes by remember(part) { mutableStateOf(current.notes) }

        AlertDialog(
            onDismissRequest = { editingPart = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = Color(0xFF14181F),
            titleContentColor = Color(0xFFF3F4F6),
            title = { Text(part.title, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = date, onValueChange = { date = it },
                        label = { Text("Дата замены (напр. 14.12.2026)") },
                        singleLine = true, shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = mileage,
                        onValueChange = { v ->
                            mileage = v.filter { it.isDigit() }
                            val km = mileage.toIntOrNull()
                            if (km != null && part.defaultIntervalKm > 0 && nextMileage.isBlank()) {
                                nextMileage = (km + part.defaultIntervalKm).toString()
                            }
                        },
                        label = { Text("Пробег при замене (км)") },
                        singleLine = true, shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = nextMileage, onValueChange = { nextMileage = it.filter { c -> c.isDigit() } },
                        label = { Text("Следующая замена (км)") },
                        singleLine = true, shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = notes, onValueChange = { notes = it },
                        label = { Text("Заметки (масло, артикул)") },
                        maxLines = 2, shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateRecord(
                            ServiceRecord(
                                part = part,
                                lastChangedDate = date.ifBlank { "Не указано" },
                                lastChangedMileageKm = mileage.toIntOrNull() ?: 0,
                                nextChangeMileageKm = nextMileage.toIntOrNull() ?: 0,
                                notes = notes.trim()
                            )
                        )
                        editingPart = null
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE8A838), contentColor = Color(0xFF0B0D10))
                ) { Text("Сохранить", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { editingPart = null }) { Text("Отмена", color = Color(0xFF8B949E)) } }
        )
    }
}
