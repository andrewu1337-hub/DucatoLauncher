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
import androidx.compose.ui.draw.blur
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
    Box(modifier = modifier.verticalScroll(scrollState).padding(horizontal = 10.dp, vertical = 6.dp)) {
        LumiaBinPackLayout(tiles = tiles, gapDp = 7) {
            tiles.forEach { tile ->
                key(tile.id) {
                val baseColor = Color(tile.colorHex)
                val shape = RoundedCornerShape(4.dp)

                Box(
                    modifier = Modifier
                        .clip(shape)
                        .combinedClickable(
                            onClick = { if (!tile.isWidget) onTileClick(tile) },
                            onLongClick = { onTileLongClick(tile) }
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .then(if (blurEnabled) Modifier.blur(12.dp) else Modifier)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        baseColor.copy(alpha = tileOpacity),
                                        baseColor.copy(alpha = (tileOpacity * 0.72f).coerceAtLeast(0.1f))
                                    )
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .border(1.dp, Color.White.copy(alpha = if (blurEnabled) 0.18f else 0.08f), shape)
                    )

                    if (tile.isWidget && tile.appWidgetId != -1) {
                        val info = remember(tile.appWidgetId) {
                            appWidgetManager.getAppWidgetInfo(tile.appWidgetId)
                        }
                        if (info != null) {
                            AndroidView(
                                modifier = Modifier.matchParentSize().padding(4.dp),
                                factory = { ctx ->
                                    appWidgetHost.createView(ctx, tile.appWidgetId, info).apply {
                                        setAppWidget(tile.appWidgetId, info)
                                    }
                                }
                            )
                        }
                    } else {
                        val iconSize = when (tile.size) {
                            TileSize.SMALL -> 32.dp
                            TileSize.MEDIUM -> 46.dp
                            TileSize.WIDE -> 48.dp
                        }
                        Box(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                            Box(modifier = Modifier.align(Alignment.Center)) {
                                if (tile.customIconUri != null) {
                                    AsyncImage(
                                        model = tile.customIconUri,
                                        contentDescription = tile.customLabel,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(iconSize).clip(RoundedCornerShape(6.dp))
                                    )
                                } else {
                                    val drawable = appIcons[tile.packageName]
                                    if (drawable != null) {
                                        val bmp = remember(tile.packageName) {
                                            drawable.toBitmap(96, 96).asImageBitmap()
                                        }
                                        Image(
                                            bitmap = bmp,
                                            contentDescription = tile.customLabel,
                                            modifier = Modifier.size(iconSize)
                                        )
                                    } else {
                                        Icon(Icons.Default.Apps, null, tint = Color.White, modifier = Modifier.size(iconSize))
                                    }
                                }
                            }
                            if (tile.size != TileSize.SMALL || tile.customLabel.isNotBlank()) {
                                Text(
                                    text = tile.customLabel,
                                    color = Color.White,
                                    fontSize = if (tile.size == TileSize.SMALL) 10.sp else 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.align(Alignment.BottomStart)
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
            loop@ for (r in 0..200) {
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

    val colors = listOf(
        0xFF0078D7L, 0xFF00B7C3L, 0xFF107C10L, 0xFFD83B01L,
        0xFFE81123L, 0xFFE3008CL, 0xFF5C2D91L, 0xFF1F2937L, 0xFF0F172AL
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF121620),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFCBD5E1),
        title = { Text("Настройка плитки", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!tile.isWidget) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Текст под плиткой") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("Размер", fontSize = 13.sp, color = Color(0xFF94A3B8))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TileSize.entries.forEach { option ->
                        FilterChip(
                            selected = size == option,
                            onClick = { size = option },
                            label = { Text(option.label.substringBefore(" "), fontSize = 12.sp) }
                        )
                    }
                }
                Text("Цвет плитки", fontSize = 13.sp, color = Color(0xFF94A3B8))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    colors.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(
                                    if (colorHex == hex) Modifier.border(2.5.dp, Color.White, CircleShape)
                                    else Modifier
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!tile.isWidget) {
                        OutlinedButton(onClick = onPickCustomIcon, modifier = Modifier.weight(1f)) {
                            Text("Своя иконка", fontSize = 12.sp)
                        }
                    }
                    IconButton(onClick = onMoveUp) { Icon(Icons.Default.ArrowUpward, "Выше", tint = Color.White) }
                    IconButton(onClick = onMoveDown) { Icon(Icons.Default.ArrowDownward, "Ниже", tint = Color.White) }
                    IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Удалить", tint = Color(0xFFEF4444)) }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(tile.copy(customLabel = label, size = size, colorHex = colorHex)) }) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
