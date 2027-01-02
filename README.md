<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" width="128" height="128" alt="FitNote 应用图标">
</p>

<h1 align="center">FitNote</h1>

<p align="center">离线优先的健身训练记录 Android 应用</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-13%2B-3ddc84?logo=android&logoColor=white" alt="Android 13+">
  <img src="https://img.shields.io/badge/Kotlin-2.4-7f52ff?logo=kotlin&logoColor=white" alt="Kotlin 2.4">
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285f4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <a href="https://github.com/shiyaoyiya/FitNote-Android/releases/latest"><img src="https://img.shields.io/github/v/release/shiyaoyiya/FitNote-Android?label=release&color=378bff" alt="Latest release"></a>
</p>

FitNote 是一款使用 Kotlin + Jetpack Compose 构建的离线优先健身训练记录 Android 应用。它把训练日历、动作库、模板与分化计划、组间休息计时、训练统计、身体数据和备份恢复放进一个完整的工作流里：无需注册账号就能完整记录和查看本地训练，登录后可按需使用云端备份、模板广场、计划广场、反馈与通知。

界面采用统一的液态玻璃视觉、可中断弹簧动效与触觉反馈、容器变换转场和深浅色主题，数据默认保存在本机，强调打开即用、记录顺手和长期可回看。

## 核心体验

- **日历与训练日**：月历与年度总览（休息日按自定义休息日 + 今天及以前空白无记录日统计，展示出勤率与月均训练天数）、训练日详情、有氧/休息日标记、纪念日和快捷体重记录；长按日期即可调整或删除当天安排。
- **今日训练与分化计划**：按最近 14 天记录推荐今天练什么，支持循环/周计划、休息日、动作检查与计划文本导入导出。
- **训练执行**：普通、递减、递增、暂停、复合组自动识别，自重/辅助/负重自重模式，单侧动作与单边休息，组间休息计时、后台通知、悬浮窗倒计时与提示音；支持息屏锁屏提醒（含小米 HyperOS 自启动与省电策略检测）。
- **模板与计划广场**：本地模板管理、拖拽排序、文本导入导出；模板广场和计划广场支持热门/标签筛选、搜索、下拉刷新、广场分享与离线文本分享、举报与审核。
- **动作库**：按身体部位与子部位分组，支持搜索、自定义部位、单侧与动作模式标记、归档以及动作历史趋势。
- **数据与统计**：身体档案、体重趋势、训练组数、出勤率、部位组数分布、人体热力图、压力状态、年度概览与自适应基线。
- **备份与恢复**：本地目录备份、自动备份（打开软件时对比内容，有变化才备份，训练中顺延到训练结束）、云端备份、完整/增量 JSON 文本备份、系统分享与最近 90 天训练 CSV，支持覆盖或合并恢复。
- **账号与通知**：登录/注册/资料与安全设置、反馈提交、通知收件箱（模板审核与下架、计划审核与下架、反馈结果、云端备份下载）与每日训练提醒。
- **界面与更新**：自研液态玻璃组件与自绘底栏、8 档弹簧与触觉反馈、容器变换页面转场与预测性返回、V1/V2/V3/V4 玻璃弹窗、底部抽屉半屏/全屏吸附、下拉菜单与更多菜单液滴动效、深浅色边缘高光、首次训练引导、应用内更新检查与更新弹窗排版优化。

## 下载与安装

当前正式版为 **v1.3.0**（versionCode 263，约 11.3 MB）。

1. 前往 [GitHub Releases](https://github.com/shiyaoyiya/FitNote-Android/releases/latest) 下载最新 APK。
2. 也可以访问应用主页：[shiyaoyiya.github.io/fitnote](https://shiyaoyiya.github.io/fitnote/)，查看实拍截图、规格和更新日志。
3. 安装包支持 Android 13（API 33）及以上。
4. 正式包使用与 v1.0.0 相同的 release keystore 签名（证书 `CN=Lucien`），后续版本可直接覆盖升级。

## 技术栈

- **语言与 UI**：Kotlin 2.4、Jetpack Compose、Material 3、Navigation Compose
- **数据**：Room、DataStore、Gson
- **视觉**：Liquid Glass（`io.github.kyant0:backdrop`）、自研液态玻璃/弹簧动效与手势（组件样式参考 Mochi，不内置其依赖）
- **性能**：Baseline Profile + Profile Installer、Release R8 优化、debug/perf 独立变体
- **最低系统**：Android 13（API 33）；compileSdk 37.2
- **应用 ID**：`com.fitnote.app`

## 工程结构

```text
app/                  Android 客户端（Kotlin + Compose）
baselineprofile/      真机 Baseline Profile 生成测试（针对 perf 变体）
backend/              Android 版专用后端与审核后台源码（仅源码入库）
docs/                 设计规格、更新发布说明与 Agent 文档
scripts/              调试包发布与在线更新辅助脚本
```

## 本地构建

使用 Android Studio 打开项目，或通过命令行执行：

```powershell
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

调试包使用独立包名 `com.fitnote.app.debug`，可与正式版 `com.fitnote.app` 共存；`perf` 变体（`com.fitnote.app.perf`）用于真机性能对照测试，不会覆盖正式版。

### Baseline Profile

`app/src/release/generated/baselineProfiles/baseline-prof.txt` 会随 Release 包一起打包进 `assets/dexopt/baseline.prof`。需要重新采集时，在真机连接后执行：

```powershell
./gradlew :app:generatePerfBaselineProfile
```

生成器位于 `baselineprofile/src/main/java/com/fitnote/app/baselineprofile/BaselineProfileGenerator.kt`，覆盖冷启动首屏、五个主页面切换以及模板广场/计划广场的列表滚动。

## 正式签名与发布

生产签名只从本机环境变量或 `~/.gradle/gradle.properties` 读取，不写入仓库：

- `FITNOTE_RELEASE_KEYSTORE`
- `FITNOTE_RELEASE_STORE_PASSWORD`
- `FITNOTE_RELEASE_KEY_ALIAS`（默认 `fitnote`）
- `FITNOTE_RELEASE_KEY_PASSWORD`

配置后执行 `./gradlew :app:assembleRelease`，产物位于 `app/build/outputs/apk/release/`。未配置签名时生成未签名 APK，可再使用 `zipalign` 和 `apksigner` 处理。版本号以 `app/build.gradle.kts` 中的 `versionName` / `versionCode` 为准。

正式包证书固定为 `CN=Lucien`（证书 SHA-256 `99d91ff9cea6e35b0d200c068282cd14a3f93a73c5137da465695bbeae668fda`），打包后请用 `apksigner verify --print-certs` 核对指纹，必须与 v1.0.0 一致。早期 beta 测试包 `com.fitnote.native.beta` 使用的另一张 `CN=FitNote` 证书不能用于正式包签名，否则无法覆盖升级。

发版流程与在线更新清单说明见 [docs/update/README.md](docs/update/README.md)。

## 数据说明

派生容量、训练状态和兼容导出均由事实重新计算。个人备份文件、性能抓取日志、签名密钥和本地发布产物不会提交到仓库。