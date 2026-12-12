package com.aiverse.feature.plugins.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aiverse.core.datastore.preferencesCorruptionHandler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pluginStoreSettingsDataStore by preferencesDataStore(
    name = "plugin_store_settings",
    corruptionHandler = preferencesCorruptionHandler
)

/**
 * 插件商店的通用设置。
 * 镜像加速地址是 URL 前缀，只作用于 GitHub 托管的索引与插件包；
 * 默认走 [DEFAULT_DOWNLOAD_MIRROR]，留空同样回落默认。
 */
@Singleton
class PluginStoreSettingsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    /** 默认走内置公共镜像；留空或没填过都回落默认，填了才用用户自己的镜像。 */
    val downloadMirror: Flow<String> = context.pluginStoreSettingsDataStore.data.map {
        it[KEY]?.trim()?.takeIf { value -> value.isNotEmpty() } ?: DEFAULT_DOWNLOAD_MIRROR
    }

    /** 只接受 http(s) 前缀；空白表示关闭加速，非法输入直接忽略。 */
    suspend fun setDownloadMirror(url: String) {
        val text = url.trim()
        if (text.isNotEmpty() && !isValidMirror(text)) return
        context.pluginStoreSettingsDataStore.edit { it[KEY] = text }
    }

    /** 只接受 http(s) 前缀；空白表示关闭加速。供 UI 侧校验输入。 */
    fun isValidMirror(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return (uri.scheme == "https" || uri.scheme == "http") && uri.host != null && uri.userInfo == null
    }

    companion object {
        /** 内置公共镜像：没填过或留空都走它，用户填了自己的前缀则覆盖。 */
        const val DEFAULT_DOWNLOAD_MIRROR = "https://gh.qlyyz.xyz/"

        private val KEY = stringPreferencesKey("download_mirror")
        private val SCHEME = Regex("https?://")

        /**
         * 从输入框的值里提取「纯代理前缀」：
         * trim 后为空返回 null（直连）；否则找第 2 个 http(s) scheme 出现位置并截取到它之前，
         * 只有 1 个 scheme 则整体作为前缀，最后去掉尾斜杠。
         *
         * 例：`https://cdn.gh-proxy.com/https://github.com/` → `https://cdn.gh-proxy.com`；
         * `https://myproxy.com/` → `https://myproxy.com`；空串 → null。
         */
        fun mirrorPrefix(value: String): String? {
            val text = value.trim()
            if (text.isEmpty()) return null
            val schemes = SCHEME.findAll(text).toList()
            val prefix = if (schemes.size >= 2) text.substring(0, schemes[1].range.first) else text
            return prefix.trimEnd('/').takeIf { it.isNotEmpty() }
        }
    }
}
