# 小凡洛克手机网页版启动入口 v1.1

这是一个 Android 启动入口，不是游戏本体，也不包含 Flash/Ruffle 运行器、游戏资源或第三方“时光匣”APK。

## 功能

- 首页名称：小凡洛克手机网页版
- 图标：手机轮廓 +“小凡 / 洛克 / 网页版”+金色星标
- 点击图标后通过显式组件启动已安装的时光匣，不修改其包名、签名、登录数据或更新渠道
- 不申请网络、存储、电话、位置、无障碍或其他敏感权限
- 不申请 Root，不修改游戏数据，不包含自动任务或悟空辅助

## 安装顺序

1. 先安装公开项目“时光匣 Android 0.2.0”（arm64）：<https://github.com/coderleexl/roco-app/releases/tag/android-v0.2.0>
2. 安装本 Release 的 `XiaoFan-Roco-Mobile-Web-v1.1-release.apk`
3. 点击首页的“小凡洛克手机网页版”图标

如果未安装时光匣，启动入口会提示先安装运行内核。

## 版本与签名

- 包名：`com.roco.mobileweb.launcher`
- versionCode：2
- versionName：`1.1`
- minSdk：26（Android 8.0）
- targetSdk：35
- 签名：APK Signature Scheme v2，RSA 3072
- 证书 DN：`CN=XiaoFan Roco Mobile Web, OU=Personal, O=XiaoFan, C=CN`
- 证书 SHA-256：`F62928CD430FD739A495EB8E4F1E6940CD633CFC30A1E6B822D632C3C6A4BC9B`
- APK SHA-256：`4CA61E26D4978E5EE85C28F025FD63EC53836EF9719369B00C24F644ABC44A16`
- APK 大小：33,140 字节

## 隐私与边界

- 本项目与腾讯不存在官方合作、授权或背书关系。
- “时光匣”是独立第三方公开项目，本项目不二次分发其 APK；请从其官方 GitHub Release 下载。
- 实际游戏账号、登录状态和游戏数据由时光匣及其访问的官方页面处理，本启动入口不读取、不保存、不转发这些数据。
- 本项目不提供游戏资源、悟空辅助、自动任务、挂机、多开、Hook、数据修改或反作弊绕过。

## 源码

启动入口源码位于仓库 `launcher/` 目录，遵循仓库根目录的 MIT License。正式签名密钥和密码不会提交到仓库。
