package com.aiverse.feature.plugins.domain

import com.aiverse.feature.plugins.domain.newmodel.PluginLanguageServer

/**
 * 启用插件声明的本地语言服务：按文件路径找出该用哪个 server。
 *
 * 只发布「用哪个 server」这一层信息，进程与协议细节留在编辑器侧，插件模块不依赖编辑器实现。
 * 同一条路径命中多个插件时按插件 ID 稳定排序取第一个，避免同一文件被两个 server 抢。
 */
object LspPluginCatalog {

    @Volatile
    private var entries: List<PluginLanguageServer> = emptyList()

    /** 插件启停 / 安装卸载后由 `PluginManager` 调用。 */
    fun update(plugins: List<InstalledPlugin>) {
        entries = plugins.filter { it.isActive }
            .flatMap { it.content?.languageServers.orEmpty() }
            .sortedWith(compareBy({ it.pluginId }, { it.localId }))
    }

    /** 当前文件该用的语言服务；没有则返回 null，编辑器按原样工作。 */
    fun serverFor(path: String): PluginLanguageServer? = entries.firstOrNull { it.matches(path) }

    /** 按 key（pluginId/localId）反查，供安装入口定位安装命令。 */
    fun serverByKey(key: String): PluginLanguageServer? = entries.firstOrNull { it.key == key }

    /** 这个文件命中的全部 server：多于一个时由编辑器让用户选，只有一个时直接用。 */
    fun serversFor(path: String): List<PluginLanguageServer> = entries.filter { it.matches(path) }
}
