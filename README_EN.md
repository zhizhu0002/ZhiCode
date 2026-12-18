<div align="right">

[简体中文](README.md) · **English**

</div>

<div align="center">

<img src="docs/readme/hero.svg" alt="ZhiCode — Native Android AI Coding Workspace" width="100%">

<br><br>

**A full AI coding agent, Ubuntu 24.04 toolchain, and Android debugging sandbox — right in your pocket.**

Open any local repository, let Pi Agent inspect code, edit files, and review diffs, then run and verify inside an embedded Ubuntu 24.04 terminal and BlackBox runtime.

<p>
  <a href="https://github.com/zhizhu0002/ZhiCode/releases"><img src="https://img.shields.io/badge/Download_APK-2563EB?style=flat-square&logo=android&logoColor=white" alt="Download APK"></a>
  <a href="https://github.com/zhizhu0002/ZhiCode/actions/workflows/build.yml"><img src="https://github.com/zhizhu0002/ZhiCode/actions/workflows/build.yml/badge.svg?branch=main" alt="Android Build"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache--2.0-1D4ED8?style=flat-square" alt="Apache-2.0 License"></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B_%7C_arm64--v8a-0F766E?style=flat-square" alt="Android 7.0+ arm64-v8a">
</p>

<p>
  <a href="#end-to-end-mobile-workflow">Preview</a> ·
  <a href="#feature-overview">Capabilities</a> ·
  <a href="#models-plugin-market--sandbox">Ecosystem &amp; Sandbox</a> ·
  <a href="#tablet-workspace--dual-ui-skins">Tablet &amp; Themes</a> ·
  <a href="#quick-start">Quick Start</a> ·
  <a href="#build-from-source">Build</a>
</p>

</div>

---

## End-to-End Mobile Workflow

<img src="docs/readme/showcase-trio.png" alt="ZhiCode showcase: Sora Code Editor, Pi Agent Coding Session, and Ubuntu 24.04 Terminal" width="100%">

| Left · Sora Code Editor | Center · Pi Agent Session | Right · Ubuntu 24.04 Terminal |
| --- | --- | --- |
| Built-in TextMate syntax highlighting, line numbers, multi-encoding support, and instant file saving. | Collapsible tool calls, self-healing test runs, turn speed (`tok/s`) &amp; token metrics, plus the interactive pixel mascot "XiaoZhi". | PRoot-powered Ubuntu 24.04 LTS with Node.js and Pi CLI, paired with Termux ExtraKeys for rootless builds &amp; testing. |

### Turn Diff Review & Light/Dark Polish

<p align="center">
  <img src="docs/readme/showcase-diff-light.png" alt="ZhiCode Turn Changes colored diff drawer and Material 3 Expressive Light mode" width="90%">
</p>

- **Colorized Turn Diffs**: Every agent turn summarizes modified files and line deltas; tap once to inspect side-by-side red/green hunks and copy patches.
- **Prompt Queue & Multimodal Input**: Queue or edit follow-up prompts while the agent streams; attach workspace files, multi-selected system files, gallery photos, or **camera shots** for visual reasoning.
- **Six-Mode Permission Gate**: Choose between Ask, Accept Edits, Plan Only, Auto, Don't Ask, or Bypass per workflow risk.

---

## Feature Overview

| Area | Highlights |
| --- | --- |
| **Agent Orchestration** | Pi Agent runtime · 6 permission gate modes · Subagent delegation with dedicated session viewer · Message branching · Foreground keep-alive &amp; Android 16 live progress notifications |
| **Models &amp; Protocols** | **119+ provider presets** (OpenAI, Anthropic, Gemini, DeepSeek, Kimi, ZCode, etc.) · Custom OpenAI / Anthropic / Gemini endpoints · **Keyless OAuth** (Claude, ChatGPT, GitHub Copilot, WorkBuddy, Trae) · Reasoning effort mapping &amp; auto context compaction |
| **Extensions &amp; Search** | Built-in **Pi npm plugin market** (`keywords:pi-package`) · **MCP** server manager · Project/User **Skills** · Role cards &amp; `AGENTS.md` injection · Web search providers (Tavily, Exa, Brave, Perplexity, SearXNG) |
| **Local Dev Environment** | PRoot **Ubuntu 24.04 LTS** + **Node.js** + **Pi CLI** · Termux terminal view · Sora TextMate editor · SAF document integration (`ZhiDocumentsProvider`) |
| **Virtualization &amp; Debug** | Embedded **BlackBox** runtime to launch &amp; screenshot APKs without installation · **Hide Root** &amp; floating log overlay · Process/module/SO base inspection &amp; memory R/W · **Frida Gadget** bridge · Optional **Shizuku (UID 2000)** &amp; Root shell |
| **Security &amp; Theming** | API keys encrypted via **Android Keystore (AES-GCM)** · Dual native UI skins (**Material 3 Expressive** &amp; **Miuix**) · Grouped card / iOS-compact settings · Monet dynamic colors &amp; custom fonts |

