# 调研与交付报告

调研日期：2026-12-29。以下将“已验证事实”“工程实现”和“真机待确认”分开记录。

## A. 调研结论与待确认项

### 网页入口与登录

- 官方入口 `https://17roco.qq.com/` 返回 200，页面标题为“洛克王国-Roco kingdom-官方网站”。首页仍检测 Flash，并引用 `//res.17roco.qq.com/preloader.swf`。
- `https://17roco.qq.com/default.html` 引用 `//res.17roco.qq.com/swf/ROCO-Z8.swf?b`；`login.html` 加载 `xui.ptlogin2.qq.com/js/ptlogin_v1.js`，并跳转 QQ OAuth 的 `graph.qq.com/oauth2.0/show`。官网首页脚本在未检测到登录 Cookie 时加载 `login.html`，检测到登录状态后请求 `web2.17roco.qq.com/fcgi-bin/login2`。
- 直接匿名访问 `web2.17roco.qq.com/fcgi-bin/login2` 在本次探测中返回 502，不能把这个响应当作游戏入口。正确入口仍应从官方首页完成 QQ 登录。
- `curl` 只证明服务器当前响应和页面结构，不代表 Honor 30 Pro 的 WebView 已通过 QQ 验证码、登录回跳和选服。

### Flash 与兼容层

- 官网是 SWF/Flash 经典版，不是 HTML5 页面。Android WebView 本身没有 Flash 插件，必须依赖 Ruffle 一类运行时。
- Ruffle v0.8.0 官方 self-hosted 包包含 `ruffle.js` 和两个 WebAssembly 文件，许可为 MIT OR Apache-2.0；配置接口确认支持 `socketProxy`，每项格式为 `{host, port, proxyUrl}`。
- 公开项目 `coderleexl/roco-app` 的 README 记录：魅族 21 已实测登录、选服、地图和回合战斗；其架构使用 GeckoView、Ruffle、限定目标的 WebSocket→TCP 桥、跨域适配、字体与 GPU 处理。它同时记录了活动 `ioError`、卡顿和长期稳定性问题。
- `coderleexl/roco-app` 当前仓库未发现 LICENSE 文件，GitHub license API 返回 404。因此本项目未复制其源码，只参考公开问题清单和架构约束，采用独立实现。
- `Earthink030918/mole-flash-android` 为 MIT 许可的摩尔庄园兼容层笔记，证明 WebView + Ruffle + 本地 Socket 桥是可行结构，但它不是洛克王国的兼容性证明。

### 悟空辅助

- 官网 `http://www.5kfz.com/` 列出 PC 端“悟空神辅”和移动端“掌上悟空”。移动官网列出版本 5.1.8、约 22.2 MB，公开功能包括刷级、活动、免币恢复和 WPE 封包编辑。
- 官方蓝奏分享页标题为 `掌上悟空 Ver5.1.8.apk`，说明存在 Android APK 形态；本次仅读取公开页面元数据，没有下载、安装、反编译或运行 APK。
- 官网免责声明明确写明辅助可能违反部分游戏协议、可能导致突破游戏限制，并称相关后果由用户承担。WPE、自动活动和自动刷级不属于本项目应内置或自动执行的功能。
- 待确认：原始 APK 的 SHA-256、签名证书、包名、权限、目标 SDK、是否依赖无障碍/Root、是否包含动态加载或封包修改、Honor 30 Pro 兼容性、官方授权与隐私政策。

## B. 推荐技术方案与取舍

当前工程采用以下 MVP 路线：

1. Kotlin + 标准 Android Activity/WebView，横屏沉浸、常亮、桌面 UA、Cookie、DOM Storage、登录弹窗和 QQ 深链人工确认。
2. 只重写官方两个 HTTPS 文档源的 GET HTML 响应，把 Ruffle 配置和脚本插到页面末尾；Ruffle 资源由本地拦截 URL 提供。
3. Ruffle `socketProxy` 指向 `127.0.0.1` 的受限桥；桥只接受两个官方 Origin，只连接 `dir/stat/zoneN.17roco.qq.com:443`，不解析、保存或记录封包。
4. 提供纯触屏、虚拟鼠标和虚拟按键三种输入路径；系统登录深链必须由用户确认后交给 QQ/TIM。
5. `AssistantProvider` 保留最终扩展点；目前 `WukongAssistantProvider` 永远返回不可启动，不触碰 APK、无障碍或外部自动化。

取舍：WebView 方案体积和工程复杂度较低，也便于先验证页面、输入与桥。它的风险是 QQ/Flash 的跨域、设备字体、GPU 和 Ruffle WebExtension 行为比 GeckoView 更容易失败。若荣耀 30 Pro 实测不能进入服务器列表，下一阶段应把 `GameHost` 宿主替换为 GeckoView + Ruffle WebExtension，并保留现有设置、输入层、受限桥和辅助抽象层。

