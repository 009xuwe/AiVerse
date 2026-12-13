package com.aiverse.feature.plugins.domain

import com.aiverse.core.theme.PluginStyleColorTokens
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.feature.plugins.domain.newmodel.PluginSheetHeight
import java.net.URI
import java.net.URISyntaxException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** 宿主实现的插件 API 版本；清单 `engines.pluginApi` 的范围必须包含它。 */
object PluginApi {
    val VERSION = SemVer(1, 1, 0)
}

sealed interface ManifestParseResult {
    data class Success(val manifest: PluginManifest) : ManifestParseResult
    data class Failure(val errors: List<PluginError>) : ManifestParseResult
}

/**
 * `plugin.json` 的严格解析器：未知字段、未实现的贡献类型一律拒绝，不静默忽略。
 * 只做静态结构校验，不读取包内其他文件，也不执行任何代码。
 */
object PluginManifestParser {
    const val MAX_MANIFEST_BYTES = 256 * 1024

    fun parse(text: String, hostApi: SemVer = PluginApi.VERSION): ManifestParseResult {
        val root = try {
            Json.parseToJsonElement(text)
        } catch (e: IllegalArgumentException) {
            return failure(PluginErrorCode.MANIFEST_NOT_JSON, e.message?.lineSequence()?.firstOrNull().orEmpty().take(120))
        }
        val obj = root as? JsonObject ?: return failure(PluginErrorCode.MANIFEST_NOT_JSON, "root")
        return Reader(hostApi).read(obj)
    }

    private fun failure(code: PluginErrorCode, detail: String) =
        ManifestParseResult.Failure(listOf(PluginError(code, detail)))

    private val TOP_LEVEL_KEYS = setOf(
        // 仅给编辑器（JSON Schema）用，宿主不解析其内容。
        "\$schema",
        "manifestVersion", "id", "name", "version", "publisher", "repository",
        "description", "license", "engines", "runtime", "contributes", "configPage", "styleTokens", "icon"
    )
    private val ENGINE_KEYS = setOf("pluginApi")
    private val RUNTIME_KEYS = setOf("type", "entry", "command", "dependencies", "resident")
    private val RUNTIME_DEPENDENCY_KEYS = setOf("tool", "file")
    private val CONTRIBUTION_KEYS = setOf("id", "file")
    private val TOOL_KEYS = setOf("id", "title", "description", "inputSchema", "handler")
    private val HOOK_KEYS = setOf("id", "event", "handler", "mode")
    private val UI_ENTRY_KEYS = setOf(
        "id", "slot", "title", "page", "handler", "confirm", "icon", "picker", "presentation", "sheet", "when"
    )
    private val UI_ENTRY_WHEN_KEYS = setOf("extensions", "filenames")
    private val WORKSPACE_TOOL_KEYS = setOf("id", "title", "description", "icon", "category", "pageFile")
    private val SESSION_SOURCE_KEYS = setOf("id", "title", "handlers")
    private val SESSION_SOURCE_HANDLER_KEYS =
        setOf("listSessions", "readSession", "sendMessage", "interruptSession", "createSession", "refresh")
    private val SHIZUKU_KEYS = setOf("purpose")
    private val SSH_KEYS = setOf("purpose")
    private val BACKUP_KEYS = setOf("purpose")
    private val MODEL_ACCESS_KEYS = setOf("purpose")
    private val PROVIDER_KEYS = setOf("id", "name", "description", "format", "baseUrl")
    private val OVERLAY_KEYS = setOf("purpose", "surfaces")
    private val LANGUAGE_KEYS = setOf("id", "name", "scopeName", "grammar", "extensions", "filenames")
    private val COMPLETION_KEYS = setOf("id", "file", "extensions", "filenames")
    private val LANGUAGE_SERVER_KEYS = setOf(
        "id", "name", "languageId", "extensions", "filenames", "command",
        "initializationOptions", "settings", "install"
    )
    private val OVERLAY_SURFACE_KEYS = setOf("id", "page", "width", "height", "draggable", "snap")
    private val STYLE_TOKEN_KEYS = setOf(
        "chatInputRadius", "cardRadius", "buttonRadius", "fieldRadius", "bubbleRadius", "imageRadius",
        "userBubbleOpacity", "assistantBubbleOpacity", "chatPanelOpacity",
        "topBarOpacity", "drawerOpacity",
        "bubbleUserColor", "bubbleUserTextColor", "topBarColor", "topBarTextColor",
        "drawerColor", "drawerTextColor", "iconColor",
        "chatInputMinHeight", "chatInputShadow"
    )

    private val PLUGIN_ID = Regex("^[\\p{L}][\\p{L}\\p{N}_-]{0,31}\\.[\\p{L}][\\p{L}\\p{N}_-]{0,31}$")
    private val PUBLISHER = Regex("^[a-z][a-z0-9-]{0,31}$")
    private val LOCAL_ID = Regex("^[A-Za-z][A-Za-z0-9_-]{0,63}$")
    private val HANDLER_NAME = Regex("^[A-Za-z][A-Za-z0-9_.-]{0,63}$")
    private val BUILTIN_ICON = Regex("^[a-z][a-z0-9-]{0,31}$")
    private val LANGUAGE_TAG = Regex("^[a-z]{2,3}(-[a-z0-9]{2,8})*$")

    private const val MAX_NAME = 80
    /** 单个插件最多声明的语法数；超出的清单直接拒绝，避免一次注册几十份语法拖慢编辑器初始化。 */
    private const val MAX_LANGUAGES = 16
    private const val MAX_COMPLETIONS = 16
    private const val MAX_LANGUAGE_SERVERS = 16
    private const val MAX_LANGUAGE_SERVER_COMMAND_PARTS = 16
    private const val MAX_LANGUAGE_SERVER_COMMAND_CHARS = 200
    private const val MAX_LANGUAGE_SERVER_JSON_BYTES = 32 * 1024
    private val LANGUAGE_SERVER_LANGUAGE_ID = Regex("^[A-Za-z0-9][A-Za-z0-9_.+-]{0,63}$")
    private val LANGUAGE_SERVER_COMMAND = Regex("^[A-Za-z0-9][A-Za-z0-9_.+-]{0,63}$")

