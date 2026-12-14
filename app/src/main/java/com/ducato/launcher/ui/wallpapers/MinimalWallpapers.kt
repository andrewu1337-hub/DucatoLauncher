package com.ducato.launcher.ui.wallpapers

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.ducato.launcher.model.WallpaperStyle
import kotlin.random.Random

@Composable
fun MinimalWallpaperCanvas(style: WallpaperStyle, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        // Deep automotive obsidian gradient (Tesla / Rivian studio background)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF0A0F18),
                    Color(0xFF070A10),
                    Color(0xFF05070B)
                )
            )
        )

        // Subtle studio radial spotlight behind the 3D Ducato in the upper half
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF1E3A5F).copy(alpha = 0.28f),
                    Color(0xFF0F172A).copy(alpha = 0.12f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.5f, size.height * 0.23f),
                radius = size.width * 0.85f
            ),
            radius = size.width * 0.85f,
            center = Offset(size.width * 0.5f, size.height * 0.23f)
        )

        val accent = Color(0xFFFFFFFF).copy(alpha = 0.035f)
        val accentStrong = Color(0xFF38BDF8).copy(alpha = 0.06f)

        when (style) {
            WallpaperStyle.MINIMAL_LINES -> {
                val step = 64f
                var y = -size.width
                while (y < size.height + size.width) {
                    drawLine(accent, Offset(0f, y), Offset(size.width, y - size.width * 0.42f), strokeWidth = 1.2f)
                    y += step
                }
            }
            WallpaperStyle.MINIMAL_SQUARES -> {
                val cell = 96f
                val pad = 18f
                var x = 0f
                while (x < size.width) {
                    var y = 0f
                    while (y < size.height) {
                        drawRect(
                            color = if (((x + y).toInt() / 96) % 4 == 0) accentStrong else accent,
                            topLeft = Offset(x + pad, y + pad),
                            size = Size(cell - pad * 2, cell - pad * 2),
                            style = Stroke(width = 1.2f)
                        )
                        y += cell
                    }
                    x += cell
                }
            }
            WallpaperStyle.MINIMAL_RHOMBS -> {
                val step = 96f
                val path = Path()
                var x = -step
                while (x < size.width + step) {
                    var y = -step
                    while (y < size.height + step) {
                        path.reset()
                        path.moveTo(x, y - step / 2)
                        path.lineTo(x + step / 2, y)
                        path.lineTo(x, y + step / 2)
                        path.lineTo(x - step / 2, y)
                        path.close()
                        drawPath(path, accent, style = Stroke(width = 1.1f))
                        y += step
                    }
                    x += step
                }
            }
            WallpaperStyle.MINIMAL_STARS -> {
                val rng = Random(2015)
                repeat(95) {
                    val sx = rng.nextFloat() * size.width
                    val sy = rng.nextFloat() * size.height
                    val r = rng.nextFloat() * 1.9f + 0.6f
                    val alpha = rng.nextFloat() * 0.35f + 0.08f
                    drawCircle(Color.White.copy(alpha = alpha), radius = r, center = Offset(sx, sy))
                }
            }
            else -> Unit
        }
    }
}
