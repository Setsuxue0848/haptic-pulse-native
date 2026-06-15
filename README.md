# 脉冲潜行 Native

脉冲潜行是一款围绕手机震动设计的小游戏。玩家在限定时间内寻找绿色脉冲核心，同时避开红色危险裂隙。游戏的关键提示不只来自画面，而是来自不同节奏的震动反馈。

这个仓库包含 iOS 和 Android 两个原生版本，目的都是调用系统真实震动能力，而不是依赖网页 `navigator.vibrate()`。

## 玩法

- 收集绿色核心获得分数，并延长少量时间。
- 靠近核心时会出现短促震动提示。
- 靠近红色危险裂隙时会出现更强、更长的警告震动。
- 撞到危险裂隙会损失能量。
- 能量耗尽或时间结束后游戏结束。

## 触觉反馈设计

| 游戏事件 | 触觉反馈 |
| --- | --- |
| 改变方向 | 轻微短震 |
| 核心在中距离 | 单次短震 |
| 核心很近 | 连续短促脉冲 |
| 靠近危险区 | 强烈警告震动 |
| 收集核心 | 上扬式成功节奏 |
| 受到伤害 | 双段重震 |
| 游戏结束 | 结束提示震动 |

## 项目结构

```text
haptic-pulse-native/
  android/                         Android 原生版本
    app/src/main/AndroidManifest.xml
    app/src/main/java/com/firstcc/hapticpulse/MainActivity.kt
  ios/                             iOS 原生版本
    HapticPulse/HapticPulse/
      HapticPulseApp.swift
      ContentView.swift
      HapticEngine.swift
```

## Android 版本

Android 版使用 Kotlin + Jetpack Compose 实现界面和游戏循环。

真实震动由 `VibrationEffect.createWaveform(...)` 实现，权限在 `AndroidManifest.xml` 中声明：

```xml
<uses-permission android:name="android.permission.VIBRATE" />
```

主要文件：

```text
android/app/src/main/java/com/firstcc/hapticpulse/MainActivity.kt
```

构建 debug APK：

```powershell
cd android
gradle assembleDebug
```

生成文件通常在：

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

当前 Android 版本号：

```text
versionName = 0.01
versionCode = 1
```

## iOS 版本

iOS 版使用 SwiftUI 实现界面和游戏循环。

真实触觉反馈由 `CoreHaptics` 实现；如果设备不支持 Core Haptics，会降级使用 UIKit 的基础触觉反馈：

- `UIImpactFeedbackGenerator`
- `UINotificationFeedbackGenerator`

主要文件：

```text
ios/HapticPulse/HapticPulse/HapticEngine.swift
ios/HapticPulse/HapticPulse/ContentView.swift
ios/HapticPulse/HapticPulse/HapticPulseApp.swift
```

运行方式：

1. 在 macOS 上用 Xcode 新建一个 SwiftUI iOS App。
2. 将 `ios/HapticPulse/HapticPulse/` 下的 3 个 Swift 文件加入项目。
3. 选择真实 iPhone 运行。

注意：iOS 模拟器无法验证真实震动，必须使用真机。

## 测试建议

Android：

1. 安装 debug APK 到 Android 真机。
2. 点击“测试震动”，确认设备能震动。
3. 开始游戏后，靠近绿色核心和红色危险区，感受不同震动节奏。

iOS：

1. 用 Xcode 运行到真实 iPhone。
2. 点击“测试触觉”，确认触觉反馈可用。
3. 进入游戏测试不同距离和碰撞事件的触觉反馈。

## 备注

- APK、AAB、Gradle 缓存、Android `build/` 目录、Xcode 用户文件和签名文件不会提交到仓库。
- Debug APK 适合本地测试，不适合正式发布。
- 正式发布 Android 版时，需要使用自己的 release keystore 签名。
