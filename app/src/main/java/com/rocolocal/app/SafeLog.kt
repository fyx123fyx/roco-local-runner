package com.rocolocal.app

import android.util.Log
import java.util.ArrayDeque

object SafeLog {
    private const val TAG = "RocoLocal"
    private const val MAX_LINES = 240
    private val lines = ArrayDeque<String>()

    @Synchronized
    fun add(category: String, detail: String) {
        val cleanCategory = category.filter { it.isLetterOrDigit() || it == '-' }.take(32)
        val cleanDetail = sanitize(detail).take(220)
        val line = "${System.currentTimeMillis()} [${cleanCategory.ifEmpty { "event" }}] $cleanDetail"
        if (lines.size >= MAX_LINES) lines.removeFirst()
        lines.addLast(line)
        Log.i(TAG, line.substringAfter(' '))
    }

    @Synchronized
    fun snapshot(): List<String> = lines.toList()

    internal fun sanitize(value: String): String {
        if (value.isBlank()) return ""
        val withoutQuery = value.replace(Regex("(https?://[^/\\s?]+)[^\\s]*"), "$1/[redacted]")
        return withoutQuery
            .replace(Regex("(?i)(cookie|token|ticket|skey|uin|p_skey|access_token)=([^&\\s]+)"), "$1=[redacted]")
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }
}
