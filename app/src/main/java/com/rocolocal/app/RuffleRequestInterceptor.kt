package com.rocolocal.app

import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Injects the official Ruffle self-hosted build into the two official Roco document origins and
 * serves the bundled WebAssembly files locally. Only GET HTML responses are rewritten.
 */
class RuffleRequestInterceptor(
    context: Context,
    private val bridge: WebSocketTcpBridge,
    private val preferences: AppPreferences,
) {
    private val assets = context.applicationContext.assets
    private val assetNames: Set<String> by lazy {
        assets.list("ruffle")?.toSet().orEmpty()
    }
    private val client = OkHttpClient.Builder()
        .cookieJar(WebViewCookieJar())
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
    private val resourceClient = OkHttpClient.Builder()
        .cookieJar(WebViewCookieJar())
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    fun intercept(request: WebResourceRequest): WebResourceResponse? {
        val uri = request.url
        if (uri.scheme != "https") return null

        if (uri.host in resourceHosts && request.method == "GET") {
            return proxyOfficialResource(request)
        }

        if (uri.host !in officialHosts) return null

        val asset = serveRuffleAsset(uri)
        if (asset != null) return asset

        if (request.method != "GET" || !isHtmlRequest(request, uri)) return null
        return rewriteOfficialHtml(request)
    }

    fun fallbackBootstrap(pageUrl: String): String? {
        val uri = Uri.parse(pageUrl)
        if (uri.scheme != "https" || uri.host !in officialHosts) return null
        return RuffleConfigFactory.buildDynamicBootstrap(currentConfig(originOf(uri)))
    }

    private fun serveRuffleAsset(uri: Uri): WebResourceResponse? {
        val prefix = "/__roco/ruffle/"
        if (!uri.path.orEmpty().startsWith(prefix)) return null
        val name = uri.path.orEmpty().removePrefix(prefix)
        if (name.contains('/') || name.contains('\\') || name == ".." || name !in assetNames) {
            return null
        }

        val mime = when {
            name.endsWith(".js") -> "application/javascript"
            name.endsWith(".wasm") -> "application/wasm"
            name.endsWith(".json") -> "application/json"
            else -> "text/plain"
        }
        val charset = if (mime.startsWith("text/") || mime.endsWith("json")) "UTF-8" else null
        val headers = mapOf(
            "Cache-Control" to "public, max-age=86400",
            "Access-Control-Allow-Origin" to "*",
            "Cross-Origin-Resource-Policy" to "cross-origin",
        )
        return WebResourceResponse(mime, charset, 200, "OK", headers, assets.open("ruffle/$name"))
    }

    private fun isHtmlRequest(request: WebResourceRequest, uri: Uri): Boolean {
        val headers = request.requestHeaders.mapKeys { it.key.lowercase(Locale.ROOT) }
        val accept = headers["accept"].orEmpty()
        val path = uri.path.orEmpty()
        return accept.contains("text/html", ignoreCase = true) ||
            path == "/" || path.endsWith(".html") || path == "/fcgi-bin/login2"
    }

    private fun rewriteOfficialHtml(request: WebResourceRequest): WebResourceResponse? {
        val uri = request.url
        val incoming = request.requestHeaders.mapKeys { it.key.lowercase(Locale.ROOT) }
        val builder = Request.Builder().url(uri.toString())
        val settings = preferences.read()
        builder.header("User-Agent", if (settings.desktopUserAgent) UserAgents.DESKTOP else incoming["user-agent"] ?: UserAgents.DESKTOP)
        allowedForwardHeaders.forEach { name ->
            val value = incoming[name]
            if (!value.isNullOrBlank()) builder.header(name, value)
        }

        val response = try {
            client.newCall(builder.build()).execute()
        } catch (error: Exception) {
            SafeLog.add("http-bridge", "fetch failed for ${uri.host}: ${error.javaClass.simpleName}")
            return null
        }

        response.use {
            if (!response.isSuccessful || response.code != 200) return null
            val contentType = response.header("Content-Type").orEmpty()
            if (!contentType.startsWith("text/html", ignoreCase = true)) return null
            val bytes = response.body?.bytes() ?: return null
            if (bytes.size > MAX_HTML_BYTES) return null

            val mime = contentType.substringBefore(';').trim().ifEmpty { "text/html" }
            val charset = CHARSET_PATTERN.find(contentType)?.groupValues?.getOrNull(1)
            val injected = injectHtml(bytes, RuffleConfigFactory.buildHtmlInjection(currentConfig(originOf(uri))))
            val headers = linkedMapOf<String, String>()
            response.headers.forEach { (name, value) ->
                val lower = name.lowercase(Locale.ROOT)
                if (lower !in excludedResponseHeaders) headers[name] = value
            }
            headers["Cache-Control"] = "no-store"
            headers["Pragma"] = "no-cache"
            SafeLog.add("http-bridge", "rewrote HTML for ${uri.host}")
            return WebResourceResponse(
                mime,
                charset,
                200,
                "OK",
                headers,
                ByteArrayInputStream(injected),
            )
        }
    }

    /**
     * Ruffle fetches SWF resources with the Fetch API, while the official static CDN does not send
     * ACAO headers for the web2/home origins. This narrow GET-only adapter fetches public Ruffle
     * resources for the exact official origins and preserves the upstream status without rewriting
     * bodies. Redirects outside res.17roco.qq.com are rejected.
     */
    private fun proxyOfficialResource(request: WebResourceRequest): WebResourceResponse? {
        val incoming = request.requestHeaders.mapKeys { it.key.lowercase(Locale.ROOT) }
        val origin = incoming["origin"]
        if (origin != null && !RuffleConfigFactory.isOfficialOrigin(origin)) {
            SafeLog.add("resource-proxy", "blocked non-official origin")
            return null
        }

        var target = request.url
        var response = try {
            executeResourceRequest(target.toString(), incoming, preferences.read())
        } catch (error: Exception) {
            SafeLog.add("resource-proxy", "fetch failed for ${target.host}: ${error.javaClass.simpleName}")
            return null
        }

        var redirects = 0
        while (response.isRedirect && redirects < MAX_RESOURCE_REDIRECTS) {
            val location = response.header("Location")
            response.close()
            val next = if (location.isNullOrBlank()) {
                null
            } else {
                runCatching { java.net.URI(target.toString()).resolve(location) }.getOrNull()
            }
            if (next == null || next.scheme != "https" || next.host !in resourceHosts) {
                SafeLog.add("resource-proxy", "blocked off-host redirect")
                return null
            }
            target = Uri.parse(next.toString())
            redirects += 1
            response = try {
                executeResourceRequest(target.toString(), incoming, preferences.read())
            } catch (error: Exception) {
                SafeLog.add("resource-proxy", "redirect fetch failed: ${error.javaClass.simpleName}")
                return null
            }
        }
        if (response.code in 300..399) {
            response.close()
            return null
        }

        val body = response.body
        if (body == null) {
            response.close()
            return null
        }
        val contentType = response.header("Content-Type").orEmpty().ifBlank { "application/octet-stream" }
        val mime = contentType.substringBefore(';').trim()
        val charset = CHARSET_PATTERN.find(contentType)?.groupValues?.getOrNull(1)
        val headers = linkedMapOf<String, String>()
        response.headers.forEach { (name, value) ->
            val lower = name.lowercase(Locale.ROOT)
            if (lower !in excludedResourceResponseHeaders) headers[name] = value
        }
        if (origin != null) {
            headers["Access-Control-Allow-Origin"] = origin
            headers["Access-Control-Allow-Credentials"] = "true"
            headers["Vary"] = "Origin"
        }
        SafeLog.add("resource-proxy", "served ${target.host} status=${response.code}")
        return WebResourceResponse(
            mime,
            charset,
            response.code,
            response.message.ifBlank { "OK" },
            headers,
            body.byteStream(),
        )
    }

    private fun executeResourceRequest(
        url: String,
        incoming: Map<String, String>,
        settings: RunnerSettings,
    ): okhttp3.Response {
        val builder = Request.Builder().url(url)
        builder.header(
            "User-Agent",
            if (settings.desktopUserAgent) UserAgents.DESKTOP else incoming["user-agent"] ?: UserAgents.DESKTOP,
        )
        resourceForwardHeaders.forEach { name ->
            val value = incoming[name]
            if (!value.isNullOrBlank()) builder.header(name, value)
        }
        return resourceClient.newCall(builder.build()).execute()
    }

    private fun currentConfig(origin: String): RuffleConfigFactory.RuntimeConfig =
        RuffleConfigFactory.RuntimeConfig(
            origin = origin,
            bridgePort = bridge.port,
            token = bridge.token,
            settings = preferences.read(),
        )

    private fun originOf(uri: Uri): String = "${uri.scheme}://${uri.host}"

    private fun injectHtml(original: ByteArray, injection: String): ByteArray {
        val marker = "__rocoRuffleBootstrap".toByteArray(StandardCharsets.US_ASCII)
        if (indexOf(original, marker) >= 0) return original
        val injectionBytes = injection.toByteArray(StandardCharsets.UTF_8)
        val closingBody = "</body>".toByteArray(StandardCharsets.US_ASCII)
        val index = lastIndexOfIgnoreCase(original, closingBody)
        return if (index < 0) {
            original + injectionBytes
        } else {
            original.copyOfRange(0, index) + injectionBytes + original.copyOfRange(index, original.size)
        }
    }

    private fun indexOf(source: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty() || source.size < needle.size) return -1
        for (index in 0..source.size - needle.size) {
            var matches = true
            for (offset in needle.indices) {
                if (source[index + offset] != needle[offset]) {
                    matches = false
                    break
                }
            }
            if (matches) return index
        }
        return -1
    }

    private fun lastIndexOfIgnoreCase(source: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty() || source.size < needle.size) return -1
        for (index in source.size - needle.size downTo 0) {
            var matches = true
            for (offset in needle.indices) {
                val left = source[index + offset].toInt() and 0xff
                val right = needle[offset].toInt() and 0xff
                val leftLower = if (left in 'A'.code..'Z'.code) left + 32 else left
                val rightLower = if (right in 'A'.code..'Z'.code) right + 32 else right
                if (leftLower != rightLower) {
                    matches = false
                    break
                }
            }
            if (matches) return index
        }
        return -1
    }

    private class WebViewCookieJar : CookieJar {
        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val raw = CookieManager.getInstance().getCookie(url.toString()) ?: return emptyList()
            return raw.split(';').mapNotNull { item -> Cookie.parse(url, item.trim()) }
        }

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val manager = CookieManager.getInstance()
            cookies.forEach { cookie -> manager.setCookie(url.toString(), cookie.toString()) }
            manager.flush()
        }
    }

    companion object {
        private const val MAX_HTML_BYTES = 8 * 1024 * 1024
        private const val MAX_RESOURCE_REDIRECTS = 3
        private val officialHosts = setOf("17roco.qq.com", "web2.17roco.qq.com")
        private val resourceHosts = setOf("res.17roco.qq.com")
        private val CHARSET_PATTERN = Regex("(?i)charset\\s*=\\s*[\"']?([^;\"'\\s]+)")
        private val allowedForwardHeaders = setOf(
            "accept",
            "accept-language",
            "referer",
            "origin",
            "x-requested-with",
        )
        private val resourceForwardHeaders = setOf(
            "accept",
            "accept-language",
            "referer",
            "origin",
            "range",
        )
        private val excludedResponseHeaders = setOf(
            "content-length",
            "content-encoding",
            "content-type",
            "set-cookie",
            "transfer-encoding",
            "connection",
            "keep-alive",
            "cache-control",
        )
        private val excludedResourceResponseHeaders = setOf(
            "content-length",
            "content-encoding",
            "content-type",
            "set-cookie",
            "transfer-encoding",
            "connection",
            "keep-alive",
            "access-control-allow-origin",
            "access-control-allow-credentials",
        )
    }
}
