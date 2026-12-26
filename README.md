# 拾月

一次整理一个月的照片与视频。打开后优先继续有待删除项目的月份，没有时随机进入一个未完成月份，在网格多选或大图横滑标记，复查后统一删除。明确完成的月份退出随机，新增内容会重新开启整月。

**[下载最新 Android 安装包](https://github.com/YangJR08/ShiYue/releases/latest)** · Android 11 及以上 · [MIT 许可证](LICENSE)

打开 Releases，在 Assets 中下载以 .apk 结尾的文件。升级时直接覆盖安装即可。

**删除和恢复可能同步至小米云相册及其他设备。** 请在系统确认前仔细复查所选内容。

[历史同步记录](docs/P0_EVIDENCE.md#正式验收前的已有证据) · [当前操作说明](docs/APP_PREVIEW.md#使用)

## 已发布功能

[拾月 v1.10.3](https://github.com/YangJR08/ShiYue/releases/tag/v1.10.3) 打开月份总览时直接显示当前月，支持网格多选、大图滑动标记、撤销、批量复查和回收站恢复。完整授权不变且已有列表时，解锁或切回应用会保留画面并在后台刷新。

想分几次清理同一个月，可以先点「仅删除」。整理完再点「完成本月」。详见[月份整理规则](docs/PRD.md)和[版本记录](docs/APP_PREVIEW.md)。

## 拍摄日期与本机范围

首次打开后，拾月先展示系统媒体列表，再在后台核对本机照片、视频的拍摄时间。打开「设置 → 拍摄时间」查看进度，完成后点这一行或「刷新媒体列表」应用新日期。日期修正不会更改原件。同一天内按时间从新到旧排列。

拾月仅整理已获授权且系统已索引的本机内容。同名、相同拍摄时间的不同条目分别保留。仅云端可见的内容请在小米相册中处理。

## 小米手机与多设备同步

拾月面向支持 Android 系统回收站的小米手机，最低系统为 Android 11（API 30）。应用不限制小米机型或同账号的设备数量。各设备需登录同一小米账号、开启相册同步，相关照片或视频已纳入同步范围。拾月调用系统回收站，删除与恢复的跨设备传播由小米云服务处理。整理进度、标记和范围设置只保存在本机。

机主已在小米 15、小米 18 与小米云相册之间观察到双向删除、重连同步和恢复，系统取消未影响其他设备。其他机型、系统版本和账号配置的实际效果可能不同。最低安装版本不代表所有设备都通过联动测试。详见[机主反馈及评审](docs/P0_EVIDENCE.md#机主多设备验收反馈)。

## 文档索引

| 要解决的问题 | 文档 |
|---|---|
| 首版做什么、月份如何变化 | [产品需求](docs/PRD.md) |
| 页面如何操作、处理异常 | [交互规范](docs/UI_UX.md) |
| 如何体现澎湃 OS 4 风格 | [设计系统](docs/DESIGN_SYSTEM.md) |
| 工程分层和接口职责 | [架构](docs/ARCHITECTURE.md) |
| 如何持久化和恢复进度 | [数据模型](docs/DATA_MODEL.md) |
| 双机删除是否可行 | [小米同步专项](docs/XIAOMI_SYNC.md) |
| 开发顺序和依赖 | [路线图](docs/ROADMAP.md) |
| 怎样证明任务完成 | [验收用例](docs/ACCEPTANCE.md) |

## 集中验证

PowerShell 7 运行 ` .\Verify-P0.ps1 ` 执行离线构建、单测、Lint 和测试包构建。使用已启动的专用临时模拟器时，附加参数 -Emulator emulator-5582（替换为实际模拟器编号），脚本只向指定模拟器安装并运行测试，不操作实体手机。详见 [单项初筛](docs/P0_EVIDENCE.md#单张初筛准备)。

## 开发环境

用 Android Studio 打开根目录，配置本机 SDK 路径、Android SDK 37 和与工程 AGP 兼容的 Gradle JDK。使用现有 Wrapper。当前 app 最低 SDK 30、编译和目标 SDK 37，正式包 app.shiyue.gallery，调试包 com.example.shiyue。最低 SDK 不代表所有机型均通过小米同步验收。

后续开发在根目录用 PowerShell 7 执行以下命令。最后一条仅在已准备好测试设备并核对测试不会触及私人媒体后运行。

~~~powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:connectedDebugAndroidTest
~~~

在 Android Studio 选择 app 和目标测试机运行。调试版和正式版都可以向系统提交真实回收站请求，测试仅用获准的专用样本。通用测试不能替代双机实测。

## 正式版构建与签名

正式版拾月与调试版拾月预览版使用不同的应用 ID。首次安装分别授权，整理进度互不继承。两版都能操作获准访问的同一系统媒体库。

在 Windows PowerShell 7 中使用 JDK 17、Android Build Tools 36.0.0 和项目 Wrapper。先运行以下检查，全部通过后再签名。

~~~powershell
.\Check-P0Evidence.ps1 -SelfTest
.\gradlew.bat :app:assembleRelease :app:testDebugUnitTest :app:lintRelease --offline --console=plain
.\Sign-Release.ps1
~~~

首次为自己的独立发行创建签名时使用 `.\Sign-Release.ps1 -Initialize`。后续更新沿用原密钥。脚本把 PKCS12 和 Windows 当前用户加密的口令保存在 `%LOCALAPPDATA%\ShiYue\signing`，产物为 `app/build/outputs/ShiYue-release.apk`。请将密钥与可恢复口令分别安全备份，切勿入库。加密口令文件绑定当前电脑和 Windows 用户，单独复制到新机器无法解密。重新生成密钥无法覆盖原签名安装。

签名后在专用空白模拟器运行 `.\Test-Release.ps1 -Emulator emulator-5582`（替换成实际编号），核对两版共存和正式版两次冷启动。
