# AiVerse 开发指南（从零开始）

[中文](development-guide.md) · [English](development-guide.en.md)

这份文档讲清楚一件事：**从一台空电脑到能构建、提 PR、发版，AiVerse 仓库里每一样东西分别是干什么的**——构建配置、签名、仓库 Secrets、`.github/workflows/` 下的每个工作流，以及它们之间怎么衔接。

代码架构、分层约定和改动流程见仓库根目录的 [CLAUDE.md](../CLAUDE.md)，本文不重复。

---

## 目录

- [1. 技术栈与工具链](#1-技术栈与工具链)
- [2. 把项目跑起来](#2-把项目跑起来)
- [3. 构建类型与产物](#3-构建类型与产物)
- [4. 版本号是怎么来的](#4-版本号是怎么来的)
- [5. 签名：本地与 CI](#5-签名本地与-ci)
- [6. 仓库 Secrets 一览](#6-仓库-secrets-一览)
- [7. 工作流一览](#7-工作流一览)
- [8. 各工作流详解](#8-各工作流详解)
- [9. data 分支是什么](#9-data-分支是什么)
- [10. 发版流程](#10-发版流程)
- [11. Fork 贡献者须知](#11-fork-贡献者须知)
- [12. 常用脚本](#12-常用脚本)

---

## 1. 技术栈与工具链

| 项目 | 要求 |
|---|---|
| 语言 / UI | Kotlin、Jetpack Compose、Hilt、Coroutines/Flow、Room |
| JDK | **17**（Temurin），CI 与本地保持一致 |
| Android SDK | compileSdk **36** |
| NDK | **27.0.12077973**（`app/build.gradle.kts` 的 `ndkVersion`，CI 缺失时会自动安装） |
| Gradle | **8.14**，用仓库自带的 `gradlew`，不要用系统全局 Gradle |
| AGP | 8.9.3 |
| Node.js | 仅改插件相关内容时需要（`scripts/check-*.mjs`、`plugins/sdk` 的 `npm run build`） |
| Python | 3.11+，仅同步脚本与迁移对账需要 |

两个硬约束：

- `minSdk = 26`、`targetSdk = 28`。targetSdk **故意不升**，原因见 `app/build.gradle.kts` 的注释，代价是不能上 Google Play。
- 模块：`:app`（主应用）、`:terminal-emulator` / `:terminal-view`（Termux 终端组件）。

---

## 2. 把项目跑起来

```bash
git clone https://github.com/yhdmgf/AiVerse.git
cd AiVerse
```

1. **SDK 路径**：在仓库根目录新建 `local.properties`，写一行 `sdk.dir=/path/to/Android/Sdk`。该文件已 gitignore。
2. **用 Android Studio 打开**：直接 Sync 并选 `universalDebug` 变体运行。
3. **或命令行构建**：

```bash
# 编译冒烟（最常用，只编一个 flavor）
./gradlew :app:assembleUniversalDebug

# 单元测试
./gradlew :app:testUniversalDebugUnitTest
```

内存较小的机器（≤ 8 GB）请限制堆，否则 Kotlin 编译会被 OOM 杀掉：

```bash
./gradlew :app:assembleUniversalDebug \
  -Dorg.gradle.jvmargs="-Xmx3072m -XX:MaxMetaspaceSize=768m -XX:+UseParallelGC"
```

不要跑 `assembleDebug`、`build`、`test` 这类聚合任务，它们会跨三个 flavor 全跑。

构建完成先什么都不用配：没有签名文件时 debug 包用 Android Studio 的默认 debug 证书，应用照样能装、能用；只是与 CI 产出的 debug 包签名不同，互相覆盖安装会报「签名不一致」。

---

## 3. 构建类型与产物

### 三个 flavor（按容器镜像的 CPU 架构分）

| flavor | ABI | 对应任务 | 产物 |
|---|---|---|---|
| `universal` | arm64-v8a + x86_64 | `assembleUniversal<BuildType>` | `app-universal-<buildType>.apk`，体积约为单架构两倍 |
| `armsolo` | arm64-v8a | `assembleArmsolo<BuildType>` | `app-armsolo-<buildType>.apk` |
| `x86solo` | x86_64 | `assembleX86solo<BuildType>` | `app-x86solo-<buildType>.apk` |

flavor 只影响 ABI 和随包的容器镜像（`assets/container/...`），代码完全相同，所以 CI 只对 `universalDebug` 做编译冒烟和单测。

### 三个 buildType

| buildType | 包名 | 用途 | 签名 | 混淆 |
|---|---|---|---|---|
| `debug` | `com.aiverse.debug` | 本地开发、PR 验证包 | 有 `keystore.properties` 时用正式证书，否则用默认 debug 证书 | 否 |
| `beta` | `com.aiverse.beta` | 每日自动构建的测试版 | 正式证书 | 是（R8） |
| `release` | `com.aiverse` | 正式版 / rc 预发布 | 正式证书 | 是（R8） |

三个包名互不相同，可以在同一台手机上并存。debug 包的版本号被固定为 `9.9.9`，这样应用内检查更新不会把开发机引导去升级正式版。

---

## 4. 版本号是怎么来的

`app/build.gradle.kts` 里的 `versionName` 与 `versionCode` 都**不从文件里读**，全部由 git 派生：

- `versionName = git describe --tags --always` 解析结果：
  - 当前提交正好打了 tag → `1.0.7` 或 `1.0.7-rc1`
  - 比上个 tag 多 N 个提交 → `1.0.7-dev.N+g<短哈希>`
  - 没有 git 环境 → `1.7.0-dev`
- `versionCode` 由 `versionName` 推导：`major×1,000,000 + minor×10,000 + patch×100 + 通道位`

| 通道 | 通道位 | 例 |
|---|---|---|
| dev / pre / alpha / snapshot | 0–29 | `1.7.0-dev.2` → 1700002 |
| beta | 30–42 | `1.7.0-beta.1` → 1700031 |
| rc | 43–49 | `1.7.0-rc1` → 1700044 |
| 正式版 | 50 | `1.7.0` → 1700050 |

这样同一版本内 `dev < beta < rc < 正式版`，设备永远不会被「升级」到更旧的通道。

CI 构建时可以用 `-PversionNameOverride=1.0.7` 强行指定版本号（发版和测试版工作流都是这样做的），`versionCode` 会跟着重新推导。

---

## 5. 签名：本地与 CI

签名信息从 `app/keystore.properties` 读取，格式固定四行：

```properties
storeFile=AiVerse.jks
storePassword=<keystore 密码>
keyAlias=<别名>
keyPassword=<key 密码>
```

`*.jks`、`*.keystore`、`keystore.properties` 都已 gitignore，**任何情况下都不要提交**。

- **本地**：把上面两个文件放进 `app/` 目录即可，debug / beta / release 都会自动用这把钥匙。
- **CI**：每次运行由工作流从仓库 Secrets 还原出 `app/AiVerse.jks` 和 `app/keystore.properties`，用完即弃（PR 检查会在签名后删除）。

如果要从零生成一把新钥匙（仅在新仓库或钥匙泄露需要更换时）：

```bash
keytool -genkeypair -v -keystore app/AiVerse.jks -alias <别名> \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 app/AiVerse.jks      # 这段输出填进 ANDROID_KEYSTORE_BASE64
```

正式版一旦发布，这把钥匙就必须一直用下去：换了钥匙，老用户无法覆盖安装。

构建期还会读取证书并计算 MD5 / SHA-256，切成随机片段写进 `BuildConfig`（`SIG_MD5_SEGMENTS` / `SIG_SHA256_SEGMENTS`），运行时由 `SignatureGuard` 还原比对，用于识别被二次签名的包。没有 `keystore.properties` 时这两个数组为空，运行期跳过校验。

---

## 6. 仓库 Secrets 一览

位置：仓库 **Settings → Secrets and variables → Actions**。

| Secret 名 | 用在哪 | 作用 | 怎么来 |
|---|---|---|---|
| `ANDROID_KEYSTORE_BASE64` | `pr-check` / `nightly-build` / `android-release` | 正式签名 keystore 的 base64 文本 | `base64 -w0 app/AiVerse.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | 同上 | keystore 密码 | 生成 keystore 时设定 |
| `ANDROID_KEY_ALIAS` | 同上 | 密钥别名 | 同上 |
| `ANDROID_KEY_PASSWORD` | 同上 | 密钥密码 | 同上 |
| `GH_PROXY_SECRET` | 同上 | 自建镜像 `gh-proxy.xyz` 的请求签名密钥 | 自行设定一串随机字符串，并同步配置到 Worker |
| `BETA_RELEASE_TOKEN` | `nightly-build` | 向测试版仓库 `yhdmgf/aiverse-beta` 读写 Release 的 PAT | GitHub 个人令牌，需对 `aiverse-beta` 有 Contents 读写权限 |
| `GITEE_TOKEN` | `sync-mirror` | 推送代码与 Release 到 Gitee 镜像 | Gitee 个人令牌，需对 `aiverse-app/aiverse` 有仓库权限 |
| `GITCODE_TOKEN` | `sync-mirror` | 推送代码与 Release 到 GitCode 镜像 | GitCode 个人令牌，需对 `aiverse/aiverse` 有仓库权限 |

另外有一个不用配置的 `secrets.GITHUB_TOKEN`，GitHub 自动注入，用于读 Release 列表、删旧 Release、触发其他工作流。

**关于 `GH_PROXY_SECRET`**：它会被拆成若干片段编进 native 库 `libaiverse_secret.so`，运行时经 JNI 取出，用于给镜像站请求签名。为空时应用自动直连 GitHub，功能不受影响，只是不走加速。本地需要测试镜像功能时可以临时传入：

```bash
GH_PROXY_SECRET=<密钥> ./gradlew :app:assembleUniversalDebug
# 或
./gradlew :app:assembleUniversalDebug -PghproxySecret=<密钥> -PghproxyDecoyKb=48
```

`ghproxyDecoyKb` 控制 so 内嵌的伪随机噪声体积，默认 48 KB。

**Fork PR 拿不到这些 Secrets。** 从 fork 发起的 PR 在 CI 里读到的是空值，工作流对此都有降级处理（见第 11 节）。

---

## 7. 工作流一览

全部位于 `.github/workflows/`。

| 文件 | 名称 | 触发 | 干什么 |
|---|---|---|---|
| `pr-check.yml` | PR 检查 | 提 PR / 推新提交；可手动 | 门禁：各项对账 + 编译冒烟 + 签名 + 单元测试 |
| `nightly-build.yml` | Nightly Build | 每天 4 次（北京 0/6/12/18 点）；可手动 | 用最新 `main` 构建测试版并发布到 `aiverse-beta` |
| `android-release.yml` | Android Release | **仅手动** | 按输入的版本号构建正式版 / rc，发布 GitHub Release，并触发镜像同步 |
| `sync-mirror.yml` | Sync Mirror | 发版后；每天 2 次（北京 0/12 点）；可手动 | 把代码、Tag、Release 同步到 Gitee 与 GitCode |
| `sync-models.yml` | Sync Models Metadata | 每天 1 次（北京 12:00）；可手动 | 抓取 models.dev 元数据写到 `data` 分支 |
| `sync-container-images.yml` | Sync Container Image Catalog | 每天 1 次（北京 12:30）；可手动 | 抓取上游容器镜像目录写到 `data` 分支 |
| `sync-contributors.yml` | Sync Contributors | 每天 2 次（北京 0/12 点）；可手动 | 从提交历史生成贡献者名单写到 `data` 分支 |

时间关系：**PR 检查**守合入；**Nightly** 给测试者；**Release** 是正式出口；**四个 sync** 负责镜像站和 App 内拉取的在线数据。

---

## 8. 各工作流详解

### 8.1 `pr-check.yml` — PR 检查

合入前的门禁，两个 job 并行，再由一个 gate 汇总：

```
build (Build universal debug) ─┐
                               ├─→ gate (Gate)
unit-test (Unit tests) ────────┘
```

**只在相关路径变动时触发**：`app/**`、`terminal-*/**`、`plugins/**`、`scripts/**`、`*.gradle.kts`、`gradle.properties`、`gradlew*` 和该工作流自身。只改 `docs/`、`docs-site/`、`README` 等 Markdown 不会触发，所以纯文档 PR 上没有检查项是正常的。

`build` job 的步骤顺序：

1. 完整克隆（`fetch-depth: 0`，因为版本号要数提交数）+ JDK 17 + NDK
2. `scripts/select-gradle-mirror.sh`：按华为 → 腾讯 → 官方的顺序探测 Gradle 分发镜像，选第一个可用的
3. 从 Secrets 还原签名；没有 Secrets（fork PR）只告警
4. 六项秒级对账：
   - `check_migrations.py` — Room 迁移编号连续、`SCHEMA_VERSION` 一致、已发布迁移未被篡改
   - `check-host-methods.mjs` — 宿主 `host.*` 方法表与插件 SDK 类型声明一一对应
   - `check-page-bridge.mjs` — 插件页面桥调用名与 dispatch 分支一一对应
   - `check-plugin-manifests.mjs` — 所有 `plugin.json` 符合 schema
   - `check-ui-tokens.mjs` — 下拉菜单走统一的 `AppMenu`，不裸用 M3 组件
   - `sync-container-images.py --self-test` — 容器镜像同步脚本的离线自测
5. `./gradlew :app:assembleUniversalDebug`
6. 用 `apksigner` 以 **v1 + v2 + v3** 三套方案签名（显式 `--min-sdk-version 23` 强制写 v1）
7. 验签，上传两个 artifact：`app-universal-debug`（APK）、`apk-signature-info`（验签报告）

`unit-test` job 跑 `:app:testUniversalDebugUnitTest`；首次失败会自动重跑一次，用来排除 Robolectric 从 Maven 下载依赖时的网络抖动。失败时上传 `unit-test-reports`。

`gate` 只有在 `build` 和 `unit-test` 都成功（或被跳过）时才通过。同一个 PR 新推送会取消旧的运行。

### 8.2 `nightly-build.yml` — 每日测试版

三个 job：

- **prepare**：读 `aiverse-beta` 仓库现有 tag，取最大的 `beta-x.y.z` 加一得到新版本号；再把上次发布的 commit 与当前 `main` HEAD 比较，相同就整轮跳过；接着做迁移对账和三项插件对账。
- **build**：matrix 并行构建 `universal` / `armsolo` / `x86solo` 的 `beta` 变体（正式签名 + R8），每个 runner 各自从 Secrets 还原签名。APK 与 R8 mapping 一并上传。
- **release**：汇总三个 APK，生成 `README.txt`，用 `BETA_RELEASE_TOKEN` 发布到 `yhdmgf/aiverse-beta` 的 Releases。正文列出上个测试版以来的提交，按 Conventional Commits 类型分组。

### 8.3 `android-release.yml` — 正式发版

**纯手动触发**，在 Actions 页选「Android Release → Run workflow」，填三个输入：

| 输入 | 说明 |
|---|---|
| `version` | 版本号，如 `1.0.7` |
| `rc` | 留空 = 正式版；填数字 `1` = `1.0.7-rc1` 预发布 |
| `notes` | 可选的一句话说明；多行公告请写到 `docs-site/release-notes/<版本号>.md` |

三个 job：

- **prepare**：解析版本号（输出 `full` 和 `prerelease`）、迁移对账、还原签名。
- **build**：matrix 并行构建三个 `release` 变体，带 `-PversionNameOverride=<版本号>`；APK 与 mapping 一并上传。
- **release**：严格检查三个 APK 齐全（缺一个就失败），重命名为 `AiVerse-{universal|arm64|x86_64}-v<版本>.apk`；删除同名旧 Release；拼正文（输入的 notes 优先，否则读 `docs-site/release-notes/<版本号>.md`）；发布 GitHub Release；最后调用 `gh workflow run sync-mirror.yml` 触发镜像同步。

推送 `main` 或打 `v*` tag 都**不会**自动触发发版。

### 8.4 `sync-mirror.yml` — 镜像同步

两个并行 job：

- `sync-gitee`：用 `GITEE_TOKEN` 比对 Gitee 上 `main` 的 HEAD，不同则强推 `main` 和所有 tag；再运行 `scripts/sync-gitee-releases.py --all` 把 Release 正文和 APK 附件复制过去。
- `sync-gitcode`：同样逻辑，目标是 GitCode，用 `GITCODE_TOKEN` 和 `scripts/sync-gitcode-releases.py`。

Release 同步是幂等的，已存在的会跳过。同一时刻只跑一份，避免重复上传附件。

### 8.5 `sync-models.yml` / `sync-container-images.yml` / `sync-contributors.yml` — 在线数据

三者结构相同：生成一个 JSON → 以「单个无父提交」强推到 `data` 分支。

| 工作流 | 脚本 | 产物 |
|---|---|---|
| `sync-models.yml` | `scripts/sync-models-dev.py` | `data/models.json` |
| `sync-container-images.yml` | `scripts/sync-container-images.py` | `data/container-images.json` |
| `sync-contributors.yml` | `scripts/update-contributors.py` | `data/contributors.json` |

`sync-contributors.yml` 手动运行时可以填 `extra_contributors`（JSON 数组），把提交历史里看不到的贡献者（设计、翻译等）补进去。

---

## 9. data 分支是什么

`data` 是一个**孤儿分支**，永远只有一个提交，只放上面三个 JSON。App 在运行时从该分支的 raw 地址拉取这些文件，拉不到就用 APK 内置的副本。

这样做的目的：模型价格、容器镜像版本、贡献者名单可以随时更新，**不需要发新版 App**。

三个同步工作流共用 `concurrency.group: sync-data-branch` 串行执行，并且发布前会先拉取远端 `data` 分支的现有内容、只覆盖自己负责的那个文件。如果确认不了远端分支状态，脚本会直接中止，而不是推一个空快照把别的文件删掉。

---

## 10. 发版流程

### 正式版 / rc

1. 确认要进的改动都已合入 `main`。
2. 在 `docs-site/release-notes/<版本号>.md` 写好公告（格式要求见 CLAUDE.md 5.8），并合入 `main`。
3. 打开 Actions → **Android Release** → Run workflow，填 `version`（和 `rc`）。
4. 等三个 job 跑完，到 Releases 页确认三个 APK 和正文。
5. `sync-mirror` 会被自动触发；若失败可在 Actions 页手动运行。

### 测试版（beta）

不需要任何操作。只要 `main` 有新提交，下一个定时点会自动构建并发布到 [aiverse-beta](https://github.com/yhdmgf/aiverse-beta/releases)。需要立刻出一个测试版时，在 Actions 页手动运行 **Nightly Build**。

### 线上崩溃还原

Release 与测试版都开了 R8 混淆，崩溃栈里只有 `a.b.c`。到对应工作流运行页下载 `mapping-<flavor>` artifact，然后：

```bash
./scripts/retrace-release-crash.sh <mapping.txt> <crash.txt>
```

mapping 必须是**同一次构建**的，不同构建之间不能混用。

---

## 11. Fork 贡献者须知

- **不需要任何 Secrets 就能提 PR。** 本地构建用默认 debug 证书即可，`GH_PROXY_SECRET` 为空时应用直连。
- fork 发起的 PR 在 CI 里读不到仓库 Secrets，`pr-check` 会保留 AGP 原始产物、只打一条告警，不会失败；但这样产出的 debug 包签名与官方不同，覆盖安装会冲突，需要先卸载。
- PR 从哪个账号提交，版本号里的提交数、公告里的署名就归谁；提交前确认 git 作者信息正确。
- CI 构建用的 JDK / NDK / Gradle 版本以工作流文件为准，本地请对齐，避免「本地能编、CI 编不过」。

---

## 12. 常用脚本

| 脚本 | 用途 |
|---|---|
| `scripts/select-gradle-mirror.sh` | 选择可用的 Gradle 分发镜像（CI 每次构建前都跑） |
| `scripts/check_migrations.py` | Room 迁移对账 |
| `scripts/check-host-methods.mjs` | 插件宿主方法表对账 |
| `scripts/check-page-bridge.mjs` | 插件页面桥对账 |
| `scripts/check-plugin-manifests.mjs` | 插件清单 schema 校验 |
| `scripts/check-ui-tokens.mjs` | 菜单 / 分隔线 UI token 守卫 |
| `scripts/sync-models-dev.py` | 同步 models.dev 元数据 |
| `scripts/sync-container-images.py` | 同步容器镜像目录（`--self-test` 为离线自测） |
| `scripts/update-contributors.py` | 生成贡献者快照 |
| `scripts/sync-gitee-releases.py` / `sync-gitcode-releases.py` | 同步 Release 到镜像站 |
| `scripts/retrace-release-crash.sh` | 用 mapping 还原混淆后的崩溃栈 |
| `scripts/build-vscode-themes.py` | 生成内置编辑器主题 |
