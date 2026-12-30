package com.rocolocal.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import java.lang.ref.WeakReference
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var preferences: AppPreferences
    private lateinit var bridge: WebSocketTcpBridge
    private lateinit var interceptor: RuffleRequestInterceptor
    private lateinit var root: FrameLayout
    private lateinit var webView: WebView
    private lateinit var virtualMouse: VirtualMouseView
    private lateinit var virtualKeys: VirtualKeysView
    private var defaultUserAgent: String = ""
    private var popupLayer: FrameLayout? = null
    private var popupWebView: WebView? = null
    private var errorTarget: WeakReference<WebView>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        preferences = AppPreferences(this)
        bridge = WebSocketTcpBridge().also { it.start() }
        interceptor = RuffleRequestInterceptor(this, bridge, preferences)
        defaultUserAgent = WebSettings.getDefaultUserAgent(this)

        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        webView = createWebView()
        root.addView(webView, matchParent())

        virtualMouse = VirtualMouseView(this, webView)
        root.addView(virtualMouse, matchParent())

        virtualKeys = VirtualKeysView(this) { keyCode, down ->
            dispatchKeyToWebView(keyCode, down)
        }
        root.addView(
            virtualKeys,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.START or Gravity.BOTTOM,
            ).apply {
                setMargins(dp(14f), 0, 0, dp(14f))
            },
        )

        val settingsButton = TextView(this).apply {
            text = "设置"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.control_pill)
            minWidth = dp(66f)
            minHeight = dp(44f)
            setOnClickListener { showSettings() }
        }
        root.addView(
            settingsButton,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END,
            ).apply {
                setMargins(0, dp(10f), dp(10f), 0)
            },
        )

        setContentView(root)
        root.post { enterImmersiveMode() }
        val settings = preferences.read()
        applyRuntimeSettings(settings, reload = false)
        webView.loadUrl(settings.siteUrl)
        SafeLog.add("app", "opened official entry host=${Uri.parse(settings.siteUrl).host.orEmpty()}")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView = WebView(this).also { view ->
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        view.setBackgroundColor(Color.BLACK)
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(view, true)
        }
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowContentAccess = false
            allowFileAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            textZoom = 100
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            safeBrowsingEnabled = true
        }
        view.settings.userAgentString =
            if (preferences.read().desktopUserAgent) UserAgents.DESKTOP else defaultUserAgent
        view.webViewClient = RocoWebViewClient()
        view.webChromeClient = RocoChromeClient()
        view.addJavascriptInterface(ErrorPageBridge(), "RocoBridge")
        view
    }

    private fun applyRuntimeSettings(settings: RunnerSettings, reload: Boolean) {
        webView.settings.userAgentString =
            if (settings.desktopUserAgent) UserAgents.DESKTOP else defaultUserAgent
        virtualMouse.visibility = if (settings.showVirtualMouse) View.VISIBLE else View.GONE
        virtualKeys.visibility = if (settings.showVirtualKeys) View.VISIBLE else View.GONE
        if (reload) webView.reload()
    }

    private fun showSettings() {
        RunnerDialogs.showSettings(
            activity = this,
            preferences = preferences,
            onApply = { next ->
                applyRuntimeSettings(next, reload = false)
                webView.loadUrl(next.siteUrl)
                SafeLog.add("settings", "applied and reloaded host=${Uri.parse(next.siteUrl).host.orEmpty()}")
            },
            onClearData = ::clearBrowsingData,
        )
    }

    private fun clearBrowsingData() {
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            runOnUiThread {
                webView.clearCache(true)
                webView.clearHistory()
                WebStorage.getInstance().deleteAllData()
                webView.loadUrl(preferences.read().siteUrl)
            }
        }
        SafeLog.add("data", "requested cookie/storage/cache removal")
    }

    private fun dispatchKeyToWebView(keyCode: Int, down: Boolean) {
        webView.requestFocus()
        val now = SystemClock.uptimeMillis()
        val action = if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
        webView.dispatchKeyEvent(KeyEvent(now, now, action, keyCode, 0))
    }

    private fun openPopup(): WebView {
        closePopup()
        val layer = FrameLayout(this).apply { setBackgroundColor(Color.WHITE) }
        val child = createWebView()
        layer.addView(child, matchParent())

        val close = TextView(this).apply {
            text = "关闭登录窗口"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.control_pill)
            setOnClickListener { closePopup() }
        }
        layer.addView(
            close,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END,
            ).apply { setMargins(0, dp(10f), dp(10f), 0) },
        )
        root.addView(layer, matchParent())
        popupLayer = layer
        popupWebView = child
        SafeLog.add("window", "opened login popup")
        return child
    }

    private fun closePopup(expected: WebView? = null) {
        val current = popupWebView ?: return
        if (expected != null && expected !== current) return
        popupLayer?.let { root.removeView(it) }
        current.stopLoading()
        current.destroy()
        popupLayer = null
        popupWebView = null
        SafeLog.add("window", "closed login popup")
    }

    private fun confirmExternalLogin(uri: Uri) {
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        AlertDialog.Builder(this)
            .setTitle("交给 QQ / TIM 打开？")
            .setMessage("系统会把这次登录请求交给已安装的 QQ 或 TIM。请只在信任该应用时继续；本应用不会读取回调中的凭据。")
            .setPositiveButton("打开") { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (error: ActivityNotFoundException) {
                    Toast.makeText(this, "未找到可处理该链接的应用", Toast.LENGTH_SHORT).show()
                } catch (error: SecurityException) {
                    Toast.makeText(this, "系统拒绝了外部登录请求", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
        SafeLog.add("window", "requested user confirmation for external scheme=$scheme")
    }

    private fun showErrorPage(target: WebView, code: Int, description: String?, host: String) {
        errorTarget = WeakReference(target)
        val raw = runCatching {
            assets.open("error.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse { "<html><body><h1>页面加载失败</h1><p>错误码 $code</p></body></html>" }
        val safeDetail = "错误码：$code · 主机：${host.ifBlank { "未知" }} · ${description.orEmpty()}"
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        target.loadDataWithBaseURL(
            "https://local.invalid/",
            raw.replace("__ERROR_DETAIL__", safeDetail),
            "text/html",
            "UTF-8",
            null,
        )
    }

    private fun enterImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.decorView.windowInsetsController?.apply {
                hide(WindowInsets.Type.systemBars())
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        }
    }

    private fun matchParent(): FrameLayout.LayoutParams =
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    override fun onResume() {
        super.onResume()
        webView.onResume()
        popupWebView?.onResume()
        enterImmersiveMode()
    }

    override fun onPause() {
        popupWebView?.onPause()
        webView.onPause()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersiveMode()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        enterImmersiveMode()
        virtualMouse.invalidate()
    }

    @Deprecated("Deprecated in the platform API")
    override fun onBackPressed() {
        when {
            popupLayer != null -> closePopup()
            webView.canGoBack() -> webView.goBack()
            else -> super.onBackPressed()
        }
    }

    override fun onDestroy() {
        closePopup()
        bridge.close()
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.destroy()
        super.onDestroy()
    }

    private inner class RocoWebViewClient : WebViewClient() {
        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest,
        ): WebResourceResponse? = interceptor.intercept(request)

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
            if (scheme == "http" || scheme == "https" || scheme == "about") return false
            if (scheme in externalLoginSchemes) {
                confirmExternalLogin(uri)
            } else {
                SafeLog.add("window", "blocked unsupported scheme=$scheme")
            }
            return true
        }

        override fun onPageFinished(view: WebView, url: String) {
            super.onPageFinished(view, url)
            interceptor.fallbackBootstrap(url)?.let { javaScript ->
                view.evaluateJavascript(javaScript, null)
            }
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError,
        ) {
            val host = request.url.host.orEmpty()
            SafeLog.add("network", "main error code=${error.errorCode} host=$host")
            if (request.isForMainFrame) {
                showErrorPage(view, error.errorCode, error.description?.toString(), host)
            }
        }

        override fun onReceivedHttpError(
            view: WebView,
            request: WebResourceRequest,
            errorResponse: WebResourceResponse,
        ) {
            val host = request.url.host.orEmpty()
            SafeLog.add("http", "status=${errorResponse.statusCode} host=$host")
            if (request.isForMainFrame && errorResponse.statusCode >= 500) {
                showErrorPage(view, errorResponse.statusCode, errorResponse.reasonPhrase, host)
            }
        }
    }

    private inner class RocoChromeClient : WebChromeClient() {
        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message,
        ): Boolean {
            val child = openPopup()
            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
            transport.webView = child
            resultMsg.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView) {
            closePopup(window)
        }

        override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
            val missingProxy = MISSING_PROXY_PATTERN.find(consoleMessage.message())
            if (missingProxy != null) {
                SafeLog.add("ruffle", "missing proxy for ${missingProxy.groupValues[1]}:${missingProxy.groupValues[2]}")
            } else if (consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                val sourceHost = runCatching { Uri.parse(consoleMessage.sourceId()).host }.getOrNull().orEmpty()
                SafeLog.add("webconsole", "error line=${consoleMessage.lineNumber()} host=$sourceHost")
            }
            return super.onConsoleMessage(consoleMessage)
        }
    }

    private inner class ErrorPageBridge {
        @JavascriptInterface
        fun reloadPage() {
            runOnUiThread {
                (errorTarget?.get() ?: webView).loadUrl(preferences.read().siteUrl)
            }
        }

        @JavascriptInterface
        fun openSettings() {
            runOnUiThread(::showSettings)
        }

        @JavascriptInterface
        fun openLogs() {
            runOnUiThread { RunnerDialogs.showLogs(this@MainActivity) }
        }
    }

    companion object {
        private val externalLoginSchemes = setOf("wtloginmqq", "mqqapi", "mqqwpa", "tim")
        private val MISSING_PROXY_PATTERN =
            Regex("Missing WebSocket proxy for host ([a-z0-9.-]+\\.17roco\\.qq\\.com), port (443)")
    }
}
