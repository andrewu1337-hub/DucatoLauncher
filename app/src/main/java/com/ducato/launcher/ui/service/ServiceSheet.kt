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
            .background(Color(0xE60B0F17), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Журнал ТО • X-Ray скелет", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Нажми на узел — он подсветится на 3D-модели", color = Color(0xFF94A3B8), fontSize = 11.sp)
            }
            IconButton(onClick = onCloseXRay) {
                Icon(Icons.Default.Close, contentDescription = "Закрыть ТО", tint = Color.White)
            }
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ServicePartType.entries) { part ->
                val rec = records[part] ?: ServiceRecord(part)
                val isSelected = selectedPart == part
                val accent = Color(part.highlightColorHex)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) accent.copy(alpha = 0.16f) else Color(0xFF141A26))
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) accent else Color.White.copy(alpha = 0.07f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectPart(part) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (part == ServicePartType.TIMING_BELT) Color(0xFF0F172A) else accent)
                            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(part.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        val kmText = if (rec.lastChangedMileageKm > 0) "${rec.lastChangedMileageKm} км" else "пробег не указан"
                        val nextText = if (rec.nextChangeMileageKm > 0) " → след. ${rec.nextChangeMileageKm} км" else ""
                        Text("${rec.lastChangedDate} • $kmText$nextText", color = Color(0xFF94A3B8), fontSize = 12.sp)
                        if (rec.notes.isNotBlank()) {
                            Text(rec.notes, color = Color(0xFFCBD5E1), fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    IconButton(onClick = {
                        onSelectPart(part)
                        editingPart = part
                    }) {
                        Icon(Icons.Default.Edit, contentDescription = "Редактировать", tint = Color(0xFF38BDF8))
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
            containerColor = Color(0xFF121620),
            titleContentColor = Color.White,
            title = { Text(part.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = date, onValueChange = { date = it },
                        label = { Text("Дата замены (напр. 12.12.2026)") }, singleLine = true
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
                        label = { Text("Пробег при замене (км)") }, singleLine = true
                    )
                    OutlinedTextField(
                        value = nextMileage, onValueChange = { nextMileage = it.filter { c -> c.isDigit() } },
                        label = { Text("Следующая замена (км)") }, singleLine = true
                    )
                    OutlinedTextField(
                        value = notes, onValueChange = { notes = it },
                        label = { Text("Заметки (бренд масла, артикул и т.д.)") }, maxLines = 2
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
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
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editingPart = null }) { Text("Отмена") } }
        )
    }
}
