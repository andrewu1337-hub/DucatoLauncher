package com.ducato.launcher.ui.scene

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.MotionEvent
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

class Ducato3DController {
    internal var webView: WebView? = null

    fun toggleDoor(door: String) = eval("window.DucatoAPI?.toggleDoor('$door')")
    fun toggleLight(light: String) = eval("window.DucatoAPI?.toggleLight('$light')")
    fun setXRayMode(enabled: Boolean) = eval("window.DucatoAPI?.setXRayMode($enabled)")
    fun highlightPart(partId: String) = eval("window.DucatoAPI?.highlightPart('$partId')")

    private fun eval(js: String) {
        webView?.post { webView?.evaluateJavascript(js, null) }
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun Ducato3DView(
    controller: Ducato3DController,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(Color.TRANSPARENT)
                settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = true
                    domStorageEnabled = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                }
                setOnTouchListener { v, event ->
                    when (event.action) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                    false
                }
                controller.webView = this
                loadUrl("file:///android_asset/ducato3d/index.html")
            }
        },
        onRelease = {
            controller.webView = null
            it.destroy()
        }
    )
}
