package com.aiverse.feature.editor.domain.lsp

import com.aiverse.core.util.FileLogger
import com.aiverse.feature.agent.domain.container.LinuxContainerEngine
import com.aiverse.feature.plugins.domain.newmodel.PluginLanguageServer
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** 一次长按查询的结果：悬停说明 + 可跳转的定义位置。 */
data class LspInspect(
    val line: Int,
    val column: Int,
    val hover: String?,
    val definitions: List<LspLocation>
)

/** 一个定义位置（0 基行列），点击后把光标挪过去。 */
data class LspLocation(val line: Int, val character: Int)

/** 一条诊断（错误 / 警告 / 提示），已转成编辑器文本偏移，供波浪线渲染。 */
data class LspDiagnostic(
    val message: String,
    val severity: Int,
    val startOffset: Int,
    val endOffset: Int
)

/** 一条 LSP 补全候选，已经过长度与换行清洗，可直接塞进编辑器补全列表。 */
data class LspCompletion(
    val label: String,
    val detail: String?,
    val insertText: String,
    val kind: Int
)

/**
 * 与插件声明的本地语言服务之间的一条会话（一个文件一条）。
 *
 * 进程由 [LinuxContainerEngine.startStdioProcess] 在容器内拉起，stdin/stdout 走 JSON-RPC：
 * 这里只做「初始化 → 打开文档 → 变更同步 → 补全」四件事，诊断、跳转、重命名等能力留给后续。
 *
 * 设计上的几条硬规则：
 * - 所有读写都在后台线程，调用方线程不会因为 server 卡住而被拖死；补全带超时，超时就当没有候选。
 * - server 发来的客户端请求统一回 null，避免它因为等不到回应而停摆。
 * - 进程异常退出只让这条会话失效，编辑器退回词表补全，不影响打开与保存文件。
 * - 退出时先发 shutdown/exit，再宽限一小会儿才强杀，避免容器里留僵尸进程。
 */
