package com.rocolocal.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuffleConfigFactoryTest {
    private val settings = RunnerSettings(
        siteUrl = AppPreferences.DEFAULT_SITE_URL,
        desktopUserAgent = true,
        showVirtualMouse = false,
        showVirtualKeys = false,
        deviceFontCanvas = true,
        quality = "low",
        zoneLimit = 128,
    )

    @Test
    fun generatedConfigIsScopedToOfficialTargets() {
        val output = RuffleConfigFactory.buildHtmlInjection(
            RuffleConfigFactory.RuntimeConfig(
                origin = "https://17roco.qq.com",
                bridgePort = 43210,
                token = "fixed-token",
                settings = settings,
            ),
        )

        assertTrue(output.contains("publicPath: \"https://17roco.qq.com/__roco/ruffle/\""))
        assertTrue(output.contains("host\":\"dir.17roco.qq.com\""))
        assertTrue(output.contains("host\":\"zone128.17roco.qq.com\""))
        assertFalse(output.contains("zone129.17roco.qq.com"))
        assertFalse(output.contains("evil.test"))
        assertTrue(output.contains("deviceFontRenderer: \"canvas\""))
        assertTrue(output.contains("quality: \"low\""))
        assertTrue(output.contains("devicePixelRatio"))
        assertTrue(output.contains("return 1;"))
    }

    @Test
    fun failedBridgeProducesNoFakeProxyEntries() {
        val output = RuffleConfigFactory.buildHtmlInjection(
            RuffleConfigFactory.RuntimeConfig(
                origin = "https://web2.17roco.qq.com",
                bridgePort = 0,
                token = "unused",
                settings = settings,
            ),
        )
        assertTrue(output.contains("socketProxy: []"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonOfficialOrigin() {
        RuffleConfigFactory.buildHtmlInjection(
            RuffleConfigFactory.RuntimeConfig(
                origin = "https://evil.test",
                bridgePort = 1234,
                token = "token",
                settings = settings,
            ),
        )
    }
}
