# RocoLocal（洛克王国本地运行器原型）

这是一个非官方的 Android 本地网页运行器工程。它不包含《洛克王国》游戏资源，也不代表腾讯官方客户端。默认入口是已核实的官方网站 `https://17roco.qq.com/`。

公开仓库：<https://github.com/fyx123fyx/roco-local-runner>  
最新实验版：<https://github.com/fyx123fyx/roco-local-runner/releases/tag/v0.1.3-exp>

当前代码是 `0.1.3-mvp` 工程原型，已实现：

- Kotlin Android 工程、横屏全屏、常亮、桌面 UA、DOM Storage、Cookie 与多窗口登录；
- 注入未修改的 Ruffle 0.7.1 Web 版，并本地提供 `.wasm`，不依赖 Ruffle CDN；
- 对官方 `res.17roco.qq.com` 的 Ruffle GET 资源做限定来源适配，解决主 SWF 的 CORS 阻止；
- 自动把官网 960×560 电脑舞台等比缩放并居中，避免手机横屏裁掉底部“开始”按钮；
- 仅允许官方游戏目标的本地 WebSocket→TCP 桥；
- 虚拟鼠标触控板（悬停、左键、长按拖拽、双指滚动/右键）与方向键/空格/回车/ESC；
- 设置、错误页、脱敏日志、清除登录数据；
- “悟空辅助”抽象入口，明确显示“未集成”，不会下载、安装或启动辅助 APK。

## 2026-12-30 真机结论

自研 WebView 路线在荣耀 30 Pro 上已解决启动崩溃、主 SWF、CORS、舞台适配和登录入口，但登录后的 `main.swf` 在约 100% 时触发 V8/WASM 内存上限（`alloc::handle_alloc_error`）。Ruffle 0.7.1、DPR 1.0 和关闭 Canvas 字体仍不足以稳定跨过该上限。

同机安装并核验公开项目 `coderleexl/roco-app` 的“时光匣 Android 0.2.0”正式版后，应用完成登录并进入真实游戏主界面，角色与宠物栏正常显示。因此当前实际游玩应使用“时光匣”；本仓库继续保留为自研 Android 实现，后续若继续开发，应把宿主层替换为 GeckoView，而不是继续压缩 WebView 的 WASM 堆。

## 可下载发行版

### 小凡洛克手机网页版启动入口 v1.1

这是一个首页启动入口，不是游戏本体，也不包含游戏资源或第三方“时光匣”APK。它会显示“小凡洛克手机网页版”图标，并在点击后打开已安装的时光匣。

安装顺序：

1. 从公开项目安装“时光匣 Android 0.2.0”：<https://github.com/coderleexl/roco-app/releases/tag/android-v0.2.0>
2. 下载并安装启动入口 APK：<https://github.com/fyx123fyx/roco-local-runner/releases/tag/xiaofan-mobile-web-v1.1>
3. 点击“小凡洛克手机网页版”图标即可启动。

启动入口只声明外部应用查询，不申请网络、存储、无障碍或其他敏感权限；安装后不修改时光匣包名、签名和登录数据。

### RocoLocal 实验版 0.1.3

WebView 实验源码对应的 APK 保持 Pre-release：<https://github.com/fyx123fyx/roco-local-runner/releases/tag/v0.1.3-exp>。它只用于复现官网、CORS、舞台适配和登录后 100% 的 WASM 内存阻塞，不是可玩正式版。

启动入口源码位于 `launcher/`，可用 Android Studio 构建。正式签名密钥和密码保存在本地忽略文件中，不提交到仓库。

## 重要状态

荣耀 30 Pro（EBG-AN00，Android 12/API 31）已实测：冷启动、Ruffle 主 SWF、CORS、完整舞台和 QQ 登录入口均通过；登录后的 `main.swf` 可加载到 100%，但随后触发 WebView 的 V8/WASM 内存分配上限，尚未进入选服。

最新实验 APK 为 `RocoLocal-0.1.3-mvp-debug.apk`（12,882,653 字节，versionCode 4，Android Debug 签名，不是发布签名包）。SHA-256 为 `B91ACF50491EFC3D62FE7A9266B199D004A9D77F5C6D08F2FED0B6C826D418A4`。已作为 GitHub Release 实验附件发布，不提交到源码历史；[下载 Release 附件](https://github.com/fyx123fyx/roco-local-runner/releases/download/v0.1.3-exp/RocoLocal-0.1.3-mvp-debug.apk)。

发布步骤、仓库描述和 Release 文案见 [docs/GITHUB_PUBLISH.md](docs/GITHUB_PUBLISH.md) 与 [v0.1.3-exp Release Notes](docs/releases/v0.1.3-exp.md)。

## 构建

要求：JDK 17、Android SDK Platform 35、Build-Tools 35.0.0。

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`。

安装：`adb install -r app\build\outputs\apk\debug\app-debug.apk`。

Ruffle 官方二进制及许可证位于 `app/src/main/assets/ruffle/` 和 `app/src/main/assets/legal/`。

启动入口是独立小工程，在 `launcher/` 中运行 `gradlew assembleDebug` 或在 Android Studio 中打开。

`android.overridePathCheck=true` 仅用于允许当前含中文的工作区路径。Windows 上若 `testDebugUnitTest` 因中文路径报测试类 `ClassNotFoundException`，把同一项目复制到纯 ASCII 路径运行测试即可；本项目最终验证就是从纯 ASCII 的临时副本执行的。