---

## Models, Plugin Market & Sandbox

<img src="docs/readme/showcase-ecosystem.png" alt="ZhiCode Ecosystem: 119+ Provider Presets, Pi npm Plugin Market, and BlackBox Sandbox with Frida" width="100%">

1. **Multi-Protocol Model Hub**: Pick from 119+ curated presets with automatic thinking-level mapping, fetch models from custom Base URLs, or sign in via OAuth subscriptions.
2. **Pi npm Plugin Market**: Search and install `keywords:pi-package` extensions (context compression, MCP adapters, web access, etc.) directly inside the app across user or project scopes.
3. **Zero-Install APK Sandbox &amp; Frida**: Import APKs into BlackBox, hide root paths, inspect live processes and `.so` base addresses, or let the agent drive `Sandbox` and `Debug` tools.

---

## Tablet Workspace & Dual UI Skins

### Wide Three-Pane IDE on Tablets

<img src="docs/readme/tablet-ide.png" alt="ZhiCode 1200x800dp tablet workspace with collapsible rail, AI chat, and live project files" width="100%">

On tablets and wide landscape displays, ZhiCode adapts into a three-pane workspace: a collapsible navigation rail on the left, live agent conversation in the center, and project files or the Ubuntu terminal docked on the right.

### Dual-Pane Landscape Settings & Theme Studio

<img src="docs/readme/themes-adaptive.png" alt="ZhiCode dual-pane landscape settings and Material 3 Expressive Light theme settings" width="100%">

- **Two Native UI Systems**: Switch seamlessly between **Material 3 Expressive** (spring motion &amp; segmented rounded cards) and **Miuix** (HyperOS-style components &amp; real-time blur).
- **Two Settings Layouts &amp; Typography**: Choose classic grouped cards or an iOS-style compact list; customize chat `ttf/otf/ttc` fonts, text scale, LaTeX math rendering, and code block wrapping.
- **Cross-Version Polish**: Supports System/Light/Dark themes, Monet dynamic palettes, accent presets, cutout override, simplified animations on Android 7.0–10, and shader glow/blur on Android 13+.

---

## Quick Start

> [!WARNING]
> **ZhiCode is under rapid experimental development.** Large portions of the codebase, UI rework, and documentation are built with AI agents and have not undergone long-term stability verification. Back up important data before testing and avoid critical production use.

### 1. Download APK

Requires **Android 7.0 (API 24)** or newer (`arm64-v8a` only):

- **Official Releases**: Download signed APKs from [GitHub Releases][releases].
- **CI Previews**: Grab the latest `main` build artifact from [GitHub Actions][build] and extract the APK.

### 2. First-Run Setup

1. **Permissions &amp; Linux Runtime**: Grant required permissions and pick a mirror (Tsinghua TUNA, USTC, or GitHub Releases) to deploy Ubuntu 24.04, Node.js, and Pi. Enable Shizuku or Root only if needed.
2. **UI Skin &amp; Model Provider**: Choose **MD3 Expressive** or **Miuix**, then sign in with a subscription account, pick a preset, or configure a custom Base URL and model ID.
3. **Open a Workspace**: Accept the User Agreement &amp; Privacy Policy, add a project directory from the sidebar, and try a safe read-only prompt:

```text
Read the project README and directory structure, then tell me the entry points and test commands. Read-only for now.
```

---

## Build from Source

Requires **JDK 21**, **Android SDK Platform 37**, and **Build Tools 36.0.0** (Gradle Wrapper is included):

```bash
git clone https://github.com/zhizhu0002/ZhiCode.git
cd ZhiCode
./gradlew :app:assembleDebug
```

