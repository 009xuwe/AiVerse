package com.aiverse.feature.plugins.runtime

import android.content.Context
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.plugins.domain.PluginHostException
import com.aiverse.feature.plugins.domain.PluginManager
import com.aiverse.feature.plugins.domain.PluginProviderFormats
import com.aiverse.feature.settings.domain.model.AIProviderConfig
import com.aiverse.feature.settings.domain.model.ProviderType
import com.aiverse.feature.settings.domain.repository.AIProviderRepository
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 插件运行时注册提供商时传入的声明。 */
data class PluginProviderSpec(
    val localId: String,
    val name: String,
    val format: String,
    val baseUrl: String,
    val useResponseApi: Boolean = false,
    val useResponseWebSocket: Boolean = false
)

/**
 * 把插件运行时注册的提供商落成普通提供商记录，插件停用或卸载时删除。
 *
 * 注册后的条目与用户自建提供商完全同权：可改名、改地址、改 Key、拉取与选择模型。
 * 插件在本机服务端口变化后再次注册同一局部 ID 时，只更新宿主路由字段（类型、地址与新端点开关），
 * 保留使用者改过的名称、模型、Key 与代理等配置。
 */
@Singleton
class PluginProviderRegistrar @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pluginManager: PluginManager,
    private val providerRepository: AIProviderRepository
) {

    private val started = AtomicBoolean(false)

    /**
     * 应用级启动：按清单给已启用的插件补齐提供商，并监听插件流清理停用/卸载插件的条目。
     *
     * 补齐只插入清单里有、库里没有的条目，不覆盖使用者改过的内容；启动时做一次是为了让
     * 「插件早于本能力装好」的老用户升级后也能看到供应商，而不必手动重开插件开关。
     */
    fun start(scope: CoroutineScope) {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            withContext(Dispatchers.IO) { pluginManager.ensureLoaded() }
            pluginManager.plugins.value.filter { it.isActive }.forEach { plugin ->
                runCatching { sync(plugin.id) }
                    .onFailure { FileLogger.e(TAG, "按清单补齐插件提供商失败: ${plugin.id}", it) }
            }
            pluginManager.plugins.collect { plugins ->
                val activeIds = plugins.filter { it.isActive }.map { it.id }.toSet()
                runCatching {
                    providerRepository.getAllProviders().first()
                        .mapNotNull { PluginProviderIds.pluginIdOf(it.id) }
                        .distinct()
                        .filter { it !in activeIds }
                        .forEach { removeAll(it) }
                }.onFailure { FileLogger.e(TAG, "清理已停用插件的提供商失败", it) }
            }
        }
    }

    /** 注册或更新本插件的一个提供商；返回落库前的最终配置。 */
    suspend fun register(pluginId: String, spec: PluginProviderSpec): AIProviderConfig {
        pluginManager.ensureLoaded()
        pluginManager.plugins.value.firstOrNull { it.id == pluginId && it.isActive }
            ?: throw PluginHostException("PLUGIN_INACTIVE", "plugin is not active: $pluginId")
        val id = PluginProviderIds.idOf(pluginId, spec.localId)
        val type = providerTypeOf(spec.format)
        val useResponseApi = spec.useResponseApi && type != ProviderType.ANTHROPIC
        val useResponseWebSocket = spec.useResponseWebSocket && type == ProviderType.OPENAI && useResponseApi
        val existing = providerRepository.getProviderById(id)
        val config = if (existing == null) {
            if (pluginProviderIds(pluginId).size >= MAX_PROVIDERS_PER_PLUGIN) {
                throw PluginHostException("PROVIDER_LIMIT", "plugin has too many providers")
            }
            AIProviderConfig(
                id = id,
                name = spec.name,
                type = type,
                apiKey = PLACEHOLDER_API_KEY,
                baseUrl = spec.baseUrl,
                defaultModel = "",
                useResponseApi = useResponseApi,
                useResponseWebSocket = useResponseWebSocket,
                customHeaders = mapOf(SESSION_HEADER_NAME to SESSION_HEADER_VALUE)
            )
        } else {
            existing.copy(
                type = type,
                baseUrl = spec.baseUrl,
                useResponseApi = useResponseApi,
                useResponseWebSocket = useResponseWebSocket
            )
        }
        providerRepository.saveProvider(config)
        return config
    }

    /**
     * 按清单 [PluginContent.providers][com.aiverse.feature.plugins.domain.newmodel.PluginProviderDefinition]
     * 把插件自带的上游写进供应商列表。
     *
     * - 只补缺失的条目：已存在的一律不动，使用者可能改过名称、模型、Key 与代理；
     * - 清单里删掉的条目靠上次写入记录回收，插件运行时自己注册的条目不受影响；
     * - 记录里保留 `{{SESSION_ID}}` 占位，插件本地网关据此区分是哪个会话在调用。
     */
    suspend fun sync(pluginId: String) = withContext(Dispatchers.IO) {
        pluginManager.ensureLoaded()
        val plugin = pluginManager.plugins.value.firstOrNull { it.id == pluginId && it.isActive }
            ?: return@withContext
        val declared = plugin.content?.providers.orEmpty()
        val wanted = declared.map { PluginProviderIds.idOf(pluginId, it.localId) }.toSet()
        val tracked = trackedIds(pluginId)
        (tracked - wanted).forEach { stale ->
            runCatching { providerRepository.deleteProvider(stale) }
                .onFailure { FileLogger.w(TAG, "删除清单已下线的插件提供商失败: $stale", it) }
        }
        if (declared.isNotEmpty()) {
            val languageTag = Locale.getDefault().toLanguageTag()
            var count = pluginProviderIds(pluginId).size
            for (provider in declared) {
                val id = PluginProviderIds.idOf(pluginId, provider.localId)
                if (providerRepository.getProviderById(id) != null) continue
                if (count >= MAX_PROVIDERS_PER_PLUGIN) break
                providerRepository.saveProvider(
                    AIProviderConfig(
                        id = id,
                        name = provider.name.resolve(languageTag),
                        type = providerTypeOf(provider.format),
                        apiKey = PLACEHOLDER_API_KEY,
                        baseUrl = provider.baseUrl,
                        defaultModel = "",
                        customHeaders = mapOf(SESSION_HEADER_NAME to SESSION_HEADER_VALUE)
                    )
                )
                count++
            }
        }
        persistTracked(pluginId, wanted)
    }

    /** 插件停用或卸载：移除它注册的全部提供商记录。 */
    suspend fun removeAll(pluginId: String) {
        val ids = pluginProviderIds(pluginId)
        if (ids.isNotEmpty()) providerRepository.deleteProviders(ids)
        persistTracked(pluginId, emptySet())
    }

    private suspend fun pluginProviderIds(pluginId: String): List<String> =
        providerRepository.getAllProviders().first()
            .map { it.id }
            .filter { PluginProviderIds.pluginIdOf(it) == pluginId }

    /**
     * 上次按清单写入的提供商 ID。只用来回收「清单删掉了这一条」的情况，
     * 与插件运行时注册的条目区分开，避免误删插件自己后来注册的供应商。
     */
    private fun trackedIds(pluginId: String): Set<String> =
        prefs().getStringSet(trackKey(pluginId), emptySet()).orEmpty().toSet()

    private fun persistTracked(pluginId: String, ids: Set<String>) {
        prefs().edit().putStringSet(trackKey(pluginId), ids.toSet()).apply()
    }

    private fun trackKey(pluginId: String) = "declared:$pluginId"

    private fun prefs() = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun providerTypeOf(format: String): ProviderType = when (format) {
        PluginProviderFormats.ANTHROPIC -> ProviderType.ANTHROPIC
        PluginProviderFormats.GEMINI -> ProviderType.GEMINI
        else -> ProviderType.OPENAI
    }

    companion object {
        private const val TAG = "PluginProviderRegistrar"

        private const val PREFS_NAME = "plugin_providers"

        /** 插件服务自行处理上游凭据；占位值只用于通过宿主适配器的 Key 检查。 */
        const val PLACEHOLDER_API_KEY = "plugin"

        /** 插件本地网关据此识别宿主当前会话；值由 provider 适配器发请求前替换。 */
        const val SESSION_HEADER_NAME = "X-AiCode-Session-Id"
        const val SESSION_HEADER_VALUE = "{{SESSION_ID}}"

        const val MAX_PROVIDERS_PER_PLUGIN = 64
    }
}