# Contributions & Authorization Declarations

## The nine array contributions

### 1. tools — AI-callable tools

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

| Field | Required | Notes |
| --- | --- | --- |
| `id` | yes | Local ID |
| `title` | yes | Localized, ≤ 80 |
| `description` | no | Localized, ≤ 600; empty string when omitted (the model uses it to decide when to call) |
| `inputSchema` | yes | In-package `.json`, ≤ 256 KiB, root must be `{"type": "object"}` |
| `handler` | yes | Key in the process handlers table |

Effect: registered as an AI tool exposed to the model as `plugin__<pluginId>__<toolId>` (e.g. `plugin__community.demo-kit__echo`). The process starts on first call; the host invokes `handler` with `tool.invoke`, where `args` is exactly what the model produced, with a default 120-second timeout per call. Whatever JSON the handler returns becomes the tool result; a thrown error is a tool failure. Plugin tools are treated as external tools: they require user confirmation by default, are blocked by the permission policy in PLAN mode, and cannot be invoked through `host.tools.execute`.

### 2. skills

```json
{ "skills": [{ "id": "hello", "file": "skills/hello/SKILL.md" }] }
```

`file` is an in-package `.md` (≤ 512 KiB) parsed by the host skill parser; the body must not be empty. Once enabled the skill is named `<pluginId>:<localId>`; its `description` is flattened to one line in the skill list injected into the system prompt; **no resource directory is attached** (`dirPath` is cleared), so files referenced by the skill are not exposed to the model.

### 3. agents

```json
{ "agents": [{ "id": "reviewer", "file": "agents/reviewer.md" }] }
```

`file` must parse with the sub-agent parser and **must not declare `provider` or `model`** (always inherits the parent session); `description` is flattened to one line as well. Name: `<pluginId>:<localId>`.

### 4. workspaceTools — project tool pages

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

| Field | Required | Notes |
| --- | --- | --- |
| `id` / `title` | yes | Local ID; localized ≤ 80 |
| `description` | no | Localized ≤ 600, empty by default |
| `icon` | no | Any short label, ≤ 32, default `play` |
| `category` | no | ≤ 32, default `通用` |
| `pageFile` | yes | In-package `.html` / `.htm`, ≤ 512 KiB |

Effect: appears in the project tools drawer on the right, grouped by `category`; tapping opens the page in a WebView, which can use the page bridge. Key: `<pluginId>:<localId>`.

### 5. uiEntries — slot entries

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

