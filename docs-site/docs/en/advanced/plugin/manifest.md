# Manifest Fields & Contribution Types

## plugin.json fields

```json
{
  "$schema": "../schema/plugin.schema.json",
  "manifestVersion": 1,
  "id": "community.demo-kit",
  "name": { "default": "Demo Kit", "zh-CN": "演示套件" },
  "version": "1.0.0",
  "publisher": "community",
  "repository": "https://github.com/example/demo-kit",
  "description": { "default": "A demo plugin.", "zh-CN": "演示插件。" },
  "license": "MIT",
  "icon": "icons/icon.png",
  "engines": { "pluginApi": "^1.0.0" },
  "runtime": {
    "type": "javascript",
    "entry": "dist/main.js",
    "dependencies": { "tool": "npm", "file": "package.json" },
    "resident": true
  },
  "contributes": {}
}
```

**Exactly these 15 keys** are allowed at the top level; anything else is rejected with `UNSUPPORTED_FIELD`:

| Field | Required | Notes |
| --- | --- | --- |
| `$schema` | no | Editor hint only; the host ignores its content |
| `manifestVersion` | yes | Integer `1`; any other value is rejected |
| `id` | yes | `publisher.name`, regex below |
| `name` | yes | Localized text, ≤ 80 characters, no newlines |
| `version` | yes | Strict semver; build metadata is dropped |
| `publisher` | yes | Must equal the first segment of `id` |
| `repository` | yes | `https://`, must have a host and a non-empty path, no credentials / query / fragment, ≤ 300 |
| `description` | yes | Localized text, ≤ 600 characters, newlines allowed |
| `license` | yes | ≤ 100 characters |
| `icon` | no | Built-in icon name, or an in-package `.png` / `.webp` path |
| `engines` | yes | Must be `{ "pluginApi": "range" }` |
| `runtime` | conditional | Required when `tools` / `hooks` / `sessionSources` are non-empty, or any `uiEntries` item has a `handler` |
| `contributes` | no | The contribution set; **may be omitted entirely** (e.g. a pure-appearance plugin that only uses top-level `styleTokens`) |
| `configPage` | no | Config page HTML path; may also be written as `contributes.configPage` |
| `styleTokens` | no | Style tokens; may also be written as `contributes.styleTokens` (when both exist, `contributes` wins) |

### id and publisher

- `id` regex: `^[\p{L}][\p{L}\p{N}_-]{0,31}\.[\p{L}][\p{L}\p{N}_-]{0,31}$`, each segment ≤ 32 characters, Unicode letters allowed;
- `publisher` regex: `^[a-z][a-z0-9-]{0,31}$`, lowercase ASCII only, and must equal the first segment of `id`;
- Consequently the first segment of `id` is still restricted by `publisher` to lowercase ASCII such as `yhdmgf`; the second segment (plugin name) may use Chinese;
- `id` is also the install directory name. On the store side the first segment must be the author name; `aiverse.*` is reserved for official plugins.

### Localized text

`name`, `description` and the `title` / `description` of each contribution all accept two forms:

```json
{ "name": "演示套件" }
```

```json
{ "name": { "default": "Demo Kit", "zh-CN": "演示套件", "en": "Demo Kit" } }
```

Object form: 1–16 keys; keys are `default` or a language tag (regex `^[a-z]{2,3}(-[a-z0-9]{2,8})*$`; `zh_CN` and `zh-cn` normalize to `zh-cn`); values are non-empty and within the length limit; duplicate keys after normalization are invalid. `default` is **not** mandatory.

Lookup order: full tag (`zh-CN`) → language part (`zh`) → `default` → `en` → first entry.

### version and engines.pluginApi

- `version` must be `major.minor.patch`, optionally with `-prerelease` and `+build` (the latter is dropped when parsed); no leading zeros.
- `pluginApi` is one or more whitespace-separated comparators; all must match: `^1.0.0`, `~1.0.0`, `>=1.0.0`, `>1.0.0`, `<=2.0.0`, `<2.0.0`, `=1.0.0`, or a bare `1.0.0` (exact). `1.x`, `*`, `||` and hyphen ranges are not supported. The host's plugin API is `1.0.0`; a range that does not include it is rejected with `API_INCOMPATIBLE`.

### Icon

If `icon` ends with `.png` / `.webp` it is treated as an in-package bitmap (must satisfy the path constraints, exist, and be ≤ 256 KiB); otherwise it must be a built-in icon name matching `^[a-z][a-z0-9-]{0,31}$`. `.svg` / `.jpg` are rejected outright rather than treated as names. If omitted, the host default icon is used.

### runtime

```json
{
  "runtime": {
    "type": "javascript",
    "entry": "dist/main.js",
    "command": ["node", "--max-old-space-size=256", "dist/main.js"],
    "dependencies": { "tool": "npm", "file": "package.json" },
    "resident": true
  }
}
```

| Field | Required | Notes |
| --- | --- | --- |
| `type` | yes | `javascript` (default `node <entry>`) or `python` (default `python3 <entry>`) |
| `entry` | yes | In-package entry; extension must match `type` |
| `command` | no | Overrides the launch command: 1–16 parts, each non-empty, ≤ 200 characters, not starting with `/`, no `..`; passed to `execve` directly, no shell |
| `dependencies` | no | `tool` is `npm` (`file` must be `.json`) or `pip` (`file` must be `.txt`) |
| `resident` | no | When `true` the process is exempt from idle recycling; it is still closed on disable, uninstall, version replacement or app exit |

Only these 5 keys are allowed inside `runtime`. `runtime` is mandatory when: `contributes.tools` is non-empty, `contributes.hooks` is non-empty, `contributes.sessionSources` is non-empty, or any `uiEntries` item has a `handler`.

## Contribution types

`contributes` is an object whose allowed keys are **exactly these 16**; any other key is rejected with `UNSUPPORTED_CONTRIBUTION`. Writing `contributes` with all 16 items empty is also invalid.

| Key | Shape | Purpose | Needs runtime |
| --- | --- | --- | --- |
| `tools` | array ≤ 64 | AI-callable tools | yes |
| `skills` | array ≤ 64 | Skill Markdown | no |
| `agents` | array ≤ 64 | Sub-agent definitions | no |
| `workspaceTools` | array ≤ 64 | Page entries in the project tools drawer | no |
| `uiEntries` | array ≤ 64 | Entries mounted into 13 host slots | only entries with a `handler` |
| `hooks` | array ≤ 64 | Lifecycle hooks | yes |
| `mcp` | array ≤ 64 | MCP server config files | no |
| `sessionSources` | array ≤ 64 | External session sources | yes |
| `shizuku` | object | Declares Shizuku use for system commands | no |
| `ssh` | object | Declares SSH bridge use | no |
| `backup` | object | Declares receiving backup / restore events | no |
| `modelAccess` | object | Declares calling the user's configured providers | no |
| `providers` | array ≤ 64 | OpenAI-compatible upstreams bundled by the plugin | yes |
| `overlay` | object | Declares system overlays | no |
| `styleTokens` | object | Purely decorative host appearance | no |
| `configPage` | string | Config page inside the plugin detail | no |

Every `id` inside an array is a local ID: regex `^[A-Za-z][A-Za-z0-9_-]{0,63}$`, unique within its array (`DUPLICATE_ID`).
