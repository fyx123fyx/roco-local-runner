package com.rocolocal.app

import android.app.Activity

data class AssistantStatus(
    val title: String,
    val available: Boolean,
    val summary: String,
)

sealed interface AssistantLaunchResult {
    data class Launched(val provider: String) : AssistantLaunchResult
    data class Unavailable(val reason: String) : AssistantLaunchResult
}

interface AssistantProvider {
    val id: String
    fun status(): AssistantStatus
    fun launch(activity: Activity): AssistantLaunchResult
}

object WukongAssistantProvider : AssistantProvider {
    override val id: String = "wukong"

    override fun status(): AssistantStatus = AssistantStatus(
        title = "悟空辅助（未集成）",
        available = false,
        summary = """
            官网公开列出了 PC 端“悟空神辅”和 Android APK“掌上悟空”。
            公开说明包含自动刷级、自动活动、免币恢复和 WPE 封包编辑，可能违反游戏协议并带来封号风险。
            目前没有用户提供的、可核验签名与权限的原版 APK，也没有在本机验证它在荣耀 30 Pro 上可用。
            因此本版本只保留说明入口，不会下载、安装、启动或注入任何未经验证的辅助程序。
        """.trimIndent(),
    )

    override fun launch(activity: Activity): AssistantLaunchResult = AssistantLaunchResult.Unavailable(
        "未提供可核验的官方 APK 与本机兼容性证据，且自动化/封包编辑功能存在明确合规风险。",
    )
}
