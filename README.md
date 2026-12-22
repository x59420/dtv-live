# DTV Live

五平台直播聚合 Android 应用：斗鱼、虎牙、抖音、B站、快手，关注、置顶、搜索、弹幕、画中画与后台播放。

界面接上游 dtv_mobile 的接口与弹幕层，UI 为自有实现，提供两种界面风格：

- **Miuix**：HyperOS 风格，主题设置对齐 KernelSU（Monet 取色、纯黑背景、界面缩放、悬浮底栏默认 / Liquid）
- **Material**：Material 3 Expressive 风格，与 Miuix 共用同一套主题选择

主要功能：

- 首页关注列表（置顶主播、正在直播 / 未开播分组）
- 平台分类浏览与无限加载
- 最近播放、搜索（含历史）
- 播放器：弹幕（自动重连）、清晰度 / 线路切换、小窗播放、后台播放
- B站账号登录（网页 / 扫码），登录状态仅保存在本机
- 主题设置：跟随系统 / 浅色 / 深色、Monet 颜色、强调色、色彩风格与标准、纯黑背景
- 手势：四页左右滑动、横移返回、预测性返回、页面切换手势（默认 / 跨轴拦截）

## 构建

需要 JDK 21 与 Android SDK（compileSdk 37、build-tools 36.1.0），minSdk 33。

```bash
./gradlew assembleRelease
```

签名钥匙不进仓库：CI 从 Actions Secrets（`DTV_KEYSTORE_B64`、`DTV_STORE_PASSWORD`、`DTV_KEY_PASSWORD`）注入，debug 与 release 同签名，新版可直接覆盖安装、保留关注与设置。本地构建把 `dtv-release.keystore` 放到根目录并设置同名环境变量。

CI：推送 `main` 自动构建并发布 Release（APK 在 Release 附件里）。

## 说明

直播内容来自第三方平台接口，本应用仅作聚合演示；账号登录状态与 Cookie 只保存在本机，不进系统备份。

