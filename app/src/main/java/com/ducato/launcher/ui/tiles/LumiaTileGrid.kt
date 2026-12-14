package com.ducato.launcher.ui.tiles

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.ducato.launcher.data.InstalledApp
import com.ducato.launcher.model.MetroTile
import com.ducato.launcher.model.TileSize

private val GlassBorderTop = Color.White.copy(alpha = 0.22f)
private val GlassBorderBot = Color.White.copy(alpha = 0.05f)
private val GlassAccent = Color(0xFFE8A838)
private val GlassText = Color(0xFFF3F5F8)
private val GlassMuted = Color(0xFF94A3B8)

/**
 * Floating Tesla V12 / Rivian Gen 2 "Liquid Glass" Bottom Dock.
 * Floats effortlessly over the full-screen wallpaper & 3D Ducato scene with zero hard split line!
 * - Shows up to 5 pinned favorite apps + subtle glass hairline + All Apps / Widgets Drawer button.
 * - Supports upward swipe gesture to open the full Frosted Glass App & Widget Deck.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiquidGlassDock(
    tiles: List<MetroTile>,
    appIcons: Map<String, ImageBitmap>,
    dockOpacity: Float,
    onLaunchTile: (MetroTile) -> Unit,
    onEditTile: (MetroTile) -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val favoriteApps = remember(tiles) { tiles.filterNot { it.isWidget }.take(5) }
    val dockShape = RoundedCornerShape(28.dp)
    val baseAlpha = (dockOpacity * 0.86f).coerceIn(0.32f, 0.90f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .pointerInput(Unit) {
                var dragAccum = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dragAccum += dragAmount
                        if (dragAccum < -42f) {
                            dragAccum = 0f
                            onOpenDrawer()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(dockShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF171E2A).copy(alpha = baseAlpha),
                            Color(0xFF0D1119).copy(alpha = (baseAlpha + 0.08f).coerceAtMost(0.95f))
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderBot)),
                    shape = dockShape
                )
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (favoriteApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(66.dp)
                        .clickable(onClick = onOpenDrawer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Приложения и виджеты",
                        color = GlassMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    favoriteApps.forEach { tile ->
                        key(tile.id) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(68.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .combinedClickable(
                                        onClick = { onLaunchTile(tile) },
                                        onLongClick = { onEditTile(tile) }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                GlassAppIcon(
                                    tile = tile,
                                    iconBitmap = appIcons[tile.packageName],
                                    size = 62.dp
                                )
                            }
                        }
                    }
                }
            }

            // Razor-thin vertical Rivian hairline separator
            Box(
                modifier = Modifier
                    .padding(horizontal = 5.dp)
                    .width(1.dp)
                    .height(42.dp)
                    .background(Color.White.copy(alpha = 0.14f))
            )

            // Crisp All Apps & Widgets Grid Trigger (+30% larger!)
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenDrawer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Apps,
                    contentDescription = "Все приложения",
                    tint = GlassText,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

/**
 * Ultra-sheer Frosted Translucent Media Player floating cleanly between the 3D Ducato and Dock.
 * Track title sits above the 4 sheer glass buttons in the user's exact left-to-right order:
 *   1. Track Forward (Next)  |  2. Play/Pause  |  3. Track Back (Prev)  |  4. Mute / Unmute
 */
