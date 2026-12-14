package com.ducato.launcher.ui.scene

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.ducato.launcher.R
import kotlinx.coroutines.delay
import kotlin.math.sin

class Ducato3DController {
    internal var webView: WebView? = null
    private val pendingScripts = mutableListOf<String>()
    internal var pageLoaded: Boolean = false

    fun toggleDoor(door: String) = eval("window.DucatoAPI?.toggleDoor('$door')")
    fun toggleLight(light: String) = eval("window.DucatoAPI?.toggleLight('$light')")
    fun toggleEngine() = eval("window.DucatoAPI?.toggleEngine?.()")
    fun revBurst() = eval("window.DucatoAPI?.revBurst?.()")
    fun syncState(engine: Boolean, head: Boolean, fog: Boolean, hazard: Boolean, rear: Boolean) =
        eval("window.DucatoAPI?.syncState?.($engine,$head,$fog,$hazard,$rear)")
    fun resetCamera() = eval("window.DucatoAPI?.resetCamera?.()")
    fun setPaused(paused: Boolean) = eval("window.DucatoAPI?.setPaused?.($paused)")

    internal fun onPageReady() {
        pageLoaded = true
        val copy = pendingScripts.toList()
        pendingScripts.clear()
        copy.forEach { eval(it) }
    }

    private fun eval(js: String) {
        val wv = webView ?: return
        if (!pageLoaded) {
            pendingScripts.add(js)
            return
        }
        wv.post { wv.evaluateJavascript(js, null) }
    }
}

private data class SemiSmokePuff(
    val x: Float,
    val y: Float,
    val r: Float,
    val alpha: Float,
    val vx: Float,
    val vy: Float
)

/**
 * Seamless Transparent Semi-3D Studio View (BMW i3 / Tesla Studio style, 120 FPS).
 * Zero rectangular seam: floats the user's transparent cutout Ducato L4H2 directly over
 * ANY live wallpaper or gallery photo with 2.5D drag parallax, live projector headlight & fog halos,
 * blinking hazards, and animated volumetric diesel exhaust smoke on engine start!
 */
