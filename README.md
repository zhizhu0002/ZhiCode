<div align="center">

<img src="docs/readme/hero.svg" alt="ZhiCode · Android 编码工作区" width="100%">

<h1>在 Android 手机上写代码</h1>

打开项目，让 Pi Agent 读代码、改文件，再进 Ubuntu 终端跑起来。

[![下载 APK][download-badge]][releases]
[![Android Build][build-badge]][build]
[![Apache-2.0 License][license-badge]](LICENSE)

Android 7.0+ · `arm64-v8a`

[实机预览](#实机预览) · [工作区](#从项目目录到运行结果) · [平板布局](#平板布局与界面风格) · [快速开始](#快速开始)

</div>

## 实机预览

<table>
  <tr>
    <th width="33%">附件与拍照</th>
    <th width="33%">代码编辑</th>
    <th width="33%">Ubuntu 终端</th>
  </tr>
  <tr>
    <td valign="top"><a href="docs/readme/chat.png"><img src="docs/readme/chat.png" width="100%" alt="新会话中的附件菜单，支持项目文件、相册和拍照"></a></td>
    <td valign="top"><a href="docs/readme/editor.png"><img src="docs/readme/editor.png" width="100%" alt="在 ZhiCode 编辑器中打开演示项目的 Python 文件"></a></td>
    <td valign="top"><a href="docs/readme/terminal.png"><img src="docs/readme/terminal.png" width="100%" alt="实机 Ubuntu 24.04 终端，运行 Node.js 版本与架构检查"></a></td>
  </tr>
</table>

可以把项目文件、相册图片或刚拍的照片发给 Agent，也可以直接编辑代码，在 Ubuntu 终端里验证改动。点击图片可看大图。

## 从项目目录到运行结果

1. **打开项目。** 选定目录，在文件页查看源码，按工作区保存会话。
2. **交给 Agent。** 让 Pi 定位文件、解释代码或修改实现，按需审批工具操作。
3. **验证结果。** 在编辑器里检查改动，用 Ubuntu 终端执行构建或测试。

回复过程中可以排队发送后续消息，也能编辑待发内容。回合末尾会显示耗时，有用量数据时还能看到平均输出速度和本轮 Token 消耗。

<p align="center"><a href="docs/readme/project-files.png"><img src="docs/readme/project-files.png" alt="演示工作区的 src、tests、package.json 和 README.md" width="490"></a></p>

## 平板布局与界面风格

### 平板宽屏里，对话和项目文件同屏

在足够宽的横屏上，可以一边和 Agent 对话，一边在右侧翻项目目录，也可以把文件面板换成终端。左侧导航能收起为图标栏，给对话腾出空间。

<a href="docs/readme/tablet-workspace.png"><img src="docs/readme/tablet-workspace.png" alt="平板宽度的 ZhiCode 工作区。左侧是图标栏，中间是新会话，右侧是演示项目文件" width="100%"></a>

*使用 Android 手机实拍，显示尺寸与密度临时调整为约 1200 × 800 dp 的横屏布局。*

### 横过来，目录和详情同时显示

横屏且可用宽度达到 560 dp 时，设置页左侧保留目录，右侧显示当前设置。宽屏工作区也能收起侧栏，给当前内容留出更多空间。

<a href="docs/readme/landscape.png"><img src="docs/readme/landscape.png" alt="横屏实机。左侧是设置目录，右侧是主题设置" width="100%"></a>

### 两套界面，两种设置版式

在主题设置切换 **Miuix** 和 **Material 3 Expressive**，设置主页可选分组卡片或 iOS 式紧凑列表，也可以按需开启「忽略刘海屏」。Android 7.0 至 10 会自动启用精简的 Material 3 Expressive，保留基础动画。流光效果需要 Android 13 或更新版本。

<p align="center"><a href="docs/readme/styles.png"><img src="docs/readme/styles.png" alt="实机界面风格与设置版式选项" width="490"></a></p>

## 模型、工具与 Android 调试

- **接入自定义模型。** 可填写 Base URL，连接兼容 OpenAI Responses、OpenAI Chat Completions 或 Anthropic Messages 的模型服务。
- **给 Agent 添加工具。** 支持 MCP 服务、技能、角色卡和记忆，也可委派子 Agent 并查看它的会话。
- **在 Android 上开发。** 代码编辑器支持 TextMate 语法高亮。Ubuntu 终端通过 PRoot 运行，包含 Node.js 与 Pi。可在应用的虚拟化运行时里免安装运行和调试 APK，也可以按需通过 Shizuku 使用 Android shell 权限。

## 快速开始

ZhiCode 仅构建 `arm64-v8a` APK，要求 Android 7.0（API 24）或更高版本。

- [GitHub Releases][releases] 提供正式发布的 APK。
- [GitHub Actions][build] 提供 `main` 分支的构建。打开最近一次成功的 `main` 构建，在 Artifacts 中下载并解压 APK。

以下步骤适用于 `main` 分支的构建。正式发行版的功能和引导流程以对应版本为准。

> [!WARNING]
> **ZhiCode 仍处于快速迭代和实验阶段。** 大部分代码、界面改造和文档由 AI Agent 协作完成，尚未经过充分的人工审查与长期稳定性验证。请在试用前备份重要数据，暂勿用于生产环境。

### 首次启动

1. **准备运行环境。** 按引导授予所需权限，选择镜像源，安装 Ubuntu 24.04、Node.js 和 Pi。安装需要网络和足够的解压空间，Shizuku 等可选能力按需开启。
2. **选择界面和模型。** 确定界面风格，再点「前往 API 配置」，为所选供应商授权或填写凭据，选择可用模型。接入自定义服务时填写协议、Base URL 和模型 ID。
3. **打开项目。** 完成引导后阅读用户协议与隐私政策，同意后从侧栏新建或添加工作区，选定项目目录并新建会话。

<p align="center"><a href="docs/readme/setup.png"><img src="docs/readme/setup.png" alt="首次引导的运行环境步骤。Ubuntu 24.04、Node.js 与 Pi 已就绪" width="620"></a></p>

### 试一条任务

打开项目后，可以用下面这条消息让 Agent 先熟悉目录和构建方式。

```text
先读项目的 README 和目录结构，告诉我入口和运行测试的命令。这次只查看文件。
```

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

[download-badge]: https://img.shields.io/badge/下载_APK-3956BB?style=flat-square&logo=android&logoColor=white
[build-badge]: https://github.com/zhizhu0002/ZhiCode/actions/workflows/build.yml/badge.svg?branch=main
[license-badge]: https://img.shields.io/badge/License-Apache--2.0-blue
[build]: https://github.com/zhizhu0002/ZhiCode/actions/workflows/build.yml
[releases]: https://github.com/zhizhu0002/ZhiCode/releases
[issues]: https://github.com/zhizhu0002/ZhiCode/issues/new
