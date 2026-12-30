# GitHub 发布说明

推荐仓库名：`roco-local-runner`  
推荐账户：`fyx123fyx`  
可见性：Public  
许可证：MIT（项目自有代码）；第三方组件许可证见 `THIRD_PARTY_NOTICES.md`。

## 仓库 About

> 荣耀 30 Pro 上的洛克王国经典网页版本地运行实验：Android WebView + Ruffle、登录链路修复，以及 WebView V8/WASM 内存上限的实测记录。当前不是可玩正式版。

Topics：

`android`, `kotlin`, `webview`, `ruffle`, `flash`, `harmonyos`, `honor-30-pro`, `roco-kingdom`, `experimental`, `technical-research`

## 发布前检查

1. 不提交 `dist/`、`publish/`、`archive/`、`.gradle/`、`.kotlin/` 或 `app/build/`；这些目录已在 `.gitignore` 中排除。
2. 确认仓库中没有 QQ 二维码、Cookie、账号名、宠物列表、聊天记录、设备日志中的登录票据。
3. 确认 README 明确写着：当前自研 WebView 版本只到登录后 100%，随后受 V8/WASM 堆限制；不要把实验包描述成可玩正式版。
4. 第三方“时光匣”只放链接，不复制其源码、APK、图标或资源。游戏截图只用于 B 站视频说明，不提交到 GitHub。
5. Release 附件只放实验 APK 和 SHA-256；勾选 **Set as a pre-release**。

## 初始化本地 Git 仓库

```powershell
git init -b main
git add .
git status --short
git commit -m "feat: publish RocoLocal WebView experiment v0.1.3"
git tag -a v0.1.3-exp -m "RocoLocal 0.1.3 experiment: login flow and WebView WASM limit"
```

## 创建远端并推送

先在 GitHub 创建空仓库 `fyx123fyx/roco-local-runner`，然后执行：

```powershell
git remote add origin https://github.com/fyx123fyx/roco-local-runner.git
git push -u origin main
git push origin v0.1.3-exp
```

## GitHub Release

- Tag：`v0.1.3-exp`
- Title：`RocoLocal 0.1.3 实验版：登录链路与 WebView WASM 瓶颈`
- 勾选项：Pre-release
- 正文：复制 `docs/releases/v0.1.3-exp.md`
- 附件：
  - 本地 `dist/RocoLocal-0.1.3-mvp-debug.apk`
  - `dist/SHA256SUMS.txt`

APK SHA-256：

```text
B91ACF50491EFC3D62FE7A9266B199D004A9D77F5C6D08F2FED0B6C826D418A4  RocoLocal-0.1.3-mvp-debug.apk
```

## 建议的社交预览文案

> Android WebView + Ruffle 已经能打开官网、进入 QQ 登录并加载主影片，但登录后在 100% 触发 V8/WASM 内存上限。仓库保留完整排错资料和实验源码；实际可玩的 GeckoView 对照项目见 Release Notes。
