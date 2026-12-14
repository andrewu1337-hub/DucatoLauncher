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
import androidx.compose.ui.unit.Dp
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
    if (tiles.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Откройте настройки, чтобы добавить приложения",
                color = Color(0xFF586069),
                fontSize = 13.sp
            )
        }
        return
    }

    val scrollState = rememberScrollState()
    Box(
        modifier = modifier
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        LumiaBinPackLayout(tiles = tiles, gapDp = 11) {
            tiles.forEach { tile ->
                key(tile.id) {
                    val accentColor = Color(tile.colorHex)
                    val shape = RoundedCornerShape(20.dp)
                    val surfaceAlpha = (tileOpacity * 0.94f).coerceIn(0.24f, 0.96f)

                    // Authentic Rivian matte charcoal surface with subtle refined tint
                    val bgBrush = if (blurEnabled) {
                        Brush.linearGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.14f * tileOpacity),
                                Color(0xFF151920).copy(alpha = surfaceAlpha),
                                Color(0xFF11141A).copy(alpha = surfaceAlpha)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF171C24).copy(alpha = surfaceAlpha),
                                Color(0xFF12161D).copy(alpha = surfaceAlpha)
                            )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(shape)
                            .background(bgBrush)
                            .border(1.dp, Color.White.copy(alpha = 0.07f), shape)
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
                            when (tile.size) {
                                TileSize.WIDE -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 18.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        // Subtle Rivian accent pillar
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .height(26.dp)
                                                .clip(CircleShape)
                                                .background(accentColor.copy(alpha = 0.85f))
                                        )
                                        TileIconBadge(
                                            tile = tile,
                                            drawable = appIcons[tile.packageName],
                                            badgeSize = 50.dp,
                                            iconSize = 36.dp
                                        )
                                        Text(
                                            text = tile.customLabel,
                                            color = Color(0xFFF3F4F6),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                TileSize.MEDIUM -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(14.dp)
                                    ) {
                                        Box(modifier = Modifier.align(Alignment.TopStart)) {
                                            TileIconBadge(
                                                tile = tile,
                                                drawable = appIcons[tile.packageName],
                                                badgeSize = 46.dp,
                                                iconSize = 34.dp
                                            )
                                        }
                                        Text(
                                            text = tile.customLabel,
                                            color = Color(0xFFE5E7EB),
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
                                            badgeSize = 40.dp,
                                            iconSize = 28.dp
                                        )
                                        if (tile.customLabel.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = tile.customLabel,
                                                color = Color(0xFFD1D5DB),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Normal,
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
    badgeSize: Dp,
    iconSize: Dp
) {
    val badgeShape = RoundedCornerShape(13.dp)
    Box(
        modifier = Modifier
            .size(badgeSize)
            .clip(badgeShape)
            .background(Color(0xFF0B0D10).copy(alpha = 0.55f)),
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
                tint = Color(0xFFE5E7EB),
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

    // Refined Rivian muted automotive palette
    val colors = listOf(
        0xFFE8A838L, 0xFF34D399L, 0xFF60A5FAL, 0xFF818CF8L,
        0xFFF97316L, 0xFFEF4444L, 0xFF2DD4BFL, 0xFF94A3B8L, 0xFF475569L
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = Color(0xFF14181F),
        titleContentColor = Color(0xFFF3F4F6),
        textContentColor = Color(0xFFD1D5DB),
        title = { Text("Плитка", fontWeight = FontWeight.SemiBold, fontSize = 18.sp) },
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
                Text("Размер", fontSize = 12.sp, color = Color(0xFF8B949E))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TileSize.entries.forEach { option ->
                        val selected = size == option
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color(0xFFE8A838) else Color(0xFF1E242E))
                                .clickable { size = option }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = option.label.substringBefore(" "),
                                color = if (selected) Color(0xFF0B0D10) else Color(0xFFE5E7EB),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Text("Оттенок", fontSize = 12.sp, color = Color(0xFF8B949E))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    colors.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(
                                    if (colorHex == hex) Modifier.border(2.5.dp, Color.White, CircleShape)
                                    else Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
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
                            Text("Иконка", fontSize = 12.sp, color = Color(0xFFE5E7EB))
                        }
                    }
                    IconButton(onClick = onMoveUp) { Icon(Icons.Default.ArrowUpward, "Выше", tint = Color(0xFFE5E7EB)) }
                    IconButton(onClick = onMoveDown) { Icon(Icons.Default.ArrowDownward, "Ниже", tint = Color(0xFFE5E7EB)) }
                    IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Удалить", tint = Color(0xFFEF4444)) }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(tile.copy(customLabel = label, size = size, colorHex = colorHex)) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE8A838), contentColor = Color(0xFF0B0D10))
            ) {
                Text("Сохранить", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена", color = Color(0xFF8B949E)) }
        }
    )
}