| Field | Required | Notes |
| --- | --- | --- |
| `id` | yes | Local ID, unique within the plugin |
| `title` | yes | Localized ≤ 80 |
| `slot` | yes | One of the 13 slots (see [Slots and entry rendering](./page#slots-and-entry-rendering)) |
| `page` | exactly one | In-package `.html` / `.htm` |
| `handler` | exactly one | Process handler name; needs `runtime` |
| `confirm` | no | Only with `handler`; shows a confirmation dialog before running |
| `icon` | no | ≤ 32, default `book` |
| `presentation` | no | Page entries only: `fullscreen` (default, full screen) or `sheet` (native bottom drawer) |
| `sheet` | no | With `presentation: "sheet"`: `{ "height": { "mode": "content" \| "fixed", "initial", "max" } }`; `initial` / `max` are 0..1 fractions of screen height |

Rules: exactly one of `page` / `handler`; **at most 2 entries per slot**, array length ≤ 64. Action entries are invoked with `ui.invoke`; `args` always contains `entryId` and `slot`, plus whichever of `sessionId`, `path`, `isDirectory`, `selection`, `language`, `lineStart`, `lineEnd` exist in the current context. Returning `{ "message": "..." }` shows that text in the host. Each call times out after 120 seconds, matching plugin tool calls; a handler may wait for user interaction (for example `host.askUser.pick`).

### 6. hooks — lifecycle hooks

```json
{
  "hooks": [
    { "id": "run-log", "event": "agent.run.finished", "handler": "hooks.runFinished" },
    { "id": "guard-bash", "event": "agent.tool.before", "handler": "hooks.guardBash", "mode": "transform" },
    { "id": "review", "event": "agent.permission.review", "handler": "hooks.review", "mode": "review" }
  ]
}
```

| Field | Required | Notes |
| --- | --- | --- |
| `id` | yes | Local ID |
| `event` | yes | One of the 18 events |
| `handler` | yes | Process handler name |
| `mode` | no | `observe` (default), `transform`, `review`; **must exactly match the event's mode** |

Payloads, return values and timeouts: [hooks: 18 events](./hooks#hooks-18-events). `backup.*` events also require `contributes.backup`.

### 7. mcp — MCP servers

```json
{ "mcp": [{ "id": "project-context", "file": "mcp/project-context.json" }] }
```

`file` is an in-package `.json` (≤ 256 KiB) with the shape `{"mcpServers": {...}}`; if no server can be parsed the file is invalid. Each server name is rewritten to `plugin__<pluginId>__<localId>__<original>` (characters outside letters, digits, `_`, `-` become `_`) so it cannot override the user's global MCP config.

### 8. providers — bundled providers

Both routes work together: declare fixed entries in the manifest so the host writes them into the provider list on enable, then use the runtime API to add models or change ports once the service is up.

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

| Field | Required | Notes |
| --- | --- | --- |
| `id` | Yes | Local ID; stored as `plugin:<pluginId>:<localId>` |
| `name` | Yes | Provider name, localized object accepted |
| `description` | Yes | One-line summary shown on the plugin detail page |
| `format` | Yes | Only `openai` (the runtime API also accepts `anthropic` / `gemini`) |
| `baseUrl` | Yes | Absolute `http`/`https` URL without credentials, at most 2048 characters |

Declarative registration only fills missing entries: an existing entry keeps the name, models, key and proxy the user edited; an entry dropped from the manifest is removed on the next enable. The runtime API below stays available for changing the URL, adding models and writing keys:

| Step | Call | Notes |
| --- | --- | --- |
| Register | `host.providers.register({providerId, name, format, baseUrl, options?})` | `format` is `openai` / `anthropic` / `gemini`; the result carries `created` and the final config |
| Change URL | `host.providers.setBaseUrl({providerId, baseUrl})` | For a port change only; keeps name, models and key |
| Unregister | `host.providers.unregister({providerId})` | Clean up before stopping the service; the entry, its models and key go away |
| Maintain models | `host.providers.addModel` / `deleteModel` / `setModelContext` | `addModel` can also write context window, capability flags and pricing metadata |
| Maintain credentials | `host.providers.setApiKey` | Single key; empty string clears; stored encrypted, never echoed |

The entry id is `plugin:<pluginId>:<localId>` and is marked as a plugin entry in the provider list; disabling or uninstalling the plugin removes it. Registering the same local ID again only refreshes type, URL and the two endpoint switches, keeping any name, models, key and proxy the user edited. The host reuses the matching OpenAI / Anthropic / Gemini adapter per `format`; plugins usually run the service themselves and should set `runtime.resident` to `true`. See [Plugin providers](/en/advanced/plugin/shizuku-providers) for all fields and format differences.

### 9. sessionSources — external session sources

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

| Field | Required | Notes |
| --- | --- | --- |
| `id` | yes | Local ID |
| `title` | yes | Localized ≤ 80 |
| `handlers.listSessions` / `readSession` | yes | Process handler names |
| `handlers.sendMessage` / `interruptSession` / `createSession` / `refresh` | no | The corresponding action is unavailable when omitted |

Effect: a group for this source appears in the sidebar; the host calls the handlers above via `ui.invoke` to fetch sessions and messages and never writes external messages into the local database. Protocol: [Session source protocol](./session#session-source-protocol).

## The five authorization declarations

`shizuku`, `ssh`, `backup`, `modelAccess` are all `{ "purpose": "..." }` (1–200 characters); `overlay` adds a `surfaces` array. They only appear in the install preview and the authorization UI of the plugin detail; by themselves they grant nothing.

| Declaration | Unlocks | How it is granted |
| --- | --- | --- |
| `shizuku` | Process `host.shizuku.exec`, page `aicode.shizuku.exec` | User toggles it in the plugin detail; the system Shizuku service must also be ready |
| `ssh` | Process `host.ssh.list` / `host.ssh.exec`, page `aicode.ssh.*` | User toggles it; commands run only on servers the **user has already configured** |
| `backup` | `backup.export.before` / `backup.import.finished` events; the `backup.data` slot | User toggles it |
| `modelAccess` | Process `host.model.*`, page `aicode.model.*` | **No separate grant**; declaring is enough. Calling without it returns `MODEL_ACCESS_NOT_DECLARED` |
| `overlay` | Host-managed system overlays | User toggles it, and the app needs the "display over other apps" permission |

```json
{
  "shizuku": { "purpose": "Toggle DND and read system settings" },
  "ssh": { "purpose": "Run deploy commands on servers the user configured" },
  "backup": { "purpose": "Export extra data with each backup" },
  "modelAccess": { "purpose": "Rotate models in a team chat" },
  "overlay": {
    "purpose": "Floating widget and status HUD",
    "surfaces": [
      { "id": "pet", "page": "pages/pet.html", "width": 240, "height": 320, "draggable": true, "snap": "x" }
    ]
  }
}
```

### overlay surfaces

| Field | Required | Notes |
| --- | --- | --- |
| `id` | yes | Local ID, unique within the plugin |
| `page` | yes | In-package `.html` / `.htm`, ≤ 512 KiB |
| `width` | no | Default 240, range 48–720 (dp) |
| `height` | no | Default 320, range 48–1200 (dp) |
| `draggable` | no | Default `true` |
| `snap` | no | `none` (default), `x`, `y`, `both` |

`surfaces`: at least 1, at most 3. The declaration only defines the default appearance; an overlay is actually shown when the process calls `host.overlay.create` (or a page calls `aicode.overlay.create`). Overlay pages send to the process with `aicode.overlay.postMessage` (the process receives an `overlay.message` handler with `args` = `{overlayId, payload}`); the process sends back with `host.overlay.postMessage` and the page receives it via `aicode.overlay.onMessage`. Visibility policy for `setVisibilityPolicy` is `foreground` / `background` / `always`.

## styleTokens and configPage

### styleTokens — purely decorative appearance

Write it at the top level or as `contributes.styleTokens` (the latter wins). It only changes how host components **look** — no behavior, layout or content changes, and no access to user data. Every field is independently optional; for a given field the **first enabled plugin that declares it** wins; overall precedence is plugin > user setting > default; disabling restores the previous look. At least one field is required; an empty object is invalid.

| Field | Type | Range | Applies to |
| --- | --- | --- | --- |
| `chatInputRadius` | radius | 0–48 | Chat input corner radius |
| `cardRadius` | radius | 0–48 | Card corner radius |
| `buttonRadius` | radius | 0–48 | Button corner radius |
| `fieldRadius` | radius | 0–48 | Input / textarea corner radius |
| `bubbleRadius` | radius | 0–48 | Chat bubble corner radius |
| `imageRadius` | radius | 0–48 | Image corner radius |
| `userBubbleOpacity` | opacity % | 10–100 | User bubble |
| `assistantBubbleOpacity` | opacity % | 10–100 | Assistant bubble |
| `chatPanelOpacity` | opacity % | 10–100 | Chat panel (input, floating panels, bubbles, …) |
| `topBarOpacity` | opacity % | 10–100 | Chat top bar; falls back to the themed surface when no color is declared |
| `drawerOpacity` | opacity % | 10–100 | Sidebar; falls back to the page background when no color is declared |
| `chatInputMinHeight` | size dp | 0–160 | Chat input minimum height |
| `chatInputShadow` | shadow dp | 0–40 | Chat input shadow strength; declaring it overrides the host shadow, `0` means no shadow |
| `bubbleUserColor` | color | token / hex | User bubble background |
| `bubbleUserTextColor` | color | same | User bubble text color |
| `topBarColor` | color | same | Chat top bar background |
| `topBarTextColor` | color | same | Chat top bar title color |
| `drawerColor` | color | same | Sidebar background |
| `drawerTextColor` | color | same | Sidebar item text color |
| `iconColor` | color | same | Icon color |

Numeric fields accept integers only (not strings); out-of-range or wrong types invalidate the whole manifest. Colors are one of 16 semantic tokens (`primary`, `onPrimary`, `secondary`, `tertiary`, `surface`, `surfaceVariant`, `background`, `onSurface`, `onSurfaceVariant`, `outline`, `error`, `success`, `warning`, `info`, `cardSurface`, `pageBackground`) or `#RRGGBB` / `#AARRGGBB`; tokens follow the light/dark theme automatically.

```json
{ "styleTokens": { "bubbleRadius": 22, "bubbleUserColor": "cardSurface", "userBubbleOpacity": 85, "topBarOpacity": 90 } }
```

### configPage

A single in-package `.html` / `.htm` path (≤ 512 KiB), at the top level or as `contributes.configPage`. It appears only under "Settings → Plugins → plugin detail → Config" and never in the main settings menu; it loads only when the plugin is enabled and the Config tab is first opened. A config page is a regular plugin page with the full page bridge. Disabling, uninstalling or replacing the plugin invalidates the old page bridge and cancels its in-flight work; after re-enabling, the page must be reopened.
