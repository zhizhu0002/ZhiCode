<div align="right">

**简体中文** · [English](README_EN.md)

</div>

<div align="center">

<img src="docs/readme/hero.svg" alt="ZhiCode · Android 原生 AI 编码工作区" width="100%">

<br><br>

**把完整的 AI Agent、Ubuntu 终端与 Android 调试沙箱装进口袋。**

打开本地项目，让 Pi Agent 读码、改文件、审 Diff，并在内置 Ubuntu 24.04 与 BlackBox 沙箱中直接运行验证。

<p>
  <a href="https://github.com/zhizhu0002/ZhiCode/releases"><img src="https://img.shields.io/badge/下载_APK-2563EB?style=flat-square&logo=android&logoColor=white" alt="下载 APK"></a>
  <a href="https://github.com/zhizhu0002/ZhiCode/actions/workflows/build.yml"><img src="https://github.com/zhizhu0002/ZhiCode/actions/workflows/build.yml/badge.svg?branch=main" alt="Android Build"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache--2.0-1D4ED8?style=flat-square" alt="Apache-2.0 License"></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B_%7C_arm64--v8a-0F766E?style=flat-square" alt="Android 7.0+ arm64-v8a">
</p>

<p>
  <a href="#实机编码闭环">实机预览</a> ·
  <a href="#核心能力全景">核心能力</a> ·
  <a href="#模型插件市场与调试沙箱">生态与沙箱</a> ·
  <a href="#平板三栏与双套界面体系">平板与主题</a> ·
  <a href="#快速上手">快速上手</a> ·
  <a href="#从源码构建">源码构建</a>
</p>

</div>

---

## 实机编码闭环

<img src="docs/readme/showcase-trio.png" alt="ZhiCode 实机三联预览：Sora 编辑器、Pi Agent 编程对话、Ubuntu 24.04 终端" width="100%">

| 左 · Sora 代码编辑器 | 中 · Pi Agent 实战对话 | 右 · Ubuntu 24.04 终端 |
| --- | --- | --- |
| 内置 TextMate 语法高亮、行号、多编码识别与快捷保存，随时查看与精修源码。 | 工具调用折叠与耗时追踪、自动纠错重跑、平均速度 (`tok/s`) 与 Token 统计，更有像素伙伴「小织」实时互动。 | 基于 PRoot 的 Ubuntu 24.04 LTS + Node.js + Pi 环境，配合 ExtraKeys 快捷栏免 Root 跑通测试与构建。 |

### 轮次 Diff 审查与日夜外观

<p align="center">
  <img src="docs/readme/showcase-diff-light.png" alt="ZhiCode 轮次变更彩色 Diff 与 Material 3 Expressive 浅色模式" width="90%">
</p>

- **彩色变更汇总**：每轮任务自动汇总修改文件数与增删行数，点击即可展开高亮 Diff 抽屉并一键复制补丁。
- **回复排队与多模态输入**：Agent 输出期间可继续排队发送或编辑待发提示词；支持附加项目文件、系统多选文件、相册图片及**直接拍照**作为视觉输入。
- **工具权限门控**：内置 `询问确认`、`自动编辑`、`仅规划`、`自动`、`不询问` 与 `跳过权限` 6 种闸门策略，兼顾效率与控制力。

---

## 核心能力全景

| 维度 | 核心特性 |
| --- | --- |
| **Agent 编排** | Pi Agent 核心循环 · 工具审批门控 · 子 Agent 委派与独立会话监控 · 会话消息分叉回溯 · 后台保活与 Android 16 实况通知 / 流体云进度提醒 |
| **模型与协议** | **119+ 厂商预设**（OpenAI / Anthropic / Gemini / DeepSeek / Kimi / ZCode 等）· OpenAI / Anthropic / Gemini 自定义接入 · **OAuth 免 Key**（Claude / ChatGPT / GitHub Copilot / WorkBuddy / Trae）· 思考档位映射与自动上下文压缩 |
| **插件与扩展** | 内置 **Pi npm 插件市场**（`keywords:pi-package` 一键安装）· **MCP** 多服务器管理 · **Skill** 项目/用户级技能 · 角色卡 · `AGENTS.md` 指令注入 · 多搜索服务（Tavily / Exa / Brave / Perplexity / SearXNG） |
| **本地开发环境** | PRoot **Ubuntu 24.04 LTS** + **Node.js** + **Pi CLI** · Termux 终端渲染 · Sora TextMate 编辑器 · 系统文件管理器直连（`ZhiDocumentsProvider`） |
| **沙箱与逆向调试** | 内置 **BlackBox** 虚拟运行时免安装运行/截图 APK · **隐藏 Root** 与**日志悬浮窗** · 进程/模块/SO 基址与内存读写 · **Frida Gadget** 注入桥接 · 可选 **Shizuku（UID 2000）** 与 Root Shell |
| **安全与外观** | API Key 由 **Android Keystore (AES-GCM)** 加密存储 · **Material 3 Expressive** 与 **Miuix** 双套原生 UI · 分组卡片 / iOS 紧凑双设置版式 · Monet 动态取色与自定义字体 |

