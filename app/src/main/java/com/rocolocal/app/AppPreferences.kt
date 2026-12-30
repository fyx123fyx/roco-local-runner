package com.rocolocal.app

import android.content.Context
import android.content.SharedPreferences

data class RunnerSettings(
    val siteUrl: String,
    val desktopUserAgent: Boolean,
    val showVirtualMouse: Boolean,
    val showVirtualKeys: Boolean,
    val deviceFontCanvas: Boolean,
    val quality: String,
    val zoneLimit: Int,
)

object UserAgents {
    const val DESKTOP =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
}

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("runner_settings", Context.MODE_PRIVATE)

    fun read(): RunnerSettings = RunnerSettings(
        siteUrl = prefs.getString(KEY_SITE_URL, DEFAULT_SITE_URL) ?: DEFAULT_SITE_URL,
        desktopUserAgent = prefs.getBoolean(KEY_DESKTOP_UA, true),
        showVirtualMouse = prefs.getBoolean(KEY_VIRTUAL_MOUSE, false),
        showVirtualKeys = prefs.getBoolean(KEY_VIRTUAL_KEYS, false),
        deviceFontCanvas = prefs.getBoolean(KEY_DEVICE_FONT_CANVAS, false),
        quality = prefs.getString(KEY_QUALITY, "low") ?: "low",
        zoneLimit = prefs.getInt(KEY_ZONE_LIMIT, 1024).coerceIn(64, 2048),
    )

    fun write(settings: RunnerSettings) {
        prefs.edit()
            .putString(KEY_SITE_URL, settings.siteUrl)
            .putBoolean(KEY_DESKTOP_UA, settings.desktopUserAgent)
            .putBoolean(KEY_VIRTUAL_MOUSE, settings.showVirtualMouse)
            .putBoolean(KEY_VIRTUAL_KEYS, settings.showVirtualKeys)
            .putBoolean(KEY_DEVICE_FONT_CANVAS, settings.deviceFontCanvas)
            .putString(KEY_QUALITY, settings.quality)
            .putInt(KEY_ZONE_LIMIT, settings.zoneLimit)
            .apply()
    }

    companion object {
        const val DEFAULT_SITE_URL = "https://17roco.qq.com/"
        private const val KEY_SITE_URL = "site_url"
        private const val KEY_DESKTOP_UA = "desktop_ua"
        private const val KEY_VIRTUAL_MOUSE = "virtual_mouse"
        private const val KEY_VIRTUAL_KEYS = "virtual_keys"
        private const val KEY_DEVICE_FONT_CANVAS = "device_font_canvas"
        private const val KEY_QUALITY = "quality"
        private const val KEY_ZONE_LIMIT = "zone_limit"
    }
}
