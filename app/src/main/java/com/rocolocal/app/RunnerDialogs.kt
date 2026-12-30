package com.rocolocal.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

object RunnerDialogs {
    @SuppressLint("SetTextI18n")
    fun showSettings(
        activity: Activity,
        preferences: AppPreferences,
        onApply: (RunnerSettings) -> Unit,
        onClearData: () -> Unit,
    ) {
        val settings = preferences.read()
        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 20f), dp(activity, 8f), dp(activity, 20f), dp(activity, 12f))
        }

        layout.addView(label(activity, "目标地址"))
        val url = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
            setText(settings.siteUrl)
            hint = AppPreferences.DEFAULT_SITE_URL
        }
        layout.addView(url, matchWrap())
        layout.addView(hint(activity, "默认使用已核实的官方入口；仅在你知道其他可用入口时修改。"))

        layout.addView(space(activity, 12f))
        layout.addView(label(activity, "浏览器与 Flash"))
        val desktopUa = check(activity, "桌面浏览器 UA", settings.desktopUserAgent)
        val deviceFonts = check(activity, "中文设备字体使用 Canvas 渲染（实验，可能导致 Ruffle 崩溃）", settings.deviceFontCanvas)
        layout.addView(desktopUa)
        layout.addView(deviceFonts)

        layout.addView(label(activity, "Ruffle 画质（重载后生效）"))
        val quality = Spinner(activity).apply {
            adapter = ArrayAdapter(
                activity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("流畅 low", "均衡 medium", "清晰 high"),
            )
            setSelection(
                when (settings.quality) {
                    "medium" -> 1
                    "high" -> 2
                    else -> 0
                },
            )
        }
        layout.addView(quality, matchWrap())

        layout.addView(label(activity, "预注册 Ruffle 区服编号上限（64–2048）"))
        val zoneLimit = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setText(settings.zoneLimit.toString())
        }
        layout.addView(zoneLimit, matchWrap())
        layout.addView(hint(activity, "Ruffle 需要精确的 host 映射。编号越大配置越长；超出上限的区服不会自动连接。"))

        layout.addView(space(activity, 12f))
        layout.addView(label(activity, "触屏操作"))
        val virtualMouse = check(activity, "显示虚拟鼠标触控板", settings.showVirtualMouse)
        val virtualKeys = check(activity, "显示方向键/空格/回车", settings.showVirtualKeys)
        layout.addView(virtualMouse)
        layout.addView(virtualKeys)

        layout.addView(space(activity, 16f))
        val assistant = Button(activity).apply {
            text = "悟空辅助：未集成，查看调研说明"
            isAllCaps = false
            setOnClickListener { showAssistant(activity) }
        }
        layout.addView(assistant, matchWrap())

        val clear = Button(activity).apply {
            text = "清除 Cookie、存储与网页缓存"
            isAllCaps = false
            setOnClickListener { confirmClearData(activity, onClearData) }
        }
        layout.addView(clear, matchWrap())

        val scroll = ScrollView(activity).apply { addView(layout) }
        val dialog = AlertDialog.Builder(activity)
            .setTitle("本地运行器设置")
            .setView(scroll)
            .setPositiveButton("保存并重载", null)
            .setNegativeButton("取消", null)
            .setNeutralButton("日志", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val nextUrl = url.text.toString().trim()
                val parsed = runCatching { Uri.parse(nextUrl) }.getOrNull()
                if (parsed == null || parsed.scheme !in setOf("http", "https") || parsed.host.isNullOrBlank()) {
                    Toast.makeText(activity, "请输入有效的 http/https 地址", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val zone = zoneLimit.text.toString().toIntOrNull()
                if (zone == null || zone !in 64..2048) {
                    Toast.makeText(activity, "区服编号上限必须在 64 到 2048 之间", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val next = RunnerSettings(
                    siteUrl = nextUrl,
                    desktopUserAgent = desktopUa.isChecked,
                    showVirtualMouse = virtualMouse.isChecked,
                    showVirtualKeys = virtualKeys.isChecked,
                    deviceFontCanvas = deviceFonts.isChecked,
                    quality = when (quality.selectedItemPosition) {
                        1 -> "medium"
                        2 -> "high"
                        else -> "low"
                    },
                    zoneLimit = zone,
                )
                preferences.write(next)
                onApply(next)
                dialog.dismiss()
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { showLogs(activity) }
        }
        dialog.show()
    }

    fun showLogs(activity: Activity) {
        val lines = SafeLog.snapshot()
        val content = TextView(activity).apply {
            text = if (lines.isEmpty()) "暂无日志" else lines.joinToString("\n")
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(activity, 18f), dp(activity, 12f), dp(activity, 18f), dp(activity, 12f))
        }
        val scroll = ScrollView(activity).apply { addView(content) }
        AlertDialog.Builder(activity)
            .setTitle("安全日志（不含 Cookie、参数与封包）")
            .setView(scroll)
            .setPositiveButton("关闭", null)
            .show()
    }

    fun showAssistant(activity: Activity, provider: AssistantProvider = WukongAssistantProvider) {
        val status = provider.status()
        val launch = provider.launch(activity) as? AssistantLaunchResult.Unavailable
        val message = buildString {
            append(status.summary)
            if (!status.available) {
                append("\n\n当前操作：未启动。")
                launch?.reason?.let { append("\n").append(it) }
                append("\n\n合规提示：该程序公开说明涉及自动化与封包编辑；即使单独安装，也可能违反游戏协议并导致账号处罚。")
            }
        }
        AlertDialog.Builder(activity)
            .setTitle(status.title)
            .setMessage(message)
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun confirmClearData(activity: Activity, onConfirm: () -> Unit) {
        AlertDialog.Builder(activity)
            .setTitle("清除登录数据？")
            .setMessage("会清除 WebView Cookie、DOM Storage 和网页缓存，需要重新登录。应用设置不会被清除。")
            .setPositiveButton("清除") { _, _ ->
                onConfirm()
                Toast.makeText(activity, "登录数据与缓存已清除", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun label(activity: Activity, text: String): TextView = TextView(activity).apply {
        this.text = text
        textSize = 13f
        setTextColor(0xFF20313C.toInt())
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(activity, 10f), 0, dp(activity, 3f))
    }

    private fun hint(activity: Activity, text: String): TextView = TextView(activity).apply {
        this.text = text
        textSize = 11f
        setTextColor(0xFF61717B.toInt())
        setPadding(0, dp(activity, 3f), 0, dp(activity, 2f))
    }

    private fun check(activity: Activity, text: String, checked: Boolean): CheckBox =
        CheckBox(activity).apply {
            this.text = text
            isChecked = checked
            textSize = 14f
        }

    private fun space(activity: Activity, value: Float): TextView = TextView(activity).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(activity, value))
    }

    private fun matchWrap(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun dp(activity: Activity, value: Float): Int =
        (value * activity.resources.displayMetrics.density).toInt()
}
