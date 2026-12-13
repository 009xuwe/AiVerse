# Shizuku 与插件提供商

Shizuku 用于执行 Android 系统命令，需要插件级独立授权；插件提供商用于接入上游模型服务，由插件在运行时注册到模型设置中。两项能力可按需分别使用。

## Shizuku

### 声明与授权

在 `contributes.shizuku` 中填写用途 `purpose`，字段限制见[清单参考](/advanced/plugin/manifest#shizuku)。声明不会自动获得权限，实际执行需满足：

- Shizuku 服务正在运行。
- App 已获得 Shizuku 的系统授权。
- 使用者在插件详情中开启了该插件的 Shizuku 权限。

授权后，该插件可直接执行 Shizuku 命令，无需逐次确认。用途说明不限制具体命令，仅应为可信插件授权。

### 执行命令

页面调用：

```ts
const result = await aicode.shizuku.exec('settings get global airplane_mode_on', {timeout: 30});
```

进程调用：

```ts
import { hostCall } from '@jieapi/plugin-sdk';

const result = await hostCall('host.shizuku.exec', {
  command: 'settings get global airplane_mode_on',
  timeout: 30
});
```

`timeout` 以秒计，默认为 120。命令在 Android 系统上执行，输出与退出码按宿主返回值处理；权限缺失或服务未运行时会失败并记录日志。浮层页面的调用限制见[系统浮层](/advanced/plugin/overlay#浮层页面)。

## 插件提供商

两种写法都支持。清单里用 `contributes.providers` 声明固定条目，只允许 `openai`，宿主在插件启用时自动写入供应商列表，插件不必等自己的服务起来才注册；服务起来后再用 `aicode.providers.register` / `host.providers.register` 改地址、补模型，或注册 `anthropic` / `gemini` 上游。

### 清单声明

```json
{
  "contributes": {
    "providers": [
      {
        "id": "gateway",
        "name": {"default": "Local Gateway", "zh-CN": "本地网关"},
        "description": "插件内运行的 OpenAI 兼容网关",
        "format": "openai",
        "baseUrl": "http://127.0.0.1:18080/v1"
      }
    ]
  }
}
```

字段与限制见[清单参考](/advanced/plugin/manifest#providers)。写入只补缺失条目：已有条目保留使用者改过的名称、模型、Key 与代理；清单删掉的条目下次启用时移除；停用或卸载插件则整批清掉。

### 注册

```ts
const provider = await aicode.providers.register('gateway', {
  name: '本地网关',
  format: 'openai',
  baseUrl: 'http://127.0.0.1:18080/v1'
});
```

```ts
import { hostCall } from '@jieapi/plugin-sdk';

await hostCall('host.providers.register', {
  providerId: 'gateway',
  name: '本地网关',
  format: 'openai',
  baseUrl: 'http://127.0.0.1:18080/v1',
  options: {useResponseApi: true, useResponseWebSocket: false}
});
```

| 参数 | 必填 | 说明 |
| --- | --- | --- |
| `providerId` | 是 | 局部 ID，`^[A-Za-z][A-Za-z0-9_-]{0,63}$`；落库后全局 ID 为 `plugin:<插件ID>:<局部ID>` |
| `name` | 是 | 提供商名称，使用者可在设置里改名 |
| `format` | 是 | `openai` / `anthropic` / `gemini` |
| `baseUrl` | 是 | `http`/`https` 绝对地址，不能包含账号、查询参数或片段，最长 2048 字符；可指向 `http://127.0.0.1:<port>` |
| `options.useResponseApi` | 否 | 走 Responses API；`openai` 直接生效，`gemini` 走 Interactions API |
| `options.useResponseWebSocket` | 否 | 走 WebSocket 传输，仅 `openai` 且已开启 `useResponseApi` 时可用 |

三种格式的差异：

| 格式 | 适配的上游 | `options` |
| --- | --- | --- |
| `openai` | `/v1/chat/completions`，可叠加 Responses / WebSocket | 接受两个开关 |
| `anthropic` | `/v1/messages` | 不接受，传了返回 `PARAM_INVALID` |
| `gemini` | `v1beta`，`useResponseApi` 时走 Interactions API | 只接受 `useResponseApi` |

返回落库后的最终配置：

```ts
{providerId, format, baseUrl, useResponseApi, useResponseWebSocket, created}
```

`created` 为 `true` 表示首次注册，`false` 表示同 ID 再次注册。

### 重复注册与地址变更

同一个局部 ID 再次 `register` 只刷新宿主路由字段——类型、`baseUrl`、`useResponseApi`、`useResponseWebSocket`，并保留使用者改过的名称、模型列表、选中模型、API Key 与代理设置。因此本机端口变化后可原样再调一次 `register`，或用 `setBaseUrl` 只改地址：

```ts
await aicode.providers.setBaseUrl('gateway', 'http://127.0.0.1:18081/v1');
```

不再提供服务时注销，条目与其中的模型、Key 一并删除；不存在时返回 `removed: false`，不报错：

```ts
await aicode.providers.unregister('gateway');
```

### 生效方式

注册后宿主在「设置 → 提供商」中创建带「插件」标记的普通条目：

- 使用者可改名、修改地址和凭据、启用或停用。
- 可从兼容服务的 `/v1/models` 拉取并选择模型。
- 服务未就绪时请求直接失败，不会回退到其他渠道。
- 插件停用或卸载时，其注册的条目一并删除；插件自身用 `unregister` 删掉的条目不会自动回来。

插件不要内嵌上游密钥。凭据可由使用者在提供商条目中填写，或由插件通过加密存储维护。插件 provider 的请求会自动携带 `X-AiCode-Session-Id` 请求头，值为当前 App 会话 ID，插件网关可用它把请求路由到对应会话。

### 由插件维护模型与凭据

注册后的提供商可以继续维护模型与 Key。页面与进程只能操作本插件注册过的条目，不需要也不看 `contributes.modelAccess`。

| 页面调用 | 进程调用 | 作用 |
| --- | --- | --- |
| `aicode.providers.register(providerId, options)` | `host.providers.register({providerId, name, format, baseUrl, options?})` | 注册或刷新路由字段，返回 `created` |
| `aicode.providers.unregister(providerId)` | `host.providers.unregister({providerId})` | 注销条目，返回 `{providerId, removed}` |
| `aicode.providers.setBaseUrl(providerId, baseUrl)` | `host.providers.setBaseUrl({providerId, baseUrl})` | 只更新服务地址 |
| `aicode.providers.listModels(providerId)` | `host.providers.listModels({providerId})` | 读取配置，返回 `{providerId, models, selectedModel}`，不访问上游 |
| `aicode.providers.addModel(providerId, model, options?)` | `host.providers.addModel({providerId, model, ...metadata})` | 追加模型；重复添加视为成功，尚无选中模型时自动选中它 |
| `aicode.providers.deleteModel(providerId, model)` | `host.providers.deleteModel({providerId, model})` | 返回 `{providerId, model, models, selectedModel, removed}`；不存在时 `removed: false`，删除选中模型时回退到剩余模型 |
| `aicode.providers.setModelContext(providerId, model, contextTokens)` | `host.providers.setModelContext({providerId, model, contextTokens})` | 只写模型上下文窗口 |
| `aicode.providers.setApiKey(providerId, apiKey)` | `host.providers.setApiKey({providerId, apiKey})` | 设置单 Key；空串清除，值不回显 |

`addModel` 的 `options` 可一并写入模型元数据，未传的字段沿用宿主推断：

| 字段 | 说明 |
| --- | --- |
| `contextTokens` | 上下文窗口，1–10000000 的正整数 |
| `displayName` | 显示名称 |
| `inputTokens` / `outputTokens` | 单次输入、输出上限 |
| `supportsTools` / `supportsVision` / `supportsReasoning` / `supportsCustomTemperature` / `supportsImageOutput` | 能力开关 |
| `modelType` | `chat` 或 `embedding` |
| `reasoningLevels` / `reasoningCanDisable` / `reasoningBudgetMin` / `reasoningBudgetMax` / `reasoningDefaultLevel` | 思考档位描述 |
| `inputCostUsdPerM` / `outputCostUsdPerM` / `cacheReadCostUsdPerM` / `cacheWriteCostUsdPerM` | 每百万 token 计价，用于用量统计 |

服务启动后可在页面同步配置：

```ts
await aicode.providers.register('gateway', {
  name: '本地网关',
  format: 'openai',
  baseUrl: 'http://127.0.0.1:18080/v1'
});
await aicode.providers.addModel('gateway', 'local-model', {
  contextTokens: 32768,
  displayName: '本地回声',
  supportsTools: true,
  inputCostUsdPerM: 0,
  outputCostUsdPerM: 0
});
const token = (await aicode.secrets.get('gateway-token')).value;
await aicode.providers.setApiKey('gateway', token);
const {models, selectedModel} = await aicode.providers.listModels('gateway');
```

限制与行为：

- `providerId` 传局部 ID 或 `model.listProviders()` 返回的完整 ID 均可；其他插件或使用者自建的条目返回 `PROVIDER_NOT_FOUND`。
- 单个插件最多注册 64 个提供商；每个提供商最多 500 个模型，模型名最长 200 字符。
- `contextTokens` 设置后立即影响上下文预算；自动识别不到窗口时应给出准确值。
- `setApiKey` 由宿主加密落盘；若使用者启用了多 Key 模式，多 Key 列表仍优先于单 Key，应由使用者选择关闭多 Key 或自行维护列表。

### 启动服务

本地兼容服务由插件自行启动，宿主不代为拉起。需要随 App 启动时，使用 `runtime.resident: true` 配合 `app.started` Hook，声明方式见[常驻与自启动](/advanced/plugin/tools-runtime#常驻与自启动)。

Hook 在初始化完成后应尽快返回，服务在进程内继续运行。安装后需要立即使用时，也可提供手动启动动作；服务启动成功后再调 `register`，地址须与实际监听一致，并可从 App 访问。
