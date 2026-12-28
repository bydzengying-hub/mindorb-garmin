# MindOrb 心力球 & MindNav 转向导航 — Garmin Forerunner 255S + Android

面向 **Garmin Forerunner 255S（国行标准版 `fr255s`）** 与 **Android 手机** 的双端随身套件：
- **MindOrb 心力球**（`watch-garmin/` + `phone-android/`）：结合 Body Battery / 压力与按需语音速记（60s 灵感速记 / 会议长录音，转写后物理删除原音）的个人心力与 AI 记忆教练。
- **MindNav 转向导航**（`watch-nav/` + `phone-android/`）：实时监听 **高德地图** 与 **Google Maps** 导航通知（含通知箭头位图识别），通过手机本机 `127.0.0.1:18765` 蓝牙代理推送超大矢量箭头、距离、路名及差异化震动到 FR255S。

## 目录结构

- [DESIGN_BLUEPRINT.md](DESIGN_BLUEPRINT.md)：完整架构、本地 HTTP 协议、SQLite 数据模型与侧载指南
- `watch-garmin/`：FR255S **心力球** Connect IQ 应用（Glance + 4 页 5 键盲操 + 后台遥测）
- `watch-nav/`：FR255S **转向导航** 独立 Connect IQ 应用（Glance + 大箭头 HUD + 震动编码）
- `phone-android/`：Android Kotlin + Jetpack Compose 伴侣 App（Obsidian 界面、Ktor 本地服务、高德/Google Maps 导航监听、GitHub Release 应用内自更新）
- `scripts/`：环境检测（`setup-windows.ps1`）、本地 API 联调（`test-local-api.ps1`）、一键构建并发布 GitHub Release（`build-release.ps1`）

## 下载与无线更新

所有编译产物（`.apk`、`.prg`、`.iq`）均发布在 GitHub Releases：
- **Android 手机**：在 App「配置」页点击 **「从 GitHub Release 检查更新」**（默认仓库 `bydzengying-hub/mindorb-garmin`），直接下载并确认安装新 APK。
- **Garmin FR255S**：
  - USB 侧载：将对应 `.prg` 复制到手表 `GARMIN\APPS\`；
  - 蓝牙无线更新：将对应 `.iq` 上传至 Garmin 开发者后台（Beta App，仅自己可见），通过手机 Connect IQ App 自动同步。

> 本仓库已通过 `.gitignore` 排除所有 API Key、签名密钥（`*.der`）、本地配置（`local.properties`）及构建产物。