---

## 模型、插件市场与调试沙箱

<img src="docs/readme/showcase-ecosystem.png" alt="ZhiCode 生态扩展：119+ 供应商与订阅登录、Pi npm 插件市场、BlackBox 沙箱与 Frida 调试" width="100%">

1. **全协议模型生态**：内置上百套厂商预设与思考档位映射，既支持填写 Base URL 拉取模型列表，也支持订阅账号 OAuth 登录及免费模型目录切换。
2. **npm 插件市场开箱即用**：直接检索 `keywords:pi-package` 生态扩展（上下文压缩、MCP 适配器、网页检索等），按用户级或项目级作用域安装启用。
3. **手机端 APK 虚拟化与 Frida 桥接**：在应用内导入 APK 免安装启动、实时截屏、隐藏 Root、查看进程与 SO 基址，或交由 Agent 调用 `Sandbox` 与 `Debug` 工具执行自动化调试。

---

## 平板三栏与双套界面体系

### 平板宽屏：导航、对话与文件/终端三栏同屏

<img src="docs/readme/tablet-ide.png" alt="ZhiCode 平板 1200x800dp 三栏工作区：左侧图标栏、中间 AI 编码对话、右侧项目文件面板" width="100%">

在横屏与平板宽度下，左侧导航可收起为图标栏，中间专注与 Agent 对话，右侧可随时展开项目文件或 Ubuntu 终端，打造贴近桌面 IDE 的移动端编码体验。

### 横屏双栏设置与多套主题风格

<img src="docs/readme/themes-adaptive.png" alt="ZhiCode 横屏双栏设置与 Material 3 Expressive 浅色主题定制" width="100%">

- **双界面体系**：在主题设置中自由切换 **Material 3 Expressive**（弹性动效与分段圆角卡片）与 **Miuix**（HyperOS 风格组件与实时模糊）。
- **双设置版式 & 精细排版**：设置页可选「分组卡片」或「iOS 风格」紧凑列表；聊天正文支持导入自定义 `ttf/otf/ttc` 字体、字号比例、LaTeX 公式渲染及代码块折叠控制。
- **跨版本视觉自适应**：支持跟随系统深浅色、Monet 动态取色、多款强调色与按需「忽略刘海屏」；Android 7.0–10 自动启用精简动效，流光与高级模糊适配 Android 13+。

---

## 快速上手

> [!WARNING]
> **ZhiCode 仍处于快速迭代和实验阶段。** 大部分代码、界面改造与文档由 AI Agent 协作完成，尚未经过充分的长期稳定性验证。请在试用前备份重要数据，暂勿用于关键生产环境。

### 1. 获取安装包

要求 **Android 7.0（API 24）** 或更高版本，仅提供 `arm64-v8a` 架构 APK：

- **正式发行版**：前往 [GitHub Releases][releases] 下载最新签名 APK。
- **开发预览版**：前往 [GitHub Actions][build] 打开最近一次成功的 `main` 构建，在 Artifacts 中下载解压 APK。

### 2. 首次启动三步完成

1. **权限与 Linux 环境**：按引导授予所需权限，选择镜像源（清华大学 TUNA / 中科大 USTC / GitHub Releases）自动部署 Ubuntu 24.04、Node.js 与 Pi；Shizuku / Root 等能力按需开启。
2. **外观与模型配置**：选择 **MD3 Expressive** 或 **Miuix** 风格，进入供应商管理授权订阅账号、选用内置预设，或填写自定义服务的协议、Base URL 与模型 ID。
3. **打开工作区试跑**：同意用户协议与隐私政策后，从侧栏添加项目目录并新建会话，用下面这条只读任务快速验机：

```text
先读项目的 README 和目录结构，告诉我入口和运行测试的命令。这次只查看文件。
```

---

## 从源码构建

本地构建需要 **JDK 21**、**Android SDK Platform 37** 与 **Build Tools 36.0.0**（Gradle Wrapper 随仓库提供）：

```bash
git clone https://github.com/zhizhu0002/ZhiCode.git
cd ZhiCode
./gradlew :app:assembleDebug
```

