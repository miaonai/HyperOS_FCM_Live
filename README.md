<p align="center">
  <img src="assets/branding/icon.png" width="192" height="192" alt="Hyper FCM Live 图标">
</p>

<h1 align="center">Hyper FCM Live</h1>

面向国行 HyperOS 的 LSPosed 模块，配有基于 Compose 和 [MIUIX](https://github.com/compose-miuix-ui/miuix) 的管理应用。解除系统对 Google FCM 连接广播和应用唤醒的限制，让所选应用能够通过 FCM 接收后台推送。

项目源自 [Howard20181/HyperOS_FCM_Live](https://github.com/Howard20181/HyperOS_FCM_Live)，本分支基于 [billtv/HyperOS_FCM_Live](https://github.com/billtv/HyperOS_FCM_Live) 继续维护。

| 项目 | 说明 |
| --- | --- |
| 下载 | [正式版](https://github.com/miaonai/HyperOS_FCM_Live/releases/latest) · [Nightly](https://github.com/miaonai/HyperOS_FCM_Live/releases/tag/nightly) |
| 目标系统 | 国行 HyperOS 3 / 4（Android 16 / 17） |
| 运行环境 | Root，以及支持现代 libxposed API 101 及以上的 LSPosed |
| 作用域 | 系统框架（`system`）和电量与性能（`com.miui.powerkeeper`） |
| 管理界面 | MIUIX OS4 风格，可切换悬浮或固定底栏，支持跟随系统、浅色和深色主题 |

## 功能

- 放行 FCM 连接相关广播，解除电量与性能对 Google Play 服务联网、闹钟和唤醒锁的限制。
- 按应用选择允许 FCM 唤醒的对象，支持全选、清除和自动放行包含 FCM 的应用。
- 主页显示框架、设备和已启用应用信息，可直接打开 Google Play 服务的 FCM Diagnostics。API 102 支持查询目标进程，只有系统框架和电量与性能均加载当前版本时才显示已激活。API 101 只能确认框架连接。以上状态均不代表推送一定送达。
- 应用页、搜索和主页计数只包含检测到 FCM 组件的应用，包含系统应用。支持按名称或包名搜索。原有手动放行记录保留，清除所有选择时一并清除。已启用项置顶，组内支持按名称、包名、首次安装时间或更新时间排序。

## 安装与使用

使用前请确认 Google Play 服务已安装并启用，网络能够连接 FCM，目标应用已开启通知权限。

1. 从 [Releases](https://github.com/miaonai/HyperOS_FCM_Live/releases/latest) 下载并安装 APK。
2. 在 LSPosed 中启用模块，作用域同时勾选“系统框架”和“电量与性能”。
3. 重启手机。
4. 打开 Hyper FCM Live，在“应用”页开启需要 FCM 后台推送的应用。修改会自动保存。

“自动放行 FCM 应用”会根据应用声明的 FCM 接收组件进行识别，也适用于后续安装的应用。关闭自动放行后恢复手动选择。

“设置”页的“移除国行系统 GMS 限制”默认关闭，**开启或关闭后都需要重启手机**。开启后，模块会在系统启动时从 `SystemConfig` 移除 `cn.google.services` 和 `com.google.android.feature.services_updater` 两项系统特性。此设置对整台设备生效，独立于 FCM 应用名单，“清除所有选择”会保留此设置。

## 应用内更新

在“设置 → 更新通道”选择稳定版（GitHub 最新正式发布）或测试版（Nightly，默认）。两个通道共用版本代码，切换通道不会降级。自动检查默认关闭，开启后在打开应用时按通道每 24 小时最多检查一次。检查更新会访问本仓库的 GitHub Releases API，不上传应用列表或放行设置。

在主页依次点击检查、下载、安装。下载后校验 SHA-256、包名、版本代码和签名，再交给系统安装器确认。首次安装可能需要允许此来源安装应用。更新成功后清理安装包缓存，建议重启手机以加载新版模块。

## 贡献者与致谢

贡献者：[MiaoNai](https://github.com/miaonai)、[Howard Wu](https://github.com/Howard20181)、[zuohl](https://github.com/zuohl)、[793354162](https://github.com/793354162)、[E3N](https://github.com/E3N-glotm)。

国行 GMS 限制处理参考 [REAREye 的 GMSUnlockModule](https://github.com/killerprojecte/REAREye/blob/e1e3b2fdb139304eb03c42194fcb3c11b8e65c37/app/src/main/java/hk/uwu/reareye/hook/scopes/system/modules/misc/GMSUnlockModule.kt)。

FCM 相关实现参考 [kooritea/fcmfix](https://github.com/kooritea/fcmfix)；界面参考 [Sui](https://github.com/XiaoTong6666/Sui)、Miuix 和 InstallerX-Revived，详见[第三方说明](THIRD_PARTY_NOTICES.md)。

## 开发与许可

应用界面和 Hook 实现位于 `HyperFCMLive`，隐藏 API 桥接位于 `hiddenapi`。构建、测试和签名配置见 [Android CI](.github/workflows/android.yml)。

本项目采用 [GNU GPL v3](LICENSE) 开源。