不采用的方向：

- 不伪造“HTML5 官网入口”。
- 不把游戏 SWF/资源打包进 APK 或本仓库。
- 不关闭 TLS 证书校验、不修改系统代理/VPN/TUN、不开放任意 TCP 转发。
- 不复制无明确许可证的第三方实现。

## C. MVP 任务清单与验收标准

| 任务 | 当前状态 | 验收标准 |
| --- | --- | --- |
| Android Studio 工程与依赖锁定 | 已实现并通过构建 | `gradlew testDebugUnitTest lintDebug assembleDebug` 通过 |
| 官方入口、QQ 网页登录、登录弹窗 | 已实现；真机到达 QQ 授权页 | 荣耀 30 Pro 上已显示扫码/密码登录；用户完成本人账号授权后的回跳待测 |
| Ruffle 本地资源注入 | 已实现并在真机加载主 SWF | 主舞台正常显示；活动资源和登录后 SWF 仍待回归 |
| 受限 Socket 桥 | 已实现代码与单测 | 目录服连接并收到选服列表；游戏区服连接并可移动/战斗，待测 |
| 桌面 UA、横屏、全屏、常亮、存储 | 已实现代码 | 旋转/切后台/返回后不丢状态，待测 |
| 虚拟鼠标与虚拟按键 | 已实现代码 | 真实 WebView 接收 hover、左键、拖拽、滚轮和键盘；待测 |
| 设置、错误页、日志、清除数据 | 已实现代码 | 设置重载、错误页按钮、日志脱敏、清除后要求重新登录 |
| 悟空辅助占位 | 已实现 | UI 明确显示未集成，不会启动或下载 APK |

MVP 的最终验收仍是“能登录、能选服、能进入地图并进行基本回合战斗”。在这些真机项完成前，本工程只能标为可编译原型。

## D. 最终版任务清单与验收标准

1. 在 Honor 30 Pro 完成登录、选服、地图、战斗、聊天和活动的逐项回归；记录 WebView/Chromium 版本、GPU、内存与错误阶段。
2. 若 WebView 的 CORS、字体、Socket 或渲染链路失败，替换为 GeckoView + Ruffle WebExtension，并保留现有范围策略与日志脱敏。
3. 为字体渲染、弱网恢复、Ruffle panic、进程回收、QQ 回跳和后台恢复增加可复现测试；不把本地壳帧率当作游戏帧率。
4. 辅助功能只有在用户提供可核验原版 APK 和明确授权后才进入合规评审。优先方案是仅展示说明，最多允许用户从系统安装后人工启动；不自动安装、不申请无障碍、不注入游戏进程、不编辑封包、不实现自动任务。
5. 若评审认为辅助 APK 涉及绕过规则、数据修改或反作弊冲突，则停止集成并保留证据与不可行说明，不能为了“最终版齐全”而虚假上线。

## E. Android Studio 项目结构

```text
app/
  build.gradle.kts
  src/main/AndroidManifest.xml
  src/main/assets/error.html
  src/main/assets/ruffle/                  # Ruffle 0.8.0 官方未修改资源
  src/main/assets/legal/RUFFLE_NOTICE.txt
  src/main/java/com/rocolocal/app/
    MainActivity.kt                        # 宿主、WebView、弹窗、生命周期与错误页
    RuffleRequestInterceptor.kt            # 官方 HTML 注入与本地 wasm 服务
    RuffleConfigFactory.kt                 # Ruffle 配置及限定 socketProxy
    WebSocketTcpBridge.kt                  # 回环 WebSocket→TCP 桥
    GameSocketPolicy.kt                    # 目标与公网地址校验
    VirtualMouseView.kt                    # 虚拟鼠标
    VirtualKeysView.kt                     # 虚拟按键
    RunnerDialogs.kt                       # 设置、日志与辅助说明
    AssistantProvider.kt                   # 辅助抽象层与不可用占位
    AppPreferences.kt
    SafeLog.kt
  src/test/java/com/rocolocal/app/           # 策略与配置单测
docs/
  DELIVERY_REPORT.md
  TESTING.md
```

## F. 完整关键代码

完整源码已写入上列文件。关键入口为 [MainActivity.kt](../app/src/main/java/com/rocolocal/app/MainActivity.kt)、[RuffleRequestInterceptor.kt](../app/src/main/java/com/rocolocal/app/RuffleRequestInterceptor.kt)、[WebSocketTcpBridge.kt](../app/src/main/java/com/rocolocal/app/WebSocketTcpBridge.kt) 与 [VirtualMouseView.kt](../app/src/main/java/com/rocolocal/app/VirtualMouseView.kt)。

## G. 构建、安装与测试

见 [TESTING.md](TESTING.md)。

