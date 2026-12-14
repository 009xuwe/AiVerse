<p align="center">
  <img src="docs/icon.webp" width="112" alt="AiVerse" />
  <h1 align="center">AiVerse</h1>
  <p align="center">
    Android 上的通用 AI Coding Agent · Linux 开发环境 · 支持本地与远程 SSH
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
      <td align="center"><img src="docs/screenshots/home.webp" alt="AiVerse 主页 - AI 对话界面，带余额与用量面板" width="270"/></td>
      <td align="center"><img src="docs/screenshots/git.webp" alt="AiVerse Git 集成 - 可视化提交记录与分支管理" width="270"/></td>
    </tr>
    <tr>
      <td align="center">主页 · AI 对话</td>
      <td align="center">Git · 提交历史</td>
    </tr>
    <tr>
      <td align="center"><img src="docs/screenshots/models.webp" alt="AiVerse 模型列表 - 多供应商模型管理与测试" width="270"/></td>
      <td align="center"><img src="docs/screenshots/container.webp" alt="AiVerse 容器设置 - 容器镜像管理" width="270"/></td>
    </tr>
    <tr>
      <td align="center">模型 · 列表配置</td>
      <td align="center">容器 · 镜像管理</td>
    </tr>
  </table>
</p>

---

## 简介

AiVerse 是运行在 Android 上的通用 AI Coding Agent，把一套完整的 Linux 开发环境装进手机：内置 Alpine Linux 容器与终端，AI Agent 能读写文件、执行 Shell 命令、运行构建工具，写代码、调试到构建都在手机本地完成；也可改用远程 SSH 服务器作为执行后端，把手机变成远程项目的移动工作站。

上手无需任何准备：装上 App、在「AI 供应商」配好模型即可直接开发，不用电脑，也不用自己搭建环境。AiVerse 不内置模型、不绑定供应商，支持 OpenAI / Anthropic / Gemini 三类协议与自定义供应商，模型、密钥与端点都由你自行配置。

## 功能特性

### AI Agent

- **AI Agent** — 内置文件读写与编辑、Shell 执行、后台终端、代码与网页搜索、图片识别、待办清单等工具；流式输出并实时渲染 Markdown，长对话自动压缩上下文
- **内置浏览器** — 内置多标签 WebView 浏览器，AI 可导航、点击、填表与截图，直接在网页上完成操作；支持夜间模式与本地文件预览
- **子代理并行** — 主会话可派生独立上下文的子代理在后台并行调研、审查或对比方案，不阻塞当前对话；内置只读的 Explore 子代理，也可自定义模型、工具集与提示词
- **四种运行模式** — BUILD 正常开发、PLAN 只读规划（工具层拦截写操作）、AUTO 免授权全放行、EXPERT 专家模式（按任务调度专业角色与子代理协作，多角色分工 + 主控汇总，适合复杂任务；权限与 BUILD 同级，写入需确认），按信任程度切换 AI 权限
- **检查点与撤销** — Agent 改代码前自动记录文件快照，对话中可一键回滚代码、对话或两者
- **技能与自动记忆** — 支持全局/项目级技能（Skills）与长期记忆，AI 可跨会话复用经验与项目约定
- **MCP 协议** — 支持连接本地（stdio）与远程（HTTP）MCP 服务器，动态扩展 AI 工具能力
- **工具授权与自定义提示词** — 逐工具配置授权规则，系统提示词支持用户覆盖且 App 升级不丢失

### 模型与供应商

- **模型无关** — 不内置模型、不绑定供应商，模型、密钥与端点自行配置
- **协议兼容** — 兼容 OpenAI / Anthropic / Gemini 三类协议，内置多家官方预设，也支持自定义供应商，模型列表与单价可自定义
- **多 Key 轮换** — 同一供应商可配多个 Key，按顺序或轮询自动轮换，思考强度可调

### 开发环境

- **内置终端与容器** — 基于 Termux 与 PRoot 的本地 Linux 容器，内置 Alpine 镜像，支持导入自定义 rootfs、挂载宿主目录；终端多标签、可后台常驻
- **远程 SSH 模式** — 把远程服务器作为执行后端，命令、文件与终端都作用于远端项目
- **远程 SSH 工具** — AI 内置 sshExec、sshRead、sshList、sshTail、sshDownload、sshUpload、sshRm、sshMv 等工具，可直接在远程服务器上执行命令、读写文件、查看日志与传输文件；支持 sudo 提权与高频命令自动映射
- **Shizuku 执行后端** — 借助 Shizuku，AI 可在宿主 Android 系统上执行 shell 与 adb 命令，用于调试或操作其他设备（需逐次授权确认）
- **文件树与代码编辑器** — 缩进式文件树点开即进全屏编辑器，支持主流语言语法高亮与 Markdown 预览；AI 回复里的 `文件:行号` 链接可直接跳转到对应行，本地与远程 SSH 工作区都支持
- **Git 集成** — 可视化管理状态、分支、提交历史、差异与标签，支持暂存与回退改动、署名与凭据配置
- **工作区同步** — 支持 SFTP / FTP 同步，内置 FTP 服务端方便电脑端管理文件

### 使用体验

- **平板与大屏适配** — 按窗口宽度自适应：宽屏常驻侧边栏，聊天旁并排显示代码或终端；变窄时退回单栏
- **Token 统计** — 按渠道与模型统计用量、估算费用，可下钻查看调用明细
- **外观与语言** — 主题明暗、预设配色、莫奈取色、自定义背景图，中英双语界面
- **网络代理** — 支持全局代理与供应商级代理分别配置
- **备份与还原** — 加密导出/导入供应商配置、凭据、聊天历史与工作区文件

## 插件系统