- **Debug APK 产物**：`app/build/outputs/apk/debug/ZhiCode-debug.apk`（Windows PowerShell 使用 `.\gradlew.bat :app:assembleDebug`）。
- **完整 JVM 单测**：`./gradlew :app:testDebugUnitTest`（Pi 会话回归测试需安装 Node.js，CI 使用 Node.js 24）。
- **秒级纯逻辑快测**：`bash test-jvm-fast.sh`。

### 项目结构

| 路径 | 职责 |
| --- | --- |
| [`app/`](app) | Kotlin / Jetpack Compose 界面（MD3E & Miuix）、Java Agent 引擎、Pi 接入、模型协议、Termux 终端与沙箱宿主 |
| [`Bcore/`](Bcore) | 基于 BlackBox 的 Android 虚拟化运行时 |
| [`black-reflection/`](black-reflection) 与 [`compiler/`](compiler) | Bcore 的反射库和编译期注解处理器 |

---

## 贡献与安全

- **参与贡献**：欢迎提交 Issue、文档改进或 Pull Request。提交代码前请先阅读 [贡献指南](CONTRIBUTING.md) 中的约定与验证命令，报告问题时请附上 ZhiCode 版本、Android 版本与复现步骤。[提交 Issue][issues]
- **安全模型**：Agent 具备终端命令执行与工作区修改能力，APK 沙箱用于开发调试而非针对恶意软件的安全隔离边界。详细权限闸门、Keystore 加密实现与私下漏洞反馈方式请见 [安全说明](SECURITY.md)。

---

## 许可与致谢

ZhiCode 自有代码采用 [Apache-2.0 许可](LICENSE)。分发时请随附 [LICENSE](LICENSE)、[NOTICE](NOTICE) 与 [第三方许可文本](THIRD-PARTY-LICENSES)，并按 NOTICE 核对组件署名与源码要求。

- **IQ Code**：ZhiCode 的上游项目，早期 Agent 引擎、协议、工具与沙箱宿主由此发展而来。[上游仓库](https://github.com/iqisge-gif/IQ-Code-Android) · [MIT 许可](THIRD-PARTY-LICENSES/IQ-Code-MIT.txt)
- **Termux、PRoot、Ubuntu、Node.js、Pi、`talloc` 与 `libandroid-shmem`**：提供终端、Linux 用户空间、共享内存兼容与 Agent 运行时。[来源及许可](NOTICE)
- **BlackBox、Dobby 与 Shizuku**：提供 Android 虚拟化、底层调试与系统 shell 接入能力。[BlackBox](https://github.com/ALEX5402/NewBlackbox) · [Dobby](https://github.com/jmpews/Dobby) · [Shizuku](https://github.com/RikkaApps/Shizuku)
- **Miuix、Sora Editor、TextMate 与 Material Symbols**：提供界面组件、编辑器、语法资源与图标。[Miuix](https://github.com/compose-miuix-ui/miuix) · [Sora Editor](https://github.com/Rosemoe/sora-editor) · [TextMate 资源署名](app/src/main/assets/sora/textmate/NOTICE.md) · [完整致谢](NOTICE)
- **GitHub Actions Setup Node.js**：为 CI 中的 Pi 会话回归测试提供 Node.js。[源码及 MIT 许可](https://github.com/actions/setup-node)
- **WorkBuddy Hub Android**：提供 WorkBuddy OAuth 登录、模型目录解析、积分与签到及本地转发协议实现。[源码](https://github.com/xc3qaq/WorkBuddy-Hub-Android) · [MIT 许可](THIRD-PARTY-LICENSES/WorkBuddy-Hub-Android-MIT.txt)
- **@magpie-community/opencode-trae-auth**：提供 Trae CN / Global 浏览器 OAuth 登录、设备绑定刷新、额度签到及协议转换参考。[源码](https://github.com/magpie-community/plugins/tree/main/packages/trae) · [MIT 许可](THIRD-PARTY-LICENSES/opencode-trae-auth-MIT.txt)
- **@lobehub/icons**：提供 GitHub Copilot、GitHub 与 Trae 的供应商矢量品牌图标路径数据。[源码](https://github.com/lobehub/lobe-icons) · [MIT 许可](THIRD-PARTY-LICENSES/lobe-icons-MIT.txt)
- **dsh-our-free-model**：为 Kilo 公共免费模型目录筛选、强制思考端点兼容及风险警告提供参考（未复制源码）。[源码及 MIT 许可](https://github.com/Ebony-Vinyl/dsh-our-free-model)

[build]: https://github.com/zhizhu0002/ZhiCode/actions/workflows/build.yml
[releases]: https://github.com/zhizhu0002/ZhiCode/releases
[issues]: https://github.com/zhizhu0002/ZhiCode/issues/new
