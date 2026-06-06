# 脉冲潜行 Native

这是“脉冲潜行”的双原生版本，分为 iOS 和 Android。两个版本都使用系统原生震动/触觉能力，不再依赖网页 `navigator.vibrate()`。

## 目录

```text
haptic-pulse-native/
  ios/
    HapticPulse/HapticPulse/
      HapticPulseApp.swift
      ContentView.swift
      HapticEngine.swift
  android/
    settings.gradle.kts
    build.gradle.kts
    app/
```

## iOS 版

iOS 触觉入口：

```text
ios/HapticPulse/HapticPulse/HapticEngine.swift
```

实现方式：

- 优先使用 `CoreHaptics` 编排触觉节奏。
- 设备不支持 Core Haptics 时，降级为 `UIImpactFeedbackGenerator` / `UINotificationFeedbackGenerator`。
- `coreNear`、`hazardWarning`、`collected`、`damaged` 等事件都有独立触觉节奏。

运行方式：

1. 在 macOS 的 Xcode 中创建一个 iOS App 项目，名称建议为 `HapticPulse`。
2. 把 `ios/HapticPulse/HapticPulse/` 下的 3 个 Swift 文件放进项目。
3. 选择真实 iPhone 运行。模拟器无法验证真实震动。

## Android 版

Android 震动入口：

```text
android/app/src/main/java/com/firstcc/hapticpulse/MainActivity.kt
```

实现方式：

- 已在 `AndroidManifest.xml` 声明 `android.permission.VIBRATE`。
- 使用 `VibrationEffect.createWaveform(...)` 编排震动波形。
- `coreNear`、`hazardWarning`、`collected`、`damaged` 等事件都有独立波形。

运行方式：

1. 用 Android Studio 打开 `android/` 目录。
2. 等 Gradle Sync 完成。
3. 连接 Android 真机运行。模拟器通常不能验证真实震动。

## 当前环境说明

当前是在 Windows 工作区内生成代码。本机没有检测到 `xcodebuild` 或 `gradle` 命令，因此这里无法完成 iOS/Android 真机编译验证。代码已经做了静态结构检查，后续需要在 Xcode 和 Android Studio 中分别编译运行。
