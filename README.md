<div align="center">

# ZhiCode

**面向 Android 的编码 Agent 工作区**

在 Android 手机上打开项目，与 Pi 编码 Agent 协作，直接编辑文件并在 Ubuntu 终端运行命令。

![Android 7.0+ · arm64-v8a][android-badge]
![Kotlin][kotlin-badge]
[![Android Build][build-badge]][build]
[![Apache-2.0 License][license-badge]](LICENSE)
![快速迭代中][status-badge]

[下载 APK][releases] · [快速开始](#快速开始) · [从源码构建](#从源码构建) · [贡献指南](CONTRIBUTING.md)

</div>

> [!WARNING]
> **ZhiCode 仍处于快速迭代和实验阶段。** 大部分代码、界面改造和文档由 AI Agent 协作完成，尚未经过充分的人工审查与长期稳定性验证。请在试用前备份重要数据，暂勿用于生产环境。


## 核心功能

| 功能 | 能力 |
| --- | --- |
| **编码 Agent** | 在项目目录中读写文件、运行命令和跟踪任务。支持流式对话、执行审批、委派子 Agent 并查看其会话 |
| **对话与附件** | 支持恢复会话和管理待发送消息，可选择文件或相册图片，也可拍照添加附件。每轮回复末尾显示耗时，有用量数据时还会显示平均输出速度（tok/s）和本轮输入与输出的 Token 合计 |
| **模型接入** | 支持供应商预设与自定义 Base URL，可连接兼容 OpenAI Responses、OpenAI Chat Completions 和 Anthropic Messages 的模型服务 |
| **终端与编辑器** | 通过 PRoot 运行 Ubuntu 24.04，运行环境包含 Node.js 与 Pi。代码编辑器支持 TextMate 语法高亮 |
| **工作区管理** | 按项目组织和切换会话，支持 MCP 服务、技能、角色卡与记忆 |
| **横屏与宽屏** | 横屏且空间足够时，工作区和设置页采用双栏布局 |
| **界面风格** | 内置 Miuix 与 Material 3 Expressive 两套界面，设置页另有分组卡片与 iOS 式紧凑列表两种版式 |
| **Android 开发** | 在虚拟化运行时中免安装运行和调试 APK，按需通过 Shizuku 使用 Android shell 权限 |

## 快速开始

ZhiCode 仅构建 `arm64-v8a` APK，要求 Android 7.0（API 24）或更高版本。

- [GitHub Releases][releases] 提供正式发布的 APK。
- [GitHub Actions][build] 提供 `main` 分支的构建。打开最近一次成功的 `main` 构建，在 Artifacts 中下载并解压 APK。

以下步骤适用于 `main` 分支的构建。正式发行版的功能和引导流程以对应版本为准。

1. **设置系统权限。** 首次启动时按引导授予所需权限，Shizuku 等可选能力按需开启。
2. **初始化运行环境。** 选择镜像源，下载并安装 Ubuntu 24.04、Node.js 和 Pi。安装需要网络和足够的解压空间。
3. **选择界面风格。** 按引导设置外观，之后也可以在主题设置中调整。
4. **配置模型。** 点「前往 API 配置」，为所选供应商授权或填写 API 凭据，再选择模型。接入自定义服务时填写协议、Base URL 和模型 ID。
5. **完成引导。** 阅读用户协议与隐私政策，同意后进入工作区。
6. **打开项目。** 从侧栏新建或添加工作区，选定项目目录后新建会话。

## 界面与版式

- **两套界面**：在「主题设置 → 界面风格」里切换 Miuix（默认）与 Material 3 Expressive。Android 7.0 至 10 自动使用精简的 Material 3 Expressive 界面，关闭模糊、弹簧转场与应用内侧滑返回，保留基础动画。流光效果要求 Android 13 或更高版本。
- **两种设置版式**：分组卡片（默认）与 iOS 式紧凑列表。iOS 版式的设置主页只放跳转，开关与滑杆都在各自二级页。
- **横屏双栏**：横屏且可用宽度 ≥ 560dp 时（平板或大屏横向），设置页左侧为分组目录、右侧只渲染当前页；工作区侧栏可收起为图标栏。
- **忽略刘海屏**：主题设置里可开启，横竖屏同时生效。


## 从源码构建

使用 JDK 21、Android SDK Platform 37 和 Build Tools 36.0.0。Gradle Wrapper 随仓库提供。

```bash
git clone https://github.com/zhizhu0002/ZhiCode.git
cd ZhiCode
./gradlew :app:assembleDebug
```

Debug APK 位于 `app/build/outputs/apk/debug/ZhiCode-debug.apk`。在 Windows PowerShell 中用 `.\gradlew.bat :app:assembleDebug` 构建。

JVM 测试命令为 `./gradlew :app:testDebugUnitTest`。Pi 会话回归测试还需要 Node.js，CI 使用 Node.js 24。

## 项目结构

| 路径 | 职责 |
| --- | --- |
| [`app/`](app) | Kotlin / Jetpack Compose 界面、Java Agent 引擎、Pi 接入、模型协议、终端与沙箱宿主 |
| [`Bcore/`](Bcore) | 基于 BlackBox 的 Android 虚拟化运行时 |
| [`black-reflection/`](black-reflection) 与 [`compiler/`](compiler) | Bcore 的反射库和编译期注解处理器 |

## 贡献

欢迎提交问题、改进文档或发起 Pull Request。报告问题时请附上 ZhiCode 版本、Android 版本、设备型号和复现步骤。提交代码前请参阅[贡献指南](CONTRIBUTING.md)中的本地验证与代码约定。[提交 Issue][issues]

## 安全

Agent 可以执行命令并修改工作区文件，请在批准前检查操作内容。APK 虚拟化用于开发与调试，缺少对不可信 APK 的安全隔离保证。权限模式、密钥存储、合并清单和私下报告漏洞的方式见[安全说明](SECURITY.md)。

## 许可

ZhiCode 自有代码采用 [Apache-2.0 许可](LICENSE)。分发时请随附 [LICENSE](LICENSE)、[NOTICE](NOTICE) 和 [第三方许可文本](THIRD-PARTY-LICENSES)，并按 NOTICE 核对组件的署名和源码提供要求。修改过的文件需保留原版权声明并注明改动。

## 第三方开源项目

- **IQ Code** 是 ZhiCode 的上游项目。早期 Agent 引擎、协议、工具与沙箱宿主由此发展而来。[上游仓库](https://github.com/iqisge-gif/IQ-Code-Android) · [MIT 许可](THIRD-PARTY-LICENSES/IQ-Code-MIT.txt)
- **Termux、PRoot、Ubuntu、Node.js 和 Pi** 提供终端、Linux 用户空间与 Agent 运行时。[来源及许可](NOTICE)
- **BlackBox、Dobby 与 Shizuku** 提供 Android 虚拟化、底层调试与系统 shell 接入能力。[BlackBox](https://github.com/ALEX5402/NewBlackbox) · [Dobby](https://github.com/jmpews/Dobby) · [Shizuku](https://github.com/RikkaApps/Shizuku)
- **Miuix、Sora Editor、TextMate 与 Material Symbols** 提供界面组件、编辑器、语法资源与图标。[Miuix](https://github.com/compose-miuix-ui/miuix) · [Sora Editor](https://github.com/Rosemoe/sora-editor) · [TextMate 资源署名](app/src/main/assets/sora/textmate/NOTICE.md) · [完整致谢](NOTICE)
- **GitHub Actions Setup Node.js** 为 CI 中的 Pi 会话回归测试提供 Node.js。[源码及 MIT 许可](https://github.com/actions/setup-node)
- **WorkBuddy Hub Android** 提供 WorkBuddy OAuth 登录、模型目录解析、积分与签到及本地转发协议实现。[源码](https://github.com/xc3qaq/WorkBuddy-Hub-Android) · [MIT 许可](THIRD-PARTY-LICENSES/WorkBuddy-Hub-Android-MIT.txt)
- **@magpie-community/opencode-trae-auth** 提供 Trae CN / Trae Global 浏览器 OAuth 登录、设备绑定刷新、模型目录过滤、额度与签到及 `llm_utils_chat` 协议转换参考。[源码](https://github.com/magpie-community/plugins/tree/main/packages/trae) · [MIT 许可](THIRD-PARTY-LICENSES/opencode-trae-auth-MIT.txt)
- **@lobehub/icons** 提供 GitHub Copilot、GitHub 与 Trae 的供应商矢量品牌图标路径数据。[源码](https://github.com/lobehub/lobe-icons) · [MIT 许可](THIRD-PARTY-LICENSES/lobe-icons-MIT.txt)
- **dsh-our-free-model** 为 Kilo 公共免费模型目录筛选、强制思考端点兼容及风险警告提供参考（未复制源码）。[源码及 MIT 许可](https://github.com/Ebony-Vinyl/dsh-our-free-model)

[android-badge]: https://img.shields.io/badge/Android-7.0%2B%20%7C%20arm64--v8a-3DDC84?logo=android&logoColor=white
[kotlin-badge]: https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white
[build-badge]: https://github.com/zhizhu0002/ZhiCode/actions/workflows/build.yml/badge.svg?branch=main
[license-badge]: https://img.shields.io/badge/License-Apache--2.0-blue
[status-badge]: https://img.shields.io/badge/Status-Development-blue
[build]: https://github.com/zhizhu0002/ZhiCode/actions/workflows/build.yml
[releases]: https://github.com/zhizhu0002/ZhiCode/releases
[issues]: https://github.com/zhizhu0002/ZhiCode/issues/new