AiVerse 拥有强大的插件系统，允许第三方开发者为应用扩展新能力。插件是打包好的 zip 文件，安装后可以给 AI 增加新工具、新技能、新供应商，也能在设置、侧栏、聊天菜单等位置多出新的界面入口，或接入新的 MCP 服务器。所有插件都在「设置 → 插件」里统一管理。

### 插件能做什么

- **AI 新工具**：向 AI 注册可调用的工具，装好后出现在 AI 的工具列表里，像内置工具一样被调用
- **技能与子代理**：给 AI 补充某类任务的标准流程（技能）或专职角色（子代理）
- **新的界面入口**：在设置、侧栏底部、聊天菜单、文件树长按菜单等位置新增入口，点进去是插件提供的页面
- **MCP 服务器**：把外部工具通过 MCP 接进来，随插件启停
- **AI 供应商**：在「设置 → AI 供应商」里多一个带「插件」标签的供应商
- **悬浮窗、备份参与等**：部分插件还会申请悬浮窗、参与备份、调用 Shizuku 等能力

### 三种安装方式

1. **从 zip 包安装**：拿到插件的 zip 包，进入「设置 → 插件」，点右上角「+」，从文件里选中 zip
2. **从插件商店安装**：切到「商店」标签页，浏览或搜索插件，点安装即可
3. **开发中目录（边改边试）**：开启开发者模式后，`~/.aiverse/plugin-dev/` 下的插件目录会自动出现，改动文件会自动重打包替换

### 插件安全

插件来自第三方开发者，安装前请确认来源可信。插件在容器里以独立进程运行（Node 或 Python），具备读写文件、联网、执行命令的能力。商店会对插件做安全审计，宿主提供权限控制（Shizuku 命令、悬浮窗、备份读写可单独授权）。

## 快速开始

| 项目 | 说明 |
|------|------|
| 系统要求 | Android 8.0+（API 26），arm64-v8a / x86_64 |
| 下载地址 | **[官网下载](https://www.aivapp.cn/download)**（推荐，优先）：提供最新稳定版与历史版本<br>[GitHub Releases](https://github.com/yhdmgf/AiVerse/releases/latest)：真机选 `armsolo`、模拟器选 `x86solo`、通用选 `universal` 包 |
| 测试版 | ⚠️ **不建议普通用户使用**：每天定时构建最新 `main`，发布到 [aiverse-beta Releases](https://github.com/yhdmgf/aiverse-beta/releases)（版本号自动递增），仅供开发者/测试者尝鲜，可能不稳定甚至存在高危问题，且带水印、不参与应用内检查更新。**普通用户请用[正式版](https://www.aivapp.cn/download)或预览版（Releases 的 rc）**。确需尝鲜且该 commit 尚未构建时，可等下一个定时点（北京时间 0/6/12/18 点） |
| 快速上手 | 「设置 → AI 供应商」配模型 →「容器与镜像」选本地或 SSH → 新建会话开始对话 |
| 更新记录 | [Releases](https://github.com/yhdmgf/AiVerse/releases)（历史版本与更新说明） |
| 使用指南 | [在线文档](https://www.aivapp.cn)：快速上手、使用手册与进阶教程（与 App 内置文档同源） |
| 开发指南 | [从零开始开发 AiVerse](docs/development-guide.md)：工具链、构建类型、签名、仓库 Secrets 与各工作流说明 |

## Star

如果 AiVerse 对你有帮助，欢迎 [Star](https://github.com/yhdmgf/AiVerse) 支持，让更多开发者看到这个项目。

## Star History

<a href="https://www.star-history.com/?repos=yhdmgf%2FAiVerse&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=yhdmgf/AiVerse&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=yhdmgf/AiVerse&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=yhdmgf/AiVerse&type=date&legend=top-left" />
 </picture>
</a>

## 反馈与贡献

- **交流群**：加入 [AiVerse QQ 交流群](https://qm.qq.com/q/468hF5S7Ek)（群号：1139652342），交流使用心得、反馈问题
- **Bug 反馈**：到 [Issues](https://github.com/yhdmgf/AiVerse/issues) 提交，附上复现步骤、设备型号与系统版本，便于定位
- **功能建议**：想加新功能或改进，欢迎先在 [Issues](https://github.com/yhdmgf/AiVerse/issues) 讨论
- **贡献代码**：欢迎提交 [Pull Request](https://github.com/yhdmgf/AiVerse/pulls)，动手前先看[开发指南](docs/development-guide.md)

## 致谢

- [OpenCode](https://github.com/anomalyco/opencode) — 终端 AI 编码工具，本项目的核心灵感来源
- [Termux](https://github.com/termux/termux-app) — Android 终端模拟器，提供了终端组件与 PRoot 方案
- [Kelivo](https://github.com/Chevey339/kelivo) — 跨平台 LLM 聊天客户端，AI 对话界面设计参考
- [AiCode](https://github.com/jieapi/AiCode) — 本项目上游仓库，AiVerse 基于 AiCode 衍生，持续同步上游修复与特性，确保本地版本与远程一致

## 免责声明

AiVerse 按「现状」提供，仅供学习、研究与合法的软件开发用途。严禁将本软件用于任何违法或侵权用途，包括但不限于未经授权入侵、破解、逆向工程他人软件或系统，绕过技术保护措施，窃取或泄露他人数据，传播恶意代码等侵害他人合法权益的行为。

使用者应自行承担使用本软件的全部风险与责任；对于使用者因使用或无法使用本软件而产生的任何损失，以及其利用本软件实施的任何行为及后果，作者与贡献者均不承担任何责任。

若不同意上述声明，请立即停止使用并卸载本软件。

## 开源协议

本项目基于 [GPL-3.0](LICENSE) 协议开源。
