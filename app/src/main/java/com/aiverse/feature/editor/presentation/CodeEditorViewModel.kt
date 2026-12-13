package com.aiverse.feature.editor.presentation

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.agent.domain.container.CommandEvent
import com.aiverse.feature.agent.domain.container.LinuxContainerEngine
import com.aiverse.feature.agent.domain.tool.FileVersionRegistry
import com.aiverse.feature.editor.data.EditorSettings
import com.aiverse.feature.editor.data.EditorSettingsRepository
import com.aiverse.feature.editor.domain.EditorCompletions
import com.aiverse.feature.editor.domain.PluginCompletionCatalog
import com.aiverse.feature.editor.domain.PluginLanguageCatalog
import com.aiverse.feature.editor.domain.TextMateSetup
import com.aiverse.feature.editor.domain.lsp.LspDiagnostic
import com.aiverse.feature.editor.domain.lsp.LspInspect
import com.aiverse.feature.editor.domain.lsp.LspSession
import com.aiverse.feature.editor.domain.lsp.LspSessionRef
import com.aiverse.feature.plugins.domain.LspPluginCatalog
import com.aiverse.feature.workspace.domain.FileAccessProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

/** 编辑器页状态。 */
sealed interface EditorUiState {
    data object Loading : EditorUiState
    data class Success(
        val content: String,
        val scopeName: String?,
        /** 内置词表 + 插件补全词表合并后的候选；为空表示该文件没有补全。 */
        val completionWords: List<String> = emptyList(),
        /** 这个文件有插件声明的本地语言服务：语言层需要包一层，等会话就绪后叠加语义补全。 */
        val lspAvailable: Boolean = false,
        /** 同一文件命中多个 server 且从未选过时的候选（显示名即 key），选完即空。 */
        val lspServerOptions: List<String> = emptyList()
    ) : EditorUiState
    data class TooLarge(val sizeBytes: Long) : EditorUiState
    data object Binary : EditorUiState
    data class Error(val detail: String?) : EditorUiState
}

/** 保存结果，一次性事件，经 [CodeEditorViewModel.saveEvents] 下发。 */
sealed interface SaveResult {
    data object Success : SaveResult

    /**
     * 磁盘上的内容在编辑器打开之后被改过（多半是 AI 会话写的），本次保存**未写入**。
     *
     * 携带磁盘当前内容供 UI 展示差异：不直接覆盖，也不直接丢弃用户的编辑，由用户选。
     *
     * @param diskContent 磁盘当前内容（可能是 AI 刚写进去的）
     */
    data class Conflict(val diskContent: String) : SaveResult

    data class Error(val detail: String?) : SaveResult
}