本次实际验证记录（2026-12-29，纯 ASCII 临时副本构建 + 荣耀 30 Pro 真机运行）：

- `testDebugUnitTest`：3 个测试类、7 个测试全部通过，覆盖官方 Socket 目标白名单、区服映射上限、私有/保留地址拒绝、Ruffle 配置范围和日志 URL/凭据字段脱敏。
- `lintDebug`：0 个错误、2 个有意保留的警告——固定横屏（产品要求）和允许旧官网明文兼容（历史页面需要）。
- `assembleDebug`：通过；最新 `0.1.3-mvp`（versionCode 4）APK 12,882,653 字节，`apksigner` 验证 v2 签名通过，签名证书为 `CN=Android Debug`。
- APK SHA-256：`B91ACF50491EFC3D62FE7A9266B199D004A9D77F5C6D08F2FED0B6C826D418A4`。
- 工作区路径含中文时，AGP 需要 `android.overridePathCheck=true`；本机 Gradle 8.9 的 JUnit 工作进程在该路径下无法加载测试类，因此在 ASCII 副本完成单测和最终构建。这是构建工具路径问题，不是测试断言失败。
- 真机型号 EBG-AN00、Android 12/API 31、arm64-v8a。`0.1.0` 首次启动曾因在 `setContentView()` 前调用沉浸式 API，触发荣耀 `PhoneWindow.getInsetsController()` 空指针；`0.1.1` 已改为内容视图创建后再进入沉浸式。
- `0.1.1` 真机冷启动通过，进程保持前台且没有 `AndroidRuntime` 异常；Ruffle 已加载 `ROCO-Z8.swf`。`res.17roco.qq.com` 的 Ruffle GET 资源由限定官方 Origin 的适配层返回，解决主资源 CORS；网页 960×560 舞台自动等比缩放居中，底部“开始”按钮完整可见。
- 已通过真机点击“开始”进入官方 QQ 扫码/密码授权页。出于账号安全，未代替用户输入账号、扫描二维码或提交授权；因此登录回跳、选服、目录/区服 Socket、地图、战斗、字体和性能仍未验收。
- 2026-12-30 用户完成登录后，自研 WebView `0.1.2`/`0.1.3` 到达加载 100%，但 V8 渲染进程匿名内存接近 528 MB 后触发 Ruffle WASM `alloc::handle_alloc_error`。异常栈位于 XML 对象扩容、音频 Buffer 和运行时追踪；应用进程自身约 279 MB，WebView 渲染进程约 629 MB PSS。DPR=1、`quality=low`、Ruffle 0.7.1 和 embedded 字体均已启用，仍受 WebView 单 WASM 堆限制。
- 同机对照安装 GitHub 正式版 `coderleexl/roco-app` 0.2.0（包名 `io.github.coderleexl.rocoapp`，APK SHA-256 `33DEC52FE5D255C7166092DC3FFD0EB57753663AD0E717EB960E654EA3B6A80F`，v2/v3 签名通过）。该版本基于 GeckoView + Ruffle，实际完成登录并进入游戏主界面，角色、宠物栏和地图入口正常显示。结论：当前可玩路线为“时光匣”；自研项目若继续推进，需要重构为 GeckoView 宿主。

## H. 风险、合规提示与阻塞项

- 账户风险：辅助官网自述可能违反游戏协议；自动刷级、WPE 封包编辑和绕过受限功能存在封号、破坏公平和数据风险。
- 安全风险：未核验第三方 APK 的签名、权限和更新链路前，不应让浏览器壳加载其 DEX、脚本或 WebView 页面。
- 兼容风险：WebView 不是 GeckoView；QQ 登录弹窗、Flash 跨域、中文字体、GPU panic、区服编号和活动资源仍可能失败。
- 性能风险：Ruffle WebAssembly 和游戏特效可能造成高内存/卡顿；本原型尚未做逐帧和内存验收。
- 法律风险：《洛克王国》名称、素材和程序归权利人所有；本项目不包含或分发游戏内容，不宣称获得腾讯授权。
- 阻塞项：没有 Honor 30 Pro 真机测试、没有用户提供的悟空 APK 与授权材料、没有验证 QQ 登录回跳和服务器列表。

## I. 下一步需要用户提供的信息

1. Honor 30 Pro 上安装调试 APK 后的结果、`adb logcat -s RocoLocal:V` 日志和出错步骤；不要发送 Cookie、二维码、验证码或带票据的链接。
2. 若继续推进悟空辅助：官方原版 APK 的 SHA-256 与签名信息、来源、授权/购买凭证、目标设备上的人工安装结果，以及对“只做人工启动，不做自动任务、无障碍、注入和封包编辑”的确认。
3. 若 WebView 路线真机不通过，是否允许切换到 GeckoView + Ruffle WebExtension 的最终版路线。
