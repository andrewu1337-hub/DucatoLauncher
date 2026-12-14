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
        // Pure Rivian deep charcoal canvas matching 3D studio seamlessly
        drawRect(Color(0xFF0B0D10))

        val lineTint = Color.White.copy(alpha = 0.028f)
        val warmTint = Color(0xFFE8A838).copy(alpha = 0.045f)

        when (style) {
            WallpaperStyle.MINIMAL_LINES -> {
                val step = 68f
                var y = -size.width
                while (y < size.height + size.width) {
                    drawLine(lineTint, Offset(0f, y), Offset(size.width, y - size.width * 0.40f), strokeWidth = 1.1f)
                    y += step
                }
            }
            WallpaperStyle.MINIMAL_SQUARES -> {
                val cell = 98f
                val pad = 18f
                var x = 0f
                while (x < size.width) {
                    var y = 0f
                    while (y < size.height) {
                        drawRect(
                            color = if (((x + y).toInt() / 98) % 5 == 0) warmTint else lineTint,
                            topLeft = Offset(x + pad, y + pad),
                            size = Size(cell - pad * 2, cell - pad * 2),
                            style = Stroke(width = 1.1f)
                        )
                        y += cell
                    }
                    x += cell
                }
            }
            WallpaperStyle.MINIMAL_RHOMBS -> {
                val step = 98f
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
                        drawPath(path, lineTint, style = Stroke(width = 1.0f))
                        y += step
                    }
                    x += step
                }
            }
            WallpaperStyle.MINIMAL_STARS -> {
                val rng = Random(2015)
                repeat(90) {
                    val sx = rng.nextFloat() * size.width
                    val sy = rng.nextFloat() * size.height
                    val r = rng.nextFloat() * 1.8f + 0.5f
                    val alpha = rng.nextFloat() * 0.28f + 0.06f
                    drawCircle(Color.White.copy(alpha = alpha), radius = r, center = Offset(sx, sy))
                }
            }
            else -> Unit
        }
    }
}
