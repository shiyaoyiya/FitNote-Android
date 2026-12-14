# FitNote Native Android

FitNote 的原生 Android 客户端，使用 Android Studio 直接打开 `D:\FitNote`。

工程路径使用纯 ASCII 的 `D:\FitNote`，避免 Windows 下 Gradle 测试进程无法加载
中文类路径的问题。

- GitHub：[shiyaoyiya/FitNote-Android](https://github.com/shiyaoyiya/FitNote-Android)
- V1 规格：[docs/specs/2026-12-14-fitnote-native-android-v1.md](docs/specs/2026-12-14-fitnote-native-android-v1.md)

## 本机构建

本机 C 盘曾在 Gradle 下载过程中写满，默认缓存状态不可靠。继续复用已验证的 E 盘缓存：

- Gradle user home：`E:\FitNoteGradleHome`

在 Android Studio 的 Gradle 设置中将 Gradle user home 指向该目录，或使用命令行：

```powershell
D:\FitNote\gradlew.bat -g E:\FitNoteGradleHome :app:assembleDebug
D:\FitNote\gradlew.bat -g E:\FitNoteGradleHome :app:testDebugUnitTest
```

## 当前工程配置

- Kotlin 2.4.21
- Jetpack Compose、Navigation Compose、Room、DataStore
- 最低 Android 13 / API 33
- 编译 SDK 37.2
- namespace：`com.fitnote.app`
- Beta applicationId：`com.fitnote.native.beta`
- Liquid Glass：`io.github.kyant0:backdrop:2.0.2`

## V1 实现状态

已实现离线本地训练闭环：版本 1.0 备份预览、覆盖/合并导入与重新导出，
400 天规模的月份/年度日历和训练日详情，动作库与模板，普通及复杂组录入，
自动训练状态、草稿恢复、组间休息计时与后台通知，分化建议、自动恢复点、
训练量/1RM/部位状态统计、身体档案与体重趋势、纪念日及主题偏好。

派生容量、训练状态和兼容导出由事实重新计算。导入的个人备份不提交到仓库；
仓库测试使用同规模的去标识合成基线，并可通过环境变量
`FITNOTE_REAL_BACKUP` 对本地原备份执行非入库核验。

真机后台计时、锁屏/进程恢复、通知动作、玻璃帧率及截图验收仍需在
Android 13 中端设备上完成，模拟器和构建成功不能替代这项验收。

