# ShiYue

一次整理一个月的照片与视频。打开后随机进入一个未完成月份，在网格多选或大图横滑标记，复查后统一删除。明确完成的月份退出随机，新增内容会重新开启整月。

**当前为 [1.1.1 预览版](docs/APP_PREVIEW.md)。支持用户复查后请求照片和视频移入系统回收站。可能影响云端与其他设备，完整同步验收尚未通过。**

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

用 Android Studio 打开根目录，配置本机 SDK 路径、Android SDK 37 和与工程 AGP 兼容的 Gradle JDK。使用现有 Wrapper。当前 app 最低 SDK 30、编译和目标 SDK 37，应用 ID 为 com.example.shiyue。最低 SDK 不代表所有机型均通过小米同步验收。

后续开发在根目录用 PowerShell 7 执行以下命令。最后一条仅在已准备好测试设备并核对测试不会触及私人媒体后运行。

~~~powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:connectedDebugAndroidTest
~~~

在 Android Studio 选择 app 和目标测试机运行。初始工程不具备已验证的清理能力。通用测试不能替代双机实测。
