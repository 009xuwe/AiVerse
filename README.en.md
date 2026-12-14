<p align="center">
  <img src="docs/icon.webp" width="112" alt="AiVerse" />
  <h1 align="center">AiVerse</h1>
  <p align="center">
    Universal AI Coding Agent for Android · Linux dev environment · Local & remote SSH
    <br />
    <a href="README.md">中文</a> · <a href="README.en.md">English</a>
  </p>
  <p align="center">
    <a href="LICENSE"><img src="assets/badges/license.svg" alt="License GPL-3.0" height="20" /></a>&nbsp;<img src="assets/badges/platform-android.svg" alt="Android Platform" height="20" />&nbsp;<a href="https://github.com/yhdmgf/AiVerse/releases"><img src="https://img.shields.io/github/v/release/yhdmgf/AiVerse?display_name=tag&include_prereleases" alt="Latest Release" height="20" /></a>&nbsp;<img src="assets/badges/kotlin.svg" alt="Kotlin" height="20" />
  </p>
</p>

<p align="center">
  <table>
    <tr>
      <td align="center"><img src="docs/screenshots/home.webp" alt="AiVerse home - AI chat with balance and usage panel" width="270"/></td>
      <td align="center"><img src="docs/screenshots/git.webp" alt="AiVerse Git integration - visual commit history and branch management" width="270"/></td>
    </tr>
    <tr>
      <td align="center">Home · AI Chat</td>
      <td align="center">Git · Commit History</td>
    </tr>
    <tr>
      <td align="center"><img src="docs/screenshots/models.webp" alt="AiVerse model list - multi-provider model management and testing" width="270"/></td>
      <td align="center"><img src="docs/screenshots/container.webp" alt="AiVerse container settings - container image management" width="270"/></td>
    </tr>
    <tr>
      <td align="center">Models · List &amp; Test</td>
      <td align="center">Container · Images</td>
    </tr>
  </table>
</p>

---

## Overview

AiVerse is a universal AI coding agent that runs on Android, packing a full Linux development environment into your phone: it bundles an Alpine Linux container and terminal, and the AI agent can read and write files, run shell commands and run build tools, so writing, debugging and building all happen on-device. A remote SSH server can also serve as the execution backend, turning your phone into a mobile workstation for remote projects.

There is nothing to set up beforehand: install the app, configure a model under AI Vendors, and you can start coding — no computer, no environment to build yourself. AiVerse ships no models and locks you into no vendor: it supports the OpenAI / Anthropic / Gemini protocols plus custom providers, with models, keys and endpoints all configured by you.

## Features

### AI Agent

- **AI Agent** — Built-in tools for file read/write/edit, shell execution, background terminal, code & web search, image recognition, todo lists, and more; streaming output with live Markdown rendering and automatic context compression
- **Built-in browser** — A multi-tab WebView browser the AI can drive to navigate, click, fill forms and take screenshots to complete web tasks; supports night mode and local file previews
- **Parallel subagents** — Spawn subagents with their own isolated context to research, review or compare approaches in the background without blocking the current chat; a read-only **Explore** subagent is built in, and you can define your own with a custom model, tool set and prompt
- **Four run modes** — BUILD for normal development, PLAN for read-only planning (writes blocked at the tool layer), AUTO to approve everything without prompts, EXPERT to orchestrate specialist roles and subagents for complex tasks (multi-role division of labor + coordinator synthesis; writes need confirmation like BUILD) — pick the permission scope you trust
- **Checkpoints & Undo** — Snapshots are recorded before the agent edits code; one-tap rollback of code, chat history, or both
- **Skills & Auto Memory** — Global/project-level skills and long-term memory let the AI reuse experience and project conventions across sessions
- **MCP Protocol** — Connect to local (stdio) or remote (HTTP) MCP servers to dynamically extend AI tool capabilities
- **Tool permissions & custom prompts** — Per-tool authorization rules; system prompts can be overridden by the user and survive app upgrades

### Models & Providers

- **Model-agnostic** — No bundled models and no vendor lock-in: models, keys and endpoints are yours to configure
- **Protocol support** — Compatible with the OpenAI / Anthropic / Gemini protocols, with presets for several official providers and support for custom ones; model lists and pricing are customizable
- **Multiple keys** — Configure several keys per provider with sequential or round-robin rotation; reasoning effort is adjustable

### Development Environment

- **Built-in Terminal & Container** — A local Linux container built on Termux and PRoot with a built-in Alpine image; supports custom rootfs images and host directory mounts; multi-tab terminals that can stay alive in the background
- **Remote SSH Mode** — Use a remote SSH server as the execution backend: commands, files and terminal all act on the remote project
- **Remote SSH Tools** — Built-in sshExec, sshRead, sshList, sshTail, sshDownload, sshUpload, sshRm, sshMv tools let the AI directly execute commands, read/write files, tail logs and transfer files on the remote server; supports sudo elevation and automatic high-frequency command mapping
- **Shizuku backend** — With Shizuku, the AI can run shell and adb commands on the host Android system to debug or operate other devices (requires per-call approval)
- **File tree & code editor** — An indented file tree that opens files in a full-screen editor with syntax highlighting for mainstream languages and Markdown preview; `file:line` links in AI replies jump straight to that line, in both local and remote SSH workspaces
- **Git Integration** — Visual management of status, branches, commit history, diffs and tags, plus staging/discarding changes, sign-off and credentials
- **Workspace Sync** — SFTP / FTP synchronization with a built-in FTP server for desktop file management

### Experience

