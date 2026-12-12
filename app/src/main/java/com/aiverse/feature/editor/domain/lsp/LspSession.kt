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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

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
    private val uri: String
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
        // server → client 请求：一律回 null，别让它卡在等回应上。
        if (idElement != null) {
            send(
                buildJsonObject {
                    put("jsonrpc", "2.0")
                    put("id", idElement)
                    put("result", JsonObject(emptyMap()))
                }
            )
        }
        // 通知（发布诊断等）本轮不消费。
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

    fun didChange(text: String) {
        if (!ready || closed) return
        version++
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
                        put("contentChanges", JsonArray(listOf(buildJsonObject { put("text", text) })))
                    }
                }
            )
        }.onFailure { FileLogger.w(TAG, "同步文档失败: $serverId", it) }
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

    fun close() {
        if (closed) return
        closed = true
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
                uri = uri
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
            session.ready = true
            return session
        }

        private fun toFileUri(path: String): String {
            val normalized = path.replace('\\', '/')
            val encoded = normalized.replace(" ", "%20").replace("#", "%23").replace("?", "%3F")
            return if (encoded.startsWith("/")) "file://$encoded" else "file:///$encoded"
        }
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
                    putJsonObject("synchronization") { put("didSave", false) }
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

private const val HANDSHAKE_TIMEOUT_MS = 8_000L
private const val MAX_FRAME_BYTES = 8 * 1024 * 1024
private const val MAX_HEADER_CHARS = 256
