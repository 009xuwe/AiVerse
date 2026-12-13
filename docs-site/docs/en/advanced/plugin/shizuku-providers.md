# Shizuku and Plugin Providers

Shizuku runs Android system commands and needs a plugin-level grant of its own; plugin providers connect upstream model services and are registered into model settings by the plugin at runtime. The two are independent and used as needed.

## Shizuku

### Declaration and authorization

Fill in a `purpose` under `contributes.shizuku`; field limits are in the [manifest reference](/en/advanced/plugin/manifest#shizuku). A declaration never grants permission by itself; execution requires:

- the Shizuku service running;
- the app holding Shizuku's system authorization;
- the user enabling the Shizuku grant for this plugin on its detail page.

Once granted, the plugin runs Shizuku commands directly without per-command confirmation. The purpose text does not restrict which commands run, so only grant it to trusted plugins.

### Running commands

From a page:

```ts
const result = await aicode.shizuku.exec('settings get global airplane_mode_on', {timeout: 30});
```

From the process:

```ts
import { hostCall } from '@jieapi/plugin-sdk';

const result = await hostCall('host.shizuku.exec', {
  command: 'settings get global airplane_mode_on',
  timeout: 30
});
```

`timeout` is in seconds and defaults to 120. Commands run on the Android system and their output and exit code come back as host results; a missing grant or stopped service fails and is logged. Overlay page restrictions are in [system overlays](/en/advanced/plugin/overlay#overlay-pages).

## Plugin providers

Both routes are supported. Declare fixed entries under `contributes.providers` (only `openai`) and the host writes them into the provider list when the plugin is enabled, so nothing waits for the plugin's own service to boot; once the service is up, use `aicode.providers.register` / `host.providers.register` to change the URL, add models, or register `anthropic` / `gemini` upstreams.

### Manifest declaration

```json
{
  "contributes": {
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
}
```

Fields and limits are in the [manifest reference](/en/advanced/plugin/manifest#providers). Writing only fills missing entries: an existing entry keeps the name, models, key and proxy the user edited; entries dropped from the manifest are removed on the next enable; disabling or uninstalling the plugin clears the whole set.

### Register

```ts
const provider = await aicode.providers.register('gateway', {
  name: 'Local Gateway',
  format: 'openai',
  baseUrl: 'http://127.0.0.1:18080/v1'
});
```

```ts
import { hostCall } from '@jieapi/plugin-sdk';

await hostCall('host.providers.register', {
  providerId: 'gateway',
  name: 'Local Gateway',
  format: 'openai',
  baseUrl: 'http://127.0.0.1:18080/v1',
  options: {useResponseApi: true, useResponseWebSocket: false}
});
```

| Param | Required | Notes |
| --- | --- | --- |
| `providerId` | yes | Local ID, `^[A-Za-z][A-Za-z0-9_-]{0,63}$`; the stored global id is `plugin:<pluginId>:<localId>` |
| `name` | yes | Provider name; the user can rename it in settings |
| `format` | yes | `openai` / `anthropic` / `gemini` |
| `baseUrl` | yes | Absolute `http`/`https` URL without credentials, query or fragment, ≤ 2048 chars; may point at `http://127.0.0.1:<port>` |
| `options.useResponseApi` | no | Use the Responses API; effective for `openai`, and routes `gemini` through the Interactions API |
| `options.useResponseWebSocket` | no | Use WebSocket transport; only for `openai` with `useResponseApi` enabled |

Difference between the three formats:

| Format | Upstream it adapts | `options` |
| --- | --- | --- |
| `openai` | `/v1/chat/completions`, optionally Responses / WebSocket | accepts both switches |
| `anthropic` | `/v1/messages` | rejected with `PARAM_INVALID` |
| `gemini` | `v1beta`, Interactions API when `useResponseApi` is set | accepts `useResponseApi` only |

The result is the final stored config:

```ts
{providerId, format, baseUrl, useResponseApi, useResponseWebSocket, created}
```

`created` is `true` for the first registration and `false` for a repeat with the same ID.

### Re-registration and URL changes

Registering the same local ID again only refreshes host routing fields — type, `baseUrl`, `useResponseApi`, `useResponseWebSocket` — and keeps the name, model list, selected model, API key and proxy settings the user may have edited. So after a port change you can simply call `register` again, or change only the URL:

```ts
await aicode.providers.setBaseUrl('gateway', 'http://127.0.0.1:18081/v1');
```

When the service is gone, unregister it; the entry, its models and key are deleted. A missing entry returns `removed: false` instead of an error:

```ts
await aicode.providers.unregister('gateway');
```

### How it takes effect

After registration the host creates an ordinary entry marked "plugin" in **Settings → Providers**:

- users may rename it, change endpoint and credentials, enable or disable it;
- models can be fetched from the compatible service's `/v1/models` and selected;
- while the service is not ready, requests fail outright with no fallback;
- disabling or uninstalling the plugin removes the entries it registered; entries the plugin removed itself with `unregister` do not come back on their own.

Do not embed upstream keys in the plugin. Credentials may be filled in by the user on the provider entry, or maintained by the plugin through encrypted storage. Requests to a plugin provider carry an `X-AiCode-Session-Id` header whose value is the current app session id, so a plugin gateway can route each request to its session.

### Models and credentials maintained by the plugin

A registered provider can be maintained further. Pages and processes may only touch entries this plugin registered; `contributes.modelAccess` is neither required nor consulted.

| Page call | Process call | Effect |
| --- | --- | --- |
| `aicode.providers.register(providerId, options)` | `host.providers.register({providerId, name, format, baseUrl, options?})` | Registers or refreshes routing fields, returns `created` |
| `aicode.providers.unregister(providerId)` | `host.providers.unregister({providerId})` | Removes the entry, returns `{providerId, removed}` |
| `aicode.providers.setBaseUrl(providerId, baseUrl)` | `host.providers.setBaseUrl({providerId, baseUrl})` | Updates the URL only |
| `aicode.providers.listModels(providerId)` | `host.providers.listModels({providerId})` | Reads configuration, returns `{providerId, models, selectedModel}` without touching upstream |
| `aicode.providers.addModel(providerId, model, options?)` | `host.providers.addModel({providerId, model, ...metadata})` | Appends a model; duplicates count as success, and the model is auto-selected when none is selected |
| `aicode.providers.deleteModel(providerId, model)` | `host.providers.deleteModel({providerId, model})` | Returns `{providerId, model, models, selectedModel, removed}`; `removed: false` when missing, and deleting the selected model falls back to the remaining ones |
| `aicode.providers.setModelContext(providerId, model, contextTokens)` | `host.providers.setModelContext({providerId, model, contextTokens})` | Writes the model context window only |
| `aicode.providers.setApiKey(providerId, apiKey)` | `host.providers.setApiKey({providerId, apiKey})` | Sets a single key; an empty string clears it and values are never echoed back |

`addModel` `options` may write model metadata in the same call; omitted fields keep the host's inference:

| Field | Notes |
| --- | --- |
| `contextTokens` | context window, positive integer 1–10000000 |
| `displayName` | display name |
| `inputTokens` / `outputTokens` | per-request input and output limits |
| `supportsTools` / `supportsVision` / `supportsReasoning` / `supportsCustomTemperature` / `supportsImageOutput` | capability flags |
| `modelType` | `chat` or `embedding` |
| `reasoningLevels` / `reasoningCanDisable` / `reasoningBudgetMin` / `reasoningBudgetMax` / `reasoningDefaultLevel` | reasoning level description |
| `inputCostUsdPerM` / `outputCostUsdPerM` / `cacheReadCostUsdPerM` / `cacheWriteCostUsdPerM` | price per million tokens, used for usage stats |

After the service starts a page can sync the configuration:

```ts
await aicode.providers.register('gateway', {
  name: 'Local Gateway',
  format: 'openai',
  baseUrl: 'http://127.0.0.1:18080/v1'
});
await aicode.providers.addModel('gateway', 'local-model', {
  contextTokens: 32768,
  displayName: 'Local Echo',
  supportsTools: true,
  inputCostUsdPerM: 0,
  outputCostUsdPerM: 0
});
const token = (await aicode.secrets.get('gateway-token')).value;
await aicode.providers.setApiKey('gateway', token);
const {models, selectedModel} = await aicode.providers.listModels('gateway');
```

Limits and behavior:

- `providerId` accepts either the local ID or the full ID returned by `model.listProviders()`; entries of other plugins or user-created entries return `PROVIDER_NOT_FOUND`.
- A plugin may register up to 64 providers; each provider holds up to 500 models with names ≤ 200 chars.
- `contextTokens` immediately affects the context budget; give an accurate value when it cannot be detected automatically.
- `setApiKey` is stored encrypted by the host; if the user enabled multi-key mode, the multi-key list still wins over the single key, so the user should either turn multi-key off or maintain that list.

### Starting the service

The plugin starts its own compatible service; the host does not launch it. To start it with the app, set `runtime.resident: true` together with an `app.started` hook, declared as in [resident and autostart](/en/advanced/plugin/tools-runtime#resident-and-autostart).

Hooks should return soon after initialization while the service keeps running in the process. For immediate use after installation, also offer a manual start action; call `register` only after the service is actually listening, and the address must match the real one and be reachable from the app.
