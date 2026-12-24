# 常驻通知收纳（NotifDock）

把常驻通知从通知栏列表里收走，变成时钟右侧的一排小图标。点图标展开对应通知，再点收起；收起通知栏后会自动重新收好。

这是一个 LSPosed 模块，只作用于「系统界面」（`com.android.systemui`）。思路参考 [K40-Notification-Dock](https://github.com/tom123Do/K40-Notification-Dock)（HyperOS 4），代码针对 ColorOS 重新编写，不需要另外安装配套 App。

## 兼容性

| 状态 | 适用范围 |
| --- | --- |
| 🟢 **已实测** | OPPO Find X9 Pro（PLG110），ColorOS 17.0.2.301（Android 17），系统界面（SystemUI）17.99.02.1020，LSPosed 2.2.3。竖屏，通知栏与控制中心分开。 |
| 🟡 **理论兼容** | 其他 ColorOS 17 机型如果使用相同的 SystemUI 通知栏实现，可在通知栏与控制中心分开的模式下尝试。 |
| ⚪ **待验证** | 其他 ColorOS 或 SystemUI 版本、合并式通知栏和横屏。 |

即使同为 ColorOS 17，不同机型的系统界面也可能有差异。系统更新后模块可能失效。如果找不到所需的 SystemUI 内部类，模块不会隐藏通知。

**恢复原样**　停用模块并重启系统界面即可。

欢迎在 [Issues](https://github.com/DipsySu/NotifDock/issues) 分享机型、ColorOS 版本、SystemUI 版本、通知栏样式和实际效果。如有异常，请补充复现步骤。截图请遮去通知里的私人内容。

## 使用

1. 从 [Releases](https://github.com/DipsySu/NotifDock/releases) 下载 APK 并安装，在 LSPosed 里启用，作用域只勾「系统界面」。
2. 重启一次系统界面：

   ```sh
   adb shell su -c 'kill $(pidof com.android.systemui)'
   ```

   两次重启至少隔 4 分钟。LSPosed 会把短时间内的多次重启当成系统界面崩溃，进入安全模式，停用所有模块。
3. 在模块设置里选择要收纳的应用，改动立即生效，不用再重启。默认收纳「USB 连接与调试」和「LSPosed 状态」。

长按应用图标会打开该应用的通知设置。

## 规则

- 只收纳常驻通知（ongoing、前台服务或不可清除），同一应用的普通通知照常显示。
- 媒体播放、来电和全屏提醒从不收纳。
- 锁屏时不收纳，通知照常显示。
- 图标放不下时，多出来的应用留在列表里。
- 收纳的通知不会在状态栏左侧显示图标，因为它们已不在系统的通知列表中。

## 实现

| 位置 | 作用 |
| --- | --- |
| `ShadeListBuilder.filterNotifs` | 每轮生成列表前，统计当前通知和分组 |
| `HideNotifsForOtherUsersCoordinator$1.shouldFilterOut` | 系统的第一个过滤器，在这里把已收纳的通知过滤掉 |
| `OplusQSSimpleHeader.onInit` | 在通知栏头部加入图标栏 |
| `ShadeExpansionStateManager.onPanelExpansionChanged` | 通知栏收起后，把临时展开的通知重新收好 |

通知是在系统自己的列表流程里过滤的，不是隐藏视图，所以间距、分组和空状态都由系统计算。图标栏每帧跟随时钟的位置、缩放和透明度。

设置页与 SystemUI 之间用带签名权限的有序广播通信。SystemUI 把收到的设置存进自己的 `shared_prefs/io.github.dipsysu.notifdock.xml`，重启后从这里读取；卸载模块后这个小文件会留下，不影响系统。没有使用 `XSharedPreferences`，因为 LSPosed 即将移除它，并会提示「此模块使用了已废弃且即将移除的功能」。模块没有联网权限，日志不含包名和通知内容。

## 构建与排查

```sh
./build.sh --test
```

需要 JDK 17 以上和 Android SDK（platform 与 build-tools），不用 Gradle。SDK 不在默认位置时设置 `ANDROID_HOME`。首次构建会下载并校验 Xposed API 82，只用于编译。

输出 `dist/NotifDock.apk`，使用本机开发签名，密钥不存在时自动生成。它和 Releases 里的正式包签名不同，不能互相覆盖安装，要先卸载。正式签名和发布步骤见[签名与发布](docs/SIGNING.md)。

查看 SystemUI 里的运行状态（需要 root 的 adb）：

```sh
adb shell am broadcast -a io.github.dipsysu.notifdock.SYNC -p com.android.systemui
```

## 许可证

Copyright (C) 2026 DipsySu

本项目以 [GNU GPL v3.0](LICENSE) 发布。可以自由使用、修改和再发布，发布修改版时必须以同一许可证公开源码。本程序不提供任何担保。
