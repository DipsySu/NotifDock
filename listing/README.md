# <img src="./icon.png" width="44" alt=""> 常驻通知收纳

把常驻通知从通知栏列表里收走，变成时钟右侧的一排小图标。点图标展开对应通知，再点收起。收起通知栏后会自动重新收好。

**ColorOS 17 · Android 13 及以上 · LSPosed · 作用域仅系统界面**

思路参考面向 HyperOS 4 的 [K40-Notification-Dock](https://github.com/tom123Do/K40-Notification-Dock)，代码针对 ColorOS 重新编写，不需要另外安装配套应用。HyperOS 用户请使用原项目。

## 安装与启用

1. 从 LSPosed 仓库或 [GitHub Releases](https://github.com/Xposed-Modules-Repo/io.github.dipsysu.notifdock/releases) 下载并安装 **APK**。模块没有桌面图标。
2. 在 LSPosed 中启用「常驻通知收纳」，作用域**只勾选系统界面**（`com.android.systemui`）。
3. 重启一次系统界面，或直接重启手机。
4. 在 **LSPosed → 模块 → 常驻通知收纳 → 设置** 里选择要收纳的应用。改动立即生效，不用再重启。

默认收纳「USB 连接与调试」和「LSPosed 状态」两项。

**两次重启系统界面至少隔 4 分钟。** LSPosed 会把短时间内的多次重启当成系统界面崩溃，进入安全模式并停用所有模块，重启手机后恢复。

## 使用

- **点图标**　展开对应应用的常驻通知，再点收起。收起通知栏后会自动重新收好。
- **长按图标**　打开该应用的通知设置。
- **总开关**　在设置页关闭后，所有通知回到列表，图标栏消失。

## 收纳规则

- 只收纳常驻通知，即进行中、前台服务或不可清除的通知。同一应用的普通通知照常显示。
- 媒体播放、来电和全屏提醒从不收纳。
- 锁屏时不收纳，通知照常显示。
- 图标放不下时，多出来的应用留在列表里。
- 已收纳的通知不会在状态栏左侧显示图标。

## 兼容性与反馈

只在一套环境上开发和测试：OPPO Find X9 Pro（PLG110）、ColorOS 17.0.2.301（Android 17）、系统界面 17.99.02、LSPosed 2.2.3、通知栏与控制中心分开的样式、竖屏。

模块依赖 ColorOS 系统界面的内部类，系统更新后可能失效。找不到需要的类时，模块不会隐藏任何通知。其他机型、其他 ColorOS 版本、横屏和合并样式的通知栏没有验证过。

停用模块并重启系统界面即可恢复原样。系统界面的数据目录里会留下一个很小的设置文件，不影响系统。

如遇问题，请在 [Issues](https://github.com/DipsySu/NotifDock/issues) 附上机型、ColorOS 版本、系统界面版本和复现步骤。截图请遮去通知里的私人内容。

源码在 [DipsySu/NotifDock](https://github.com/DipsySu/NotifDock)，以 GPL-3.0 发布。数据处理方式见[隐私说明](./PRIVACY.md)。
