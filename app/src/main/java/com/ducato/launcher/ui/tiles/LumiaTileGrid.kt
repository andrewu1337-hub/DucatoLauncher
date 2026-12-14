package com.ducato.launcher.ui.tiles

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.graphics.drawable.Drawable
import androidx.compose.foundation.*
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import com.ducato.launcher.model.MetroTile
import com.ducato.launcher.model.TileSize

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LumiaTileGrid(
    tiles: List<MetroTile>,
    appIcons: Map<String, Drawable>,
    tileOpacity: Float,
    blurEnabled: Boolean,
    appWidgetHost: AppWidgetHost,
    appWidgetManager: AppWidgetManager,
    onTileClick: (MetroTile) -> Unit,
    onTileLongClick: (MetroTile) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    Box(
        modifier = modifier
            .verticalScroll(scrollState)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        LumiaBinPackLayout(tiles = tiles, gapDp = 10) {
            tiles.forEach { tile ->
                key(tile.id) {
                    val accentColor = Color(tile.colorHex)
                    val shape = RoundedCornerShape(18.dp)
                    val surfaceAlpha = (tileOpacity * 0.92f).coerceIn(0.28f, 0.95f)

                    // Tesla / Rivian frosted dark glass card with subtle accent aura
                    val bgBrush = if (blurEnabled) {
                        Brush.linearGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.22f * tileOpacity),
                                Color(0xFF131924).copy(alpha = surfaceAlpha),
                                Color(0xFF0C1018).copy(alpha = surfaceAlpha)
                            )
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF18202E).copy(alpha = surfaceAlpha),
                                Color(0xFF101520).copy(alpha = surfaceAlpha)
                            )
                        )
                    }

                    val borderBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (blurEnabled) 0.18f else 0.10f),
                            accentColor.copy(alpha = 0.16f),
                            Color.White.copy(alpha = 0.04f)
                        )
                    )

                    Box(
                        modifier = Modifier
                            .clip(shape)
                            .background(bgBrush)
                            .border(1.dp, borderBrush, shape)
                            .combinedClickable(
                                onClick = { if (!tile.isWidget) onTileClick(tile) },
                                onLongClick = { onTileLongClick(tile) }
                            )
                    ) {
                        if (tile.isWidget && tile.appWidgetId != -1) {
                            val info = remember(tile.appWidgetId) {
                                appWidgetManager.getAppWidgetInfo(tile.appWidgetId)
                            }
                            if (info != null) {
                                AndroidView(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .padding(6.dp),
                                    factory = { ctx ->
                                        appWidgetHost.createView(ctx, tile.appWidgetId, info).apply {
                                            setAppWidget(tile.appWidgetId, info)
                                        }
                                    }
                                )
                            }
                        } else {
                            // Subtle accent indicator dot in top-right on medium/wide cards
                            if (tile.size != TileSize.SMALL) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(12.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = 0.85f))
                                )
                            }

                            when (tile.size) {
                                TileSize.WIDE -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        TileIconBadge(
                                            tile = tile,
                                            drawable = appIcons[tile.packageName],
                                            accentColor = accentColor,
                                            badgeSize = 52.dp,
                                            iconSize = 36.dp
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = tile.customLabel,
                                                color = Color(0xFFF8FAFC),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Нажмите для запуска",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                TileSize.MEDIUM -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(12.dp)
                                    ) {
                                        Box(modifier = Modifier.align(Alignment.TopStart)) {
                                            TileIconBadge(
                                                tile = tile,
                                                drawable = appIcons[tile.packageName],
                                                accentColor = accentColor,
                                                badgeSize = 46.dp,
                                                iconSize = 32.dp
                                            )
                                        }
                                        Text(
                                            text = tile.customLabel,
                                            color = Color(0xFFF1F5F9),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.align(Alignment.BottomStart)
                                        )
                                    }
                                }

                                TileSize.SMALL -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        TileIconBadge(
                                            tile = tile,
                                            drawable = appIcons[tile.packageName],
                                            accentColor = accentColor,
                                            badgeSize = 38.dp,
                                            iconSize = 26.dp
                                        )
                                        if (tile.customLabel.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = tile.customLabel,
                                                color = Color(0xFFE2E8F0),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TileIconBadge(
    tile: MetroTile,
    drawable: Drawable?,
    accentColor: Color,
    badgeSize: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp
) {
    val badgeShape = RoundedCornerShape(13.dp)
    Box(
        modifier = Modifier
            .size(badgeSize)
            .clip(badgeShape)
            .background(Color(0xFF0A0E15).copy(alpha = 0.65f))
            .border(1.dp, accentColor.copy(alpha = 0.25f), badgeShape),
        contentAlignment = Alignment.Center
    ) {
        if (tile.customIconUri != null) {
            AsyncImage(
                model = tile.customIconUri,
                contentDescription = tile.customLabel,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(badgeSize)
                    .clip(badgeShape)
            )
        } else if (drawable != null) {
            val bmp = remember(tile.packageName) {
                drawable.toBitmap(96, 96).asImageBitmap()
            }
            Image(
                bitmap = bmp,
                contentDescription = tile.customLabel,
                modifier = Modifier
                    .size(iconSize)
                    .clip(RoundedCornerShape(8.dp))
            )
        } else {
            Icon(
                Icons.Default.Apps,
                contentDescription = null,
                tint = Color(0xFFE2E8F0),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
private fun LumiaBinPackLayout(
    tiles: List<MetroTile>,
    gapDp: Int,
    content: @Composable () -> Unit
) {
    Layout(content = content) { measurables, constraints ->
        val cols = 4
        val gapPx = gapDp.dp.roundToPx()
        val cellPx = ((constraints.maxWidth - gapPx * (cols - 1)) / cols).coerceAtLeast(1)

        val grid = mutableListOf<BooleanArray>()
        fun ensureRows(count: Int) {
            while (grid.size < count) grid.add(BooleanArray(cols))
        }
        fun canPlace(r: Int, c: Int, w: Int, h: Int): Boolean {
            if (c + w > cols) return false
            ensureRows(r + h)
            for (rr in r until r + h) for (cc in c until c + w) if (grid[rr][cc]) return false
            return true
        }
        fun place(r: Int, c: Int, w: Int, h: Int) {
            ensureRows(r + h)
            for (rr in r until r + h) for (cc in c until c + w) grid[rr][cc] = true
        }

        val coords = mutableListOf<Pair<Int, Int>>()
        val placeables = measurables.mapIndexed { idx, measurable ->
            val t = tiles[idx]
            val w = t.size.colSpan.coerceAtMost(cols)
            val h = t.size.rowSpan
            var foundR = 0
            var foundC = 0
            loop@ for (r in 0..300) {
                for (c in 0 until cols) {
                    if (canPlace(r, c, w, h)) {
                        foundR = r; foundC = c
                        place(r, c, w, h)
                        break@loop
                    }
                }
            }
            coords.add(foundR to foundC)
            val widthPx = w * cellPx + (w - 1) * gapPx
            val heightPx = h * cellPx + (h - 1) * gapPx
            measurable.measure(Constraints.fixed(widthPx, heightPx))
        }

        val totalRows = grid.size.coerceAtLeast(1)
        val totalHeight = totalRows * cellPx + (totalRows - 1) * gapPx
        layout(constraints.maxWidth, totalHeight) {
            placeables.forEachIndexed { idx, p ->
                val (r, c) = coords[idx]
                p.placeRelative(x = c * (cellPx + gapPx), y = r * (cellPx + gapPx))
            }
        }
    }
}

@Composable
fun TileEditorDialog(
    tile: MetroTile,
    onDismiss: () -> Unit,
    onSave: (MetroTile) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onPickCustomIcon: () -> Unit,
    onDelete: () -> Unit
) {
    var label by remember(tile.id) { mutableStateOf(tile.customLabel) }
    var size by remember(tile.id) { mutableStateOf(tile.size) }
    var colorHex by remember(tile.id) { mutableStateOf(tile.colorHex) }

    // Modern Tesla / Rivian automotive accent palette
    val colors = listOf(
        0xFF38BDF8L, 0xFF10B981L, 0xFFF59E0BL, 0xFF6366F1L,
        0xFF14B8A6L, 0xFFEC4899L, 0xFFEF4444L, 0xFF94A3B8L, 0xFF475569L
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = Color(0xFF0E131D),
        titleContentColor = Color(0xFFF8FAFC),
        textContentColor = Color(0xFFCBD5E1),
        title = { Text("Настройка карточки", fontWeight = FontWeight.SemiBold, fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!tile.isWidget) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Название") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("Размер", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF94A3B8))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TileSize.entries.forEach { option ->
                        FilterChip(
                            selected = size == option,
                            onClick = { size = option },
                            shape = RoundedCornerShape(12.dp),
                            label = { Text(option.label.substringBefore(" "), fontSize = 12.sp) }
                        )
                    }
                }
                Text("Акцент свечения", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF94A3B8))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    colors.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(
                                    if (colorHex == hex) Modifier.border(2.5.dp, Color.White, CircleShape)
                                    else Modifier.border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!tile.isWidget) {
                        OutlinedButton(
                            onClick = onPickCustomIcon,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Своя иконка", fontSize = 12.sp)
                        }
                    }
                    IconButton(onClick = onMoveUp) { Icon(Icons.Default.ArrowUpward, "Выше", tint = Color(0xFFE2E8F0)) }
                    IconButton(onClick = onMoveDown) { Icon(Icons.Default.ArrowDownward, "Ниже", tint = Color(0xFFE2E8F0)) }
                    IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Удалить", tint = Color(0xFFEF4444)) }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(tile.copy(customLabel = label, size = size, colorHex = colorHex)) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color(0xFF070A10))
            ) {
                Text("Сохранить", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена", color = Color(0xFF94A3B8)) }
        }
    )
}
