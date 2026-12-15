![Xposed](https://img.shields.io/badge/Xposed%2FLSPosed-module-blue.svg)
[![GitHub Downloads](https://img.shields.io/github/downloads/zheshilimao/io.github.zheshilimao.miuihomezq/total?label=GitHub%20Releases&logo=Android&style=flat&labelColor=F48FB1&logoColor=ffffff)](https://github.com/zheshilimao/io.github.zheshilimao.miuihomezq/releases)
[![License](https://img.shields.io/github/license/zheshilimao/io.github.zheshilimao.miuihomezq?label=license&color=2ea043)](https://github.com/zheshilimao/io.github.zheshilimao.miuihomezq/blob/main/LICENSE)

## 小米桌面增强

基于 LSPosed（libxposed API 102）的小米桌面增强模块，作用域 `com.miui.home`。美化双开图标左下角角标，并提供抽屉与启动相关的便捷增强。

## 兼容说明

- 目标应用：小米桌面 `com.miui.home`
- 适配版本：OS 3.0 桌面（Android 16） 其他版本自测
- 需支持 libxposed API 102 的框架（LSPosed）

## 功能

- **双开角标样式**：隐藏角标、白色玻璃（默认）、清透磨砂、缩小淡化
- **抽屉**：移除「全部」分页、移除「编辑」按钮、按拼音顺序排列、支持拼音首字母搜索
- **其他**：禁用应用预加载、桌面快捷方式管理

## 功能预览

设置页效果：

<p align="center">
  <img src="docs/preview/1.png" width="240" alt="设置页预览">
</p>

## 下载

- [发布页 / GitHub Releases](https://github.com/zheshilimao/io.github.zheshilimao.miuihomezq/releases)

安装后请在 LSPosed 中启用模块并勾选作用域 **小米桌面（`com.miui.home`）**，再重启桌面进程一次。安装时如遇 MIUI 拦截流式安装，可显式指定安装器：

```powershell
adb install -r -i com.miui.packageinstaller app-release.apk
```

## 反馈与交流

- QQ：[1067667904](https://qm.qq.com/q/XoUR9Nbfos)
- GitHub Issues：欢迎在发布仓库提交问题

## 打赏

如果这个模块对你有用，可以随意打赏，支持后续更新。

<table>
<tr>
<td align="center">支付宝</td>
<td align="center">微信赞赏码</td>
</tr>
<tr>
<td><img src="docs/donate/alipay-qr.jpg" width="180"></td>
<td><img src="docs/donate/wechat-reward.png" width="180"></td>
</tr>
</table>

## 声明

- 本模块仅供个人学习交流使用，请遵守相关软件许可与用户协议。
- 功能思路参考开源项目 [HyperCeiler](https://github.com/ReChronoRain/HyperCeiler) 与 [LSPosed](https://github.com/LSPosed/LSPosed)，感谢原作者及所有贡献者。
- 模块永久免费，请警惕倒卖、冒充作者与二次打包，请从上方渠道下载。

## 免责声明

- 本模块基于 Xposed 框架开发，会修改桌面应用行为，可能导致桌面异常或数据损失。
- 使用本模块请自行确认使用场景合法合规，并自行承担设备与账号风险。
- 不保证功能效果，不对任何直接或间接损失负责。

## 许可证

本项目基于 [GPL-3.0](LICENSE) 协议开源，衍生作品需以相同协议发布并保留版权声明。
