package com.ducato.launcher.ui.wallpapers

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.ducato.launcher.model.WallpaperStyle
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full-bleed edge-to-edge automotive studio & adventure atmospheric wallpapers
 * inspired by Tesla V12 cyclorama and Rivian Gen 2 Camp Mode.
 * Renders cleanly behind the transparent 3D / Semi-3D Ducato and floating Liquid Glass dock
 * with ZERO hard horizontal dividers.
 */
@Composable
fun MinimalWallpaperCanvas(
    style: WallpaperStyle,
    modifier: Modifier = Modifier,
    gradientTopHex: Long = 0xFF0A1428L,
    gradientMidHex: Long = 0xFF754233L,
    gradientBotHex: Long = 0xFF080A0FL,
    gradientTopPct: Float = 0.34f,
    gradientMidPct: Float = 0.68f,
    gradientBotPct: Float = 0.90f
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        when (style) {
            // 3-stop customizable atmospheric horizon gradient with user-configurable vertical % stops
            WallpaperStyle.CUSTOM_GRADIENT -> {
                val cTop = Color(gradientTopHex)
                val cMid = Color(gradientMidHex)
                val cBot = Color(gradientBotHex)
                val sTop = gradientTopPct.coerceIn(0.05f, 0.80f)
                val sMid = gradientMidPct.coerceIn(sTop + 0.05f, 0.92f)
                val sBot = gradientBotPct.coerceIn(sMid + 0.04f, 0.99f)
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to cTop,
                        sTop to lerp(cTop, cMid, 0.16f),
                        ((sTop + sMid) * 0.5f) to lerp(cTop, cMid, 0.62f),
                        sMid to cMid,
                        sBot to cBot,
                        1.00f to cBot
                    )
                )
                // Soft horizon glow centered at user's chosen middle %
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            cMid.copy(alpha = 0.30f),
                            cMid.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.50f, h * sMid),
                        radius = maxOf(w, h) * 0.68f
                    ),
                    radius = maxOf(w, h) * 0.68f,
                    center = Offset(w * 0.50f, h * sMid)
                )
            }
            // Infinite Tesla V12 dark automotive studio cyclorama with overhead softbox & subtle floor sheen
            WallpaperStyle.SOLID_DARK -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to Color(0xFF0E131C),
                        0.38f to Color(0xFF141B26),
                        0.66f to Color(0xFF0D1118),
                        1.00f to Color(0xFF06080C)
                    )
                )
                // Overhead studio softbox radial light behind the van
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF283447).copy(alpha = 0.62f),
                            Color(0xFF161E2B).copy(alpha = 0.28f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.50f, h * 0.38f),
                        radius = maxOf(w, h) * 0.62f
                    ),
                    radius = maxOf(w, h) * 0.62f,
                    center = Offset(w * 0.50f, h * 0.38f)
                )
                // Subtle warm floor horizon reflection glow under wheels
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF263042).copy(alpha = 0.38f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.50f, h * 0.62f),
                        radius = w * 0.72f
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.50f, h * 0.62f)
                )
            }

            // Rivian Gen 2 inspired Alpine Mountain Sunset / Camp Mode atmosphere
            WallpaperStyle.ALPINE_DUSK -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to Color(0xFF081020),
                        0.28f to Color(0xFF152238),
                        0.50f to Color(0xFF392836),
                        0.62f to Color(0xFF6B3E31),
                        0.74f to Color(0xFF1B1B24),
                        1.00f to Color(0xFF080A0F)
                    )
                )
                // Soft warm setting sun horizon glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFE88B4D).copy(alpha = 0.42f),
                            Color(0xFFC25B3F).copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.62f, h * 0.54f),
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = Offset(w * 0.62f, h * 0.54f)
                )

                // Crisp twilight stars in upper alpine sky
                val rng = Random(2026)
                repeat(55) {
                    val sx = rng.nextFloat() * w
                    val sy = rng.nextFloat() * h * 0.38f
                    val r = rng.nextFloat() * 1.6f + 0.6f
                    val a = rng.nextFloat() * 0.45f + 0.15f
                    drawCircle(Color(0xFFE8F0FF).copy(alpha = a), radius = r, center = Offset(sx, sy))
                }

                // Back mountain ridge silhouette
                val ridge1 = Path().apply {
                    moveTo(0f, h * 0.58f)
                    lineTo(w * 0.16f, h * 0.49f)
                    lineTo(w * 0.33f, h * 0.55f)
                    lineTo(w * 0.54f, h * 0.45f)
                    lineTo(w * 0.72f, h * 0.53f)
                    lineTo(w * 0.88f, h * 0.47f)
                    lineTo(w, h * 0.54f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(ridge1, color = Color(0xFF1A1E2D).copy(alpha = 0.85f))

                // Mid alpine peak ridge
                val ridge2 = Path().apply {
                    moveTo(0f, h * 0.62f)
                    lineTo(w * 0.22f, h * 0.55f)
                    lineTo(w * 0.44f, h * 0.61f)
                    lineTo(w * 0.68f, h * 0.52f)
                    lineTo(w * 0.90f, h * 0.59f)
                    lineTo(w, h * 0.56f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(ridge2, color = Color(0xFF10141E).copy(alpha = 0.92f))

                // Foreground dark alpine valley fade into floor
                drawRect(
                    brush = Brush.verticalGradient(
                        0.58f to Color.Transparent,
                        0.76f to Color(0xFF0A0D13).copy(alpha = 0.88f),
                        1.00f to Color(0xFF07090D)
                    )
                )
            }

            // Rivian Topographic Map Contours (clearly visible smooth elevation curves!)
            WallpaperStyle.MINIMAL_LINES -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color(0xFF0B111B),
                        0.5f to Color(0xFF111A28),
                        1.0f to Color(0xFF070A10)
                    )
                )
                val path = Path()
                val numCurves = 24
                for (i in 0 until numCurves) {
                    val baseY = h * (i.toFloat() / numCurves)
                    val isAccent = i % 5 == 2
                    val strokeColor = if (isAccent) {
                        Color(0xFFE8A838).copy(alpha = 0.22f)
                    } else {
                        Color(0xFF94B4D8).copy(alpha = 0.13f)
                    }
                    path.reset()
                    val steps = 28
                    for (s in 0..steps) {
                        val frac = s.toFloat() / steps
                        val x = frac * w
                        val wave = (sin(frac * PI * 2.2 + i * 0.42) * 34.0 +
                            sin(frac * PI * 4.5 - i * 0.28) * 14.0).toFloat()
                        val y = baseY + wave
                        if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = strokeColor, style = Stroke(width = if (isAccent) 1.8f else 1.2f))
                }
            }

            // Automotive Studio Perspective Floor Grid
            WallpaperStyle.MINIMAL_SQUARES -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color(0xFF0A0E16),
                        0.5f to Color(0xFF121926),
                        1.0f to Color(0xFF07090E)
                    )
                )
                val gridLine = Color(0xFF8AA8CC).copy(alpha = 0.14f)
                val accentLine = Color(0xFFE8A838).copy(alpha = 0.22f)
                val cell = (minOf(w, h) / 7f).coerceAtLeast(64f)
                var x = 0f
                var col = 0
                while (x <= w + cell) {
                    drawLine(if (col % 3 == 0) accentLine else gridLine, Offset(x, 0f), Offset(x, h), strokeWidth = 1.1f)
                    x += cell
                    col++
                }
                var y = 0f
                var row = 0
                while (y <= h + cell) {
                    drawLine(if (row % 3 == 0) accentLine else gridLine, Offset(0f, y), Offset(w, y), strokeWidth = 1.1f)
                    y += cell
                    row++
                }
                // Soft center spotlight vignette
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Transparent, Color(0xAA06080C)),
                        center = Offset(w * 0.5f, h * 0.45f),
                        radius = maxOf(w, h) * 0.72f
                    )
                )
            }

            // Automotive Woven Carbon Diamond Pattern with Studio Spotlight
            WallpaperStyle.MINIMAL_RHOMBS -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color(0xFF0B0E14),
                        0.45f to Color(0xFF151C27),
                        1.0f to Color(0xFF06080C)
                    )
                )
                val step = 76f
                val lineCol = Color(0xFF9FB4CC).copy(alpha = 0.14f)
                val accentCol = Color(0xFFE8A838).copy(alpha = 0.18f)
                val path = Path()
                var x = -step
                var ci = 0
                while (x < w + step) {
                    var y = -step
                    var ri = 0
                    while (y < h + step) {
                        path.reset()
                        path.moveTo(x, y - step * 0.5f)
                        path.lineTo(x + step * 0.5f, y)
                        path.lineTo(x, y + step * 0.5f)
                        path.lineTo(x - step * 0.5f, y)
                        path.close()
                        drawPath(path, if ((ci + ri) % 7 == 0) accentCol else lineCol, style = Stroke(width = 1.2f))
                        y += step
                        ri++
                    }
                    x += step
                    ci++
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF283448).copy(alpha = 0.35f), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.44f),
                        radius = maxOf(w, h) * 0.55f
                    ),
                    radius = maxOf(w, h) * 0.55f,
                    center = Offset(w * 0.5f, h * 0.44f)
                )
            }

            // Midnight Camper Starry Sky + Subtle Northern Aurora Band
            WallpaperStyle.MINIMAL_STARS -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to Color(0xFF040813),
                        0.42f to Color(0xFF0B1629),
                        0.76f to Color(0xFF0B111C),
                        1.00f to Color(0xFF05070B)
                    )
                )
                // Soft northern aurora glow ribbon
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF2DD4BF).copy(alpha = 0.18f),
                            Color(0xFF38BDF8).copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.35f, h * 0.28f),
                        radius = w * 0.85f
                    ),
                    radius = w * 0.85f,
                    center = Offset(w * 0.35f, h * 0.28f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF6366F1).copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.78f, h * 0.36f),
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = Offset(w * 0.78f, h * 0.36f)
                )

                val rng = Random(2015)
                repeat(150) {
                    val sx = rng.nextFloat() * w
                    val sy = rng.nextFloat() * h * 0.75f
                    val r = rng.nextFloat() * 2.1f + 0.6f
                    val a = rng.nextFloat() * 0.60f + 0.14f
                    val tint = if (it % 7 == 0) Color(0xFFFDE68A) else Color(0xFFE6F0FF)
                    drawCircle(tint.copy(alpha = a), radius = r, center = Offset(sx, sy))
                }
            }

            WallpaperStyle.CUSTOM_IMAGE -> {
                drawRect(Color(0xFF0A0D12))
            }
        }
    }
}