- **Debug APK Output**: `app/build/outputs/apk/debug/ZhiCode-debug.apk` (use `.\gradlew.bat :app:assembleDebug` on Windows PowerShell).
- **Full JVM Unit Tests**: `./gradlew :app:testDebugUnitTest` (Pi session regression tests require Node.js; CI runs Node.js 24).
- **Fast Pure-Logic Suite**: `bash test-jvm-fast.sh`.

### Project Structure

| Path | Responsibility |
| --- | --- |
| [`app/`](app) | Kotlin / Jetpack Compose UI (MD3E &amp; Miuix), Java Agent engine, Pi integration, model protocols, Termux terminal &amp; sandbox host |
| [`Bcore/`](Bcore) | Android virtualization runtime based on BlackBox |
| [`black-reflection/`](black-reflection) &amp; [`compiler/`](compiler) | Reflection library and compile-time annotation processor for Bcore |

---

## Contributing & Security

- **Contributing**: Issues, docs improvements, and PRs are welcome. Please review [CONTRIBUTING.md](CONTRIBUTING.md) for local checks and UI conventions before submitting code, and include your ZhiCode version, Android version, and repro steps when filing bugs. [Open an Issue][issues]
- **Security**: ZhiCode executes commands and edits files as part of its core design; its BlackBox sandbox is intended for development debugging rather than untrusted malware isolation. See [SECURITY.md](SECURITY.md) for permission gates, Keystore encryption details, and private vulnerability reporting.

---

## License & Acknowledgments

ZhiCode's own source code is licensed under [Apache-2.0](LICENSE). Redistributions must include [LICENSE](LICENSE), [NOTICE](NOTICE), and [THIRD-PARTY-LICENSES](THIRD-PARTY-LICENSES) with component attributions intact.

- **IQ Code**: Upstream project from which early Agent engine, protocols, tools, and sandbox host evolved. [Repository](https://github.com/iqisge-gif/IQ-Code-Android) · [MIT License](THIRD-PARTY-LICENSES/IQ-Code-MIT.txt)
- **Termux, PRoot, Ubuntu, Node.js, Pi, `talloc`, and `libandroid-shmem`**: Terminal emulation, Linux userland, shared-memory compatibility, and Agent runtime. [Sources &amp; Licenses](NOTICE)
- **BlackBox, Dobby &amp; Shizuku**: Android virtualization, low-level hooking, and system shell access. [BlackBox](https://github.com/ALEX5402/NewBlackbox) · [Dobby](https://github.com/jmpews/Dobby) · [Shizuku](https://github.com/RikkaApps/Shizuku)
- **Miuix, Sora Editor, TextMate &amp; Material Symbols**: UI components, code editor, syntax grammars, and icons. [Miuix](https://github.com/compose-miuix-ui/miuix) · [Sora Editor](https://github.com/Rosemoe/sora-editor) · [TextMate Attribution](app/src/main/assets/sora/textmate/NOTICE.md) · [Full NOTICE](NOTICE)
- **GitHub Actions Setup Node.js**: Provides Node.js for Pi session regression tests in CI. [Source &amp; MIT License](https://github.com/actions/setup-node)
- **WorkBuddy Hub Android**: Reference for WorkBuddy OAuth login, model catalog parsing, credits/check-in, and local relay protocol. [Source](https://github.com/xc3qaq/WorkBuddy-Hub-Android) · [MIT License](THIRD-PARTY-LICENSES/WorkBuddy-Hub-Android-MIT.txt)
- **@magpie-community/opencode-trae-auth**: Reference for Trae CN/Global browser OAuth, device refresh, quota check-in, and protocol translation. [Source](https://github.com/magpie-community/plugins/tree/main/packages/trae) · [MIT License](THIRD-PARTY-LICENSES/opencode-trae-auth-MIT.txt)
- **@lobehub/icons**: Vector brand icon paths for GitHub Copilot, GitHub, and Trae. [Source](https://github.com/lobehub/lobe-icons) · [MIT License](THIRD-PARTY-LICENSES/lobe-icons-MIT.txt)
- **dsh-our-free-model**: Reference for Kilo free model catalog filtering, forced-thinking endpoint compatibility, and risk warnings (no code copied). [Source &amp; MIT License](https://github.com/Ebony-Vinyl/dsh-our-free-model)

[build]: https://github.com/zhizhu0002/ZhiCode/actions/workflows/build.yml
[releases]: https://github.com/zhizhu0002/ZhiCode/releases
[issues]: https://github.com/zhizhu0002/ZhiCode/issues/new