@Composable
fun FrostedMusicPlayer(
    trackTitle: String,
    isPlaying: Boolean,
    isMuted: Boolean,
    needsNotificationAccess: Boolean = false,
    onRequestNotificationAccess: () -> Unit = {},
    onNext: () -> Unit,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerShape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(containerShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.11f),
                        Color(0xFF10151F).copy(alpha = 0.22f)
                    )
                )
            )
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f))
                ),
                shape = containerShape
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Track title cleanly above the buttons (tapping opens Notification Access if Android needs permission for track names!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = needsNotificationAccess, onClick = onRequestNotificationAccess)
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = if (needsNotificationAccess) Color(0xFFFDE68A) else Color.White.copy(alpha = 0.72f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = when {
                    trackTitle.isNotBlank() -> trackTitle
                    needsNotificationAccess -> "Нажмите, чтобы включить названия треков ›"
                    else -> "Музыка • Готов к воспроизведению"
                },
                color = if (needsNotificationAccess) Color(0xFFFDE68A) else Color.White.copy(alpha = 0.92f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        // Exact 4 sheer frosted translucent glass buttons: Next -> Play/Pause -> Prev -> Mute
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SheerMediaButton(
                icon = Icons.Default.SkipNext,
                contentDescription = "Трек вперёд",
                active = false,
                onClick = onNext,
                modifier = Modifier.weight(1f)
            )
            SheerMediaButton(
                icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                active = isPlaying,
                onClick = onPlayPause,
                modifier = Modifier.weight(1.15f)
            )
            SheerMediaButton(
                icon = Icons.Default.SkipPrevious,
                contentDescription = "Трек назад",
                active = false,
                onClick = onPrev,
                modifier = Modifier.weight(1f)
            )
            SheerMediaButton(
                icon = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                contentDescription = if (isMuted) "Включить звук" else "Выключить звук",
                active = isMuted,
                activeTint = Color(0xFFFCA5A5),
                onClick = onToggleMute,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SheerMediaButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeTint: Color = Color(0xFFFDE68A)
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    if (active) {
                        listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f))
                    } else {
                        listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.04f))
                    }
                )
            )
            .border(
                width = 0.85.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.06f))
                ),
                shape = shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) activeTint else Color.White.copy(alpha = 0.92f),
            modifier = Modifier.size(23.dp)
        )
    }
}

