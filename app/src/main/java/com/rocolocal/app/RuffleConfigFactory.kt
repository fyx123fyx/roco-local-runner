package com.rocolocal.app

object RuffleConfigFactory {
    private val allowedOrigins = setOf(
        "https://17roco.qq.com",
        "https://web2.17roco.qq.com",
    )

    data class RuntimeConfig(
        val origin: String,
        val bridgePort: Int,
        val token: String,
        val settings: RunnerSettings,
    )

    fun isOfficialOrigin(origin: String): Boolean = origin in allowedOrigins

    fun buildHtmlInjection(config: RuntimeConfig): String {
        require(isOfficialOrigin(config.origin))
        return """
            <script>
              window.__rocoRuffleBootstrap = true;
              ${buildConfigAssignment(config)}
            </script>
            <script src="/__roco/ruffle/ruffle.js"></script>
        """.trimIndent()
    }

    fun buildDynamicBootstrap(config: RuntimeConfig): String {
        require(isOfficialOrigin(config.origin))
        val source = "/__roco/ruffle/ruffle.js"
        return """
            (function(){
              if (window.__rocoRuffleBootstrap) return;
              window.__rocoRuffleBootstrap = true;
              ${buildConfigAssignment(config)}
              var s = document.createElement('script');
              s.src = '$source';
              s.async = true;
              (document.head || document.documentElement).appendChild(s);
            })();
        """.trimIndent()
    }

    private fun buildConfigAssignment(config: RuntimeConfig): String {
        val quality = when (config.settings.quality) {
            "medium", "high" -> config.settings.quality
            else -> "low"
        }
        val fontRenderer = if (config.settings.deviceFontCanvas) "canvas" else "embedded"
        val proxyEntries = if (config.bridgePort > 0 && config.token.isNotBlank()) {
            buildList {
                add(proxyObject("dir.17roco.qq.com", config))
                add(proxyObject("stat.17roco.qq.com", config))
                GameSocketPolicy.zoneHosts(config.settings.zoneLimit).forEach { host ->
                    add(proxyObject(host, config))
                }
            }.joinToString(",")
        } else {
            ""
        }

        return """
            ${PIXEL_RATIO_CAP_SCRIPT}
            window.RufflePlayer = window.RufflePlayer || {};
            window.RufflePlayer.config = Object.assign({}, window.RufflePlayer.config || {}, {
              publicPath: "${config.origin}/__roco/ruffle/",
              polyfills: true,
              quality: "$quality",
              scale: "showAll",
              forceScale: true,
              allowFullscreen: true,
              autoplay: "on",
              unmuteOverlay: "hidden",
              letterbox: "on",
              upgradeToHttps: false,
              logLevel: "error",
              deviceFontRenderer: "$fontRenderer",
              socketProxy: [$proxyEntries]
            });
            $STAGE_FIT_SCRIPT
        """.trimIndent()
    }

    private fun proxyObject(host: String, config: RuntimeConfig): String {
        val proxyUrl = "ws://127.0.0.1:${config.bridgePort}/ws/${config.token}?host=$host&port=443"
        return "{\"host\":\"$host\",\"port\":443,\"proxyUrl\":\"$proxyUrl\"}"
    }

    private val STAGE_FIT_SCRIPT = """
        (function () {
          if (window.top !== window.self) return;
          var styleId = 'roco-local-stage-fit';
          var bound = false;
          function apply() {
            var frame = document.getElementById('mainiframe');
            if (!frame) return false;
            var scale = Math.min(window.innerWidth / 960, window.innerHeight / 560);
            var style = document.getElementById(styleId);
            if (!style) {
              style = document.createElement('style');
              style.id = styleId;
              (document.head || document.documentElement).appendChild(style);
            }
            style.textContent =
              'html,body{margin:0!important;padding:0!important;width:100%!important;height:100%!important;' +
              'overflow:hidden!important;background:#000!important}' +
              'body *{visibility:hidden!important}' +
              '#mainiframe{visibility:visible!important;position:fixed!important;left:50%!important;' +
              'top:50%!important;width:960px!important;height:560px!important;border:0!important;' +
              'transform:translate(-50%,-50%) scale(' + scale + ')!important;' +
              'transform-origin:center center!important;z-index:2147483000!important}';
            if (!bound) {
              bound = true;
              window.addEventListener('resize', apply);
              if (window.visualViewport) {
                window.visualViewport.addEventListener('resize', apply);
              }
            }
            return true;
          }
          if (!apply()) {
            var tries = 0;
            var timer = setInterval(function () {
              if (apply() || ++tries > 24) clearInterval(timer);
            }, 250);
            var observer = new MutationObserver(function () {
              if (apply()) observer.disconnect();
            });
            if (document.documentElement) {
              observer.observe(document.documentElement, { childList: true, subtree: true });
            }
            setTimeout(function () { observer.disconnect(); }, 6000);
          }
        })();
    """.trimIndent()

    private val PIXEL_RATIO_CAP_SCRIPT = """
        (function () {
          try {
            Object.defineProperty(window, 'devicePixelRatio', {
              configurable: true,
              get: function () { return 1; }
            });
          } catch (ignored) {}
        })();
    """.trimIndent()
}
