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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader

class Ducato3DController {
    internal var webView: WebView? = null
    private val pendingScripts = mutableListOf<String>()
    internal var pageLoaded: Boolean = false

    fun toggleDoor(door: String) = eval("window.DucatoAPI?.toggleDoor('$door')")
    fun toggleLight(light: String) = eval("window.DucatoAPI?.toggleLight('$light')")
    fun setXRayMode(enabled: Boolean) = eval("window.DucatoAPI?.setXRayMode($enabled)")
    fun highlightPart(partId: String) = eval("window.DucatoAPI?.highlightPart('$partId')")
    fun resetCamera() = eval("window.DucatoAPI?.resetCamera?.()")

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

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun Ducato3DView(
    controller: Ducato3DController,
    modifier: Modifier = Modifier
) {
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
                // Solid Rivian charcoal matches WebGL alpha:false -> 100% reliable on all Android GPUs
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
            wv.post {
                if (controller.pageLoaded) {
                    wv.evaluateJavascript("window.DucatoAPI?.resize?.()", null)
                }
            }
        },
        onRelease = {
            controller.webView = null
            controller.pageLoaded = false
            it.destroy()
        }
    )
}
