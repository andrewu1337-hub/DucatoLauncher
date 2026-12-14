package com.ducato.launcher.ui.scene

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/**
 * Ultra-fast 120 FPS BMW F10 / Rivian Studio Photo Hero View of the user's exact white Fiat Ducato L4H2.
 * Zero WebGL overhead! Tap headlights to toggle soft beam glow, tap hood to open Service screen,
 * or long-press anywhere for diesel rev chassis shake.
 */
@Composable
fun DucatoHeroPhotoView(
    onOpenService: () -> Unit,
    modifier: Modifier = Modifier
) {
    var lightsOn by remember { mutableStateOf(false) }
    var revving by remember { mutableStateOf(false) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var revPhase by remember { mutableFloatStateOf(0f) }

    val beamAlpha by animateFloatAsState(
        targetValue = if (lightsOn || revving) 1f else 0f,
        animationSpec = tween(220),
        label = "beamAlpha"
    )

    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            delay(1300)
            toastMsg = null
        }
    }

    LaunchedEffect(revving) {
        if (revving) {
            val start = System.currentTimeMillis()
            while (revving && System.currentTimeMillis() - start < 2400L) {
                revPhase += 0.55f
                delay(16L)
            }
            revving = false
            revPhase = 0f
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D10))
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { pos ->
                        val nx = pos.x / size.width.coerceAtLeast(1)
                        val ny = pos.y / size.height.coerceAtLeast(1)
                        when {
                            // Front headlights area (right-front of van)
                            nx in 0.56f..0.88f && ny in 0.48f..0.78f -> {
                                lightsOn = !lightsOn
                                toastMsg = if (lightsOn) "Фары • вкл." else "Фары • выкл."
                            }
                            // Hood / engine area -> jump straight into BMW F10 Service diagnostics!
                            nx in 0.62f..0.88f && ny in 0.34f..0.52f -> {
                                onOpenService()
                            }
                            else -> {
                                lightsOn = !lightsOn
                                toastMsg = if (lightsOn) "Свет • вкл." else "Свет • выкл."
                            }
                        }
                    },
                    onLongPress = {
                        revving = true
                        toastMsg = "Дизель 2.3 MultiJet 🔥"
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val shakeRot = if (revving) sin(revPhase) * 0.85f else 0f
        val shakeY = if (revving) sin(revPhase * 1.4f) * 3.5f else 0f

        Image(
            painter = painterResource(id = R.drawable.ducato_hero_studio),
            contentDescription = "Fiat Ducato L4H2",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 14.dp, bottom = 4.dp)
                .graphicsLayer {
                    rotationZ = shakeRot
                    translationY = shakeY
                }
        )

        // Subtle interactive headlight glow overlay when lights are toggled on
        if (beamAlpha > 0.01f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val hlRight = Offset(size.width * 0.675f, size.height * 0.565f)
                val hlLeft = Offset(size.width * 0.825f, size.height * 0.565f)
                val r = size.width * 0.20f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFFBEB).copy(alpha = 0.72f * beamAlpha),
                            Color(0xFFFEF08A).copy(alpha = 0.25f * beamAlpha),
                            Color.Transparent
                        ),
                        center = hlRight,
                        radius = r
                    ),
                    radius = r,
                    center = hlRight
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFFBEB).copy(alpha = 0.60f * beamAlpha),
                            Color(0xFFFEF08A).copy(alpha = 0.20f * beamAlpha),
                            Color.Transparent
                        ),
                        center = hlLeft,
                        radius = r * 0.85f
                    ),
                    radius = r * 0.85f,
                    center = hlLeft
                )
            }
        }

        // Minimalist auto-fading toast pill
        toastMsg?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xDC14181F))
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Text(msg, color = Color(0xFFF3F4F6), fontSize = 11.sp)
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun Ducato3DView(
    controller: Ducato3DController,
    isPaused: Boolean,
    modifier: Modifier = Modifier
) {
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
                setBackgroundColor(0xFF0B0D10.toInt())
                overScrollMode = View.OVER_SCROLL_NEVER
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