/**
 * Optional Floating Translucent Home Widget Card (Tesla V12 Media/Widget Card style).
 * Shown ONLY when the user has pinned at least one Android system widget.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingHomeWidgetCard(
    widgetTile: MetroTile,
    opacity: Float,
    appWidgetHost: AppWidgetHost,
    appWidgetManager: AppWidgetManager,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val info = remember(widgetTile.appWidgetId) {
        appWidgetManager.getAppWidgetInfo(widgetTile.appWidgetId)
    } ?: return

    val cardShape = RoundedCornerShape(22.dp)
    val alpha = (opacity * 0.78f).coerceIn(0.28f, 0.88f)
    Box(
        modifier = modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(106.dp)
            .clip(cardShape)
            .background(Color(0xFF121822).copy(alpha = alpha))
            .border(
                1.dp,
                Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderBot)),
                cardShape
            )
            .combinedClickable(onClick = {}, onLongClick = onLongClick)
            .padding(8.dp)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                appWidgetHost.createView(ctx, widgetTile.appWidgetId, info).apply {
                    setAppWidget(widgetTile.appWidgetId, info)
                }
            }
        )
        // Always-reachable subtle frosted delete button in top-right corner (never swallowed by AndroidView!)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(26.dp)
                .clip(CircleShape)
                .background(Color(0xCC0D1119))
                .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Удалить виджет",
                tint = Color(0xFFFCA5A5),
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

/**
 * Full Frosted-Glass App & Widget Deck Overlay (opens on swipe-up or tapping Grid in Liquid Glass Dock).
 * Tab 1: "Избранное и виджеты" (modern frosted glass cards & widgets — long-press edits!)
 * Tab 2: "Все приложения" (searchable 4-column launcher app drawer — tap launches, long-press pins to dock!)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FrostedAppWidgetDeck(
    tiles: List<MetroTile>,
    installedApps: List<InstalledApp>,
    appIcons: Map<String, ImageBitmap>,
    tileOpacity: Float,
    blurEnabled: Boolean,
    appWidgetHost: AppWidgetHost,
    appWidgetManager: AppWidgetManager,
    onLaunchTile: (MetroTile) -> Unit,
    onEditTile: (MetroTile) -> Unit,
    onLaunchApp: (InstalledApp) -> Unit,
    onPinApp: (InstalledApp) -> Unit,
    onAddWidget: () -> Unit,
    onDeleteWidget: (MetroTile) -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Pinned & Widgets, 1 = All Apps
    var query by remember { mutableStateOf("") }
    var pinFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pinFeedback) {
        if (pinFeedback != null) {
            kotlinx.coroutines.delay(1400L)
            pinFeedback = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x9906080D))
            .clickable(onClick = onDismiss)
    ) {
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .clip(sheetShape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xEB141A24), Color(0xF50B0E14))
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(listOf(GlassBorderTop, Color.Transparent)),
                    shape = sheetShape
                )
                .clickable(enabled = false, onClick = {}) // consume taps inside sheet
                .navigationBarsPadding()
        ) {
            // Drag-down handle & top swipe-to-dismiss bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        var dy = 0f
                        detectVerticalDragGestures(
                            onDragStart = { dy = 0f },
                            onVerticalDrag = { _, amount ->
                                dy += amount
                                if (dy > 55f) {
                                    dy = 0f
                                    onDismiss()
                                }
                            }
                        )
                    }
                    .padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f))
                )
            }

            // Segmented Tesla/Rivian Glass Tabs + Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    listOf("Избранное", "Все приложения").forEachIndexed { idx, label ->
                        val sel = activeTab == idx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (sel) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                                .clickable { activeTab = idx }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (sel) Color.White else GlassMuted,
                                fontSize = 13.sp,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable {
                                onDismiss()
                                onAddWidget()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Widgets, "Добавить виджет", tint = GlassAccent, modifier = Modifier.size(18.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, "Закрыть", tint = GlassText, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (pinFeedback != null) {
                Text(
                    text = pinFeedback ?: "",
                    color = Color(0xFF34D399),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp)
                )
            }

            if (activeTab == 0) {
                // Tab 0: Pinned Favorites & Android Widgets in clean modern frosted glass cards
                if (tiles.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Перейдите во вкладку «Все приложения»\nи удерживайте иконку, чтобы закрепить в доке",
                            color = GlassMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        FrostedCardGridLayout(tiles = tiles, gapDp = 11) {
                            tiles.forEach { tile ->
                                key(tile.id) {
                                    val accent = Color(tile.colorHex)
                                    val shape = RoundedCornerShape(20.dp)
                                    val surfaceAlpha = (tileOpacity * 0.82f).coerceIn(0.28f, 0.88f)
                                    val bgBrush = if (blurEnabled) {
                                        Brush.linearGradient(
                                            listOf(
                                                accent.copy(alpha = 0.14f),
                                                Color(0xFF18202D).copy(alpha = surfaceAlpha),
                                                Color(0xFF11161F).copy(alpha = surfaceAlpha)
                                            )
                                        )
                                    } else {
                                        Brush.verticalGradient(
                                            listOf(
                                                Color(0xFF18202D).copy(alpha = surfaceAlpha),
                                                Color(0xFF11161F).copy(alpha = surfaceAlpha)
                                            )
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .clip(shape)
                                            .background(bgBrush)
                                            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
                                            .combinedClickable(
                                                onClick = {
                                                    if (!tile.isWidget) {
                                                        onDismiss()
                                                        onLaunchTile(tile)
                                                    }
                                                },
                                                onLongClick = { onEditTile(tile) }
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
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xCC0D1119))
                                                    .border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                                    .clickable { onDeleteWidget(tile) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Удалить виджет",
                                                    tint = Color(0xFFFCA5A5),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        } else {
                                            when (tile.size) {
                                                TileSize.WIDE -> {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                                    ) {
                                                        GlassAppIcon(tile, appIcons[tile.packageName], 48.dp)
                                                        Text(
                                                            text = tile.customLabel,
                                                            color = GlassText,
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }

                                                TileSize.MEDIUM -> {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(14.dp),
                                                        verticalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        GlassAppIcon(tile, appIcons[tile.packageName], 44.dp)
                                                        Text(
                                                            text = tile.customLabel,
                                                            color = GlassText,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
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
                                                        GlassAppIcon(tile, appIcons[tile.packageName], 38.dp)
                                                        Spacer(Modifier.height(4.dp))
                                                        Text(
                                                            text = tile.customLabel,
                                                            color = GlassText.copy(alpha = 0.86f),
                                                            fontSize = 10.sp,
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
            } else {
                // Tab 1: Searchable All Installed Apps Grid (true Android Launcher drawer!)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Поиск приложений...", color = GlassMuted, fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = GlassMuted, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GlassAccent,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.10f),
                        focusedContainerColor = Color.White.copy(alpha = 0.05f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.05f),
                        focusedTextColor = GlassText,
                        unfocusedTextColor = GlassText
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )

                Text(
                    text = "Нажмите для запуска • удерживайте, чтобы закрепить в доке",
                    color = GlassMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp)
                )

                val filtered = remember(installedApps, query) {
                    if (query.isBlank()) installedApps
                    else installedApps.filter { it.label.contains(query, ignoreCase = true) }
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 84.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .combinedClickable(
                                    onClick = {
                                        onDismiss()
                                        onLaunchApp(app)
                                    },
                                    onLongClick = {
                                        onPinApp(app)
                                        pinFeedback = "«${app.label}» закреплено в избранном"
                                    }
                                )
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Image(
                                bitmap = app.iconBitmap,
                                contentDescription = app.label,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(13.dp))
                            )
                            Text(
                                text = app.label,
                                color = GlassText,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassAppIcon(
    tile: MetroTile,
    iconBitmap: ImageBitmap?,
    size: Dp
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f)),
        contentAlignment = Alignment.Center
    ) {
        when {
            tile.customIconUri != null -> {
                AsyncImage(
                    model = tile.customIconUri,
                    contentDescription = tile.customLabel,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(size)
                        .clip(shape)
                )
            }
            iconBitmap != null -> {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = tile.customLabel,
                    modifier = Modifier
                        .size(size * 0.94f)
                        .clip(RoundedCornerShape(14.dp))
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Default.Apps,
                    contentDescription = null,
                    tint = GlassText,
                    modifier = Modifier.size(size * 0.6f)
                )
            }
        }
    }
}

@Composable
private fun FrostedCardGridLayout(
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

    val colors = listOf(
        0xFFE8A838L, 0xFF34D399L, 0xFF60A5FAL, 0xFF818CF8L,
        0xFFF97316L, 0xFFEF4444L, 0xFF2DD4BFL, 0xFF94A3B8L, 0xFF475569L
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = Color(0xFF131822),
        titleContentColor = GlassText,
        textContentColor = Color(0xFFD1D5DB),
        title = { Text("Избранное", fontWeight = FontWeight.SemiBold, fontSize = 18.sp) },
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
                Text("Размер в шторке", fontSize = 12.sp, color = GlassMuted)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TileSize.entries.forEach { option ->
                        val selected = size == option
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) GlassAccent else Color(0xFF1E242E))
                                .clickable { size = option }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = option.label.substringBefore(" "),
                                color = if (selected) Color(0xFF0B0D10) else GlassText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Text("Оттенок карточки", fontSize = 12.sp, color = GlassMuted)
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
                            Text("Иконка", fontSize = 12.sp, color = GlassText)
                        }
                    }
                    IconButton(onClick = onMoveUp) { Icon(Icons.Default.ArrowUpward, "Выше", tint = GlassText) }
                    IconButton(onClick = onMoveDown) { Icon(Icons.Default.ArrowDownward, "Ниже", tint = GlassText) }
                    IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Удалить", tint = Color(0xFFEF4444)) }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(tile.copy(customLabel = label, size = size, colorHex = colorHex)) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GlassAccent, contentColor = Color(0xFF0B0D10))
            ) {
                Text("Сохранить", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена", color = GlassMuted) }
        }
    )
}