class LspSession private constructor(
    val serverId: String,
    private val process: Process,
    private val input: BufferedInputStream,
    private val output: OutputStream,
    private val uri: String,
    private val settings: JsonObject
) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val pending = ConcurrentHashMap<Long, CompletableDeferred<JsonObject>>()
    private var nextId = 1L
    private val writeLock = Any()

    @Volatile
    private var closed = false

    @Volatile
    var ready = false
        private set

    private var version = 1

    /** 最近一次同步给 server 的正文，用于算增量区间与把诊断位置换算成文本偏移。 */
    private var lastText: String = ""

    /** server 是否声明了 diagnosticProvider：声明了才值得主动拉取。 */
    @Volatile
    private var supportsPullDiagnostics = false
    private var supportsHover = false
    private var supportsDefinition = false
    private var supportsCompletion = false

    /** 悬停说明是否可用；服务端没声明时界面上不必再问。 */
    val canHover: Boolean get() = ready && supportsHover

    /** 跳转定义是否可用。 */
    val canDefinition: Boolean get() = ready && supportsDefinition

    /** 补全是否可用。 */
    val canComplete: Boolean get() = ready && supportsCompletion

    /** 诊断回调：server 推送新结果时在读取线程调用，调用方自行切线程。 */
    var diagnosticsListener: ((List<LspDiagnostic>) -> Unit)? = null

    private val readerThread = Thread({ readLoop() }, "lsp-$serverId").apply { isDaemon = true }

    private fun readLoop() {
        try {
            while (!closed) {
                val body = readFrame(input) ?: break
                val message = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: continue
                dispatch(message)
            }
        } catch (e: IOException) {
            if (!closed) FileLogger.w(TAG, "语言服务读取中断: $serverId", e)
        } finally {
            ready = false
            pending.values.forEach { it.cancel() }
            pending.clear()
        }
    }

    private fun dispatch(message: JsonObject) {
        val idElement = message["id"]
        val method = message["method"]?.jsonPrimitive?.contentOrNull
        if (method == null) {
            // 响应：按 id 唤醒等待方。
            val id = idElement?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: return
            pending.remove(id)?.complete(message)
            return
        }
        // server → client 请求：配置查询按插件 settings 回值，其余一律回空对象，免得它卡住。
        if (idElement != null) {
            val result: JsonElement = when (method) {
                "workspace/configuration" -> configurationResponse(message["params"])
                else -> JsonObject(emptyMap())
            }
            send(
                buildJsonObject {
                    put("jsonrpc", "2.0")
                    put("id", idElement)
                    put("result", result)
                }
            )
            return
        }
        if (method == "textDocument/publishDiagnostics") {
            publishDiagnostics(message["params"] as? JsonObject)
        }
    }

    private fun send(message: JsonObject) {
        val body = message.toString().toByteArray(Charsets.UTF_8)
        synchronized(writeLock) {
            output.write("Content-Length: ${body.size}\r\n\r\n".toByteArray(Charsets.US_ASCII))
            output.write(body)
            output.flush()
        }
    }

    private fun request(method: String, params: JsonObject, timeoutMs: Long): JsonObject? {
        if (!ready && method != "initialize") return null
        val id = synchronized(writeLock) { nextId++ }
        val deferred = CompletableDeferred<JsonObject>()
        pending[id] = deferred
        runCatching {
            send(
                buildJsonObject {
                    put("jsonrpc", "2.0")
                    put("id", id)
                    put("method", method)
                    put("params", params)
                }
            )
        }.onFailure {
            pending.remove(id)
            return null
        }
        // 超时就放弃等待并摘掉挂起项：server 卡住不该把补全线程拖死。
        val result = runCatching {
            kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { deferred.await() } }
        }.getOrNull()
        pending.remove(id)
        return result
    }

    /**
     * 同步文档：只发改动区间，不再每次重发整篇。
     *
     * 前后缀对齐后仍算不出一个合法 range 的情况（极端编辑）直接退化成整篇替换，
     * 协议允许这样，server 也不会因此报错。
     */
    fun didChange(text: String) {
        if (!ready || closed) return
        val old = lastText
        if (old == text) return
        lastText = text
        version++
        val change = incrementalChange(old, text)
        runCatching {
            send(
                buildJsonObject {
                    put("jsonrpc", "2.0")
                    put("method", "textDocument/didChange")
                    putJsonObject("params") {
                        putJsonObject("textDocument") {
                            put("uri", uri)
                            put("version", version)
                        }
                        put("contentChanges", JsonArray(listOf(change)))
                    }
                }
            )
        }.onFailure { FileLogger.w(TAG, "同步文档失败: $serverId", it) }
    }

    /** 保存通知：server 可以据此重跑检查。 */
    /** 悬停说明：长按一个符号时展示 server 给的类型、签名或文档，失败返回 null。 */
    fun hover(line: Int, character: Int): String? {
        if (!ready || closed) return null
        val response = request(
            "textDocument/hover",
            positionParams(line, character),
            HOVER_TIMEOUT_MS
        ) ?: return null
        val result = response["result"] as? JsonObject ?: return null
        val contents = result["contents"] ?: return null
        val text = when (contents) {
            is JsonObject -> contents["value"]?.jsonPrimitive?.contentOrNull
            is JsonPrimitive -> contents.contentOrNull
            is JsonArray -> contents.mapNotNull { element ->
                when (element) {
                    is JsonPrimitive -> element.contentOrNull
                    is JsonObject -> element["value"]?.jsonPrimitive?.contentOrNull
                    else -> null
                }
            }.joinToString("\n")
            else -> null
        }
        return text?.trim()?.take(MAX_HOVER_CHARS)?.takeIf { it.isNotEmpty() }
    }

    /** 定义位置：只取前几个，够用户跳过去就行。 */
    fun definition(line: Int, character: Int): List<LspLocation> {
        if (!ready || closed) return emptyList()
        val response = request(
            "textDocument/definition",
            positionParams(line, character),
            HOVER_TIMEOUT_MS
        ) ?: return emptyList()
        val result = response["result"] ?: return emptyList()
        val items = when (result) {
            is JsonArray -> result
            is JsonObject -> listOf(result)
            else -> return emptyList()
        }
        return items.mapNotNull { element ->
            val target = element as? JsonObject ?: return@mapNotNull null
            // LocationLink 把位置放在 targetRange 里，Location 直接用 range。
            val range = (target["targetSelectionRange"] ?: target["range"]) as? JsonObject ?: return@mapNotNull null
            val start = range["start"] as? JsonObject ?: return@mapNotNull null
            val lineNo = start["line"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return@mapNotNull null
            val characterNo = start["character"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
            LspLocation(lineNo, characterNo)
        }.take(MAX_DEFINITION_ITEMS)
    }

    private fun positionParams(line: Int, character: Int): JsonObject = buildJsonObject {
        putJsonObject("textDocument") { put("uri", uri) }
        putJsonObject("position") {
            put("line", line)
            put("character", character)
        }
    }

    fun didSave(text: String) {
        if (!ready || closed) return
        runCatching {
            send(
                buildJsonObject {
                    put("jsonrpc", "2.0")
                    put("method", "textDocument/didSave")
                    putJsonObject("params") {
                        putJsonObject("textDocument") { put("uri", uri) }
                        put("text", text)
                    }
                }
            )
        }.onFailure { FileLogger.w(TAG, "保存通知失败: $serverId", it) }
    }

    /** 关闭文档：会话销毁前告诉 server，避免它一直挂着这份文档的状态。 */
    fun didClose() {
        if (!ready || closed) return
        runCatching {
            send(
                buildJsonObject {
                    put("jsonrpc", "2.0")
                    put("method", "textDocument/didClose")
                    putJsonObject("params") {
                        putJsonObject("textDocument") { put("uri", uri) }
                    }
                }
            )
        }.onFailure { FileLogger.w(TAG, "关闭文档通知失败: $serverId", it) }
    }

    /** 同步拿补全；超时或 server 不可用返回空表，调用方直接退回词表补全。 */
    fun complete(line: Int, character: Int): List<LspCompletion> {
        if (!ready || closed) return emptyList()
        val params = buildJsonObject {
            putJsonObject("textDocument") { put("uri", uri) }
            putJsonObject("position") {
                put("line", line)
                put("character", character)
            }
            putJsonObject("context") { put("triggerKind", 1) }
        }
        val response = request("textDocument/completion", params, COMPLETION_TIMEOUT_MS) ?: return emptyList()
        val result = response["result"] ?: return emptyList()
        val items = when (result) {
            is JsonArray -> result
            is JsonObject -> result["items"] as? JsonArray ?: return emptyList()
            else -> return emptyList()
        }
        return items.mapNotNull(::parseItem).take(MAX_ITEMS)
    }

    private fun parseItem(element: JsonElement): LspCompletion? {
        val obj = element as? JsonObject ?: return null
        val labelElement = obj["label"] ?: return null
        val label = when (labelElement) {
            is JsonPrimitive -> labelElement.contentOrNull
            is JsonObject -> labelElement["label"]?.jsonPrimitive?.contentOrNull
            else -> null
        }?.trim()?.replace("\n", " ")?.take(MAX_LABEL_CHARS)
        if (label.isNullOrEmpty()) return null
        val insert = obj["insertText"]?.jsonPrimitive?.contentOrNull
            ?: obj["textEdit"]?.let { edit ->
                (edit as? JsonObject)?.get("newText")?.jsonPrimitive?.contentOrNull
            }
        val detail = obj["detail"]?.jsonPrimitive?.contentOrNull?.replace("\n", " ")?.take(MAX_DETAIL_CHARS)
        val kind = obj["kind"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
        return LspCompletion(
            label = label,
            detail = detail?.takeIf { it.isNotBlank() },
            // 没给 insertText 就用标签本身；snippet 占位符一律降级成普通文本。
            insertText = sanitizeInsert(insert ?: label),
            kind = kind
        )
    }

    private fun sanitizeInsert(text: String): String =
        text.replace(SNIPPET_PLACEHOLDER, "")
            .replace("\r", "")
            .take(MAX_INSERT_CHARS)

    // ---- 文档同步与诊断的位置换算 ----

    /** 把新旧两版正文压成一个最小改动 range；算不出合法区间时退回整篇替换。 */
    private fun incrementalChange(old: String, new: String): JsonObject {
        val minLength = minOf(old.length, new.length)
        var prefix = 0
        while (prefix < minLength && old[prefix] == new[prefix]) prefix++
        var suffix = 0
        while (suffix < minLength - prefix &&
            old[old.length - 1 - suffix] == new[new.length - 1 - suffix]
        ) {
            suffix++
        }
        val startOffset = prefix
        val endOffset = old.length - suffix
        val inserted = new.substring(prefix, new.length - suffix)
        if (endOffset < startOffset) return fullChange(new)
        return buildJsonObject {
            putJsonObject("range") {
                put("start", positionJson(old, startOffset))
                put("end", positionJson(old, endOffset))
            }
            put("text", inserted)
        }
    }

    private fun fullChange(text: String): JsonObject = buildJsonObject { put("text", text) }

    private fun positionJson(text: String, offset: Int): JsonObject {
        val (line, character) = positionAt(text, offset)
        return buildJsonObject {
            put("line", line)
            put("character", character)
        }
    }

    /** 文本偏移 → 行列（LSP 的 0 基）。 */
    private fun positionAt(text: String, offset: Int): Pair<Int, Int> {
        val limit = offset.coerceIn(0, text.length)
        var line = 0
        var lineStart = 0
        var index = 0
        while (index < limit) {
            if (text[index] == '\n') {
                line++
                lineStart = index + 1
            }
            index++
        }
        return line to (limit - lineStart)
    }

    /** 行列 → 文本偏移；越界一律夹到正文范围内，诊断位置异常时不至于崩溃。 */
    private fun offsetAt(text: String, line: Int, character: Int): Int {
        var currentLine = 0
        var offset = 0
        while (currentLine < line && offset < text.length) {
            if (text[offset] == '\n') currentLine++
            offset++
        }
        val lineEnd = text.indexOf('\n', offset).let { if (it < 0) text.length else it }
        return (offset + character).coerceIn(offset, lineEnd)
    }

    // ---- 服务端请求与通知 ----

    /** `workspace/configuration`：按插件清单里的 settings 分段回值，未声明的段回 null。 */
    private fun configurationResponse(params: JsonElement?): JsonArray {
        val items = (params as? JsonObject)?.get("items") as? JsonArray ?: return JsonArray(emptyList())
        return JsonArray(
            items.map { item ->
                val section = (item as? JsonObject)?.get("section")?.jsonPrimitive?.contentOrNull
                lookupSection(section)
            }
        )
    }

    private fun lookupSection(section: String?): JsonElement {
        if (section.isNullOrBlank()) return settings
        var current: JsonElement = settings
        for (part in section.split('.')) {
            val obj = current as? JsonObject ?: return JsonNull
            current = obj[part] ?: return JsonNull
        }
        return current
    }

    /** `textDocument/publishDiagnostics`：server 主动推送时更新波浪线。 */
    private fun publishDiagnostics(params: JsonObject?) {
        val listener = diagnosticsListener ?: return
        val list = params?.get("diagnostics") as? JsonArray ?: JsonArray(emptyList())
        runCatching { listener(parseDiagnostics(list)) }
    }

    /** 主动拉一次诊断：server 声明了 diagnosticProvider 才有意义，结果直接替换当前波浪线。 */
    fun pullDiagnostics() {
        if (!ready || closed || !supportsPullDiagnostics) return
        val listener = diagnosticsListener ?: return
        val params = buildJsonObject { putJsonObject("textDocument") { put("uri", uri) } }
        val response = request("textDocument/diagnostic", params, HOVER_TIMEOUT_MS) ?: return
        val result = response["result"] as? JsonObject ?: return
        val items = result["items"] as? JsonArray ?: return
        runCatching { listener(parseDiagnostics(items)) }
    }

    private fun parseDiagnostics(list: JsonArray): List<LspDiagnostic> {
        val text = lastText
        return list.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val message = item["message"]?.jsonPrimitive?.contentOrNull
                ?.replace("\n", " ")
                ?.take(MAX_DIAGNOSTIC_CHARS)
                ?: return@mapNotNull null
            val range = item["range"] as? JsonObject ?: return@mapNotNull null
            val start = (range["start"] as? JsonObject)?.let {
                offsetAt(text, it["line"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                    it["character"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0)
            } ?: return@mapNotNull null
            val end = (range["end"] as? JsonObject)?.let {
                offsetAt(text, it["line"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                    it["character"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0)
            } ?: return@mapNotNull null
            val severity = when (item["severity"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()) {
                1 -> SEVERITY_ERROR
                2 -> SEVERITY_WARNING
                4 -> SEVERITY_HINT
                else -> SEVERITY_INFO
            }
            LspDiagnostic(message, severity, start, end)
        }
    }


    fun close() {
        if (closed) return
        closed = true
        runCatching { didClose() }
        runCatching {
            send(buildJsonObject { put("jsonrpc", "2.0"); put("id", nextId++); put("method", "shutdown") })
            send(buildJsonObject { put("jsonrpc", "2.0"); put("method", "exit") })
            process.waitFor(CLOSE_GRACE_MS, TimeUnit.MILLISECONDS)
        }
        runCatching { process.destroy() }
        runCatching { process.destroyForcibly() }
        pending.values.forEach { it.cancel() }
        pending.clear()
    }

    companion object {
        private const val TAG = "LspSession"
        private const val COMPLETION_TIMEOUT_MS = 1_500L
        private const val CLOSE_GRACE_MS = 300L
        private const val MAX_ITEMS = 200
        private const val MAX_LABEL_CHARS = 120
        private const val MAX_DETAIL_CHARS = 120
        private const val MAX_INSERT_CHARS = 2_000

        private val SNIPPET_PLACEHOLDER = Regex("\\$\\{\\d+(:[^}]*)?}")

        /**
         * 打开一条会话：拉起容器内进程、握手、打开文档。
         *
         * 返回 null 表示这台设备现在跑不了（容器没装 / 命令起不来 / 握手失败），
         * 编辑器照常打开文件，只是没有语义补全。
         */
        fun open(
            engine: LinuxContainerEngine,
            server: PluginLanguageServer,
            filePath: String,
            text: String
        ): LspSession? {
            if (server.command.isEmpty()) return null
            if (!runCatching { engine.isContainerInstalled() }.getOrDefault(false)) {
                FileLogger.w(TAG, "容器未安装，跳过语言服务: ${server.key}")
                return null
            }
            val process = runCatching {
                engine.startStdioProcess(
                    program = server.command.first(),
                    programArgs = server.command.drop(1),
                    projectPath = null
                )
            }.onFailure {
                FileLogger.w(TAG, "语言服务启动失败: ${server.key}", it)
            }.getOrNull() ?: return null
            val uri = toFileUri(filePath)
            val session = LspSession(
                serverId = server.key,
                process = process,
                input = BufferedInputStream(process.inputStream),
                output = process.outputStream,
                uri = uri,
                settings = server.settings
            )
            // stderr 单独吃掉，避免缓冲区写满把 server 卡死。
            Thread({
                runCatching {
                    process.errorStream.bufferedReader().forEachLine {
                        FileLogger.w(TAG, "语言服务日志: ${server.key}: $it")
                    }
                }
            }, "lsp-err-${server.key}").apply { isDaemon = true }.start()
            session.readerThread.start()
            if (!session.handshake(server)) {
                session.close()
                return null
            }
            session.openDocument(server.languageId, text)
            session.lastText = text
            session.ready = true
            return session
        }

        private fun toFileUri(path: String): String {
            val normalized = path.replace('\\', '/')
            val encoded = normalized.replace(" ", "%20").replace("#", "%23").replace("?", "%3F")
            return if (encoded.startsWith("/")) "file://$encoded" else "file:///$encoded"
        }
    }

    /** LSP 能力字段既可能是 true 也可能是配置对象；false、null 或缺失都表示不支持。 */
    private fun JsonObject?.support(name: String): Boolean {
        val value = this?.get(name) ?: return false
        if (value is JsonNull) return false
        // 布尔字面量按值判断；对象（能力配置）一律视为支持。
        return if (value is JsonPrimitive) value.content != "false" else true
    }

    private fun handshake(server: PluginLanguageServer): Boolean {
        val params = buildJsonObject {
            put("processId", JsonPrimitive(android.os.Process.myPid()))
            putJsonObject("clientInfo") {
                put("name", "AiVerse")
                put("version", "1")
            }
            put("rootUri", JsonPrimitive(uri.substringBeforeLast('/', "")))
            putJsonObject("capabilities") {
                putJsonObject("textDocument") {
                    putJsonObject("completion") {
                        putJsonObject("completionItem") {
                            // 接受普通文本；snippet 由客户端降级处理。
                            put("snippetSupport", false)
                        }
                    }
                    putJsonObject("hover") { putJsonObject("contentFormat") { put("markdown", false); put("plaintext", true) } }
                    putJsonObject("definition") { put("linkSupport", true) }
                    putJsonObject("synchronization") { put("didSave", true) }
                    putJsonObject("publishDiagnostics") { put("versionSupport", false) }
                }
                putJsonObject("workspace") { put("workspaceFolders", false) }
            }
            server.initializationOptions?.let { put("initializationOptions", it) }
        }
        val response = request("initialize", params, HANDSHAKE_TIMEOUT_MS) ?: return false
        if (response["error"] != null) {
            FileLogger.w(TAG, "语言服务初始化被拒: ${server.key}")
            return false
        }
        val capabilities = (response["result"] as? JsonObject)?.get("capabilities") as? JsonObject
        supportsPullDiagnostics = capabilities.support("diagnosticProvider")
        supportsHover = capabilities.support("hoverProvider")
        supportsDefinition = capabilities.support("definitionProvider")
        supportsCompletion = capabilities.support("completionProvider")
        runCatching {
            send(buildJsonObject { put("jsonrpc", "2.0"); put("method", "initialized"); put("params", JsonObject(emptyMap())) })
        }.onFailure { return false }
        return true
    }

    private fun openDocument(languageId: String, text: String) {
        runCatching {
            send(
                buildJsonObject {
                    put("jsonrpc", "2.0")
                    put("method", "textDocument/didOpen")
                    putJsonObject("params") {
                        putJsonObject("textDocument") {
                            put("uri", uri)
                            put("languageId", languageId)
                            put("version", 1)
                            put("text", text)
                        }
                    }
                }
            )
        }.onFailure { FileLogger.w(TAG, "打开文档失败: $serverId", it) }
    }

    private fun readFrame(input: InputStream): String? {
        var length = -1
        while (true) {
            val line = readHeaderLine(input) ?: return null
            if (line.isEmpty()) break
            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                length = line.substringAfter(':').trim().toIntOrNull() ?: return null
            }
        }
        if (length <= 0 || length > MAX_FRAME_BYTES) return null
        val buffer = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(buffer, read, length - read)
            if (n < 0) return null
            read += n
        }
        return String(buffer, Charsets.UTF_8)
    }

    private fun readHeaderLine(input: InputStream): String? {
        val builder = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return null
            if (b == '\n'.code) return builder.toString().trimEnd('\r')
            builder.append(b.toChar())
            if (builder.length > MAX_HEADER_CHARS) return null
        }
    }
}

/** 诊断严重级别，与编辑器波浪线取值一致：3 错误、2 警告、1 提示、0 普通信息。 */
private const val SEVERITY_ERROR = 3
private const val SEVERITY_WARNING = 2
private const val SEVERITY_INFO = 1
private const val SEVERITY_HINT = 0
private const val MAX_DIAGNOSTIC_CHARS = 200
private const val HOVER_TIMEOUT_MS = 2_000L
private const val MAX_HOVER_CHARS = 2_000
private const val MAX_DEFINITION_ITEMS = 5
private const val HANDSHAKE_TIMEOUT_MS = 8_000L
private const val MAX_FRAME_BYTES = 8 * 1024 * 1024
private const val MAX_HEADER_CHARS = 256
