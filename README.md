# FitNote Android

FitNote 是一款使用 Kotlin + Jetpack Compose 开发的离线优先健身训练记录 Android 应用，支持训练日历、动作模板、组间休息计时、分化计划、数据统计与备份恢复。

- 下载安装包：[Releases](https://github.com/shiyaoyiya/FitNote-Android/releases)
- 项目仓库：[shiyaoyiya/FitNote-Android](https://github.com/shiyaoyiya/FitNote-Android)
- 设计规格：[docs/specs/2026-12-14-fitnote-native-android-v1.md](docs/specs/2026-12-14-fitnote-native-android-v1.md)

## 功能特性

- **日历与训练日**：月历和年度日历、训练日详情，支持为空白日期选择有氧或休息；已选模板或已有记录的日期可长按删除当天训练记录。
- **今日训练**：根据分化计划自动推荐当天训练日，按钮支持待开始/进行中状态和液态玻璃效果；长按可进入分化计划编辑。
- **训练执行**：动作库与训练模板、普通组和复杂组录入、组间休息计时与后台通知、草稿恢复、训练状态自动判定。
- **模板中心**：本地模板管理、拖拽排序、模板详情、模板导入导出与分享广场。
- **数据备份**：本地目录备份与云端备份，紧凑 JSON 格式压缩备份体积；导入支持覆盖与合并，并兼容旧版备份文件。
- **身体与统计**：身体档案、体重趋势、训练量/1RM/部位状态统计、年度概览、纪念日、主题与视觉偏好。
- **账号与反馈**：账号登录/注册/资料与安全设置、反馈提交、公告与通知收件箱。
- **界面**：统一液态玻璃视觉组件与自定义底栏。

## 下载与安装

1. 前往 [Releases](https://github.com/shiyaoyiya/FitNote-Android/releases) 下载最新 APK。
2. 安装包支持 Android 13（API 33）及以上。
3. Release APK 使用 release keystore 签名，后续版本需使用同一 keystore 签名才能覆盖升级。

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
- 版本：`versionName 1.0.0` / `versionCode 2`
- Liquid Glass：`io.github.kyant0:backdrop:2.0.2`

## V1.0.0 更新摘要

- 冷启动优化：无缓存默认浅色主题、启动占位窗口与关闭深色强制，Release 冷启动约 0.3 秒。
- 统一液态玻璃顶栏、底栏及多个页面子页（日历、训练、统计、我的、备份、模板中心），修复进入页面闪烁。
- 日历长按逻辑：已有记录或已选模板日期长按删除当天记录；空白/有氧/休息日期长按选择日期类型。
- 修复分化计划计算与今日训练按钮绑定：循环模式仅参考近 14 天记录，无最近匹配时从第 1 天重新开始。
- 今日训练按钮：液态玻璃外观，进行中状态增加小圆点呼吸与脉冲外圈动效；长按进入分化计划。
- 修复训练状态误判：计划动作未全部达标或后台休息计时中不会自动变为已完成；训练页“训练进行中/结束训练”按钮移至全部动作卡片之后。
- 备份性能与格式：校验缓存、上传进度与完成状态修复；紧凑 JSON 输出并省略默认字段，备份体积较旧格式显著下降；兼容旧版模板动作导入。
- 账号与连接页始终显示云端备份板块。
- 更多弹窗与个人中心入口布局微调：弹窗限制最大高度并可滚动，个人中心账号玻璃卡片高度增加。

## 数据说明

派生容量、训练状态和兼容导出均由事实重新计算。个人备份文件不会提交到仓库。