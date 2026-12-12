package com.aiverse.feature.editor.domain

import com.aiverse.core.util.FileLogger
import com.aiverse.feature.plugins.domain.InstalledPlugin
import com.aiverse.feature.plugins.domain.newmodel.PluginCompletion
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 插件补全词表：启用插件的 `contributes.completions` 汇总在这里，按当前文件匹配后并入补全候选。
 *
 * 词表是包内的 `{"words": ["..."]}`，体积很小，按「文件内容特征 + 修改时间」缓存解析结果；
 * 插件停用后不再参与匹配，缓存留着无影响。读取或解析失败只让这份词表失效，不影响打开文件。
 */
object PluginCompletionCatalog {

    private const val TAG = "PluginCompletionCatalog"

    private val json = Json { ignoreUnknownKeys = false }
    private val cache = LinkedHashMap<String, List<String>>()

    @Volatile
    private var entries: List<PluginCompletion> = emptyList()

    /** 插件启停 / 安装卸载后由 `PluginManager` 调用。 */
    fun update(plugins: List<InstalledPlugin>) {
        entries = plugins.filter { it.isActive }
            .flatMap { it.content?.completions.orEmpty() }
            .sortedWith(compareBy({ it.pluginId }, { it.localId }))
    }

    /** 当前文件匹配到的插件词条，去重并限量，顺序按插件 ID 稳定。 */
    fun wordsFor(path: String): List<String> {
        val matched = entries.filter { it.matches(path) }
        if (matched.isEmpty()) return emptyList()
        val words = LinkedHashSet<String>()
        for (completion in matched) {
            words += cachedWords(completion)
            if (words.size >= MAX_TOTAL_WORDS) break
        }
        return words.take(MAX_TOTAL_WORDS).toList()
    }

    private fun cachedWords(completion: PluginCompletion): List<String> {
        val file = completion.wordsFile
        val key = "${completion.key}@${completion.pluginVersion}:${file.lastModified()}:${file.length()}"
        synchronized(cache) {
            cache[key]?.let { return it }
            if (cache.size >= MAX_CACHE_ENTRIES) cache.clear()
        }
        val words = runCatching {
            val parsed = json.decodeFromString<CompletionFile>(file.readText())
            parsed.words.asSequence()
                .map(String::trim)
                .filter { it.length in 1..MAX_WORD_LENGTH }
                .filter { word -> word.none { it.isWhitespace() || it.isISOControl() } }
                .distinct()
                .take(MAX_WORDS_PER_FILE)
                .toList()
        }.onFailure {
            FileLogger.w(TAG, "读取插件补全词表失败: ${completion.key}", it)
        }.getOrDefault(emptyList())
        synchronized(cache) { cache[key] = words }
        return words
    }

    @Serializable
    private data class CompletionFile(val words: List<String>)

    private const val MAX_WORD_LENGTH = 64
    private const val MAX_WORDS_PER_FILE = 2_000
    private const val MAX_TOTAL_WORDS = 3_000
    private const val MAX_CACHE_ENTRIES = 32
}
