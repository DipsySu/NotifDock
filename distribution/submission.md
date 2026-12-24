# 常驻通知收纳首次申请

使用 GitHub 账号 `DipsySu` 进入 [LSPosed 官方提交页](https://modules.lsposed.org/submission/)，选择提交新模块，填写 `io.github.dipsysu.notifdock`。下方内容可用于预览和核对即将公开的 Issue。

## 标题

```text
[submission] io.github.dipsysu.notifdock
```

## 正文

常驻通知收纳（NotifDock）把 ColorOS 的常驻通知从通知栏列表里收走，变成时钟右侧的小图标，点图标展开该应用的常驻通知，再点收起。可按应用选择。作用域仅需系统界面（`com.android.systemui`）。针对 ColorOS 17 开发，目前只在 OPPO Find X9 Pro 的 ColorOS 17.0.2.301、通知栏与控制中心分开的竖屏样式下验证过。思路参考面向 HyperOS 4 的 K40-Notification-Dock（`io.github.tom123do.notificationdock`），代码针对 ColorOS 重新编写。模块没有网络权限，不保存通知内容。

NotifDock collapses ongoing notifications on ColorOS into small icons beside the clock in the notification shade. Tap an icon to show or hide that app's docked notifications. It targets only `com.android.systemui`. It is built for ColorOS 17 and has been tested only on an OPPO Find X9 Pro running ColorOS 17.0.2.301, with the split notification shade in portrait. The idea comes from K40-Notification-Dock for HyperOS 4, and the code is written from scratch for ColorOS. The module has no network permission and does not store notification content.

源码 / Source: https://github.com/DipsySu/NotifDock

## 提交后

1. 接受[模块仓库邀请](https://github.com/Xposed-Modules-Repo/io.github.dipsysu.notifdock/invitations)，在 GitHub 网页把仓库 Description 设为 **常驻通知收纳**。这一步只能在网页上做。
2. 按[发布说明](../docs/PUBLISHING.md)先预览，再发布介绍和安装包。
3. 在 [LSPosed 仓库](https://modules.lsposed.org/)搜索模块名。只创建仓库不会触发收录，要有简介和带 APK 的 Release。
