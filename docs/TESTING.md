# 构建与真机测试

## 工具链

- JDK 17
- Android SDK Platform 35
- Android SDK Build-Tools 35.0.0
- `adb`（Android SDK Platform-Tools）

项目根目录含中文时已启用 `android.overridePathCheck=true`。Windows 上如果 Gradle 8.9 的 `testDebugUnitTest` 报测试类 `ClassNotFoundException`，请把源码复制到纯 ASCII 路径再运行测试；编译 APK 不受该测试工作进程问题影响。

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

如缺少 `local.properties`，在 Android Studio 打开项目并指定 SDK，或写入：

```properties
sdk.dir=C\:\\Users\\你的用户名\\AppData\\Local\\Android\\Sdk
```

## 安装

```powershell
adb devices
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.rocolocal.app/.MainActivity
```

覆盖安装失败时，先核对旧包签名；如需清除旧数据，再执行 `adb uninstall com.rocolocal.app`，这会删除本地 Cookie 和设置。

## 模拟器

建议 Android 11 或以上、横屏 1920×1080、8 GB RAM、启用硬件加速。模拟器能验证页面壳、设置、错误页和输入事件通道，不能替代真实网络、QQ 登录、Mali/Adreno 驱动和 Honor 30 Pro 性能测试。

## Honor 30 Pro 真机清单

按顺序记录每一步的通过/失败，不要跳过失败阶段直接下结论：

1. 安装、首次横屏启动、常亮、切后台再返回。
2. 打开 `https://17roco.qq.com/`，确认无证书错误、页面文字编码正常。
3. 打开设置，测试桌面 UA、虚拟鼠标、虚拟按键、画质和区服上限保存重载。
4. 使用 QQ 网页登录/扫码/验证码，确认登录弹窗和回跳；只能截图脱敏后的结果。
5. 观察 Ruffle 是否替换登录相关 SWF；打开开发者工具只能用于本地调试，不导出原始登录状态。
6. 检查是否出现服务器列表；若出现，进入一个区服并测试角色移动、鼠标悬停、点击和键盘。
7. 进入普通回合战斗，检查技能文字、图标、声音、动画和退出战斗后的内存。
8. 测试虚拟鼠标：滑动悬停、点按左键、长按拖拽、双指滚动、双指轻点右键。
9. 测试虚拟按键：方向键、空格、回车、Esc，以及弹出软键盘输入中文/拼音。
10. 测试错误页和“清除 Cookie、存储与网页缓存”，确认清除后确实要求重新登录。
11. 打开“悟空辅助：未集成”，确认文字明确且按钮不会触发下载、安装或启动。

## 日志

```powershell
adb logcat -c
adb logcat -v time -s RocoLocal:V chromium:V
```

只反馈 `RocoLocal` 日志和脱敏截图。不要提交 Cookie、`skey`、`p_skey`、二维码、验证码、带票据 URL 或抓包原始账号数据。`RocoLocal` 日志只记录阶段、状态码、主机名、连接分类与错误类型，不记录 Socket 内容。

## 2026-12-29 荣耀 30 Pro 已验证进度

- EBG-AN00、Android 12/API 31、arm64-v8a 上安装 `0.1.1-mvp`（versionCode 2）成功。
- 冷启动、横屏/全屏和 Ruffle 主舞台通过，不再复现 `PhoneWindow.getInsetsController()` 闪退。
- 主 SWF 的资源 CORS 已处理，960×560 舞台已居中缩放；点击“开始”可到达 QQ 扫码/密码授权页。
- 用户本人完成 QQ 授权之后的行为仍按本页清单继续验收。

## 退出标准

- 工程检查：单元测试、Lint、Debug APK 构建均通过。
- MVP：真机完成登录、选服、进入地图、基本移动与一轮战斗；虚拟输入至少左键/悬停/方向键/回车可用。
- 最终版：在 MVP 基础上补齐已证实问题、恢复流程和辅助合规结论；未验证项目必须继续标为待确认。