@Composable
fun DucatoSemi3DView(
    engineRunning: Boolean,
    headlightsOn: Boolean,
    fogLightsOn: Boolean,
    hazardsOn: Boolean,
    onToggleEngine: () -> Unit,
    onToggleHeadlights: () -> Unit,
    onOpenService: () -> Unit,
    modifier: Modifier = Modifier
) {
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var blinkPhase by remember { mutableStateOf(false) }
    var idleTick by remember { mutableFloatStateOf(0f) }
    val smokePuffs = remember { mutableStateListOf<SemiSmokePuff>() }

    val smoothParallaxX by animateFloatAsState(
        targetValue = dragX,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 220f),
        label = "parallaxX"
    )
    val smoothParallaxY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 220f),
        label = "parallaxY"
    )
    val headAlpha by animateFloatAsState(
        targetValue = if (headlightsOn) 1f else if (engineRunning) 0.28f else 0f,
        animationSpec = tween(260),
        label = "headAlpha"
    )
    val fogAlpha by animateFloatAsState(
        targetValue = if (fogLightsOn) 1f else 0f,
        animationSpec = tween(220),
        label = "fogAlpha"
    )

    // Synchronized hazard blinker
    LaunchedEffect(hazardsOn) {
        if (!hazardsOn) {
            blinkPhase = false
            return@LaunchedEffect
        }
        while (hazardsOn) {
            blinkPhase = !blinkPhase
            delay(420L)
        }
    }

    // Realistic diesel idle & volumetric exhaust smoke animation (zero violent shaking!)
    LaunchedEffect(engineRunning) {
        if (engineRunning) {
            // Immediate startup diesel puff burst
            repeat(6) { i ->
                smokePuffs.add(
                    SemiSmokePuff(
                        x = 0.165f - i * 0.008f,
                        y = 0.725f - i * 0.006f,
                        r = 0.028f + i * 0.006f,
                        alpha = 0.56f,
                        vx = -0.0042f - (i % 3) * 0.0012f,
                        vy = -0.0024f - (i % 2) * 0.0010f
                    )
                )
            }
        }
        var spawnCounter = 0
        while (engineRunning || smokePuffs.isNotEmpty()) {
            idleTick += 0.25f
            if (engineRunning && spawnCounter % 7 == 0) {
                smokePuffs.add(
                    SemiSmokePuff(
                        x = 0.168f,
                        y = 0.726f,
                        r = 0.022f,
                        alpha = 0.34f,
                        vx = -0.0034f,
                        vy = -0.0020f
                    )
                )
            }
            spawnCounter++
            val next = smokePuffs.mapNotNull { p ->
                val na = p.alpha - 0.011f
                if (na <= 0.01f) null
                else p.copy(x = p.x + p.vx, y = p.y + p.vy, r = p.r + 0.0016f, alpha = na)
            }
            smokePuffs.clear()
            smokePuffs.addAll(next)
            delay(28L)
        }
        idleTick = 0f
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { dragX = 0f; dragY = 0f },
                    onDragCancel = { dragX = 0f; dragY = 0f },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragX = (dragX + dragAmount.x * 0.12f).coerceIn(-22f, 22f)
                        dragY = (dragY + dragAmount.y * 0.08f).coerceIn(-12f, 12f)
                    }
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { pos ->
                        val nx = pos.x / size.width.coerceAtLeast(1)
                        val ny = pos.y / size.height.coerceAtLeast(1)
                        when {
                            nx in 0.58f..0.88f && ny in 0.32f..0.52f -> onOpenService()
                            else -> onToggleHeadlights()
                        }
                    },
                    onLongPress = { onToggleEngine() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val isPortrait = maxHeight > maxWidth
        val targetRatio = 16f / 9f
        val fitModifier = if (isPortrait) {
            Modifier
                .fillMaxWidth(0.98f)
                .aspectRatio(targetRatio)
                .offset(y = (-24).dp)
        } else {
            Modifier
                .fillMaxHeight(0.84f)
                .aspectRatio(targetRatio)
                .offset(y = (-12).dp)
        }

        val microIdleY = if (engineRunning) sin(idleTick * 2.2f) * 0.9f else 0f

        Box(
            modifier = fitModifier.graphicsLayer {
                rotationY = smoothParallaxX * 0.32f
                rotationX = -smoothParallaxY * 0.22f
                translationX = smoothParallaxX * 0.7f
                translationY = smoothParallaxY * 0.4f + microIdleY
                cameraDistance = 14f * density
            }
        ) {
            // Animated volumetric diesel exhaust smoke behind the rear-left corner
            if (smokePuffs.isNotEmpty()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    smokePuffs.forEach { p ->
                        val center = Offset(size.width * p.x, size.height * p.y)
                        val rad = size.width * p.r
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFB8C4D4).copy(alpha = p.alpha),
                                    Color(0xFF7D8B9E).copy(alpha = p.alpha * 0.45f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = rad
                            ),
                            radius = rad,
                            center = center
                        )
                    }
                }
            }

            // Razor-clean transparent semi-3D Ducato cutout (zero dark rectangle seam!)
            Image(
                painter = painterResource(id = R.drawable.ducato_semi3d_cutout),
                contentDescription = "Fiat Ducato L4H2",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )

            // Live Headlight, Fog Lamp & Hazard LED Glow Halos mapped 1:1 onto the transparent PNG!
            if (headAlpha > 0.01f || fogAlpha > 0.01f || blinkPhase) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (headAlpha > 0.01f) {
                        val hlNear = Offset(size.width * 0.665f, size.height * 0.565f)
                        val hlFar = Offset(size.width * 0.822f, size.height * 0.555f)
                        val floorPool = Offset(size.width * 0.79f, size.height * 0.86f)
                        // Soft studio floor glow pool
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFDCEEFF).copy(alpha = 0.28f * headAlpha),
                                    Color.Transparent
                                ),
                                center = floorPool,
                                radius = size.width * 0.22f
                            ),
                            radius = size.width * 0.22f,
                            center = floorPool
                        )
                        // Optical lens flares
                        listOf(hlNear to 0.14f, hlFar to 0.11f).forEach { (pt, rf) ->
                            val r = size.width * rf
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFFFFFFFF).copy(alpha = 0.85f * headAlpha),
                                        Color(0xFFD8ECFF).copy(alpha = 0.32f * headAlpha),
                                        Color.Transparent
                                    ),
                                    center = pt,
                                    radius = r
                                ),
                                radius = r,
                                center = pt
                            )
                        }
                    }

                    if (fogAlpha > 0.01f) {
                        val fogNear = Offset(size.width * 0.672f, size.height * 0.782f)
                        val r = size.width * 0.10f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFFFF7D6).copy(alpha = 0.85f * fogAlpha),
                                    Color(0xFFFFE082).copy(alpha = 0.30f * fogAlpha),
                                    Color.Transparent
                                ),
                                center = fogNear,
                                radius = r
                            ),
                            radius = r,
                            center = fogNear
                        )
                    }

                    if (blinkPhase) {
                        // Front turn signal, mirror 3-LED strip, and 3 lower side markers
                        val amberPts = listOf(
                            Offset(size.width * 0.625f, size.height * 0.562f) to 0.065f,
                            Offset(size.width * 0.502f, size.height * 0.495f) to 0.042f,
                            Offset(size.width * 0.438f, size.height * 0.720f) to 0.032f,
                            Offset(size.width * 0.282f, size.height * 0.674f) to 0.028f,
                            Offset(size.width * 0.164f, size.height * 0.648f) to 0.026f
                        )
                        amberPts.forEach { (pt, rf) ->
                            val r = size.width * rf
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFFFFA500).copy(alpha = 0.85f),
                                        Color(0xFFFF7A00).copy(alpha = 0.26f),
                                        Color.Transparent
                                    ),
                                    center = pt,
                                    radius = r
                                ),
                                radius = r,
                                center = pt
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-Screen Transparent WebGL 3D View of the user's exact custom 6.36m Fiat Ducato L4H2.
 * Transparent background lets any live atmospheric wallpaper or gallery photo shine edge-to-edge
 * behind the 3D van with ZERO hard horizontal seam!
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun Ducato3DView(
    controller: Ducato3DController,
    isPaused: Boolean,
    onReady: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentOnReady by rememberUpdatedState(onReady)

    LaunchedEffect(isPaused) {
        controller.setPaused(isPaused)
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val assetLoader = WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
                .build()

            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                // Transparent WebView compositing so full-screen wallpaper is 100% visible behind the 3D van!
                setBackgroundColor(AndroidColor.TRANSPARENT)
                overScrollMode = WebView.OVER_SCROLL_NEVER
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false

                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean = true
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        return assetLoader.shouldInterceptRequest(request.url)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        controller.onPageReady()
                        view?.evaluateJavascript("window.DucatoAPI?.resize?.()", null)
                        currentOnReady()
                    }
                }

                setOnTouchListener { v, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_POINTER_DOWN ->
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                    false
                }

                controller.webView = this
                controller.pageLoaded = false
                loadUrl("https://appassets.androidplatform.net/assets/ducato3d/index.html")
            }
        },
        update = { wv ->
            if (isPaused) wv.onPause() else wv.onResume()
        },
        onRelease = {
            controller.webView = null
            controller.pageLoaded = false
            it.destroy()
        }
    )
}