    /** 允许作为安装命令首项的包管理器；不含 shell、解释器与下载器。 */
    private val LANGUAGE_SERVER_INSTALLERS = setOf(
        "npm", "pnpm", "yarn", "bun",
        "pip", "pip3", "pipx", "uv",
        "go", "cargo", "rustup", "gem", "composer", "dotnet", "opam",
        "apk", "apt", "apt-get", "dnf", "yum", "pacman", "zypper"
    )
    private const val MAX_EXTENSIONS = 16
    private val SCOPE_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9_.+-]{0,127}$")
    private val FILE_EXTENSION = Regex("^[a-z0-9]{1,16}$")
    private val FILE_NAME = Regex("^[A-Za-z0-9_.+-]{1,64}$")
    private const val MAX_DESCRIPTION = 600
    private const val MAX_COMMAND_PARTS = 16
    private const val MAX_COMMAND_PART_CHARS = 200
    private const val MAX_LICENSE = 100
    private const val MAX_REPOSITORY = 300
    private const val MAX_LOCALES = 16
    private const val MAX_IDS_PER_TYPE = 64
    private const val MAX_PICKER_OPTIONS = 20
    private const val MAX_SHIZUKU_PURPOSE = 200
    private const val MAX_SSH_PURPOSE = 200
    private const val MAX_BACKUP_PURPOSE = 200
    private const val MAX_MODEL_ACCESS_PURPOSE = 200
    private const val MAX_PROVIDERS = 64
    private const val MAX_PROVIDER_BASE_URL = 2048
    private const val MAX_OVERLAY_PURPOSE = 200
    private const val MAX_WORKSPACE_TOOL_ICON = 32
    private const val MAX_WORKSPACE_TOOL_CATEGORY = 32
    private const val MAX_OVERLAY_SURFACES = 3
    private const val MIN_OVERLAY_EDGE = 48
    private const val MAX_OVERLAY_WIDTH = 720
    private const val MAX_OVERLAY_HEIGHT = 1200
    private val STYLE_TOKEN_RADIUS_RANGE = 0..48
    private val STYLE_TOKEN_OPACITY_RANGE = 10..100
    private val STYLE_TOKEN_SIZE_RANGE = 0..160
    private val STYLE_TOKEN_SHADOW_RANGE = 0..40

    /** 各样式令牌的取值范围；颜色令牌不在其中，单独校验。 */
    private val STYLE_TOKEN_RANGES = mapOf(
        "chatInputRadius" to STYLE_TOKEN_RADIUS_RANGE,
        "cardRadius" to STYLE_TOKEN_RADIUS_RANGE,
        "buttonRadius" to STYLE_TOKEN_RADIUS_RANGE,
        "fieldRadius" to STYLE_TOKEN_RADIUS_RANGE,
        "bubbleRadius" to STYLE_TOKEN_RADIUS_RANGE,
        "imageRadius" to STYLE_TOKEN_RADIUS_RANGE,
        "userBubbleOpacity" to STYLE_TOKEN_OPACITY_RANGE,
        "assistantBubbleOpacity" to STYLE_TOKEN_OPACITY_RANGE,
        "chatPanelOpacity" to STYLE_TOKEN_OPACITY_RANGE,
        "topBarOpacity" to STYLE_TOKEN_OPACITY_RANGE,
        "drawerOpacity" to STYLE_TOKEN_OPACITY_RANGE,
        "chatInputMinHeight" to STYLE_TOKEN_SIZE_RANGE,
        "chatInputShadow" to STYLE_TOKEN_SHADOW_RANGE
    )
    private val STYLE_TOKEN_COLOR_KEYS = setOf(
        "bubbleUserColor", "bubbleUserTextColor", "topBarColor", "topBarTextColor",
        "drawerColor", "drawerTextColor", "iconColor"
    )
    const val MAX_PATH_LENGTH = 200
    const val MAX_PATH_DEPTH = 8

    /** 插件 ID 同时用作安装目录名，读取已保存记录时也要用它拦住被篡改的值。 */
    fun isValidPluginId(id: String): Boolean = PLUGIN_ID.matches(id)

    /** 清单 `icon` 以 `.png` / `.webp` 结尾时按包内位图路径解析，其余值按内置图标名处理。 */
    fun isIconFilePath(value: String): Boolean {
        val lower = value.lowercase()
        return lower.endsWith(".png") || lower.endsWith(".webp")
    }

    /** 包内相对路径：不含绝对路径、`.` / `..` 段、空段、反斜杠与控制字符，长度与深度有限。 */
    fun isSafeRelativePath(path: String): Boolean {
        if (path.isEmpty() || path.length > MAX_PATH_LENGTH) return false
        if (path.startsWith('/') || path.contains('\\') || path.any { it.isISOControl() }) return false
        val segments = path.split('/')
        if (segments.size > MAX_PATH_DEPTH) return false
        return segments.none { it.isEmpty() || it == "." || it == ".." }
    }

    private class Reader(private val hostApi: SemVer) {
        private val errors = mutableListOf<PluginError>()

        private fun err(code: PluginErrorCode, detail: String = "") {
            errors += PluginError(code, detail)
        }

        fun read(obj: JsonObject): ManifestParseResult {
            obj.keys.filter { it !in TOP_LEVEL_KEYS }.forEach { err(PluginErrorCode.UNSUPPORTED_FIELD, it) }

            val manifestVersion = readManifestVersion(obj)
            val id = readPluginId(obj)
            val name = readLocalized(obj, "name", MAX_NAME)
            val version = readVersion(obj)
            val publisher = readPublisher(obj, id)
            val repository = readRepository(obj)
            val description = readLocalized(obj, "description", MAX_DESCRIPTION, allowNewlines = true)
            val license = readText(obj, "license", MAX_LICENSE)
            val engines = readEngines(obj)
            val runtime = readRuntime(obj)
            val parsedContributes = readContributes(obj)
            val icon = readIcon(obj)

            val needsRuntime = parsedContributes != null && (
                parsedContributes.tools.isNotEmpty() || parsedContributes.hooks.isNotEmpty() ||
                    parsedContributes.sessionSources.isNotEmpty() ||
                    parsedContributes.uiEntries.any { it.handler != null }
                )
            if (needsRuntime && runtime == null) missing("runtime")
            if (errors.isNotEmpty()) return ManifestParseResult.Failure(errors.toList())
            // readContributes 只在「contributes 缺失」或「类型不对」时返回 null，两种情况都会先记录错误，
            // 因此走到这里时 null 只可能是上面已返回的分支；显式兜底一次，让后续读取拿到非空类型。
            val contributes = parsedContributes
                ?: return ManifestParseResult.Failure(errors.toList())

            return ManifestParseResult.Success(
                PluginManifest(
                    manifestVersion = requireNotNull(manifestVersion),
                    id = requireNotNull(id),
                    name = requireNotNull(name),
                    version = requireNotNull(version),
                    publisher = requireNotNull(publisher),
                    repository = requireNotNull(repository),
                    description = requireNotNull(description),
                    license = requireNotNull(license),
                    pluginApi = requireNotNull(engines),
                    skills = contributes.skills,
                    agents = contributes.agents,
                    workspaceTools = contributes.workspaceTools,
                    uiEntries = contributes.uiEntries,
                    runtime = runtime,
                    tools = contributes.tools,
                    hooks = contributes.hooks,
                    mcp = contributes.mcp,
                    sessionSources = contributes.sessionSources,
                    shizuku = contributes.shizuku,
                    ssh = contributes.ssh,
                    overlay = contributes.overlay,
                    backup = contributes.backup,
                    modelAccess = contributes.modelAccess,
                    providers = contributes.providers,
                    languages = contributes.languages,
                    completions = contributes.completions,
                    languageServers = contributes.languageServers,
                    configPage = contributes.configPage ?: readConfigPage(obj["configPage"], "configPage"),
                    styleTokens = contributes.styleTokens
                        ?: readStyleTokens(obj["styleTokens"], "styleTokens"),
                    icon = icon
                )
            )
        }

        private fun missing(path: String) = err(PluginErrorCode.FIELD_MISSING, path)

        private fun invalid(path: String) = err(PluginErrorCode.FIELD_INVALID, path)

        private fun JsonElement.stringOrNull(): String? =
            (this as? JsonPrimitive)?.takeIf { it.isString }?.content

        private fun hasControlChars(text: String, allowNewlines: Boolean = false) =
            text.any { it.isISOControl() && !(allowNewlines && it == '\n') }

        private fun readManifestVersion(obj: JsonObject): Int? {
            val raw = obj["manifestVersion"] ?: return null.also { missing("manifestVersion") }
            val value = (raw as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
                ?: return null.also { invalid("manifestVersion") }
            if (value != 1) {
                err(PluginErrorCode.UNSUPPORTED_MANIFEST_VERSION, value.toString())
                return null
            }
            return value
        }

        private fun readPluginId(obj: JsonObject): String? {
            val raw = obj["id"] ?: return null.also { missing("id") }
            val id = raw.stringOrNull()
            if (id == null || !PLUGIN_ID.matches(id)) return null.also { invalid("id") }
            return id
        }

        private fun readPublisher(obj: JsonObject, id: String?): String? {
            val raw = obj["publisher"] ?: return null.also { missing("publisher") }
            val publisher = raw.stringOrNull()
            if (publisher == null || !PUBLISHER.matches(publisher)) return null.also { invalid("publisher") }
            // 发布者必须与插件 ID 的第一段一致，避免展示的发布者与 ID 命名空间不符
            if (id != null && id.substringBefore('.') != publisher) return null.also { invalid("publisher") }
            return publisher
        }

        private fun readVersion(obj: JsonObject): SemVer? {
            val raw = obj["version"] ?: return null.also { missing("version") }
            return raw.stringOrNull()?.let { SemVer.parse(it) } ?: null.also { invalid("version") }
        }

        /** 可选插件图标：内置标识符，或以 `.png` / `.webp` 结尾的包内相对路径。 */
        private fun readIcon(obj: JsonObject): String? {
            val raw = obj["icon"] ?: return null
            val text = raw.stringOrNull()?.trim()
            if (text.isNullOrEmpty()) return null.also { invalid("icon") }
            if (isIconFilePath(text)) {
                return if (isSafeRelativePath(text)) text else null.also { invalid("icon") }
            }
            // 不支持的图片后缀（如 .svg / .jpg）在这里明确拒绝，不静默当作内置图标名
            return if (BUILTIN_ICON.matches(text)) text else null.also { invalid("icon") }
        }

        private fun readText(obj: JsonObject, key: String, maxLength: Int): String? {
            val raw = obj[key] ?: return null.also { missing(key) }
            val text = raw.stringOrNull()?.trim()
            if (text.isNullOrEmpty() || text.length > maxLength || hasControlChars(text)) {
                return null.also { invalid(key) }
            }
            return text
        }

        private fun readRepository(obj: JsonObject): String? {
            val text = readText(obj, "repository", MAX_REPOSITORY) ?: return null
            val uri = try {
                URI(text)
            } catch (e: URISyntaxException) {
                return null.also { invalid("repository") }
            }
            val valid = uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null &&
                uri.rawQuery == null && uri.rawFragment == null && uri.path.trim('/').isNotEmpty()
            return if (valid) text else null.also { invalid("repository") }
        }

        private fun readLocalized(
            obj: JsonObject,
            key: String,
            maxLength: Int,
            allowNewlines: Boolean = false
        ): LocalizedText? {
            val raw = obj[key] ?: return null.also { missing(key) }
            return parseLocalized(raw, key, maxLength, allowNewlines)
        }

        private fun parseLocalized(
            raw: JsonElement,
            path: String,
            maxLength: Int,
            allowNewlines: Boolean = false
        ): LocalizedText? {
            fun validText(text: String?): String? = text?.trim()?.takeIf {
                it.isNotEmpty() && it.length <= maxLength && !hasControlChars(it, allowNewlines)
            }

            raw.stringOrNull()?.let { single ->
                val text = validText(single) ?: return null.also { invalid(path) }
                return LocalizedText.single(text)
            }
            val map = raw as? JsonObject ?: return null.also { invalid(path) }
            if (map.isEmpty() || map.size > MAX_LOCALES) return null.also { invalid(path) }
            val values = LinkedHashMap<String, String>()
            for ((tag, element) in map) {
                val normalized = LocalizedText.normalize(tag)
                val tagOk = normalized == LocalizedText.DEFAULT_KEY || LANGUAGE_TAG.matches(normalized)
                val text = validText(element.stringOrNull())
                if (!tagOk || text == null || values.put(normalized, text) != null) {
                    return null.also { invalid("$path.$tag") }
                }
            }
            return LocalizedText(values)
        }

        /** 返回 pluginApi 范围原文。 */
        private fun readEngines(obj: JsonObject): String? {
            val raw = obj["engines"] ?: return null.also { missing("engines") }
            val engines = raw as? JsonObject ?: return null.also { invalid("engines") }
            engines.keys.filter { it !in ENGINE_KEYS }.forEach { err(PluginErrorCode.UNSUPPORTED_FIELD, "engines.$it") }

            val apiText = engines["pluginApi"]?.stringOrNull()?.trim()
            if (apiText == null) {
                if (engines["pluginApi"] == null) missing("engines.pluginApi") else invalid("engines.pluginApi")
                return null
            }
            val apiRange = SemVerRange.parse(apiText) ?: return null.also { invalid("engines.pluginApi") }
            if (!apiRange.matches(hostApi)) {
                err(PluginErrorCode.API_INCOMPATIBLE, apiText)
                return null
            }
            return apiText
        }

        /** 缺省视为纯声明式包；存在时必须指定运行时类型、包内入口与可选命令/依赖。 */
        private fun readRuntime(obj: JsonObject): PluginRuntimeRef? {
            val raw = obj["runtime"] ?: return null
            val runtime = raw as? JsonObject ?: return null.also { invalid("runtime") }
            runtime.keys.filter { it !in RUNTIME_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "runtime.$it")
            }
            val type = runtime["type"]?.stringOrNull()?.trim()
            if (type == null) {
                if (runtime["type"] == null) missing("runtime.type") else invalid("runtime.type")
                return null
            }
            if (type !in PluginRuntimeTypes.ALL) {
                err(PluginErrorCode.UNSUPPORTED_CONTRIBUTION, "runtime.type")
                return null
            }
            val entry = runtime["entry"]?.stringOrNull()?.trim()
            if (entry == null) {
                if (runtime["entry"] == null) missing("runtime.entry") else invalid("runtime.entry")
                return null
            }
            if (!isSafeRelativePath(entry) || !entryMatchesType(entry, type)) {
                invalid("runtime.entry")
                return null
            }
            val command = readCommand(runtime["command"])
            val dependencies = readDependencies(runtime["dependencies"])
            if (command == null && runtime["command"] != null) return null
            if (dependencies == null && runtime["dependencies"] != null) return null
            val resident = when (val raw = runtime["resident"]) {
                null -> false
                else -> (raw as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
                    ?: return null.also { invalid("runtime.resident") }
            }
            return PluginRuntimeRef(type, entry, command, dependencies, resident)
        }

        private fun entryMatchesType(entry: String, type: String): Boolean = when (type) {
            PluginRuntimeTypes.JAVASCRIPT ->
                entry.endsWith(".js", true) || entry.endsWith(".mjs", true) || entry.endsWith(".cjs", true)
            PluginRuntimeTypes.PYTHON -> entry.endsWith(".py", true)
            else -> false
        }

        /** 命令数组直接交给 execve，不经 shell；限制长度并禁止绝对路径与控制字符。 */
        private fun readCommand(raw: JsonElement?): List<String>? {
            if (raw == null) return null
            val array = raw as? JsonArray ?: return null.also { invalid("runtime.command") }
            if (array.isEmpty() || array.size > MAX_COMMAND_PARTS) {
                return null.also { invalid("runtime.command") }
            }
            val parts = array.map { item ->
                (item as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()
            }
            if (parts.any { part ->
                    part == null || part.isEmpty() || part.length > MAX_COMMAND_PART_CHARS ||
                        part.any { it.isISOControl() } || part.startsWith('/') || part.contains("..")
                }
            ) {
                invalid("runtime.command")
                return null
            }
            return parts.filterNotNull()
        }

        private fun readDependencies(raw: JsonElement?): PluginDependencyRef? {
            if (raw == null) return null
            val obj = raw as? JsonObject ?: return null.also { invalid("runtime.dependencies") }
            obj.keys.filter { it !in RUNTIME_DEPENDENCY_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "runtime.dependencies.$it")
            }
            val tool = obj["tool"]?.stringOrNull()?.trim()
            val file = obj["file"]?.stringOrNull()?.trim()
            if (tool != "npm" && tool != "pip") {
                err(PluginErrorCode.UNSUPPORTED_CONTRIBUTION, "runtime.dependencies.tool")
                return null
            }
            if (file == null || !isSafeRelativePath(file) || !file.endsWith(
                    if (tool == "npm") ".json" else ".txt",
                    ignoreCase = true
                )
            ) {
                invalid("runtime.dependencies.file")
                return null
            }
            return PluginDependencyRef(tool, file)
        }

        private class Contributes(
            val skills: List<PluginContributionRef>,
            val agents: List<PluginContributionRef>,
            val workspaceTools: List<PluginWorkspaceToolRef>,
            val uiEntries: List<PluginUiEntryRef>,
            val tools: List<PluginToolRef>,
            val hooks: List<PluginHookRef>,
            val mcp: List<PluginMcpRef>,
            val sessionSources: List<PluginSessionSourceRef>,
            val shizuku: PluginShizukuRef?,
            val ssh: PluginSshRef?,
            val overlay: PluginOverlayRef?,
            val backup: PluginBackupRef?,
            val modelAccess: PluginModelAccessRef?,
            val providers: List<PluginProviderRef>,
            val configPage: String?,
            val styleTokens: PluginStyleTokensRef?,
            val languages: List<PluginLanguageRef>,
            val completions: List<PluginCompletionRef>,
            val languageServers: List<PluginLanguageServerRef>
        )

        private fun readContributes(obj: JsonObject): Contributes? {
            // contributes 可整体缺省（例如只有顶层 styleTokens 的纯外观插件，见 #273/#271 测试）：
            // 缺省时按空贡献处理，不记错误；只有类型不对才算清单非法。
            val raw = obj["contributes"] ?: return Contributes(
                skills = emptyList(),
                agents = emptyList(),
                workspaceTools = emptyList(),
                uiEntries = emptyList(),
                tools = emptyList(),
                hooks = emptyList(),
                mcp = emptyList(),
                sessionSources = emptyList(),
                shizuku = null,
                ssh = null,
                overlay = null,
                backup = null,
                modelAccess = null,
                providers = emptyList(),
                configPage = null,
                styleTokens = null,
                languages = emptyList(),
                completions = emptyList(),
                languageServers = emptyList()
            )
            val contributes = raw as? JsonObject ?: return null.also { invalid("contributes") }
            var ok = true
            contributes.keys.filter {
                it != "skills" && it != "agents" && it != "workspaceTools" && it != "uiEntries" &&
                    it != "tools" && it != "hooks" && it != "mcp" &&
                    it != "sessionSources" && it != "shizuku" && it != "ssh" && it != "overlay" && it != "backup" &&
                    it != "modelAccess" && it != "providers" && it != "configPage" && it != "styleTokens" && it != "languages" &&
                    it != "completions" && it != "languageServers"
            }.forEach {
                err(PluginErrorCode.UNSUPPORTED_CONTRIBUTION, it)
                ok = false
            }
            val skills = readContributionList(contributes["skills"], "contributes.skills") ?: run { ok = false; emptyList() }
            val agents = readContributionList(contributes["agents"], "contributes.agents") ?: run { ok = false; emptyList() }
            val workspaceTools = readWorkspaceTools(contributes["workspaceTools"], "contributes.workspaceTools") ?: run { ok = false; emptyList() }
            val uiEntries = readUiEntries(contributes["uiEntries"], "contributes.uiEntries")
                ?: run { ok = false; emptyList() }
            val tools = readTools(contributes["tools"], "contributes.tools") ?: run { ok = false; emptyList() }
            val hooks = readHooks(contributes["hooks"], "contributes.hooks") ?: run { ok = false; emptyList() }
            val mcpRefs = readContributionList(contributes["mcp"], "contributes.mcp", extension = ".json")
                ?: run { ok = false; emptyList() }
            val mcp = mcpRefs.map { PluginMcpRef(it.id, it.file) }
            val sessionSources = readSessionSources(contributes["sessionSources"], "contributes.sessionSources")
                ?: run { ok = false; emptyList() }
            val shizuku = readShizuku(contributes["shizuku"], "contributes.shizuku")
                ?: run {
                    if (contributes["shizuku"] != null) ok = false
                    null
                }
            val ssh = readSsh(contributes["ssh"], "contributes.ssh")
                ?: run {
                    if (contributes["ssh"] != null) ok = false
                    null
                }
            val overlay = readOverlay(contributes["overlay"], "contributes.overlay")
                ?: run {
                    if (contributes["overlay"] != null) ok = false
                    null
                }
            val backup = readBackup(contributes["backup"], "contributes.backup")
                ?: run {
                    if (contributes["backup"] != null) ok = false
                    null
                }
            val modelAccess = readModelAccess(contributes["modelAccess"], "contributes.modelAccess")
                ?: run {
                    if (contributes["modelAccess"] != null) ok = false
                    null
                }
            val providers = readProviders(contributes["providers"], "contributes.providers")
                ?: run { ok = false; emptyList() }
            if (hooks.any { it.event in PluginHookEvents.BACKUP } && backup == null) {
                missing("contributes.backup")
                ok = false
            }
            if (uiEntries.any { it.slot == PluginUiSlots.BACKUP_DATA }) {
                if (backup == null) {
                    missing("contributes.backup")
                    ok = false
                }
                if (hooks.none { it.event == PluginHookEvents.BACKUP_EXPORT_BEFORE }) {
                    missing("contributes.hooks")
                    ok = false
                }
            }
            val languages = readLanguages(contributes["languages"], "contributes.languages")
                ?: run { ok = false; emptyList() }
            val completions = readCompletions(contributes["completions"], "contributes.completions")
                ?: run { ok = false; emptyList() }
            val languageServers =
                readLanguageServers(contributes["languageServers"], "contributes.languageServers")
                    ?: run { ok = false; emptyList() }
            val configPage = readConfigPage(contributes["configPage"], "contributes.configPage")
            val styleTokens = readStyleTokens(contributes["styleTokens"], "contributes.styleTokens")
                ?: run {
                    if (contributes["styleTokens"] != null) ok = false
                    null
                }
            if (ok && skills.isEmpty() && agents.isEmpty() && workspaceTools.isEmpty() && uiEntries.isEmpty() &&
                tools.isEmpty() && hooks.isEmpty() && mcp.isEmpty() && sessionSources.isEmpty() &&
                shizuku == null && ssh == null && overlay == null && backup == null && modelAccess == null &&
                providers.isEmpty() &&
                configPage == null && styleTokens == null && languages.isEmpty() && completions.isEmpty() &&
                languageServers.isEmpty()
            ) {
                invalid("contributes")
                ok = false
            }
            return if (ok) Contributes(
                skills, agents, workspaceTools, uiEntries, tools, hooks, mcp, sessionSources,
                shizuku, ssh, overlay, backup, modelAccess, providers, configPage, styleTokens, languages,
                completions, languageServers
            ) else null
        }

        /**
         * `contributes.languages`：每项声明一份包内 TextMate 语法。
         *
         * 只接受扩展名匹配（`extensions`），文件名匹配与词表补全留到需要时再加；
         * scope 与扩展名在单份清单内必须唯一，否则编辑器按扩展名匹配时会出现歧义。
         */
        private fun readLanguages(raw: JsonElement?, path: String): List<PluginLanguageRef>? {
            if (raw == null) return emptyList()
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.size > MAX_LANGUAGES) return null.also { invalid(path) }
            val result = mutableListOf<PluginLanguageRef>()
            var ok = true
            array.forEachIndexed { index, element ->
                val itemPath = "$path[$index]"
                val item = element as? JsonObject
                if (item == null) {
                    invalid(itemPath)
                    ok = false
                    return@forEachIndexed
                }
                item.keys.filter { it !in LANGUAGE_KEYS }.forEach {
                    err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                    ok = false
                }
                val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
                val name = item["name"]?.let { parseLocalized(it, "$itemPath.name", MAX_NAME) }
                val scopeName = item["scopeName"]?.stringOrNull()?.trim()?.takeIf { SCOPE_NAME.matches(it) }
                val grammar = item["grammar"]?.stringOrNull()?.trim()?.takeIf {
                    isSafeRelativePath(it) && it.endsWith(".json", ignoreCase = true)
                }
                val extensions = readExtensions(item["extensions"], "$itemPath.extensions", allowEmpty = true)
                val filenames = readFilenames(item["filenames"], "$itemPath.filenames")
                if (id == null) { invalid("$itemPath.id"); ok = false }
                if (name == null) { invalid("$itemPath.name"); ok = false }
                if (scopeName == null) { invalid("$itemPath.scopeName"); ok = false }
                if (grammar == null) { invalid("$itemPath.grammar"); ok = false }
                if (extensions == null) ok = false
                if (filenames == null) ok = false
                if (extensions != null && filenames != null && extensions.isEmpty() && filenames.isEmpty()) {
                    invalid(itemPath)
                    ok = false
                }
                if (id != null && name != null && scopeName != null && grammar != null &&
                    extensions != null && filenames != null
                ) {
                    if (result.any { it.id == id || it.scopeName == scopeName }) {
                        err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                        ok = false
                    } else {
                        result += PluginLanguageRef(id, name, scopeName, grammar, extensions, filenames)
                    }
                }
            }
            return if (ok) result else null
        }

        /**
         * 扩展名列表。[allowEmpty] 为 true 时空数组合法：语法、词表、语言服务允许只用文件名匹配，
         * 「至少一个匹配条件」由调用方另行校验。
         */
        private fun readExtensions(raw: JsonElement?, path: String, allowEmpty: Boolean = false): List<String>? {
            if (raw == null) return emptyList()
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if ((array.isEmpty() && !allowEmpty) || array.size > MAX_EXTENSIONS) {
                return null.also { invalid(path) }
            }
            val result = LinkedHashSet<String>()
            for (element in array) {
                val ext = element.stringOrNull()?.trim()?.removePrefix(".")?.lowercase()
                if (ext == null || !FILE_EXTENSION.matches(ext) || !result.add(ext)) {
                    return null.also { invalid(path) }
                }
            }
            return result.toList()
        }

        /** 精确文件名列表（如 `Dockerfile`）：大小写敏感，不做小写化，每项不含路径分隔符。 */
        private fun readFilenames(raw: JsonElement?, path: String): List<String>? {
            if (raw == null) return emptyList()
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.size > MAX_EXTENSIONS) return null.also { invalid(path) }
            val result = LinkedHashSet<String>()
            for (element in array) {
                val name = element.stringOrNull()?.trim()
                if (name == null || !FILE_NAME.matches(name) || !result.add(name)) {
                    return null.also { invalid(path) }
                }
            }
            return result.toList()
        }

        /**
         * `contributes.completions`：每项指定一份包内 JSON 词表，按扩展名 / 文件名匹配当前文件。
         * 词表不绑定 grammar，插件也可以给内置语言补充候选。
         */
        private fun readCompletions(raw: JsonElement?, path: String): List<PluginCompletionRef>? {
            if (raw == null) return emptyList()
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.size > MAX_COMPLETIONS) return null.also { invalid(path) }
            val result = mutableListOf<PluginCompletionRef>()
            var ok = true
            array.forEachIndexed { index, element ->
                val itemPath = "$path[$index]"
                val item = element as? JsonObject
                if (item == null) {
                    invalid(itemPath)
                    ok = false
                    return@forEachIndexed
                }
                item.keys.filter { it !in COMPLETION_KEYS }.forEach {
                    err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                    ok = false
                }
                val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
                val file = item["file"]?.stringOrNull()?.trim()?.takeIf {
                    isSafeRelativePath(it) && it.endsWith(".json", ignoreCase = true)
                }
                val extensions = readExtensions(item["extensions"], "$itemPath.extensions", allowEmpty = true)
                val filenames = readFilenames(item["filenames"], "$itemPath.filenames")
                if (id == null) { invalid("$itemPath.id"); ok = false }
                if (file == null) { invalid("$itemPath.file"); ok = false }
                if (extensions == null) ok = false
                if (filenames == null) ok = false
                if (extensions != null && filenames != null && extensions.isEmpty() && filenames.isEmpty()) {
                    invalid(itemPath)
                    ok = false
                }
                if (id != null && file != null && extensions != null && filenames != null) {
                    if (result.any { it.id == id }) {
                        err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                        ok = false
                    } else {
                        result += PluginCompletionRef(id, file, extensions, filenames)
                    }
                }
            }
            return if (ok) result else null
        }

        /**
         * `contributes.languageServers`：纯声明式本地 LSP server，不需要 runtime。
         * 命令只接受容器 PATH 中的简单可执行名与不含路径的 argv，避免借清单启动包内文件。
         */
        private fun readLanguageServers(raw: JsonElement?, path: String): List<PluginLanguageServerRef>? {
            if (raw == null) return emptyList()
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.size > MAX_LANGUAGE_SERVERS) return null.also { invalid(path) }
            val result = mutableListOf<PluginLanguageServerRef>()
            var ok = true
            array.forEachIndexed { index, element ->
                val itemPath = "$path[$index]"
                val item = element as? JsonObject
                if (item == null) {
                    invalid(itemPath)
                    ok = false
                    return@forEachIndexed
                }
                item.keys.filter { it !in LANGUAGE_SERVER_KEYS }.forEach {
                    err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                    ok = false
                }
                var valid = true
                val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
                val nameRaw = item["name"]
                val name = if (nameRaw != null) parseLocalized(nameRaw, "$itemPath.name", MAX_NAME) else null
                val languageId = item["languageId"]?.stringOrNull()
                    ?.takeIf { LANGUAGE_SERVER_LANGUAGE_ID.matches(it) }
                val extensions = readExtensions(item["extensions"], "$itemPath.extensions", allowEmpty = true)
                val filenames = readFilenames(item["filenames"], "$itemPath.filenames")
                val command = readLanguageServerCommand(item["command"], "$itemPath.command")
                val initializationOptions = item["initializationOptions"]?.let {
                    readLanguageServerJsonObject(it, "$itemPath.initializationOptions")
                        ?: run { valid = false; null }
                }
                val settingsRaw = item["settings"]
                val settings = if (settingsRaw != null) {
                    readLanguageServerJsonObject(settingsRaw, "$itemPath.settings") ?: run { valid = false; null }
                } else {
                    JsonObject(emptyMap())
                }
                val installRaw = item["install"]
                val install = if (installRaw != null) {
                    readLanguageServerInstallCommand(installRaw, "$itemPath.install") ?: run { valid = false; null }
                } else {
                    null
                }
                if (id == null) { invalid("$itemPath.id"); valid = false }
                if (name == null) { invalid("$itemPath.name"); valid = false }
                if (languageId == null) { invalid("$itemPath.languageId"); valid = false }
                if (extensions == null) valid = false
                if (filenames == null) valid = false
                if (extensions != null && filenames != null && extensions.isEmpty() && filenames.isEmpty()) {
                    invalid(itemPath)
                    valid = false
                }
                if (command == null) valid = false
                if (valid && id != null && name != null && languageId != null &&
                    extensions != null && filenames != null && command != null && settings != null
                ) {
                    if (result.any { it.id == id }) {
                        err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                        ok = false
                    } else {
                        result += PluginLanguageServerRef(
                            id = id,
                            name = name,
                            languageId = languageId,
                            extensions = extensions,
                            filenames = filenames,
                            command = command,
                            initializationOptions = initializationOptions,
                            settings = settings,
                            install = install
                        )
                    }
                } else {
                    ok = false
                }
            }
            return if (ok) result else null
        }

        /**
         * 首个命令项必须是 PATH 中的简单命令名；其余 argv 不含控制符、路径分隔符或 `..`，
         * 因此插件不能借命令参数引用包内或宿主文件。
         */
        private fun readLanguageServerCommand(raw: JsonElement?, path: String): List<String>? {
            if (raw == null) {
                err(PluginErrorCode.FIELD_MISSING, path)
                return null
            }
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.isEmpty() || array.size > MAX_LANGUAGE_SERVER_COMMAND_PARTS) {
                return null.also { invalid(path) }
            }
            val parts = mutableListOf<String>()
            array.forEachIndexed { index, element ->
                val part = element.stringOrNull() ?: return null.also { invalid("$path[$index]") }
                if (index == 0) {
                    if (!LANGUAGE_SERVER_COMMAND.matches(part)) return null.also { invalid("$path[$index]") }
                } else {
                    val hasPath = part.isEmpty() || part.length > MAX_LANGUAGE_SERVER_COMMAND_CHARS ||
                        part.any { it == '/' || it == '\\' || it.isISOControl() } || part.contains("..")
                    if (hasPath) return null.also { invalid("$path[$index]") }
                }
                parts += part
            }
            return parts
        }

        /** 可选安装命令：首项必须是受限的包管理器，参数按 argv 保存、由宿主逐项引用后执行。 */
        private fun readLanguageServerInstallCommand(raw: JsonElement?, path: String): List<String>? {
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.isEmpty() || array.size > MAX_LANGUAGE_SERVER_COMMAND_PARTS) {
                return null.also { invalid(path) }
            }
            val parts = mutableListOf<String>()
            array.forEachIndexed { index, element ->
                val part = element.stringOrNull() ?: return null.also { invalid("$path[$index]") }
                if (index == 0) {
                    if (part !in LANGUAGE_SERVER_INSTALLERS) return null.also { invalid("$path[$index]") }
                } else {
                    val invalidArg = part.isEmpty() ||
                        part.length > MAX_LANGUAGE_SERVER_COMMAND_CHARS ||
                        part.any { it.isISOControl() } ||
                        part.contains("..")
                    if (invalidArg) return null.also { invalid("$path[$index]") }
                }
                parts += part
            }
            return parts
        }

        /** 初始化参数与 settings 只接受 JSON 对象，并限制序列化后的 UTF-8 字节数。 */
        private fun readLanguageServerJsonObject(raw: JsonElement, path: String): JsonObject? {
            val obj = raw as? JsonObject ?: return null.also { invalid(path) }
            val bytes = obj.toString().toByteArray(Charsets.UTF_8).size
            if (bytes > MAX_LANGUAGE_SERVER_JSON_BYTES) return null.also { invalid(path) }
            return obj
        }

        /** `when` 仅允许编辑器选区菜单使用；扩展名 / 文件名至少一个。 */
        private fun readUiEntryWhen(raw: JsonElement?, path: String): PluginUiEntryWhenRef? {
            if (raw == null) return null
            val obj = raw as? JsonObject ?: return null.also { invalid(path) }
            obj.keys.filter { it !in UI_ENTRY_WHEN_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
            }
            val extensions = readExtensions(obj["extensions"], "$path.extensions", allowEmpty = true) ?: return null
            val filenames = readFilenames(obj["filenames"], "$path.filenames") ?: return null
            if (extensions.isEmpty() && filenames.isEmpty()) return null.also { invalid(path) }
            return PluginUiEntryWhenRef(extensions, filenames)
        }

        private fun readConfigPage(raw: JsonElement?, path: String): String? {
            if (raw == null) return null
            val value = raw.stringOrNull() ?: return null.also { invalid(path) }
            if (value.isBlank() || !isSafeRelativePath(value)) return null.also { invalid(path) }
            val lower = value.lowercase()
            if (!lower.endsWith(".html") && !lower.endsWith(".htm")) return null.also { invalid(path) }
            return value
        }

        /** 缺省视为空列表；每项必须有合法局部 ID、标题、JSON Schema 文件与 handler 名。 */
        private fun readTools(raw: JsonElement?, path: String): List<PluginToolRef>? {
            if (raw == null) return emptyList()
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.size > MAX_IDS_PER_TYPE) return null.also { invalid(path) }
            val result = mutableListOf<PluginToolRef>()
            array.forEachIndexed { index, element ->
                val itemPath = "$path[$index]"
                val item = element as? JsonObject
                if (item == null) {
                    invalid(itemPath)
                    return@forEachIndexed
                }
                item.keys.filter { it !in TOOL_KEYS }.forEach {
                    err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                }
                val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
                val titleRaw = item["title"]
                val title = if (titleRaw != null) parseLocalized(titleRaw, "$itemPath.title", MAX_NAME) else null
                val descRaw = item["description"]
                val description = if (descRaw != null) {
                    parseLocalized(descRaw, "$itemPath.description", MAX_DESCRIPTION)
                } else {
                    LocalizedText.single("")
                }
                val inputSchema = item["inputSchema"]?.stringOrNull()
                val handler = item["handler"]?.stringOrNull()?.trim()
                var valid = true
                if (id == null) { invalid("$itemPath.id"); valid = false }
                if (title == null) { invalid("$itemPath.title"); valid = false }
                if (inputSchema == null || !isSafeRelativePath(inputSchema) || !inputSchema.endsWith(".json", ignoreCase = true)) {
                    invalid("$itemPath.inputSchema")
                    valid = false
                }
                if (handler == null || !HANDLER_NAME.matches(handler)) {
                    invalid("$itemPath.handler")
                    valid = false
                }
                if (description == null) {
                    invalid("$itemPath.description")
                    valid = false
                }
                if (valid && id != null && title != null && inputSchema != null && handler != null && description != null) {
                    if (result.any { it.id == id }) {
                        err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                    } else {
                        result += PluginToolRef(
                            id = id,
                            title = title,
                            description = description,
                            inputSchema = inputSchema,
                            handler = handler
                        )
                    }
                }
            }
            return result
        }

        /** 缺省视为空列表；每项声明一个外部会话源与五个可选 handler。 */
        private fun readSessionSources(raw: JsonElement?, path: String): List<PluginSessionSourceRef>? {
            if (raw == null) return emptyList()
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.size > MAX_IDS_PER_TYPE) return null.also { invalid(path) }
            val result = mutableListOf<PluginSessionSourceRef>()
            var ok = true
            array.forEachIndexed { index, element ->
                val itemPath = "$path[$index]"
                val item = element as? JsonObject
                if (item == null) {
                    invalid(itemPath)
                    ok = false
                    return@forEachIndexed
                }
                item.keys.filter { it !in SESSION_SOURCE_KEYS }.forEach {
                    err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                    ok = false
                }
                val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
                val title = item["title"]?.let { parseLocalized(it, "$itemPath.title", MAX_NAME) }
                val handlersObj = item["handlers"] as? JsonObject
                if (handlersObj == null) {
                    invalid("$itemPath.handlers")
                    ok = false
                } else {
                    handlersObj.keys.filter { it !in SESSION_SOURCE_HANDLER_KEYS }.forEach {
                        err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.handlers.$it")
                        ok = false
                    }
                }
                val listSessions = handlersObj?.get("listSessions")?.stringOrNull()
                    ?.takeIf { HANDLER_NAME.matches(it) }
                val readSession = handlersObj?.get("readSession")?.stringOrNull()
                    ?.takeIf { HANDLER_NAME.matches(it) }
                val sendMessage = handlersObj?.get("sendMessage")?.stringOrNull()
                    ?.takeIf { HANDLER_NAME.matches(it) }
                val interruptSession = handlersObj?.get("interruptSession")?.stringOrNull()
                    ?.takeIf { HANDLER_NAME.matches(it) }
                val createSession = handlersObj?.get("createSession")?.stringOrNull()
                    ?.takeIf { HANDLER_NAME.matches(it) }
                val refresh = handlersObj?.get("refresh")?.stringOrNull()
                    ?.takeIf { HANDLER_NAME.matches(it) }
                if (id == null) { invalid("$itemPath.id"); ok = false }
                if (title == null) { invalid("$itemPath.title"); ok = false }
                if (listSessions == null) { invalid("$itemPath.handlers.listSessions"); ok = false }
                if (readSession == null) { invalid("$itemPath.handlers.readSession"); ok = false }
                if (id != null && title != null && listSessions != null && readSession != null) {
                    if (result.any { it.id == id }) {
                        err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                        ok = false
                    } else {
                        result += PluginSessionSourceRef(
                            id = id,
                            title = title,
                            handlers = PluginSessionSourceHandlersRef(
                                listSessions = listSessions,
                                readSession = readSession,
                                sendMessage = sendMessage,
                                interruptSession = interruptSession,
                                createSession = createSession,
                                refresh = refresh
                            )
                        )
                    }
                }
            }
            return if (ok) result else null
        }

        /** 缺省视为空列表；每项只允许 id/event/handler，event 必须在宿主支持的事件表内。 */
        private fun readHooks(raw: JsonElement?, path: String): List<PluginHookRef>? {
            if (raw == null) return emptyList()
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.size > MAX_IDS_PER_TYPE) return null.also { invalid(path) }
            val result = mutableListOf<PluginHookRef>()
            var ok = true
            array.forEachIndexed { index, element ->
                val itemPath = "$path[$index]"
                val item = element as? JsonObject
                if (item == null) {
                    invalid(itemPath)
                    ok = false
                    return@forEachIndexed
                }
                item.keys.filter { it !in HOOK_KEYS }.forEach {
                    err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                    ok = false
                }
                val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
                val event = item["event"]?.stringOrNull()?.takeIf { it in PluginHookEvents.ALL }
                val handler = item["handler"]?.stringOrNull()?.trim()?.takeIf { HANDLER_NAME.matches(it) }
                val mode = when (val raw = item["mode"]) {
                    null -> PluginHookModes.OBSERVE
                    else -> raw.stringOrNull()?.takeIf { it in PluginHookModes.ALL } ?: run {
                        invalid("$itemPath.mode")
                        ok = false
                        null
                    }
                }
                if (id == null) { invalid("$itemPath.id"); ok = false }
                if (event == null) { invalid("$itemPath.event"); ok = false }
                if (handler == null) { invalid("$itemPath.handler"); ok = false }
                if (event != null && mode != null) {
                    val expectedMode = when (event) {
                        in PluginHookEvents.TRANSFORM -> PluginHookModes.TRANSFORM
                        in PluginHookEvents.REVIEW -> PluginHookModes.REVIEW
                        else -> PluginHookModes.OBSERVE
                    }
                    if (mode != expectedMode) {
                        invalid("$itemPath.mode")
                        ok = false
                    }
                }
                if (id != null && event != null && handler != null && mode != null) {
                    if (result.any { it.id == id }) {
                        err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                        ok = false
                    } else {
                        result += PluginHookRef(id, event, handler, mode)
                    }
                }
            }
            return if (ok) result else null
        }

        /** 缺省表示不使用 Shizuku；声明只需给出用途。 */
        private fun readShizuku(raw: JsonElement?, path: String): PluginShizukuRef? {
            if (raw == null) return null
            val obj = raw as? JsonObject ?: return null.also { invalid(path) }
            obj.keys.filter { it !in SHIZUKU_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
            }
            val purpose = obj["purpose"]?.stringOrNull()?.trim()
            if (purpose.isNullOrEmpty() || purpose.length > MAX_SHIZUKU_PURPOSE) {
                invalid("$path.purpose")
                return null
            }
            return PluginShizukuRef(purpose)
        }

        /** 缺省表示不使用 SSH 桥；声明只需给出用途，展示在使用者授权界面。 */
        private fun readSsh(raw: JsonElement?, path: String): PluginSshRef? {
            if (raw == null) return null
            val obj = raw as? JsonObject ?: return null.also { invalid(path) }
            obj.keys.filter { it !in SSH_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
            }
            val purpose = obj["purpose"]?.stringOrNull()?.trim()
            if (purpose.isNullOrEmpty() || purpose.length > MAX_SSH_PURPOSE) {
                invalid("$path.purpose")
                return null
            }
            return PluginSshRef(purpose)
        }

        /** 缺省表示不接收备份事件；声明只需给出用途，展示在使用者授权界面。 */
        private fun readBackup(raw: JsonElement?, path: String): PluginBackupRef? {
            if (raw == null) return null
            val obj = raw as? JsonObject ?: return null.also { invalid(path) }
            obj.keys.filter { it !in BACKUP_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
            }
            val purpose = obj["purpose"]?.stringOrNull()?.trim()
            if (purpose.isNullOrEmpty() || purpose.length > MAX_BACKUP_PURPOSE) {
                invalid("$path.purpose")
                return null
            }
            return PluginBackupRef(purpose)
        }

        /** 缺省表示不调用使用者供应商；声明只需给出用途，安装预览会展示。 */
        private fun readModelAccess(raw: JsonElement?, path: String): PluginModelAccessRef? {
            if (raw == null) return null
            val obj = raw as? JsonObject ?: return null.also { invalid(path) }
            obj.keys.filter { it !in MODEL_ACCESS_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
            }
            val purpose = obj["purpose"]?.stringOrNull()?.trim()
            if (purpose.isNullOrEmpty() || purpose.length > MAX_MODEL_ACCESS_PURPOSE) {
                invalid("$path.purpose")
                return null
            }
            return PluginModelAccessRef(purpose)
        }

        /**
         * `contributes.providers`：每项声明一条「插件自带网关」的供应商记录。
         *
         * 只允许 OpenAI 兼容格式（与 schema 一致）；地址必须是绝对 http(s) 且不带账号信息，
         * 否则宿主会把请求发到清单控制不了的地方。局部 ID 在单份清单内唯一。
         */
        private fun readProviders(raw: JsonElement?, path: String): List<PluginProviderRef>? {
            if (raw == null) return emptyList()
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.size > MAX_PROVIDERS) return null.also { invalid(path) }
            val result = mutableListOf<PluginProviderRef>()
            var ok = true
            array.forEachIndexed { index, element ->
                val itemPath = "$path[$index]"
                val item = element as? JsonObject
                if (item == null) {
                    invalid(itemPath)
                    ok = false
                    return@forEachIndexed
                }
                item.keys.filter { it !in PROVIDER_KEYS }.forEach {
                    err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                    ok = false
                }
                val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
                val name = item["name"]?.let { parseLocalized(it, "$itemPath.name", MAX_NAME) }
                val description = item["description"]?.let {
                    parseLocalized(it, "$itemPath.description", MAX_DESCRIPTION)
                }
                val format = item["format"]?.stringOrNull()
                val baseUrl = item["baseUrl"]?.stringOrNull()?.trim()
                    ?.takeIf { it.length <= MAX_PROVIDER_BASE_URL && isHttpUrl(it) }
                if (id == null) { invalid("$itemPath.id"); ok = false }
                if (name == null) { invalid("$itemPath.name"); ok = false }
                if (description == null) { invalid("$itemPath.description"); ok = false }
                if (format != PluginProviderFormats.OPENAI) { invalid("$itemPath.format"); ok = false }
                if (baseUrl == null) { invalid("$itemPath.baseUrl"); ok = false }
                if (id != null && result.any { it.id == id }) {
                    err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                    ok = false
                }
                if (id != null && name != null && description != null && baseUrl != null &&
                    format == PluginProviderFormats.OPENAI && result.none { it.id == id }
                ) {
                    result += PluginProviderRef(
                        id = id,
                        name = name,
                        description = description,
                        format = PluginProviderFormats.OPENAI,
                        baseUrl = baseUrl
                    )
                }
            }
            return if (ok) result else null
        }

        /** 绝对 http(s) 且不含账号信息；端口与路径交给插件自行安排。 */
        private fun isHttpUrl(text: String): Boolean {
            val uri = try {
                URI(text)
            } catch (e: URISyntaxException) {
                return false
            }
            return (uri.scheme == "http" || uri.scheme == "https") &&
                !uri.host.isNullOrBlank() && uri.userInfo == null
        }

        private fun readOverlay(raw: JsonElement?, path: String): PluginOverlayRef? {
            if (raw == null) return null
            val obj = raw as? JsonObject ?: return null.also { invalid(path) }
            var ok = true
            obj.keys.filter { it !in OVERLAY_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
                ok = false
            }
            val purpose = obj["purpose"]?.stringOrNull()?.trim()
            if (purpose.isNullOrEmpty() || purpose.length > MAX_OVERLAY_PURPOSE) {
                invalid("$path.purpose")
                ok = false
            }
            val surfaces = mutableListOf<PluginOverlaySurfaceRef>()
            val rawSurfaces = obj["surfaces"]
            if (rawSurfaces != null) {
                val array = rawSurfaces as? JsonArray
                if (array == null) {
                    invalid("$path.surfaces")
                    ok = false
                } else if (array.size > MAX_OVERLAY_SURFACES) {
                    invalid("$path.surfaces")
                    ok = false
                } else {
                    val seen = mutableSetOf<String>()
                    array.forEachIndexed { index, element ->
                        val itemPath = "$path.surfaces[$index]"
                        val item = element as? JsonObject
                        if (item == null) {
                            invalid(itemPath)
                            ok = false
                            return@forEachIndexed
                        }
                        item.keys.filter { it !in OVERLAY_SURFACE_KEYS }.forEach {
                            err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                            ok = false
                        }
                        val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
                        if (id == null || !seen.add(id)) {
                            invalid("$itemPath.id")
                            ok = false
                        }
                        val page = item["page"]?.stringOrNull()?.trim()
                        val isHtml = page != null && (
                            page.endsWith(".html", ignoreCase = true) || page.endsWith(".htm", ignoreCase = true)
                            )
                        if (page == null || !isSafeRelativePath(page) || !isHtml) {
                            invalid("$itemPath.page")
                            ok = false
                        }
                        val widthRaw = item["width"]
                        val width = if (widthRaw == null) {
                            240
                        } else {
                            (widthRaw as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
                                ?: run { invalid("$itemPath.width"); ok = false; 0 }
                        }
                        val heightRaw = item["height"]
                        val height = if (heightRaw == null) {
                            320
                        } else {
                            (heightRaw as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
                                ?: run { invalid("$itemPath.height"); ok = false; 0 }
                        }
                        if (width !in MIN_OVERLAY_EDGE..MAX_OVERLAY_WIDTH ||
                            height !in MIN_OVERLAY_EDGE..MAX_OVERLAY_HEIGHT
                        ) {
                            invalid("$itemPath.size")
                            ok = false
                        }
                        val draggableRaw = item["draggable"]
                        val draggable = if (draggableRaw == null) {
                            true
                        } else {
                            (draggableRaw as? JsonPrimitive)?.booleanOrNull
                                ?: run { invalid("$itemPath.draggable"); ok = false; false }
                        }
                        val snapRaw = item["snap"]
                        val snap = if (snapRaw == null) {
                            PluginOverlaySnap.NONE
                        } else {
                            (snapRaw as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                                ?.takeIf { it in PluginOverlaySnap.ALL }
                                ?: run { invalid("$itemPath.snap"); ok = false; PluginOverlaySnap.NONE }
                        }
                        if (id != null && page != null) {
                            surfaces += PluginOverlaySurfaceRef(id, page, width, height, draggable, snap)
                        }
                    }
                }
            }
            if (surfaces.isEmpty()) {
                invalid("$path.surfaces")
                ok = false
            }
            return if (ok && purpose != null) PluginOverlayRef(purpose, surfaces) else null
        }

        /** 缺省表示不改外观；每个字段独立可选，越界数值与非法颜色均拒绝。 */
        private fun readStyleTokens(raw: JsonElement?, path: String): PluginStyleTokensRef? {
            if (raw == null) return null
            val obj = raw as? JsonObject ?: return null.also { invalid(path) }
            var ok = true
            obj.keys.filter { it !in STYLE_TOKEN_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
                ok = false
            }
            var radius: Int? = null
            var card: Int? = null
            var button: Int? = null
            var field: Int? = null
            var bubble: Int? = null
            var image: Int? = null
            var userOpacity: Int? = null
            var assistantOpacity: Int? = null
            var panelOpacity: Int? = null
            var topBarOpacity: Int? = null
            var drawerOpacity: Int? = null
            var bubbleUser: String? = null
            var bubbleUserText: String? = null
            var topBar: String? = null
            var topBarText: String? = null
            var drawer: String? = null
            var drawerText: String? = null
            var icon: String? = null
            var inputMinHeight: Int? = null
            var inputShadow: Int? = null
            for ((key, element) in obj) {
                val fieldPath = "$path.$key"
                when {
                    key in STYLE_TOKEN_RANGES -> {
                        val value = (element as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
                        if (value == null || value !in STYLE_TOKEN_RANGES.getValue(key)) {
                            invalid(fieldPath)
                            ok = false
                        } else {
                            when (key) {
                                "chatInputRadius" -> radius = value
                                "cardRadius" -> card = value
                                "buttonRadius" -> button = value
                                "fieldRadius" -> field = value
                                "bubbleRadius" -> bubble = value
                                "imageRadius" -> image = value
                                "userBubbleOpacity" -> userOpacity = value
                                "assistantBubbleOpacity" -> assistantOpacity = value
                                "chatPanelOpacity" -> panelOpacity = value
                                "topBarOpacity" -> topBarOpacity = value
                                "drawerOpacity" -> drawerOpacity = value
                                "chatInputMinHeight" -> inputMinHeight = value
                                "chatInputShadow" -> inputShadow = value
                            }
                        }
                    }
                    key in STYLE_TOKEN_COLOR_KEYS -> {
                        val value = element.stringOrNull()?.trim()
                        if (value.isNullOrEmpty() || !PluginStyleColorTokens.isValidColor(value)) {
                            invalid(fieldPath)
                            ok = false
                        } else {
                            when (key) {
                                "bubbleUserColor" -> bubbleUser = value
                                "bubbleUserTextColor" -> bubbleUserText = value
                                "topBarColor" -> topBar = value
                                "topBarTextColor" -> topBarText = value
                                "drawerColor" -> drawer = value
                                "drawerTextColor" -> drawerText = value
                                "iconColor" -> icon = value
                            }
                        }
                    }
                }
            }
            return if (ok) PluginStyleTokensRef(
                chatInputRadius = radius,
                cardRadius = card,
                buttonRadius = button,
                fieldRadius = field,
                bubbleRadius = bubble,
                imageRadius = image,
                userBubbleOpacity = userOpacity,
                assistantBubbleOpacity = assistantOpacity,
                chatPanelOpacity = panelOpacity,
                topBarOpacity = topBarOpacity,
                drawerOpacity = drawerOpacity,
                bubbleUserColor = bubbleUser,
                bubbleUserTextColor = bubbleUserText,
                topBarColor = topBar,
                topBarTextColor = topBarText,
                drawerColor = drawer,
                drawerTextColor = drawerText,
                iconColor = icon,
                chatInputMinHeight = inputMinHeight,
                chatInputShadow = inputShadow
            ) else null
        }

        private fun readWorkspaceTools(raw: JsonElement?, path: String): List<PluginWorkspaceToolRef>? {
            if (raw == null) return emptyList()
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.size > MAX_IDS_PER_TYPE) return null.also { invalid(path) }
            val result = mutableListOf<PluginWorkspaceToolRef>()
            var ok = true
            array.forEachIndexed { index, element ->
                val itemPath = "$path[$index]"
                val item = element as? JsonObject
                if (item == null) {
                    invalid(itemPath)
                    ok = false
                    return@forEachIndexed
                }
                item.keys.filter { it !in WORKSPACE_TOOL_KEYS }.forEach {
                    err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                    ok = false
                }
                val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
                val titleRaw = item["title"]
                val title = if (titleRaw != null) parseLocalized(titleRaw, "$itemPath.title", MAX_NAME) else null
                val descRaw = item["description"]
                val description = if (descRaw != null) parseLocalized(descRaw, "$itemPath.description", MAX_DESCRIPTION) ?: LocalizedText.single("") else LocalizedText.single("")
                var icon = "play"
                val iconRaw = item["icon"]
                if (iconRaw != null) {
                    val text = readWorkspaceToolLabel(iconRaw, "$itemPath.icon", MAX_WORKSPACE_TOOL_ICON)
                    if (text == null) {
                        ok = false
                    } else {
                        icon = text
                    }
                }
                var category = "通用"
                val categoryRaw = item["category"]
                if (categoryRaw != null) {
                    val text = readWorkspaceToolLabel(categoryRaw, "$itemPath.category", MAX_WORKSPACE_TOOL_CATEGORY)
                    if (text == null) {
                        ok = false
                    } else {
                        category = text
                    }
                }
                val pageFile = item["pageFile"]?.stringOrNull()
                val isHtmlPage = pageFile != null && (
                    pageFile.endsWith(".html", ignoreCase = true) ||
                        pageFile.endsWith(".htm", ignoreCase = true)
                    )
                if (id == null) { invalid("$itemPath.id"); ok = false }
                if (title == null) { invalid("$itemPath.title"); ok = false }
                if (pageFile == null || !isSafeRelativePath(pageFile) || !isHtmlPage) {
                    invalid("$itemPath.pageFile")
                    ok = false
                }
                if (id != null && title != null && pageFile != null && ok) {
                    if (result.any { it.id == id }) {
                        err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                        ok = false
                    } else {
                        result += PluginWorkspaceToolRef(
                            id = id,
                            title = title,
                            description = description,
                            icon = icon,
                            category = category,
                            pageFile = pageFile
                        )
                    }
                }
            }
            return if (ok) result else null
        }

        /** workspaceTools 的 icon/category 是短标签：非空、有长度上限、不含控制字符。 */
        private fun readWorkspaceToolLabel(raw: JsonElement, path: String, maxLength: Int): String? {
            val text = raw.stringOrNull()?.trim()
            if (text.isNullOrEmpty() || text.length > maxLength || hasControlChars(text)) {
                invalid(path)
                return null
            }
            return text
        }

        /** 缺省视为空列表；每项必须有局部 ID、标题、已知槽位，以及 page / handler 二者之一。 */
        private fun readUiEntries(raw: JsonElement?, path: String): List<PluginUiEntryRef>? {
            if (raw == null) return emptyList()
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.size > MAX_IDS_PER_TYPE) return null.also { invalid(path) }
            val result = mutableListOf<PluginUiEntryRef>()
            var ok = true
            array.forEachIndexed { index, element ->
                val itemPath = "$path[$index]"
                val item = element as? JsonObject
                if (item == null) {
                    invalid(itemPath)
                    ok = false
                    return@forEachIndexed
                }
                item.keys.filter { it !in UI_ENTRY_KEYS }.forEach {
                    err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                    ok = false
                }
                val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
                val titleRaw = item["title"]
                val title = if (titleRaw != null) parseLocalized(titleRaw, "$itemPath.title", MAX_NAME) else null
                val slot = item["slot"]?.stringOrNull()?.takeIf { it in PluginUiSlots.ALL }
                val page = item["page"]?.stringOrNull()
                val handlerRaw = item["handler"]?.stringOrNull()
                val handler = handlerRaw?.trim()?.takeIf { HANDLER_NAME.matches(it) }
                val confirmRaw = item["confirm"]
                val confirm = if (confirmRaw != null) (confirmRaw as? JsonPrimitive)?.booleanOrNull else false
                val icon = item["icon"]?.stringOrNull()?.trim() ?: "book"
                val picker = readPickerOptions(item["picker"], "$itemPath.picker")
                val presentationRaw = item["presentation"]?.stringOrNull()?.trim()
                val presentation = presentationRaw?.takeIf { it == PluginPage.PRESENTATION_SHEET }
                if (presentationRaw != null &&
                    presentationRaw != PluginPage.PRESENTATION_FULLSCREEN &&
                    presentationRaw != PluginPage.PRESENTATION_SHEET
                ) {
                    invalid("$itemPath.presentation")
                    ok = false
                }
                val sheet = readSheetHeight(item["sheet"], "$itemPath.sheet", presentation)
                val whenFilter = readUiEntryWhen(item["when"], "$itemPath.when")
                if (item["when"] != null && whenFilter == null) ok = false
                if (id == null) { invalid("$itemPath.id"); ok = false }
                if (title == null) { invalid("$itemPath.title"); ok = false }
                if (slot == null) { invalid("$itemPath.slot"); ok = false }
                if (page != null && (!isSafeRelativePath(page) ||
                        !(page.endsWith(".html", ignoreCase = true) || page.endsWith(".htm", ignoreCase = true)))
                ) {
                    invalid("$itemPath.page")
                    ok = false
                }
                if (handlerRaw != null && handler == null) { invalid("$itemPath.handler"); ok = false }
                if (confirmRaw != null && confirm == null) { invalid("$itemPath.confirm"); ok = false }
                if (slot != null) {
                    if (slot in PluginUiSlots.DATA_ONLY) {
                        // 数据选项由宿主渲染开关，不接受页面、动作或确认框。
                        if (page != null) { invalid("$itemPath.page"); ok = false }
                        if (handlerRaw != null) { invalid("$itemPath.handler"); ok = false }
                        if (confirmRaw != null) { invalid("$itemPath.confirm"); ok = false }
                        if (result.count { it.slot == slot } >= 1) { invalid("$itemPath.slot"); ok = false }
                    } else {
                        val kinds = listOfNotNull(page, handler)
                        if (kinds.size != 1) { invalid(itemPath); ok = false }
                        if (confirm == true && handler == null) { invalid("$itemPath.confirm"); ok = false }
                        if (slot in PluginUiSlots.ACTION_ONLY && page != null) {
                            invalid("$itemPath.page")
                            ok = false
                        }
                        if (PluginUiSlots.isSettingsSlot(slot) && handler != null) {
                            invalid("$itemPath.slot")
                            ok = false
                        }
                        if (result.count { it.slot == slot } >= PluginUiSlots.MAX_ENTRIES_PER_PLUGIN) {
                            invalid("$itemPath.slot")
                            ok = false
                        }
                    }
                }
                if (icon.isEmpty() || icon.length > 32) {
                    invalid("$itemPath.icon")
                    ok = false
                }
                if (presentation == PluginPage.PRESENTATION_SHEET) {
                    if (page == null) { invalid("$itemPath.presentation"); ok = false }
                }
                if (item["sheet"] != null && presentation != PluginPage.PRESENTATION_SHEET) {
                    invalid("$itemPath.sheet")
                    ok = false
                }
                if (whenFilter != null && slot != PluginUiSlots.EDITOR_SELECTION_MENU) {
                    invalid("$itemPath.when")
                    ok = false
                }
                if (ok && id != null && title != null && slot != null) {
                    if (result.any { it.id == id }) {
                        err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                        ok = false
                    } else {
                        result += PluginUiEntryRef(
                            id = id,
                            slot = slot,
                            title = title,
                            page = page,
                            handler = handler,
                            confirm = confirm == true,
                            icon = icon,
                            picker = picker,
                            presentation = presentation,
                            sheet = sheet,
                            whenFilter = whenFilter
                        )
                    }
                }
            }
            return if (ok) result else null
        }

        /** 解析入口静态选择器选项 `picker.items`；非法项跳过并记错误。 */
        private fun readPickerOptions(raw: JsonElement?, path: String): List<PluginPickerOptionRef> {
            if (raw == null) return emptyList()
            val obj = raw as? JsonObject ?: run { invalid(path); return emptyList() }
            val items = obj["items"] as? JsonArray ?: run { invalid("$path.items"); return emptyList() }
            if (items.size > MAX_PICKER_OPTIONS) { invalid("$path.items"); return emptyList() }
            val result = mutableListOf<PluginPickerOptionRef>()
            val seen = mutableSetOf<String>()
            items.forEachIndexed { i, element ->
                val itemPath = "$path.items[$i]"
                val item = element as? JsonObject
                if (item == null) { invalid(itemPath); return@forEachIndexed }
                val id = item["id"]?.stringOrNull()?.trim().orEmpty()
                val label = item["label"]?.stringOrNull()?.trim().orEmpty()
                val description = item["description"]?.stringOrNull()?.trim().orEmpty()
                val valid = id.isNotEmpty() && id.length <= 100 && label.isNotEmpty() &&
                    label.length <= 200 && description.length <= 500 && seen.add(id)
                if (!valid) { invalid(itemPath); return@forEachIndexed }
                result += PluginPickerOptionRef(id, label, description)
            }
            return result
        }

        /**
         * 解析抽屉高度配置；仅 `presentation: "sheet"` 的入口允许携带。
         * 清单形状：`"sheet": { "height": { "mode", "initial", "max" } }`。
         */
        private fun readSheetHeight(
            raw: JsonElement?,
            path: String,
            presentation: String?
        ): PluginSheetHeightRef? {
            if (raw == null) {
                return if (presentation == PluginPage.PRESENTATION_SHEET) PluginSheetHeightRef() else null
            }
            val sheetObj = raw as? JsonObject ?: run { invalid(path); return null }
            val heightEl = sheetObj["height"]
            if (heightEl == null) {
                return if (presentation == PluginPage.PRESENTATION_SHEET) PluginSheetHeightRef() else null
            }
            val heightObj = heightEl as? JsonObject ?: run { invalid("$path.height"); return null }
            val modeRaw = heightObj["mode"]?.stringOrNull()?.trim()
            val mode = when (modeRaw) {
                null, PluginSheetHeight.SHEET_MODE_CONTENT -> PluginSheetHeight.SHEET_MODE_CONTENT
                PluginSheetHeight.SHEET_MODE_FIXED -> PluginSheetHeight.SHEET_MODE_FIXED
                else -> { invalid("$path.height.mode"); PluginSheetHeight.SHEET_MODE_CONTENT }
            }
            val initial = readSheetRatio(
                heightObj["initial"], "$path.height.initial", PluginSheetHeight.DEFAULT_INITIAL
            )
            val max = readSheetRatio(
                heightObj["max"], "$path.height.max", PluginSheetHeight.DEFAULT_MAX
            ).coerceAtLeast(initial)
            return PluginSheetHeightRef(mode = mode, initial = initial, max = max)
        }

        private fun readSheetRatio(raw: JsonElement?, path: String, fallback: Float): Float {
            if (raw == null) return fallback
            val value = (raw as? JsonPrimitive)?.content?.toFloatOrNull()
                ?: run { invalid(path); return fallback }
            if (value.isNaN() || value < 0.1f || value > 1f) { invalid(path); return fallback }
            return value
        }

        /** 缺省视为空列表；存在但格式不合法返回 null。 */
        private fun readContributionList(
            raw: JsonElement?,
            path: String,
            extension: String = ".md"
        ): List<PluginContributionRef>? {
            if (raw == null) return emptyList()
            val array = raw as? JsonArray ?: return null.also { invalid(path) }
            if (array.size > MAX_IDS_PER_TYPE) return null.also { invalid(path) }
            val result = mutableListOf<PluginContributionRef>()
            var ok = true
            array.forEachIndexed { index, element ->
                val itemPath = "$path[$index]"
                val item = element as? JsonObject
                if (item == null) {
                    invalid(itemPath)
                    ok = false
                    return@forEachIndexed
                }
                item.keys.filter { it !in CONTRIBUTION_KEYS }.forEach {
                    err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                    ok = false
                }
                val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
                val file = item["file"]?.stringOrNull()
                if (id == null) { invalid("$itemPath.id"); ok = false }
                if (file == null || !isSafeRelativePath(file) || !file.endsWith(extension, ignoreCase = true)) {
                    invalid("$itemPath.file")
                    ok = false
                }
                if (id != null && file != null && ok) {
                    if (result.any { it.id == id }) {
                        err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                        ok = false
                    } else {
                        result += PluginContributionRef(id, file)
                    }
                }
            }
            return if (ok) result else null
        }

    }
}
