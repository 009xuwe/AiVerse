package com.aiverse.feature.editor.domain

import com.aiverse.core.util.FileLogger
import com.aiverse.feature.plugins.domain.InstalledPlugin
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.model.GrammarDefinition
import java.io.File
import org.eclipse.tm4e.core.registry.IGrammarSource

/**
 * 插件声明的 TextMate 语法：**启用**插件的 `contributes.languages` 汇总到这里，
 * 编辑器每次打开文件时按「文件名 / 扩展名」查出 scope，再把没注册过的语法装进 sora 的 [GrammarRegistry]。
 *
 * 放在编辑器侧而不是插件侧，是因为插件模块不该依赖编辑器实现；两边只靠
 * `PluginManager` 的列表回调（[update]）对接。
 *
 * 几条硬规则：
 * - 内置语法优先：scope 已被内置占用时直接放弃，插件不能覆盖宿主已有的语言。
 * - 同一 scope 只能有一个占用者；sora 没有卸载接口，停用插件只移除映射，已编译的语法留在内存里。
 * - 语法加载失败（文件坏了、scope 与文件内容不一致）只影响这一种语言，其余照常高亮。
 * - 加载会编译大量正则，只能在 IO 线程调用 [loadPending]。
 */
object PluginLanguageCatalog {

    private const val TAG = "PluginLanguageCatalog"

    /** 一条启用插件的语法声明。 */
    private data class Entry(
        val pluginId: String,
        val localId: String,
        val scopeName: String,
        val grammarFile: File,
        val extensions: List<String>,
        val filenames: List<String>,
        val version: String
    ) {
        /** 语法归属（与版本无关）：同一插件换版本允许覆盖自己，不同插件不行。 */
        val baseOwner: String get() = "$pluginId/$localId"

        /** 带版本标记的归属：插件升级后允许重新注册更新过的语法。 */
        val owner: String get() = "$baseOwner@$version"
    }

    private val lock = Any()

    @Volatile
    private var entries: List<Entry> = emptyList()

    @Volatile
    private var extensionScopes: Map<String, String> = emptyMap()

    @Volatile
    private var fileScopes: Map<String, String> = emptyMap()

    /** 已成功注册的「scope → 占用者」。 */
    private val registered = mutableMapOf<String, String>()

    /** 尝试过但失败的占用者，避免坏语法每次打开文件都重试解析。 */
    private val attempted = mutableSetOf<String>()

    /** 插件启停 / 安装卸载后由 `PluginManager` 调用；只收集启用且内容加载成功的声明。 */
    fun update(plugins: List<InstalledPlugin>) {
        entries = plugins.filter { it.isActive }.flatMap { plugin ->
            plugin.content?.languages.orEmpty().map { language ->
                Entry(
                    pluginId = plugin.id,
                    localId = language.localId,
                    scopeName = language.scopeName,
                    grammarFile = language.grammarFile,
                    extensions = language.extensions,
                    filenames = language.filenames,
                    version = plugin.manifest?.version?.toString().orEmpty()
                )
            }
        }
    }

    /**
     * 按路径查插件语法的 scope；内置映射查不到时才由调用方走到这里。
     * 精确文件名比扩展名更具体（如 `Dockerfile`），先匹配文件名。
     */
    fun scopeFor(path: String): String? {
        val fileName = path.substringAfterLast('/')
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return fileScopes[fileName] ?: if (extension.isEmpty()) null else extensionScopes[extension]
    }

    /**
     * 把尚未注册的语法装进 [registry]，然后重建「文件名 / 扩展名 → scope」映射。
     * 每次打开文件都可调用：已注册的直接跳过，代价只有几次 map 查询。
     */
    fun loadPending(registry: GrammarRegistry) {
        val current = entries
        if (current.isEmpty()) {
            extensionScopes = emptyMap()
            fileScopes = emptyMap()
            return
        }
        synchronized(lock) {
            val extensions = LinkedHashMap<String, String>()
            val files = HashMap<String, String>()
            current.forEach { entry ->
                if (!ensureRegistered(registry, entry)) return@forEach
                entry.extensions.forEach { extensions.putIfAbsent(it, entry.scopeName) }
                entry.filenames.forEach { files.putIfAbsent(it, entry.scopeName) }
            }
            extensionScopes = extensions
            fileScopes = files
        }
    }

    private fun ensureRegistered(registry: GrammarRegistry, entry: Entry): Boolean {
        val previousOwner = registered[entry.scopeName]
        if (previousOwner == entry.owner) return true
        if (entry.owner in attempted) return false
        attempted += entry.owner
        // 同一插件升级：旧版本占着同 scope 时允许覆盖成新语法。
        val samePlugin = previousOwner != null && previousOwner.substringBeforeLast('@') == entry.baseOwner
        // 内置语法在初始化时已加载完，这里还能查到同 scope 就说明是宿主的，插件让位。
        if (!samePlugin && registry.findGrammar(entry.scopeName) != null) return false
        if (!entry.grammarFile.isFile) return false
        return runCatching {
            registry.loadGrammars(listOf(FileGrammarDefinition(entry)))
            // 文件里的 scopeName 必须与清单一致，否则按 scope 建语言时 sora 会抛异常。
            if (registry.findGrammar(entry.scopeName) == null) {
                FileLogger.w(TAG, "插件语法 scope 不匹配: ${entry.owner}")
                false
            } else {
                registered[entry.scopeName] = entry.owner
                true
            }
        }.onFailure {
            FileLogger.w(TAG, "插件语法加载失败: ${entry.owner}", it)
        }.getOrDefault(false)
    }

    /** 直接读包内文件；sora 的 `IGrammarSource.fromFile` 支持绝对路径。 */
    private class FileGrammarDefinition(private val entry: Entry) : GrammarDefinition {
        override fun getName(): String = entry.localId
        override fun getLanguageConfiguration(): String? = null
        override fun getScopeName(): String = entry.scopeName
        override fun getGrammar(): IGrammarSource = IGrammarSource.fromFile(entry.grammarFile)
    }
}