- **Tablet & large screen** — Layout adapts to window width: a persistent sidebar on wide screens with code or terminal beside the chat, falling back to a single pane when narrow
- **Token stats** — Usage and cost estimates per provider and model, with a drill-down into individual calls
- **Appearance & language** — Light/dark themes, preset color schemes, Material You colors, custom background images, and a bilingual (Chinese/English) UI
- **Network proxy** — Configure a global proxy and per-provider proxies separately
- **Backup & Restore** — Encrypted export/import of provider configs, credentials, chat history and workspace files

## Plugin System

AiVerse has a powerful plugin system that allows third-party developers to extend the app with new capabilities. A plugin is a packaged zip file that, once installed, can add new tools, skills, and providers to the AI, create new UI entry points in settings, sidebars, and chat menus, or connect new MCP servers. All plugins are managed under "Settings → Plugins".

### What Plugins Can Do

- **New AI Tools**: Register callable tools that appear in the AI's tool list and are invoked like built-in tools
- **Skills & Sub-agents**: Add standard workflows (skills) or specialized roles (sub-agents) for specific task types
- **New UI Entry Points**: Add entry points in settings, sidebar bottom, chat menus, file tree long-press menus, etc.
- **MCP Servers**: Connect external tools via MCP, started/stopped with the plugin
- **AI Providers**: Add a new provider with a "Plugin" tag in "Settings → AI Providers"
- **Overlay, Backup Integration, etc.**: Some plugins may request overlay windows, participate in backups, or invoke Shizuku

### Three Installation Methods

1. **From zip Package**: Get the plugin zip, go to "Settings → Plugins", tap "+" in the top right, and select the zip
2. **From Plugin Store**: Switch to the "Store" tab, browse or search for plugins, and tap Install
3. **Development Directory (Live Reload)**: Enable developer mode, and plugin directories under `~/.aiverse/plugin-dev/` will automatically appear; file changes are automatically repackaged and replaced

### Plugin Security

Plugins come from third-party developers, so please verify the source is trustworthy before installing. Plugins run as isolated processes (Node or Python) in the container with file read/write, network access, and command execution capabilities. The store performs security audits, and the host provides permission controls (Shizuku commands, overlay windows, and backup read/write can be authorized individually).

## Getting Started

| Item | Description |
|------|-------------|
| System requirements | Android 8.0+ (API 26), arm64-v8a / x86_64 |
| Download | **[Official site](https://www.aivapp.cn/download)** (recommended, primary): latest stable & archived releases<br>[GitHub Releases](https://github.com/yhdmgf/AiVerse/releases/latest): pick `armsolo` for real devices, `x86solo` for emulators, `universal` for both |
| Beta builds | ⚠️ **Not recommended for regular users**: built automatically from the latest `main` on a schedule and published to [aiverse-beta Releases](https://github.com/yhdmgf/aiverse-beta/releases) (auto-incrementing versions), intended for developers/testers only — may be unstable or contain high-risk issues, carries a watermark, and is excluded from in-app update checks. **Regular users should stick to the [stable release](https://www.aivapp.cn/download) or the preview (rc) builds on Releases**. If you still want the latest and a commit hasn't been built yet, wait for the next scheduled run (00:00 / 06:00 / 12:00 / 18:00 Beijing time) |
| Quick start | Settings → AI Vendors to add a model → Container & Images to pick local or SSH → new session and chat |
| Changelog | [Releases](https://github.com/yhdmgf/AiVerse/releases) (all versions & notes) |
| User guide | [Online docs](https://www.aivapp.cn): quick start, user manual and advanced guides (same content as the in-app docs) |
| Developer guide | [Developing AiVerse from zero](docs/development-guide.en.md): toolchain, build types, signing, repository Secrets and every workflow explained |

## Star

If AiVerse is helpful to you, give it a [Star](https://github.com/yhdmgf/AiVerse) — it helps more developers discover the project.

## Star History

<a href="https://www.star-history.com/?repos=yhdmgf%2FAiVerse&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=yhdmgf/AiVerse&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=yhdmgf/AiVerse&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=yhdmgf/AiVerse&type=date&legend=top-left" />
 </picture>
</a>

## Feedback & Contribution

- **Community**: join the [AiVerse QQ group](https://qm.qq.com/q/468hF5S7Ek) (group ID: 1139652342) for usage tips and questions
- **Bug reports**: open an [Issue](https://github.com/yhdmgf/AiVerse/issues) with reproduction steps, device model and OS version
- **Feature requests**: discuss your ideas in [Issues](https://github.com/yhdmgf/AiVerse/issues)
- **Contributing**: submit a [Pull Request](https://github.com/yhdmgf/AiVerse/pulls); read the [developer guide](docs/development-guide.en.md) first

## Acknowledgements

- [OpenCode](https://github.com/anomalyco/opencode) — Terminal-based AI coding tool, the core inspiration for this project
- [Termux](https://github.com/termux/termux-app) — Android terminal emulator, provided terminal components and PRoot solution
- [Kelivo](https://github.com/Chevey339/kelivo) — Cross-platform LLM chat client, AI conversation UI design reference
- [AiCode](https://github.com/jieapi/AiCode) — Upstream repository; AiVerse is forked from AiCode, continuously syncing upstream fixes and features to keep the local version consistent with the remote

## Disclaimer

AiVerse is provided "as is", for learning, research and lawful software development only. Using it for any illegal or infringing purpose is strictly prohibited, including but not limited to unauthorized access to, cracking or reverse engineering of others' software or systems, circumventing technological protection measures, stealing or leaking others' data, or distributing malicious code.

You bear all risks and responsibility for your use of this software. The authors and contributors shall not be liable for any loss arising from your use of, or inability to use, this software, nor for any act you perform using it or its consequences.

If you do not agree with this disclaimer, please stop using the software and uninstall it immediately.

## License

This project is licensed under [GPL-3.0](LICENSE).
