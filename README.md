<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" width="128" height="128" alt="FitNote 应用图标">
</p>

<h1 align="center">FitNote</h1>

<p align="center">离线优先的健身训练记录 Android 应用</p>

FitNote 是一款使用 Kotlin + Jetpack Compose 构建的离线优先健身训练记录 Android 应用。它围绕日常健身流程设计，将训练日历、动作库、模板与分化计划、组间休息计时、训练统计、身体数据和备份恢复整合在一起；无需注册账号即可完整记录和查看本地训练，登录后可按需使用云端备份、模板广场、反馈与通知。

界面采用统一的液态玻璃视觉、可中断弹簧动效和深浅色主题，数据默认保存在本机，强调打开即用、记录顺手和长期可回看。

## 功能特性

- **日历与训练日**：月历和年度总览、训练日详情，支持为空白日期选择有氧或休息；已有记录的日期可长按删除当天训练记录；支持纪念日与快捷记录体重。
- **今日训练与分化计划**：根据分化计划自动推荐当天训练日，今日训练按钮支持待开始/进行中状态，长按可进入分化计划编辑。
- **训练执行**：动作库与训练模板、普通/递减/递增/暂停/复合组录入、自重/辅助/负重自重模式切换、单侧动作与单边休息、组间休息计时与后台通知、悬浮窗倒计时、提示音选择、草稿恢复与训练状态自动判定。
- **模板中心**：本地模板管理、拖拽排序、模板详情、模板文本导入导出，以及按热门展示、标签筛选与搜索的模板广场和分享管理。
- **动作库**：按身体部位分组、搜索、新增与编辑动作、管理部位与子部位、单侧与动作模式标记、归档软删除、动作训练历史与趋势。
- **数据备份**：本地目录备份、云端备份、文本备份（完整/增量 JSON、剪贴板、系统分享、最近 90 天训练 CSV），支持覆盖与合并恢复；每日自动备份可同时写入云端与本地。
- **身体与统计**：身体档案、体重趋势、训练组数与出勤率、部位组数分布、部位概览热力图、部位压力状态与自适应基线、年度概览、动作历史、主题与视觉偏好。
- **账号与通知**：账号登录/注册/资料与安全设置、反馈提交、通知收件箱（模板审核、反馈结果、云端备份下载）与每日训练提醒。
- **界面**：统一液态玻璃视觉组件、自定义底栏、页面切换与列表动效、应用内更新检查。

## 下载与安装

1. 前往 [Releases](https://github.com/shiyaoyiya/FitNote-Android/releases) 下载最新 APK。
2. 安装包支持 Android 13（API 33）及以上。
3. Release APK 使用 release keystore 签名，后续版本需使用同一 keystore 签名才能覆盖升级。

也可以先逛应用主页：<https://shiyaoyiya.github.io/fitnote/>，那里有实拍截图、规格说明和更新日志。

## 构建项目

使用 Android Studio 打开项目，或通过命令行执行：

```powershell
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew :app:testDebugUnitTest
```

生产签名可通过环境变量或本地 `~/.gradle/gradle.properties` 配置：

- `FITNOTE_RELEASE_KEYSTORE`
- `FITNOTE_RELEASE_STORE_PASSWORD`
- `FITNOTE_RELEASE_KEY_ALIAS`（默认 `fitnote`）
- `FITNOTE_RELEASE_KEY_PASSWORD`

未配置正式签名时，`assembleRelease` 生成未签名 APK，可再使用 `zipalign` 和 `apksigner` 处理。

## 工程配置

- Kotlin 2.4.21
- Jetpack Compose、Navigation Compose、Room、DataStore
- 最低 Android 13 / API 33
- 编译 SDK 37.2
- namespace：`com.fitnote.app`
- applicationId：`com.fitnote.app`
- 版本：以 `app/build.gradle.kts` 中的 `versionName` / `versionCode` 为准
- Liquid Glass：`io.github.kyant0:backdrop:2.0.2`

## 数据说明

派生容量、训练状态和兼容导出均由事实重新计算。个人备份文件不会提交到仓库。