@HiltViewModel
class CodeEditorViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val fileAccess: FileAccessProvider,
    private val editorSettings: EditorSettingsRepository,
    private val versions: FileVersionRegistry,
    private val containerEngine: LinuxContainerEngine
) : ViewModel() {

    /** 当前文档的语言服务会话句柄：语言对象随时读它，会话异步到达也能生效。 */
    val lspSessionRef = LspSessionRef()

    private val _lspDiagnostics = MutableStateFlow<List<LspDiagnostic>>(emptyList())

    /** 语言服务推送的诊断；编辑器据此画波浪线，换文件或会话关闭即清空。 */
    val lspDiagnostics: StateFlow<List<LspDiagnostic>> = _lspDiagnostics.asStateFlow()

    /** 一键安装状态：有值即显示安装弹窗，running 表示命令还在跑。 */
    data class LspInstallState(
        val serverKey: String,
        val serverName: String,
        val command: List<String>,
        val running: Boolean = false,
        val output: String = "",
        val failed: Boolean = false
    )

    private val _lspInstall = MutableStateFlow<LspInstallState?>(null)
    val lspInstall: StateFlow<LspInstallState?> = _lspInstall.asStateFlow()

    private val _lspInspect = MutableStateFlow<LspInspect?>(null)

    /** 长按一个符号后的悬停说明与定义位置；关掉弹窗即清空。 */
    val lspInspect: StateFlow<LspInspect?> = _lspInspect.asStateFlow()

    private var lspChangeJob: Job? = null

    /** 加载代次：异步起的会话回来时据此判断文件是否已经换了。 */
    private val lspGeneration = AtomicInteger(0)

    private val _uiState = MutableStateFlow<EditorUiState>(EditorUiState.Loading)
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val _saveEvents = Channel<SaveResult>(Channel.BUFFERED)
    val saveEvents = _saveEvents.receiveAsFlow()

    /** 是否正在写盘（远程模式下经 SFTP，耗时较长，供 UI 转圈）。 */
    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    val settings: StateFlow<EditorSettings> = editorSettings.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EditorSettings())

    private var loadedPath: String? = null

    /** 加载时磁盘内容的指纹，用于保存前判断「文件是否被 AI/其他会话改过」。 */
    private var loadedFingerprint: String? = null

    /** 重复调用同一路径不会重复读盘，供 Compose 重组时安全调用。 */
    /** 长按查询：悬停说明 + 定义位置，两次请求都在后台线程，拿不到就返回空结果。 */
    fun inspectAt(line: Int, column: Int) {
        val session = lspSessionRef.current ?: return
        // 服务端没声明悬停也不支持跳转时不必发请求，省一次往返。
        if (!session.canHover && !session.canDefinition) return
        viewModelScope.launch(Dispatchers.IO) {
            // 光标列是 1 基，协议是 0 基。
            val character = (column - 1).coerceAtLeast(0)
            val hover = runCatching { session.hover(line, character) }.getOrNull()
            val definitions = runCatching { session.definition(line, character) }.getOrDefault(emptyList())
            if (hover == null && definitions.isEmpty()) return@launch
            _lspInspect.value = LspInspect(line, column, hover, definitions)
        }
    }

    /** 菜单「跳转定义」：只要定义位置，不查悬停说明。 */
    fun definitionAt(line: Int, column: Int) {
        val session = lspSessionRef.current ?: return
        if (!session.canDefinition) return
        viewModelScope.launch(Dispatchers.IO) {
            val character = (column - 1).coerceAtLeast(0)
            val definitions = runCatching { session.definition(line, character) }.getOrDefault(emptyList())
            if (definitions.isEmpty()) return@launch
            _lspInspect.value = LspInspect(line, column, null, definitions)
        }
    }

    /** 用户在候选列表里选定 server：记住这次选择，再用它重开会话。 */
    fun selectLspServer(key: String) {
        val path = loadedPath ?: return
        val server = LspPluginCatalog.serversFor(path).firstOrNull { it.key == key } ?: return
        // 记下「插件版本 + server key」：插件升级后版本对不上，会重新问一次。
        context.getSharedPreferences(LSP_PREFS, 0).edit()
            .putString("server:$path", "${server.pluginVersion}|$key").apply()
        val current = uiState.value as? EditorUiState.Success ?: return
        val text = current.content
        val generation = lspGeneration.incrementAndGet()
        lspSessionRef.detach()
        _lspDiagnostics.value = emptyList()
        _uiState.value = current.copy(lspAvailable = true, lspServerOptions = emptyList())
        viewModelScope.launch(Dispatchers.IO) {
            val session = runCatching {
                LspSession.open(containerEngine, server, path, text)
            }.getOrNull() ?: return@launch
            if (generation != lspGeneration.get()) {
                session.close()
            } else {
                session.diagnosticsListener = { list ->
                    if (generation == lspGeneration.get()) _lspDiagnostics.value = list
                }
                lspSessionRef.attach(session)
                session.pullDiagnostics()
            }
        }
    }

    /** 在容器里执行 install 声明：逐行收集输出，退出码 0 视为成功并重开会话。 */
    fun installLspServer() {
        val state = _lspInstall.value ?: return
        if (state.running) return
        _lspInstall.value = state.copy(running = true, output = "", failed = false)
        viewModelScope.launch(Dispatchers.IO) {
            val command = shellQuote(state.command)
            val builder = StringBuilder()
            runCatching {
                containerEngine.runCommandStream(command, timeoutMs = INSTALL_TIMEOUT_MS).collect { event ->
                    when (event) {
                        is CommandEvent.Line -> {
                            if (builder.length < MAX_INSTALL_OUTPUT_CHARS) {
                                builder.append(event.text).append('\n')
                            }
                        }
                        is CommandEvent.Exit -> {
                            val ok = event.code == 0
                            _lspInstall.value = _lspInstall.value?.copy(
                                running = false,
                                output = builder.toString().trim(),
                                failed = !ok
                            )
                            if (ok) {
                                // 装完立刻用新 server 重开会话，省得用户再点一次。
                                _lspInstall.value = null
                                selectLspServer(state.serverKey)
                            }
                        }
                    }
                }
            }.onFailure { e ->
                FileLogger.w(TAG, "安装语言服务失败: ${state.serverKey}", e)
                _lspInstall.value = _lspInstall.value?.copy(
                    running = false,
                    output = (builder.toString() + '\n' + (e.message ?: "")).trim(),
                    failed = true
                )
            }
        }
    }

    fun dismissLspInstall() {
        if (_lspInstall.value?.running == true) return
        _lspInstall.value = null
    }

    /** argv → 单引号包起来的一条 shell 命令：参数里的特殊字符不会被执行解释。 */
    private fun shellQuote(parts: List<String>): String =
        parts.joinToString(" ") { "'" + it.replace("'", "'\\''") + "'" }

    fun dismissInspect() {
        _lspInspect.value = null
    }

    /**
     * 编辑器内容变化后同步给语言服务：合并 500ms 内的连续输入，避免每敲一个字发一次。
     * 没有会话时什么都不做。
     */
    fun onEditorTextChanged(text: String) {
        if (lspSessionRef.current == null) return
        lspChangeJob?.cancel()
        lspChangeJob = viewModelScope.launch(Dispatchers.IO) {
            delay(LSP_SYNC_DEBOUNCE_MS)
            lspSessionRef.current?.didChange(text)
        }
    }

    override fun onCleared() {
        lspGeneration.incrementAndGet()
        _lspDiagnostics.value = emptyList()
        lspChangeJob?.cancel()
        lspSessionRef.detach()
        super.onCleared()
    }

    fun load(path: String) {
        if (loadedPath == path) return
        loadedPath = path
        // 换文件时先清空基线：否则旧文件的指纹会被拿来跟新文件比，误报冲突。
        loadedFingerprint = null
        _uiState.value = EditorUiState.Loading
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = runCatching {
                if (!fileAccess.exists(path) || !fileAccess.isFile(path)) {
                    return@runCatching EditorUiState.Error(null)
                }
                val size = fileAccess.fileSize(path)
                if (size > MAX_EDITABLE_BYTES) {
                    return@runCatching EditorUiState.TooLarge(size)
                }
                val bytes = fileAccess.readBytes(path)
                if (looksBinary(bytes)) {
                    return@runCatching EditorUiState.Binary
                }
                // 语法包解析放在这里，确保 AndroidView factory 在主线程创建编辑器时 registry 已就绪。
                TextMateSetup.ensureInitialized(context)
                // 换文件先把上一条会话收掉，避免容器里堆进程。
                lspSessionRef.detach()
                _lspDiagnostics.value = emptyList()
                _lspInspect.value = null
                lspChangeJob?.cancel()
                val loadGeneration = lspGeneration.incrementAndGet()
                val lspCandidates = LspPluginCatalog.serversFor(path)
                // 记录形如「1.2.0|publisher.plugin:server」；插件升级后版本不符即视为没选过。
                val savedChoice = context.getSharedPreferences(LSP_PREFS, 0).getString("server:$path", null)
                val chosenVersion = savedChoice?.substringBefore('|')
                val chosenKey = savedChoice?.substringAfter('|')
                val lspServer = lspCandidates.firstOrNull {
                    it.key == chosenKey && it.pluginVersion == chosenVersion
                } ?: lspCandidates.singleOrNull()
                val loadedText = bytes.toString(Charsets.UTF_8)
                // 内置语法优先；宿主没内置的语言（如 Vue）由插件声明的语法补位。
                val scope = TextMateSetup.scopeNameFor(path)
                    ?: PluginLanguageCatalog.scopeFor(path)
                if (scope != null) {
                    // 预热 grammar：某种语法首次构造要编译大量正则，不在这里做就会压到主线程并拖后首次上色。
                    // 不将对象传给 UI：Language 绑编辑器生命周期，editor.release() 会连带销毁它，
                    // 跨重建复用已销毁实例会出问题——此处仅为把编译结果缓进 registry。
                    runCatching { TextMateLanguage.create(scope, false).destroy() }
                }
                EditorUiState.Success(
                    content = loadedText,
                    scopeName = scope,
                    // 没识别出语法就没有补全入口，省掉词表读取。
                    completionWords = if (scope != null) {
                        (EditorCompletions.wordsFor(scope) + PluginCompletionCatalog.wordsFor(path)).distinct()
                    } else {
                        emptyList()
                    },
                    lspAvailable = lspServer != null,
                    // 多个候选且没选过：先不猜，交给界面让用户选一次。
                    lspServerOptions = if (lspServer == null) lspCandidates.map { it.key } else emptyList()
                ).also {
                    // 记下磁盘指纹：保存前据此判断「编辑器打开后文件是否被 AI/其他会话改过」。
                    loadedFingerprint = runCatching { fileAccess.fingerprint(path) }.getOrNull()
                    // 同时登记给并发保护：用户保存后，所有 AI 会话手上的版本都算过期。
                    loadedFingerprint?.let { fp ->
                        versions.recordExternal(fileAccess.toDisplayPath(path), fp)
                    }
                    if (lspServer != null) {
                        // 再开一个协程起会话：握手最长要几秒，不能把首屏卡在这里。
                        // 起不来的话补全只走词表，文件照常打开。
                        viewModelScope.launch(Dispatchers.IO) {
                            val session = runCatching {
                                LspSession.open(
                                    engine = containerEngine,
                                    server = lspServer,
                                    filePath = path,
                                    text = loadedText
                                )
                            }.getOrNull()
                            if (session == null) {
                                // 起不来又声明了安装命令：给出安装入口，让用户自己决定装不装。
                                val install = lspServer.install
                                if (install != null && install.isNotEmpty() &&
                                    loadGeneration == lspGeneration.get()
                                ) {
                                    _lspInstall.value = LspInstallState(
                                        serverKey = lspServer.key,
                                        serverName = lspServer.localId,
                                        command = install
                                    )
                                }
                                return@launch
                            }
                            // 期间用户又换了文件：这条会话已经过时，直接收掉。
                            if (loadGeneration != lspGeneration.get()) {
                                session.close()
                            } else {
                                session.diagnosticsListener = { list ->
                                    if (loadGeneration == lspGeneration.get()) {
                                        _lspDiagnostics.value = list
                                    }
                                }
                                lspSessionRef.attach(session)
                                // 有的 server 只支持拉取诊断：打开后主动要一次。
                                session.pullDiagnostics()
                            }
                        }
                    }
                }
            }.getOrElse { e ->
                FileLogger.w(TAG, "打开文件失败: $path", e)
                EditorUiState.Error(e.message)
            }
        }
    }

    /**
     * 把编辑器当前内容写回文件。写入在 IO 线程进行，结果通过 [saveEvents] 通知，期间 [saving] 置位。
     *
     * 保存前先比对磁盘指纹：若文件在编辑器打开之后被 AI 会话或别的进程改过，**不写入**，
     * 改为下发 [SaveResult.Conflict]，由用户决定覆盖还是放弃自己的编辑。否则用户的保存会
     * 静默抹掉 AI 刚写的改动（反向亦然）。
     */
    fun save(content: String) {
        val path = loadedPath ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _saving.value = true
            try {
                val current = runCatching { fileAccess.fingerprint(path) }.getOrNull()
                if (loadedFingerprint != null && current != null && current != loadedFingerprint) {
                    FileLogger.w(TAG, "保存冲突（磁盘内容已变）: $path")
                    val disk = runCatching { fileAccess.readFile(path) }.getOrNull()
                    _saveEvents.send(SaveResult.Conflict(disk.orEmpty()))
                    return@launch
                }
                _saveEvents.send(writeThrough(path, content))
            } finally {
                _saving.value = false
            }
        }
    }

    /**
     * 无视冲突直接覆盖磁盘（用户在冲突提示里选了「覆盖」）。
     *
     * 这是用户显式确认的覆盖，因此不再比对指纹——但仍走 [fileAccess] 的原子写。
     */
    fun saveForce(content: String) {
        val path = loadedPath ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _saving.value = true
            try {
                _saveEvents.send(writeThrough(path, content))
            } finally {
                _saving.value = false
            }
        }
    }

    /**
     * 放弃编辑器里的修改、重新从磁盘加载（用户在冲突提示里选了「放弃我的修改」）。
     *
     * 复用 [load] 会因 `loadedPath` 未变而直接返回，所以这里先清掉再走加载，
     * 保证拿到的是磁盘最新内容。
     */
    fun reloadFromDisk() {
        val path = loadedPath ?: return
        loadedPath = null
        load(path)
    }

    /** 真正写盘并维护版本基线；成功/失败统一转成 [SaveResult]。 */
    private fun writeThrough(path: String, content: String): SaveResult =
        runCatching { fileAccess.writeFile(path, content) }
            .fold(
                onSuccess = {
                    // 告诉语言服务文件已保存：它可据此重跑检查、更新诊断。
                    lspSessionRef.current?.didSave(content)
                    // 保存后重拉一次：多数 server 拉取模式下不会自己推。
                    lspSessionRef.current?.pullDiagnostics()
                    // 更新基线，否则紧接着的第二次保存会被自己上一次的写入判成冲突。
                    loadedFingerprint = runCatching { fileAccess.fingerprint(path) }.getOrNull()
                    loadedFingerprint?.let { fp ->
                        versions.recordExternal(fileAccess.toDisplayPath(path), fp)
                    }
                    SaveResult.Success
                },
                onFailure = { e ->
                    FileLogger.w(TAG, "保存文件失败: $path", e)
                    SaveResult.Error(e.message)
                }
            )

    private companion object {
        const val TAG = "CodeEditorViewModel"

        /** 全量读入内存，超过该体积拒绝打开以避免 OOM 与长时间卡顿。 */
        const val MAX_EDITABLE_BYTES = 2L * 1024 * 1024

        /** 连续输入的合并窗口：语言服务每 500ms 最多收一次全量文档。 */
        const val LSP_SYNC_DEBOUNCE_MS = 500L

        /** server 选择的本地偏好文件名。 */
        const val LSP_PREFS = "lsp_server_choice"

        /** 安装命令最长执行时间：装个 server 常要下载，给足 10 分钟。 */
        const val INSTALL_TIMEOUT_MS = 10 * 60 * 1000L

        /** 安装输出最多留这么多字符，够定位问题即可。 */
        const val MAX_INSTALL_OUTPUT_CHARS = 4_000

        /** 二进制嗅探的采样字节数：与 git 一致，仅看开头一段。 */
        const val BINARY_SNIFF_BYTES = 8000

        /** 二进制判定：开头采样段内出现 NUL 字节即视为二进制（文本文件不含 NUL，误判率极低）。 */
        fun looksBinary(bytes: ByteArray): Boolean {
            val limit = minOf(bytes.size, BINARY_SNIFF_BYTES)
            for (i in 0 until limit) {
                if (bytes[i].toInt() == 0) return true
            }
            return false
        }
    }
}
