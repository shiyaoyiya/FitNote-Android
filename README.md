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
- Jetpack Compose
- 最低 Android 13 / API 33
- 编译 SDK 37.2
- namespace：`com.fitnote.app`
- Beta applicationId：`com.fitnote.native.beta`
- Liquid Glass：`io.github.kyant0:backdrop:2.0.2`

