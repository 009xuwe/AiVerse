# 贡献与授权声明

## 九个数组型贡献

### 1. tools —— AI 可调用工具

```json
{
  "tools": [
    {
      "id": "echo",
      "title": { "default": "Echo", "zh-CN": "回显" },
      "description": { "default": "Echo the given text.", "zh-CN": "原样回显文本。" },
      "inputSchema": "schemas/echo.input.json",
      "handler": "tools.echo"
    }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID |
| `title` | 是 | 本地化，≤ 80 |
| `description` | 否 | 本地化，≤ 600；省略时为空串（供 AI 判断何时调用） |
| `inputSchema` | 是 | 包内 `.json`，≤ 256 KiB，根必须是 `{"type": "object"}` |
| `handler` | 是 | 进程 handlers 表里的键 |

生效方式：注册为 AI 工具，对模型暴露的名字是 `plugin__<插件ID>__<工具ID>`（如 `plugin__community.demo-kit__echo`）。首次调用才启动进程，以 `tool.invoke` 调用 `handler`，`args` 就是模型给出的工具参数，单次默认超时 120 秒。handler 返回的 JSON 直接作为工具结果交给模型；抛错则为工具失败。插件工具按外部工具处理：默认需要使用者确认，PLAN 模式下被权限策略拦截；且不能经 `host.tools.execute` 调用。

### 2. skills —— 技能

```json
{ "skills": [{ "id": "hello", "file": "skills/hello/SKILL.md" }] }
```

`file` 是包内 `.md`（≤ 512 KiB），用宿主技能解析器解析，正文不能为空。生效后名字为 `<插件ID>:<局部ID>`；`description` 会被压成单行放进系统提示词的技能清单；**不附带资源目录**（`dirPath` 置空），技能引用的附件文件不会随包暴露给模型。

### 3. agents —— 子代理

```json
{ "agents": [{ "id": "reviewer", "file": "agents/reviewer.md" }] }
```

`file` 须能被子代理解析器解析，**不得声明 `provider` 或 `model`**（一律继承父会话），`description` 同样压成单行。名字为 `<插件ID>:<局部ID>`。

### 4. workspaceTools —— 项目工具页

```json
{
  "workspaceTools": [
    {
      "id": "build-apk",
      "title": { "default": "Build APK", "zh-CN": "构建 APK" },
      "description": { "default": "Build the current project." },
      "icon": "hammer",
      "category": "构建",
      "pageFile": "pages/build-apk.html"
    }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` / `title` | 是 | 局部 ID；本地化 ≤ 80 |
| `description` | 否 | 本地化 ≤ 600，默认空串 |
| `icon` | 否 | 任意短标签，≤ 32，默认 `play` |
| `category` | 否 | ≤ 32，默认 `通用` |
| `pageFile` | 是 | 包内 `.html` / `.htm`，≤ 512 KiB |

生效方式：出现在右侧项目工具抽屉，按 `category` 分组；点击后以 WebView 打开该页面，页面可用页面桥。键名为 `<插件ID>:<局部ID>`。

### 5. uiEntries —— 槽位入口

```json
{
  "uiEntries": [
    {
      "id": "memory",
      "title": { "zh-CN": "记忆管理", "en": "Memory" },
      "slot": "settings.ai",
      "page": "pages/memory.html",
      "icon": "book"
    },
    {
      "id": "sync",
      "title": { "zh-CN": "同步笔记" },
      "slot": "drawer.footer",
      "icon": "refresh",
      "handler": "actions.sync",
      "confirm": true
    }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，同一插件内唯一 |
| `title` | 是 | 本地化 ≤ 80 |
| `slot` | 是 | 13 个槽位之一（见[槽位与入口渲染](./page#槽位与入口渲染)） |
| `page` | 二选一 | 包内 `.html` / `.htm` |
| `handler` | 二选一 | 进程 handler 名；需要 `runtime` |
| `confirm` | 否 | 只能配合 `handler`，执行前弹确认框 |
| `icon` | 否 | ≤ 32，默认 `book` |
| `presentation` | 否 | 仅 `page` 入口：`fullscreen`（缺省，全屏）或 `sheet`（原生底部抽屉） |
| `sheet` | 否 | 配 `presentation: "sheet"`：`{ "height": { "mode": "content" \| "fixed", "initial", "max" } }`，`initial` / `max` 为相对屏幕高度 0..1 比例 |

规则：`page` 与 `handler` 必须且只能出现一个；**每个槽位最多 2 条**，数组总长 ≤ 64。动作入口以 `ui.invoke` 调用，`args` 固定带 `entryId`、`slot`，以及当前上下文里存在的 `sessionId`、`path`、`isDirectory`、`selection`、`language`、`lineStart`、`lineEnd`；返回 `{ "message": "..." }` 时宿主展示该文案。单次调用超时 120 秒，与插件工具调用一致；handler 可以等用户交互（例如 `host.askUser.pick` 弹单选面板）。

### 6. hooks —— 生命周期 hook

```json
{
  "hooks": [
    { "id": "run-log", "event": "agent.run.finished", "handler": "hooks.runFinished" },
    { "id": "guard-bash", "event": "agent.tool.before", "handler": "hooks.guardBash", "mode": "transform" },
    { "id": "review", "event": "agent.permission.review", "handler": "hooks.review", "mode": "review" }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID |
| `event` | 是 | 18 个事件之一 |
| `handler` | 是 | 进程 handler 名 |
| `mode` | 否 | `observe`（默认）、`transform`、`review`；**必须与事件所属模式完全一致** |

详细载荷、返回值与超时见 [hooks：18 个事件](./hooks#hooks-18-个事件)。`backup.*` 事件必须同时声明 `contributes.backup`。

### 7. mcp —— MCP 服务器

```json
{ "mcp": [{ "id": "project-context", "file": "mcp/project-context.json" }] }
```

`file` 是包内 `.json`（≤ 256 KiB），内容为 `{"mcpServers": {...}}`，解析不出任何 server 视为无效。每个 server 名会被改写为 `plugin__<插件ID>__<局部ID>__<原名>`（非字母数字下划线连字符的字符替换为 `_`），避免覆盖使用者的全局 MCP 配置。

### 8. providers —— 自带提供商

两种写法可以并存：清单里声明固定的几条，宿主在启用时自动写入供应商列表；插件起服务后再用运行时接口补模型、换端口。

```json
{
  "providers": [
    {
      "id": "gateway",
      "name": {"default": "Local Gateway", "zh-CN": "本地网关"},
      "description": "OpenAI-compatible gateway running inside the plugin",
      "format": "openai",
      "baseUrl": "http://127.0.0.1:18080/v1"
    }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，落库后为 `plugin:<插件ID>:<局部ID>` |
| `name` | 是 | 提供商名称，支持多语言对象 |
| `description` | 是 | 一句话说明，显示在插件详情 |
| `format` | 是 | 只支持 `openai`（运行时接口另支持 `anthropic` / `gemini`） |
| `baseUrl` | 是 | `http`/`https` 绝对地址，不能带账号信息，最长 2048 字符 |

声明式注册只补缺失的条目：条目已存在时保留使用者改过的名称、模型、Key 与代理；清单里删掉某条后，下次启用会把它一并移除。运行时注册的接口如下，可用它改地址、加模型与写入 Key：

| 步骤 | 调用 | 说明 |
| --- | --- | --- |
| 注册 | `host.providers.register({providerId, name, format, baseUrl, options?})` | `format` 为 `openai` / `anthropic` / `gemini`；返回 `created` 等最终配置 |
| 改地址 | `host.providers.setBaseUrl({providerId, baseUrl})` | 本机端口变化时只换地址，保留名称、模型与 Key |
| 注销 | `host.providers.unregister({providerId})` | 停服或卸载前清理，条目与模型、Key 一并删除 |
| 维护模型 | `host.providers.addModel` / `deleteModel` / `setModelContext` | `addModel` 可一并写入上下文窗口、能力开关与计价等元数据 |
| 维护凭据 | `host.providers.setApiKey` | 单 Key，空串清除，只加密落盘、不回显 |

条目 id 为 `plugin:<插件ID>:<局部ID>`，在供应商列表里带「插件」标记，停用或卸载插件即移除。同一局部 ID 再次注册只刷新类型、地址与两个端点开关，保留使用者改过的名称、模型、Key 与代理。宿主按 `format` 复用对应的 OpenAI / Anthropic / Gemini 适配器；插件通常要自己启动服务，并把 `runtime.resident` 设为 `true`。完整字段与格式差异见[插件提供商](/advanced/plugin/shizuku-providers)。

### 9. sessionSources —— 外部会话源

```json
{
  "sessionSources": [
    {
      "id": "team",
      "title": { "zh-CN": "团队群聊", "en": "Team chat" },
      "handlers": {
        "listSessions": "sources.list",
        "readSession": "sources.read",
        "sendMessage": "sources.send",
        "interruptSession": "sources.interrupt",
        "createSession": "sources.create",
        "refresh": "sources.refresh"
      }
    }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID |
| `title` | 是 | 本地化 ≤ 80 |
| `handlers.listSessions` / `readSession` | 是 | 进程 handler 名 |
| `handlers.sendMessage` / `interruptSession` / `createSession` / `refresh` | 否 | 缺省时对应操作不可用 |

生效方式：侧栏出现该来源的分组；宿主通过 `ui.invoke` 调用上述 handler 拉取会话与消息，不把外部消息写入本地数据库。协议见[会话源协议](./session#会话源协议)。

## 五个授权型声明

`shizuku`、`ssh`、`backup`、`modelAccess` 都是 `{ "purpose": "..." }`（1～200 字符），`overlay` 多一个 `surfaces` 数组。它们只出现在安装预览与插件详情的授权界面，本身不授予任何能力。

| 声明 | 解锁的能力 | 授权方式 |
| --- | --- | --- |
| `shizuku` | 进程 `host.shizuku.exec`、页面 `aicode.shizuku.exec` | 使用者在插件详情单独开启；且系统 Shizuku 服务须处于就绪状态 |
| `ssh` | 进程 `host.ssh.list` / `host.ssh.exec`、页面 `aicode.ssh.*` | 使用者单独开启；只能在**使用者已配置**的 SSH 服务器上执行 |
| `backup` | `backup.export.before` / `backup.import.finished` 事件；`backup.data` 槽位 | 使用者单独开启 |
| `modelAccess` | 进程 `host.model.*`、页面 `aicode.model.*` | **无需单独授权**，声明即可；未声明调用返回 `MODEL_ACCESS_NOT_DECLARED` |
| `overlay` | 宿主托管的系统浮层 | 使用者单独开启，且 App 须有「显示在其他应用上层」权限 |

```json
{
  "shizuku": { "purpose": "切换免打扰与查询系统设置" },
  "ssh": { "purpose": "在使用者已配置的服务器上执行部署命令" },
  "backup": { "purpose": "把额外数据随备份一起导出" },
  "modelAccess": { "purpose": "在团队群聊中轮流调用多个模型" },
  "overlay": {
    "purpose": "悬浮小组件与状态 HUD",
    "surfaces": [
      { "id": "pet", "page": "pages/pet.html", "width": 240, "height": 320, "draggable": true, "snap": "x" }
    ]
  }
}
```

### overlay 的 surfaces

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，同一插件内唯一 |
| `page` | 是 | 包内 `.html` / `.htm`，≤ 512 KiB |
| `width` | 否 | 默认 240，范围 48–720（dp） |
| `height` | 否 | 默认 320，范围 48–1200（dp） |
| `draggable` | 否 | 默认 `true` |
| `snap` | 否 | `none`（默认）、`x`、`y`、`both` |

`surfaces` 至少 1 个、最多 3 个。声明只定义默认外观；真正显示由进程调用 `host.overlay.create`（或页面 `aicode.overlay.create`）。浮层页面用 `aicode.overlay.postMessage` 发给进程（进程收到 `overlay.message` handler，`args` 为 `{overlayId, payload}`），进程用 `host.overlay.postMessage` 回传，页面用 `aicode.overlay.onMessage` 接收。可见性策略 `setVisibilityPolicy` 取 `foreground` / `background` / `always`。

## styleTokens 与 configPage

### styleTokens —— 纯装饰外观

写在顶层或 `contributes.styleTokens`（后者优先）。只改宿主组件「长什么样」，不改功能、布局、内容，也接触不到使用者数据。每个字段独立可选；同一字段以**第一个声明它的已启用插件**为准，整体优先级为 插件 > 使用者设置 > 默认值；停用即恢复。至少写一个字段，空对象无效。

| 字段 | 类型 | 范围 | 作用 |
| --- | --- | --- | --- |
| `chatInputRadius` | 圆角 | 0–48 | 聊天输入框圆角 |
| `cardRadius` | 圆角 | 0–48 | 卡片圆角 |
| `buttonRadius` | 圆角 | 0–48 | 按钮圆角 |
| `fieldRadius` | 圆角 | 0–48 | 输入框 / 文本域圆角 |
| `bubbleRadius` | 圆角 | 0–48 | 聊天气泡圆角 |
| `imageRadius` | 圆角 | 0–48 | 图片圆角 |
| `userBubbleOpacity` | 透明度 % | 10–100 | 使用者气泡 |
| `assistantBubbleOpacity` | 透明度 % | 10–100 | AI 回复气泡 |
| `chatPanelOpacity` | 透明度 % | 10–100 | 聊天面板（输入框、悬浮面板、气泡等） |
| `topBarOpacity` | 透明度 % | 10–100 | 聊天顶栏；未声明颜色时回退主题底色 |
| `drawerOpacity` | 透明度 % | 10–100 | 侧栏；未声明颜色时回退页面背景 |
| `chatInputMinHeight` | 尺寸 dp | 0–160 | 聊天输入框最小高度 |
| `chatInputShadow` | 阴影 dp | 0–40 | 聊天输入框阴影强度；声明后覆盖宿主原阴影，填 `0` 即无阴影 |
| `bubbleUserColor` | 颜色 | 令牌名 / 十六进制 | 使用者气泡底色 |
| `bubbleUserTextColor` | 颜色 | 同上 | 使用者气泡文字色 |
| `topBarColor` | 颜色 | 同上 | 聊天顶栏底色 |
| `topBarTextColor` | 颜色 | 同上 | 聊天顶栏标题色 |
| `drawerColor` | 颜色 | 同上 | 侧栏底色 |
| `drawerTextColor` | 颜色 | 同上 | 侧栏条目文字色 |
| `iconColor` | 颜色 | 同上 | 图标颜色 |

数值字段只接受整数（不能是字符串），越界或类型不对使整个清单无效。颜色接受 16 个语义令牌名之一（`primary`、`onPrimary`、`secondary`、`tertiary`、`surface`、`surfaceVariant`、`background`、`onSurface`、`onSurfaceVariant`、`outline`、`error`、`success`、`warning`、`info`、`cardSurface`、`pageBackground`）或 `#RRGGBB` / `#AARRGGBB`；令牌名跟随亮暗主题自动变化。

```json
{ "styleTokens": { "bubbleRadius": 22, "bubbleUserColor": "cardSurface", "userBubbleOpacity": 85, "topBarOpacity": 90 } }
```

### configPage —— 配置页

顶层或 `contributes.configPage` 写一个包内 `.html` / `.htm` 路径（≤ 512 KiB）。它只出现在「设置 → 插件 → 插件详情 → 配置」标签，不会混入设置主菜单；仅在插件启用且首次切到配置标签时加载。配置页是普通插件页面，可用页面桥全部能力。停用、卸载或替换安装会使旧页面桥失效并取消其在途任务；重新启用后需重新打开页面。
