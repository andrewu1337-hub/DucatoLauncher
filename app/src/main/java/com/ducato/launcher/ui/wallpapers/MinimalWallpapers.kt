package com.ducato.launcher.ui.wallpapers

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.ducato.launcher.model.WallpaperStyle
import kotlin.random.Random

@Composable
fun MinimalWallpaperCanvas(style: WallpaperStyle, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(Color(0xFF090B10))
        val accent = Color(0xFFFFFFFF).copy(alpha = 0.06f)
        val accentStrong = Color(0xFF38BDF8).copy(alpha = 0.09f)

        when (style) {
            WallpaperStyle.MINIMAL_LINES -> {
                val step = 56f
                var y = -size.width
                while (y < size.height + size.width) {
                    drawLine(accent, Offset(0f, y), Offset(size.width, y - size.width * 0.45f), strokeWidth = 1.5f)
                    y += step
                }
            }
            WallpaperStyle.MINIMAL_SQUARES -> {
                val cell = 92f
                val pad = 16f
                var x = 0f
                while (x < size.width) {
                    var y = 0f
                    while (y < size.height) {
                        drawRect(
                            color = if (((x + y).toInt() / 92) % 3 == 0) accentStrong else accent,
                            topLeft = Offset(x + pad, y + pad),
                            size = Size(cell - pad * 2, cell - pad * 2),
                            style = Stroke(width = 1.5f)
                        )
                        y += cell
                    }
                    x += cell
                }
            }
            WallpaperStyle.MINIMAL_RHOMBS -> {
                val step = 88f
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
                        drawPath(path, accent, style = Stroke(width = 1.4f))
                        y += step
                    }
                    x += step
                }
            }
            WallpaperStyle.MINIMAL_STARS -> {
                val rng = Random(2015)
                repeat(110) {
                    val sx = rng.nextFloat() * size.width
                    val sy = rng.nextFloat() * size.height
                    val r = rng.nextFloat() * 2.2f + 0.7f
                    val alpha = rng.nextFloat() * 0.45f + 0.1f
                    drawCircle(Color.White.copy(alpha = alpha), radius = r, center = Offset(sx, sy))
                }
            }
            else -> Unit
        }
    }
}
