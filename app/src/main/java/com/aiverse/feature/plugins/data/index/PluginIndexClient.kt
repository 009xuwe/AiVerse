package com.aiverse.feature.plugins.data.index

import android.content.Context
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.plugins.data.PluginStoreSettingsRepository
import com.aiverse.feature.plugins.domain.PluginManifestParser
import com.aiverse.feature.plugins.domain.SemVer
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.nio.charset.CharacterCodingException
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.Call
import java.net.URI
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** 用户主动取消下载：属于预期流程，不当作失败展示，也不触发换镜像重试。 */
class PluginDownloadCancelledException : IOException("插件下载已取消")

/**
 * GitHub REST 响应的解码器：比索引用的 [PluginIndexJson] 宽松一档。
 *
 * GitHub 的 release 允许 `name` / `body` 为空（JSON null），而模型里它们是非空字段；
 * 不开 [coerceInputValues] 时，一条没有说明的 release 就能让整页解析失败，
 * 表现就是「星标正常、安装量与更新日志整片为空」。
 */
private val GitHubJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}

data class PluginIndexSnapshot(
    val index: PluginIndexDocument,
    val stale: Boolean,
    val fetchedAt: Long
)

/**
 * 商店热榜快照（`data/stats.json`，源自索引仓库的 `data` 分支）。
 *
 * [scores] 为插件 id → 近期热度（null 表示样本不足、不参与趋势位）；[repositories] 用于
 * 核对条目与榜单登记的是同一个源码仓库，避免同名插件串榜；[periods] 是当天剩余时段的
 * 推荐位名单，[recommendationPriorities] 是不带显式名单时的兜底排序依据。
 */
internal data class PluginStoreRanking(
    val scores: Map<String, Double?>,
    val generatedAt: Long,
    val repositories: Map<String, String>,
    val periods: List<PluginStoreRankingPeriod>,
    val recommendationPriorities: Map<String, List<Long>>,
    /** 索引仓库发布的累计指标（工作流带 token 抓的），客户端不必再打 GitHub API 吃匿名限流。 */
    val metrics: Map<String, PluginStoreMetrics> = emptyMap()
)

/** 索引仓库发布的累计指标：星标数与历史全部版本的下载量。 */
internal data class PluginStoreMetrics(
    val stars: Int?,
    val downloads: Long?,
    /**
     * 快照里附带的「最新一版」摘要，只用于发布列表拉不到时兜底出一条更新日志；
     * 旧快照没有这个字段，此时为 null，详情页仍显示空态。
     */
    val latestRelease: PluginReleaseNote? = null
)

internal data class PluginStoreRankingPeriod(val startsAt: Long, val recommendations: List<String>)

data class PluginReleaseAsset(
    val version: String,
    val name: String,
    val url: String,
    val size: Long
)

/** 一条 Release 更新日志；[body] 是 Release 正文的 Markdown。 */
data class PluginReleaseNote(
    val tag: String,
    val title: String?,
    val publishedAt: String?,
    val body: String,
    val prerelease: Boolean
)

/**
 * 商店详情页的 GitHub 仓库指标：[downloads] 是该插件最近 300 个 Release 中所有版本
 * zip 资产的下载量之和，[releases] 是只包含该插件资产的 Release 更新日志（新到旧）。
 */
data class PluginRepoStats(
    val stars: Int?,
    val downloads: Long?,
    val releases: List<PluginReleaseNote>,
    val fetchedAt: Long,
    /** 网络刷新失败时返回了过期缓存。 */
    val stale: Boolean = false,
    /**
     * 更新日志是否权威：来自发布列表，或已确认该插件确实没有带资产的 Release。
     *
     * 索引榜单兜底只能补星标与安装量，补不出日志；这种「有量无日志」的结果不能当成
     * 已加载完成，否则一小时内都不会再去拉日志。
     */
    val notesFetched: Boolean = false
)

/** 商店图标的本地缓存条目：文件本身可用，[isFresh] 表示还在有效期内。 */
data class PluginLogoCacheEntry(
    val file: File,
    val isFresh: Boolean
)

data class DownloadedPluginPackage(
    val file: File,
    val asset: PluginReleaseAsset
)

class PluginIndexException(message: String, cause: Throwable? = null) : IOException(message, cause)

class NoMatchingReleaseException(message: String) : IOException(message)

/**
 * 插件索引客户端：拉取 / 缓存 / 校验索引，并解析 Release 资产、下载插件包。
 *
 * 网络客户端复用 `AgentModule` 提供的共享 [OkHttpClient]（覆盖对话、SSE 等），
 * 此处再克隆一份独立超时与关闭缓存，避免互相影响。
 *
 * 索引、包下载与仓库查询的镜像前缀都从 [PluginStoreSettingsRepository] 读取（与插件商店设置一致）：
 * 用户填了镜像就走镜像、失败再直连；没填就直连。
 * 索引也走镜像，但代理常把错误页以 200 返回，因此每个候选地址都要解析成功才算命中。
 */
@Singleton
class PluginIndexClient @Inject constructor(
    @param:ApplicationContext private val context: Context,
    client: OkHttpClient,
    private val storeSettingsRepository: PluginStoreSettingsRepository
) {
    private val http = client.newBuilder()
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        // 与上游 AiCode 一致：单次 API 调用最多 60 秒（慢镜像下一次 release 列表能拉到 50 秒以上）。
        .callTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .cache(null)
        // 镜像加速（含用户手填的 gh.qlyyz.xyz）需要逐跳补签名头。
        .addNetworkInterceptor(com.aiverse.core.net.GhProxy.networkInterceptor)
        .build()

    // 插件包下载单独一份：不设 callTimeout（可到 6MB 以上，慢网下持续有数据就不打断），
    // 停滞交给 readTimeout。与上游 AiCode 的 downloadHttp 一致。
    private val downloadHttp = http.newBuilder()
        .callTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
        .build()

    // 下载可取消：OkHttp 的阻塞读不响应协程取消，只能由调用方显式置位并 cancel 当前 Call。
    private val downloadCancelled = AtomicBoolean(false)
    @Volatile private var activeDownloadCall: Call? = null

    private val cacheRoot = File(context.filesDir, "plugin-index-cache")
    private val logoCacheRoot = File(context.cacheDir, "plugin-store-icons")
    private val logoLocks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
    private val storeRankingProbes = java.util.concurrent.ConcurrentHashMap<String, StoreRankingProbe>()

    private val hostAppVersion: SemVer? = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName?.let(SemVer::parse)
    }.getOrNull()

    /** 只读磁盘缓存（不联网）：商店页先铺缓存再拉网络，避免每次冷启动都空等一轮。 */
    suspend fun readCachedIndex(source: PluginIndexSource): PluginIndexSnapshot? = withContext(Dispatchers.IO) {
        val file = cacheFile(source)
        val index = readCache(file) ?: return@withContext null
        PluginIndexSnapshot(index, stale = true, fetchedAt = file.lastModified())
    }

    suspend fun fetchIndex(source: PluginIndexSource, forceRefresh: Boolean = false): PluginIndexSnapshot =
        withContext(Dispatchers.IO) {
            val cached = cacheFile(source)
            // 一小时内的索引直接复用，避免每次进商店都打一遍 GitHub。
            if (!forceRefresh && isIndexCacheFresh(source.lastFetchedAt, System.currentTimeMillis())) {
                readCache(cached)?.let { index ->
                    return@withContext PluginIndexSnapshot(index, stale = true, fetchedAt = source.lastFetchedAt)
                }
            }
            // 镜像与直连按顺序尝试：返回 2xx 但内容是错误页时，解析失败也算这一路没命中。
            var lastError: IOException? = null
            for (url in mirrorCandidates(source.indexUrl)) {
                try {
                    val bytes = getBytes(url, MAX_INDEX_BYTES, noCache = forceRefresh)
                    val index = PluginIndexParser.parse(bytes)
                    writeCache(cached, bytes)
                    return@withContext PluginIndexSnapshot(index, stale = false, fetchedAt = System.currentTimeMillis())
                } catch (e: IOException) {
                    lastError = e
                }
            }
            val error = lastError ?: IOException("索引地址为空")
            if (forceRefresh) throw error
            val fallback = readCache(cached) ?: throw error
            PluginIndexSnapshot(fallback, stale = true, fetchedAt = cached.lastModified())
        }

    /** 商店热榜：只读磁盘缓存（不联网），商店页先铺上次榜单再拉网络。 */
    internal suspend fun readCachedStoreRanking(source: PluginIndexSource): PluginStoreRanking? =
        withContext(Dispatchers.IO) {
            val probe = storeRankingProbes[source.id]
            if (probe?.missing == true) null else readStoreRankingCache(storeRankingCacheFile(source))
        }

    /**
     * 商店热榜：按索引地址推导 `data/stats.json` 并拉取，返回可用榜单。
     *
     * 一小时内重复进商店不重复请求；404/410 视为「该仓库没有榜单」并记住，避免每次开页都打一次；
     * 网络失败或校验不过时退回旧快照（72 小时内有效），保证热榜不会突然空掉。
     */
    internal suspend fun fetchStoreRanking(
        source: PluginIndexSource,
        forceRefresh: Boolean = false
    ): PluginStoreRanking? = withContext(Dispatchers.IO) {
        val url = storeRankingUrl(source.indexUrl) ?: return@withContext null
        val file = storeRankingCacheFile(source)
        val probe = storeRankingProbes.computeIfAbsent(source.id) { StoreRankingProbe() }
        probe.lock.withLock {
            val cached = if (probe.missing) null else readStoreRankingCache(file)
            val now = System.currentTimeMillis()
            val checkedRecently = now - probe.lastFailedAt in 0L until STORE_RANKING_REFRESH_MS
            val cachedRecently = cached != null && now - file.lastModified() in 0L until STORE_RANKING_REFRESH_MS
            if (!forceRefresh && (checkedRecently || cachedRecently)) return@withLock cached

            val bytes = try {
                getBytes(mirrorCandidates(url), MAX_INDEX_BYTES, noCache = forceRefresh)
            } catch (e: HttpStatusException) {
                if (e.statusCode == 404 || e.statusCode == 410) {
                    file.delete()
                    probe.missing = true
                    probe.lastFailedAt = System.currentTimeMillis()
                    return@withLock null
                }
                null
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
            val ranking = bytes?.let(::parseStoreRanking)
            if (bytes == null || ranking == null || (cached != null && ranking.generatedAt < cached.generatedAt)) {
                probe.lastFailedAt = System.currentTimeMillis()
                return@withLock cached?.takeIf {
                    System.currentTimeMillis() - it.generatedAt <= STORE_RANKING_MAX_AGE_MS
                }
            }
            probe.lastFailedAt = 0
            try {
                writeStoreRankingCache(file, bytes)
                probe.missing = false
            } catch (e: IOException) {
                FileLogger.w(TAG, "写入插件商店排行缓存失败: ${source.id}", e)
            }
            ranking
        }
    }

    /** 商店图标：读本地缓存；[PluginLogoCacheEntry.isFresh] 为 false 时由调用方决定要不要刷新。 */
    suspend fun readPluginLogoCache(url: String): PluginLogoCacheEntry? = withContext(Dispatchers.IO) {
        logoCacheFile(url)?.let(::logoCacheEntry)
    }

    /**
     * 商店图标：缓存未过期直接返回；过期或缺失才回源，下载失败仍返回旧图。
     * 图标 URL 里没有内容指纹，只能靠这条时间戳兜底，否则换了图客户端永远看不到。
     */
    suspend fun refreshPluginLogo(url: String): PluginLogoCacheEntry? = withContext(Dispatchers.IO) {
        val file = logoCacheFile(url) ?: return@withContext null
        val lock = logoLocks.computeIfAbsent(url) { Mutex() }
        lock.withLock {
            logoCacheEntry(file)?.takeIf { it.isFresh } ?: run {
                try {
                    downloadLogo(url, file)
                } catch (e: IOException) {
                    return@withLock logoCacheEntry(file)
                }
                logoCacheEntry(file)
            }
        }
    }

    fun isCompatible(plugin: PluginIndexPlugin): Boolean {
        val minimum = plugin.minAppVersion?.let { SemVer.parse(it) ?: return false } ?: return true
        val current = hostAppVersion ?: return true
        // 开发 / RC 构建按同一 major.minor.patch 的正式版看待；
        // 最低版本本身是预发布时，仍按完整版本比较。
        val comparable = if (minimum.preRelease.isEmpty()) {
            SemVer(current.major, current.minor, current.patch)
        } else {
            current
        }
        return comparable >= minimum
    }

    /**
     * GitHub API 的候选地址：直连优先、用户镜像兜底。
     *
     * 和上游 AiCode 一致——官方 API 一直直连 `api.github.com`。镜像转发对 API 只是多一跳，
     * 还可能把大 JSON 截断/返回 HTML 错误页，表现就是「星标 0 能出、下载量却空」。
     */
    private suspend fun apiCandidates(url: String): List<String> =
        listOf(url) + mirrorCandidates(url).filter { it != url }

    private suspend fun mirrorCandidates(url: String): List<String> {
        // 默认走内置公共镜像，填了先走用户的镜像、失败再直连；
        // 不再内置第二备用镜像——多一次转发就多 1–2 秒，还会盖掉用户自己的选择。
        // 镜像只代理 GitHub 托管的地址：自建来源（任意域名）原样直连，避免无意义的一次 403。
        if (!isGitHubHosted(url)) return listOf(url)
        val mirror = storeSettingsRepository.downloadMirror.first()
        val prefix = PluginStoreSettingsRepository.mirrorPrefix(mirror) ?: run {
            FileLogger.i(TAG, "通道=直连（未配置镜像）: $url")
            return listOf(url)
        }
        // 自建镜像对 raw/api/Release 校验签名：没注入密钥（本地构建、fork PR）时直接跳过一次注定 401 的请求。
        if (prefix.contains(com.aiverse.core.net.GhProxy.HOST) && !com.aiverse.core.net.GhProxy.enabled) {
            FileLogger.w(TAG, "通道=直连（镜像密钥未注入，跳过 $prefix）: $url")
            return listOf(url)
        }
        FileLogger.i(TAG, "通道=镜像优先（失败再直连）: $prefix/$url")
        return listOf("$prefix/$url", url)
    }

    /** 索引 / RAW / API / Release 资产 / 头像这些 GitHub 域；自定义来源不在其列。 */
    private fun isGitHubHosted(url: String): Boolean = GITHUB_HOSTS.any { url.contains("://$it/") }

    /**
     * 解析插件对应的插件包，按三层依次尝试，前一层命中就不再往下走：
     *
     * 1. **直链**（`package_url`）：商店直接把包托管在 raw 地址，跳过所有仓库查询。
     * 2. **GitHub Releases**：AiCode 插件生态的约定——作者仓库没有 `packages/` 目录，
     *    而是把包作为 release asset 发布，asset 名同样是 `{id}_{version}.zip`。
     *    tag 格式各家不同（`plugin/{id}/{version}`、`v{version}`、`{version}` 都有），
     *    因此**不解析 tag**，只按 asset 文件名匹配，三种格式天然都能命中。
     * 3. **仓库 `packages/` 目录**：AiVerse 自有约定，文件名 `{id}_{version}.zip`。
     *    version 为空时取最高版本；有 version 时精确查找。
     *
     * 三层都未命中时抛 [NoMatchingReleaseException]，由调用方映射为「未找到可安装的插件版本」。
     */
    /** 解析结果的内存缓存：同一插件短时间内重复安装/更新检查不再打 GitHub API。 */
    private data class CachedRelease(val asset: PluginReleaseAsset, val expiresAt: Long)

    private val releaseCache = java.util.concurrent.ConcurrentHashMap<String, CachedRelease>()

    /** 详情页仓库指标的内存缓存：同一插件一小时内重复进详情页不再打 GitHub。 */
    private val repoStatsCache = java.util.concurrent.ConcurrentHashMap<String, PluginRepoStats>()
    private val repoStatsLocks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()

    /** 上次真正打网络取指标的时刻：半截缓存垫屏后，冷却期内不重复等超时。 */
    private val repoStatsAttemptAt = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /**
     * 仓库发布列表的短时缓存（按 owner/repo）：详情页预解析安装包与指标统计要的是同一份数据，
     * 各自拉一遍就是同一个大响应下两遍、匿名接口额度也双倍消耗。缓存让后到的那一路直接复用。
     */
    private data class CachedRepoReleases(val releases: List<GitHubRelease>, val expiresAt: Long)

    private val repoReleasesCache = java.util.concurrent.ConcurrentHashMap<String, CachedRepoReleases>()
    private val repoReleasesLocks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()

    private fun releaseCacheKey(plugin: PluginIndexPlugin): String =
        listOf(
            plugin.repository,
            plugin.id,
            plugin.version.orEmpty(),
            plugin.packageUrl.orEmpty()
        ).joinToString("|")

    /**
     * 详情页打开时先跑一遍解析，把结果放进缓存；用户点安装时通常直接命中，
     * 「解析中」一闪而过。失败不抛出，等真正安装时再报错。
     */
    suspend fun prefetchRelease(plugin: PluginIndexPlugin) {
        runCatching { resolveRelease(plugin) }
    }

    suspend fun resolveRelease(plugin: PluginIndexPlugin): PluginReleaseAsset = withContext(Dispatchers.IO) {
        val key = releaseCacheKey(plugin)
        releaseCache[key]?.takeIf { it.expiresAt > System.currentTimeMillis() }?.let { return@withContext it.asset }
        val asset = resolveReleaseUncached(plugin)
        releaseCache[key] = CachedRelease(asset, System.currentTimeMillis() + RELEASE_CACHE_TTL_MS)
        asset
    }

    private suspend fun resolveReleaseUncached(plugin: PluginIndexPlugin): PluginReleaseAsset = withContext(Dispatchers.IO) {
        // ① 商店直接托管包时按直链下载，不依赖作者仓库/改名跳转。
        plugin.packageUrl?.takeIf { it.isNotBlank() }?.let { direct ->
            return@withContext PluginReleaseAsset(
                version = plugin.version.orEmpty(),
                name = "${plugin.id}_${plugin.version ?: "latest"}.zip",
                url = direct,
                // 直链在索引里不带大小，下载时按上限约束
                size = 0L
            )
        }
        val (owner, repo) = parseGitHubRepo(plugin.repository)
            ?: throw NoMatchingReleaseException("不是 GitHub 仓库: ${plugin.repository}")
        val expectedName = plugin.version?.let { assetName(plugin.id, it) }
        // ② AiCode 生态：包在 GitHub Releases 的 asset 里。
        resolveFromReleases(plugin, owner, repo, expectedName)?.let { return@withContext it }
        // ③ AiVerse 约定：包在仓库 main 分支的 packages/ 目录。
        resolveFromPackages(plugin, owner, repo, expectedName)
    }

    /**
     * 从 GitHub Releases 的 asset 里找插件包（AiCode 插件生态的发布方式）。
     *
     * 一次拉 `per_page=100` 全量 release 在本地按 asset 名过滤，比逐个 release 查 assets
     * 省掉 N 次请求；找不到返回 null，交给下一层 [resolveFromPackages] 继续尝试。
     *
     * 下载地址用 asset 自带的 `browser_download_url`，**不能自己拼**：AiCode 的 tag 含斜杠
     * （`plugin/vue-language/1.0.0`），实际 URL 是多段路径，`rawUrl()` 那种单段拼接会拼错。
     */
    private suspend fun resolveFromReleases(
        plugin: PluginIndexPlugin,
        owner: String,
        repo: String,
        expectedName: String?
    ): PluginReleaseAsset? {
        val releases = runCatching { repoReleases(owner, repo) }.getOrNull() ?: return null
        // 草稿 release 的 asset 对外不可下载，预先排除。
        val assets = releases.asSequence()
            .filterNot { it.draft }
            .flatMap { it.assets.asSequence() }
            .filter { it.name.endsWith(".zip") }
            .toList()
        if (assets.isEmpty()) return null
        val matched = when {
            expectedName != null -> assets.firstOrNull { it.name == expectedName }
            else -> assets
                .mapNotNull { asset ->
                    val version = assetVersion(plugin.id, asset.name) ?: return@mapNotNull null
                    asset to version
                }
                .maxByOrNull { SemVer.parse(it.second) ?: SemVer(0, 0, 0) }
                ?.let { it.first }
        } ?: return null
        val version = expectedName?.let { plugin.version!! } ?: assetVersion(plugin.id, matched.name)!!
        return PluginReleaseAsset(
            version = version,
            name = matched.name,
            url = matched.browserDownloadUrl,
            size = matched.size
        )
    }

    /** 从仓库 main 分支的 `packages/` 目录找插件包（AiVerse 自有约定）。 */
    private suspend fun resolveFromPackages(
        plugin: PluginIndexPlugin,
        owner: String,
        repo: String,
        expectedName: String?
    ): PluginReleaseAsset {
        val listing = apiGet<List<GitHubContent>>(
            apiCandidates(GITHUB_API + "/repos/$owner/$repo/contents/$PACKAGES_DIR?ref=$DEFAULT_BRANCH")
        )
        val candidates = listing.filter { it.type == "file" && it.name.endsWith(".zip") }
        val matched = when {
            expectedName != null -> candidates.firstOrNull { it.name == expectedName }
            else -> candidates
                .mapNotNull { content ->
                    val version = assetVersion(plugin.id, content.name) ?: return@mapNotNull null
                    content to version
                }
                .maxByOrNull { SemVer.parse(it.second) ?: SemVer(0, 0, 0) }
                ?.let { it.first }
        } ?: throw NoMatchingReleaseException("未找到插件包: ${expectedName ?: "${plugin.id}_*.zip"}")
        val version = expectedName?.let { plugin.version!! } ?: assetVersion(plugin.id, matched.name)!!
        return PluginReleaseAsset(
            version = version,
            name = matched.name,
            url = rawUrl(owner, repo, matched.path),
            size = matched.size
        )
    }

    /**
     * 只读缓存（内存 → 磁盘），不联网：详情页先拿它铺一屏，再后台刷新。
     *
     * 换进程再进详情页也能立刻看到星标与安装量，不必等一轮网络；日志随后补。
     */
    suspend fun readCachedRepoStats(plugin: PluginIndexPlugin): PluginRepoStats? = withContext(Dispatchers.IO) {
        val (owner, repo) = parseGitHubRepo(plugin.repository) ?: return@withContext null
        val key = "$owner/$repo|${plugin.id}"
        repoStatsCache[key] ?: readRepoStatsCache(key)?.also { repoStatsCache[key] = it }
    }

    /**
     * 读取商店详情需要的仓库指标：星标、该插件 zip 的累计下载量与 Release 更新日志。
     *
     * 一小时内命中缓存（只要有星标或安装量就算可用）；刷新失败时退回上一次成功结果并标
     * [PluginRepoStats.stale]，只有从未成功过才返回 null（详情页显示「—」）。
     */
    suspend fun fetchRepoStats(
        plugin: PluginIndexPlugin,
        source: PluginIndexSource? = null,
        forceRefresh: Boolean = false
    ): PluginRepoStats? = withContext(Dispatchers.IO) {
        val (owner, repo) = parseGitHubRepo(plugin.repository) ?: return@withContext null
        val key = "$owner/$repo|${plugin.id}"
        val lock = repoStatsLocks.computeIfAbsent(key) { Mutex() }
        lock.withLock {
            // 内存 → 磁盘：磁盘缓存让「杀掉进程再进详情页」也能秒开，和上游 AiCode 一致。
            val cached = repoStatsCache[key] ?: readRepoStatsCache(key)?.also {
                repoStatsCache[key] = it
            }
            val now = System.currentTimeMillis()
            // 有星标、有安装量或有日志，任意一项都算可用缓存：以前要求星标与安装量都拿到，
            // 一次 403 之后缓存永远不命中，每次进详情页都要重新等一轮网络。
            // 「完整」则要求日志也拿到过，缺日志的半截结果只垫一屏，仍会再补一次。
            val cacheUsable = cached != null &&
                (cached.stars != null || cached.downloads != null || cached.releases.isNotEmpty())
            val cacheComplete = cached != null && (cached.notesFetched || cached.releases.isNotEmpty())
            if (!forceRefresh && cacheUsable) {
                val fresh = now - cached!!.fetchedAt < REPO_STATS_CACHE_TTL_MS
                val cooling = now - (repoStatsAttemptAt[key] ?: 0L) < REPO_STATS_RETRY_COOLDOWN_MS
                if ((cacheComplete && fresh) || (!cacheComplete && cooling)) {
                    return@withLock cached
                }
            }
            repoStatsAttemptAt[key] = now
            // 星标与发布列表分开请求：一项失败不再带崩另一项
            // （之前星标 403 会让下载量和更新日志一起变空）。
            // 两个请求并发跑，并且各自兜住自己的异常：一项失败不影响另一项，也不会把总耗时翻倍。
            // 发布列表走 repoReleases：详情页预解析刚拉过的同一份数据直接复用，不再下第二遍。
            val (info, releases) = coroutineScope {
                val infoJob = async {
                    runCatching {
                        apiGet<GitHubRepo>(apiCandidates(GITHUB_API + "/repos/$owner/$repo"))
                    }.onFailure {
                        FileLogger.w(TAG, "读取仓库信息失败: ${plugin.id}", it)
                    }.getOrNull()
                }
                val releasesJob = async {
                    runCatching { repoReleases(owner, repo, forceRefresh) }
                        .onFailure {
                            FileLogger.w(TAG, "读取仓库发布列表失败: ${plugin.id}", it)
                        }
                        .getOrNull()
                }
                infoJob.await() to releasesJob.await()
            }
            // GitHub 匿名接口 60 次/小时，连着看几个详情就 403；索引仓库用工作流（带 token）
            // 算好的累计指标兜底，保证星标和下载量还能出数。
            val published: PluginStoreMetrics? = if (info == null || releases == null) {
                runCatching {
                    source?.let { fetchStoreRanking(it)?.metrics?.get(plugin.id) }
                }.getOrNull()
            } else {
                null
            }
            // 完整响应落到文件日志，便于在设备上核对接口到底回了什么。
            logRepoStatsResponse(plugin, info, releases, cached, published)
            val stars = info?.stargazersCount ?: cached?.stars ?: published?.stars
            val downloads = releases?.let { sumPluginDownloads(plugin.id, it) }
                ?: cached?.downloads ?: published?.downloads
            val cachedNotes = cached?.releases.orEmpty()
            val notes = when {
                releases != null -> pluginReleaseNotes(plugin.id, releases)
                cachedNotes.isNotEmpty() -> cachedNotes
                // 最后一道兜底：发布列表彻底拉不到时，用快照里那一版顶一条日志，
                // 至少让用户看到「最新版本是什么、什么时候发的、这一版多少人下」。
                else -> listOfNotNull(published?.latestRelease)
            }
            if (stars == null && downloads == null && notes.isEmpty()) {
                return@withLock cached?.copy(stale = true)
            }
            // stale 只表示「这次是拿旧缓存顶上的」：只要拿到了实时数据（哪怕用索引兜底补了一项），
            // 就不在更新日志末尾挂「展示缓存内容」，避免兜底也被当成缓存。
            val usedCacheOnly = info == null && releases == null
            val stats = PluginRepoStats(
                stars = stars,
                downloads = downloads,
                releases = notes,
                fetchedAt = System.currentTimeMillis(),
                stale = usedCacheOnly,
                notesFetched = releases != null
            )
            repoStatsCache[key] = stats
            // 落盘条件：这次真拿到了发布列表，或缓存里本来就有日志。
            // 榜单兜底只能补出「有安装量、没日志」的假完整结果（哪怕它带了一条最新版摘要），
            // 写进缓存后一小时内都会显示这条兜底日志，网络恢复了也刷不出来。
            val notesMeaningful = releases != null || cachedNotes.isNotEmpty()
            if (stats.stars != null && stats.downloads != null && notesMeaningful) {
                runCatching { writeRepoStatsCache(key, stats) }
                    .onFailure { FileLogger.w(TAG, "写入插件仓库缓存失败: ${plugin.id}", it) }
            }
            stats
        }
    }

    /**
     * 把这次指标请求的原始返回写进文件日志：星标、每条 Release 的 tag/标题/时间/assets 与正文。
     * 只在失败排查时需要，正常路径下也一并记录，方便用户在设备上看完整结果。
     */
    private fun logRepoStatsResponse(
        plugin: PluginIndexPlugin,
        info: GitHubRepo?,
        releases: List<GitHubRelease>?,
        cached: PluginRepoStats?,
        published: PluginStoreMetrics?
    ) {
        val builder = StringBuilder()
        builder.append("插件 ").append(plugin.id).append(" 仓库 ").append(plugin.repository).append('\n')
        builder.append("星标返回: ").append(info?.stargazersCount ?: "失败").append('\n')
        builder.append("缓存星标: ").append(cached?.stars ?: "-")
            .append(" 缓存下载量: ").append(cached?.downloads ?: "-").append('\n')
        builder.append("索引兜底: 星标=").append(published?.stars ?: "-")
            .append(" 下载量=").append(published?.downloads ?: "-").append('\n')
        builder.append("索引兜底日志: ")
            .append(published?.latestRelease?.tag?.takeIf { it.isNotBlank() } ?: "无").append('\n')
        if (releases == null) {
            builder.append("发布列表返回: 失败\n")
        } else {
            builder.append("发布列表返回: ").append(releases.size).append(" 条\n")
            releases.forEachIndexed { index, release ->
                builder.append("  [").append(index).append("] ").append(release.tagName)
                    .append(" name=").append(release.name)
                    .append(" publishedAt=").append(release.publishedAt ?: "-")
                    .append(" draft=").append(release.draft)
                    .append(" prerelease=").append(release.prerelease)
                    .append(" assets=").append(
                        release.assets.joinToString(",") { "${it.name}(${it.downloadCount}/${it.size})" }
                    )
                    .append('\n')
                release.body.lineSequence().forEach { line ->
                    builder.append("    | ").append(line).append('\n')
                }
            }
        }
        builder.append("累计下载量: ").append(
            releases?.let { sumPluginDownloads(plugin.id, it) } ?: "未算出"
        )
        FileLogger.i(TAG, builder.toString())
    }

    /**
     * 取仓库的发布列表（最多 [MAX_RELEASE_PAGES] 页），[REPO_RELEASES_CACHE_TTL_MS] 内复用。
     *
     * 值用 Mutex 串行化：两路并发进来时后者等前者把缓存填好，直接拿到同一份结果，
     * 不会各下一次。解析安装包只需要其中一页，但一并缓存整份更划算——指标统计本来就要全量。
     */
    private suspend fun repoReleases(
        owner: String,
        repo: String,
        forceRefresh: Boolean = false
    ): List<GitHubRelease> {
        val key = "${owner.lowercase()}/${repo.lowercase()}"
        val lock = repoReleasesLocks.computeIfAbsent(key) { Mutex() }
        return lock.withLock {
            val cached = repoReleasesCache[key]
            if (!forceRefresh && cached != null && cached.expiresAt > System.currentTimeMillis()) {
                return@withLock cached.releases
            }
            val releases = fetchAllRepoReleases(owner, repo)
            repoReleasesCache[key] =
                CachedRepoReleases(releases, System.currentTimeMillis() + REPO_RELEASES_CACHE_TTL_MS)
            releases
        }
    }

    /** 逐页拉发布列表（每页 100，最多 3 页），和上游 AiCode 的 fetchAllReleases 一致。 */
    private suspend fun fetchAllRepoReleases(owner: String, repo: String): List<GitHubRelease> {
        val all = mutableListOf<GitHubRelease>()
        for (page in 1..MAX_RELEASE_PAGES) {
            val batch = apiGet<List<GitHubRelease>>(
                apiCandidates(
                    GITHUB_API + "/repos/$owner/$repo/releases?per_page=$MAX_RELEASES&page=$page"
                )
            )
            all += batch
            if (batch.size < MAX_RELEASES) break
        }
        return all
    }

    /** 取消正在进行的包下载；没有下载时是空操作（下次 download 会自动复位）。 */
    fun cancelActiveDownload() {
        downloadCancelled.set(true)
        activeDownloadCall?.cancel()
    }

    /** [onProgress] 默认 no-op，保证 share / updateAll 等既有调用点零改动。 */
    suspend fun download(
        asset: PluginReleaseAsset,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }
    ): DownloadedPluginPackage = withContext(Dispatchers.IO) {
        downloadCancelled.set(false)
        if (asset.size > MAX_ARCHIVE_BYTES) {
            throw PluginIndexException("资产超过上限: ${asset.size}")
        }
        // 直链包（package_url）不带大小，size=0 时按上限约束；常规包按声明大小精确校验。
        val maxBytes = if (asset.size > 0) asset.size else MAX_ARCHIVE_BYTES
        val bytes = getBytes(
            mirrorCandidates(asset.url),
            maxBytes,
            noCache = true,
            expectedSize = asset.size.takeIf { it > 0 },
            expectZip = true,
            onProgress = onProgress
        )
        val file = File(context.cacheDir, "plugin-${sha256(bytes).take(16)}.zip")
        file.writeBytes(bytes)
        DownloadedPluginPackage(file, asset)
    }

    private fun assetName(id: String, version: String): String = "${id}_$version.zip"

    private fun assetVersion(id: String, name: String): String? {
        val prefix = "${id}_"
        if (!name.startsWith(prefix) || !name.endsWith(".zip")) return null
        val version = name.removePrefix(prefix).removeSuffix(".zip")
        return version.takeIf { !it.startsWith("v") && SemVer.parse(it) != null }
    }

    /** 累计该插件在已拉取 Release（最多 100 个）中的 zip 资产下载量；没有匹配资产返回 null。 */
    private fun sumPluginDownloads(id: String, releases: List<GitHubRelease>): Long? {
        val counts = releases.asSequence()
            .filterNot { it.draft }
            .flatMap { it.assets.asSequence() }
            .filter { it.name.startsWith("${id}_") && it.name.endsWith(".zip") }
            .map { it.downloadCount }
            .toList()
        return if (counts.isEmpty()) null else counts.sum()
    }

    /** 只保留包含该插件资产的 Release，按接口返回的新到旧顺序截取更新日志。 */
    private fun pluginReleaseNotes(id: String, releases: List<GitHubRelease>): List<PluginReleaseNote> =
        releases.asSequence()
            .filterNot { it.draft }
            .filter { release ->
                release.assets.any { it.name.startsWith("${id}_") && it.name.endsWith(".zip") }
            }
            .take(MAX_RELEASE_NOTES)
            .map { release ->
                PluginReleaseNote(
                    tag = release.tagName.ifBlank { release.name },
                    title = release.name.takeIf { it.isNotBlank() && it != release.tagName },
                    publishedAt = release.publishedAt,
                    body = release.body,
                    prerelease = release.prerelease
                )
            }
            .toList()

    /**
     * 快照里的最新一版 → 一条更新日志。版本号与正文都为空时返回 null，
     * 免得详情页多出一张什么都没有的卡片。
     */
    private fun StoreRankingLatestRelease.toReleaseNote(): PluginReleaseNote? {
        if (version.isBlank() && notes.isBlank()) return null
        return PluginReleaseNote(
            tag = version,
            title = name?.takeIf { it.isNotBlank() && it != version },
            publishedAt = publishedAt,
            body = notes,
            prerelease = false
        )
    }

    private fun repoStatsCacheFile(key: String): File =
        File(File(context.filesDir, REPO_STATS_CACHE_DIR), sha256(key.toByteArray()).take(32) + ".json")

    private fun readRepoStatsCache(key: String): PluginRepoStats? = runCatching {
        val file = repoStatsCacheFile(key)
        if (!file.isFile) return@runCatching null
        val doc = Json.decodeFromString<RepoStatsCacheDoc>(file.readText())
        PluginRepoStats(
            stars = doc.stars,
            downloads = doc.downloads,
            releases = doc.releases.map {
                PluginReleaseNote(it.tag, it.title, it.publishedAt, it.body, it.prerelease)
            },
            fetchedAt = doc.fetchedAt,
            notesFetched = doc.notesFetched
        )
    }.getOrNull()

    private fun writeRepoStatsCache(key: String, stats: PluginRepoStats) {
        val doc = RepoStatsCacheDoc(
            fetchedAt = stats.fetchedAt,
            stars = stats.stars,
            downloads = stats.downloads,
            notesFetched = stats.notesFetched,
            releases = stats.releases.map {
                RepoStatsNoteDoc(it.tag, it.title, it.publishedAt, it.body, it.prerelease)
            }
        )
        val file = repoStatsCacheFile(key)
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(Json.encodeToString(doc))
        if (!temp.renameTo(file)) {
            file.delete()
            temp.renameTo(file)
        }
    }

    private fun parseGitHubRepo(repository: String): Pair<String, String>? {
        val uri = runCatching { URI(repository) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.host != "github.com") return null
        val segments = uri.path.trim('/').split('/')
        if (segments.size != 2 || segments.any { it.isBlank() }) return null
        return segments[0] to segments[1].removeSuffix(".git")
    }

    private inline fun <reified T> apiGet(url: String): T = apiGet(listOf(url))

    /**
     * 按顺序尝试多个地址（镜像优先，直连兜底），全部失败抛最后一个地址的异常。
     *
     * 镜像常把错误页以 200 返回、或者直接 4xx，这类失败必须立刻落到下一个候选，
     * 而不是把整次请求判死——否则「填了镜像」比直连更容易失败，详情页几秒就报错。
     */
    private inline fun <reified T> apiGet(
        urls: List<String>,
        client: OkHttpClient = http
    ): T {
        require(urls.isNotEmpty())
        var lastError: Exception? = null
        for (url in urls) {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "aiverse-plugin-index")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw NoMatchingReleaseException("GitHub 请求失败: HTTP ${response.code}")
                    }
                    val body = response.body?.string() ?: throw NoMatchingReleaseException("GitHub 响应为空")
                    return try {
                        GitHubJson.decodeFromString<T>(body)
                    } catch (e: Exception) {
                        // 带上长度与首个片段：解析失败有三种常见来源——GitHub 的字段是 null、
                        // 代理把错误页以 200 返回、响应被截断，只有看到内容才能分辨。
                        FileLogger.w(
                            TAG,
                            "GitHub 响应解析失败: $url status=${response.code} " +
                                "ct=${response.header("Content-Type")} len=${body.length} " +
                                "head=${body.take(120).replace('\n', ' ')}",
                            e
                        )
                        throw NoMatchingReleaseException("GitHub 响应解析失败")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: NoMatchingReleaseException("所有地址均失败")
    }

    private fun getBytes(
        url: String,
        maxBytes: Long,
        noCache: Boolean,
        expectedSize: Long? = null,
        expectZip: Boolean = false,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }
    ): ByteArray = getBytes(listOf(url), maxBytes, noCache, expectedSize, expectZip, onProgress)

    /**
     * 按顺序尝试 [urls]（首个常为镜像地址，其后为备用节点与直连），第一个成功的返回；
     * 全部失败则抛最后一个地址的异常。镜像返回 HTML 错误页或非 2xx 时状态码不为成功，
     * 自然落到下一个地址，与 [ApkDownloader] 的多地址回退约定一致。
     */
    private fun getBytes(
        urls: List<String>,
        maxBytes: Long,
        noCache: Boolean,
        expectedSize: Long? = null,
        expectZip: Boolean = false,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }
    ): ByteArray {
        require(urls.isNotEmpty())
        var lastError: IOException? = null
        for (url in urls) {
            try {
                return getBytesSingle(url, maxBytes, noCache, expectedSize, expectZip, onProgress)
            } catch (e: PluginDownloadCancelledException) {
                throw e
            } catch (e: IOException) {
                lastError = e
            }
        }
        throw lastError ?: IOException("所有地址均失败")
    }

    private fun getBytesSingle(
        url: String,
        maxBytes: Long,
        noCache: Boolean,
        expectedSize: Long? = null,
        expectZip: Boolean = false,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }
    ): ByteArray {
        val builder = Request.Builder().url(url).header("User-Agent", "aiverse-plugin-index")
        if (noCache) builder.cacheControl(CacheControl.Builder().noCache().build())
        val call = downloadHttp.newCall(builder.build())
        activeDownloadCall = call
        try {
            return readResponse(call, url, maxBytes, expectedSize, expectZip, onProgress)
        } finally {
            activeDownloadCall = null
        }
    }

    private fun readResponse(
        call: Call,
        url: String,
        maxBytes: Long,
        expectedSize: Long?,
        expectZip: Boolean,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): ByteArray = call.execute().use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code, url)
            val body = response.body ?: throw IOException("空响应: $url")
            val declared = body.contentLength()
            // declared == -1 表示长度未知（chunked，或 gzip 被 OkHttp 透明解压后长度不可知），
            // 此时不能拿长度与下载字节比对，仅靠魔数（包下载场景）与上层解析兜底。
            if (declared > maxBytes) throw PluginIndexException("响应超过大小限制: $url")
            if (expectedSize != null && declared > 0 && declared != expectedSize) {
                throw IOException("响应大小 $declared 与声明 $expectedSize 不一致")
            }
            // 分母未知（declared<=0 且无 expectedSize）时为 0，节流回调统一上报 (0, 0) 让 UI 显示 0%。
            val total = if (declared > 0) declared else expectedSize ?: 0L
            fun notifyProgress(bytes: Long) {
                if (total > 0) onProgress(bytes, total) else onProgress(0, 0)
            }
            val stream = body.byteStream()
            val output = java.io.ByteArrayOutputStream(if (declared in 1..maxBytes) declared.toInt() else 8192)
            val buffer = ByteArray(64 * 1024)
            // 每个地址独立计数，换地址重试不会跨地址累积导致百分比虚高。
            var downloaded = 0L
            var lastNotify = 0L
            notifyProgress(downloaded)
            while (true) {
                if (downloadCancelled.get()) throw PluginDownloadCancelledException()
                val read = stream.read(buffer)
                if (read < 0) break
                downloaded += read
                if (downloaded > maxBytes) throw PluginIndexException("响应超过大小限制: $url")
                output.write(buffer, 0, read)
                val now = System.currentTimeMillis()
                if (now - lastNotify >= PROGRESS_INTERVAL_MS) {
                    lastNotify = now
                    notifyProgress(downloaded)
                }
            }
            // 完整性校验：慢网下代理/连接可能在传完前提前关闭，流以 -1 收尾却只拿到半截数据。
            // 不拦下来的话，残缺字节会被当成成功包写盘，再被解压层误报「不是有效 ZIP」。
            // 取得到可信长度就必须与之一致；不一致视为该地址失败，换下一个镜像重试。
            val expectedLength = expectedSize ?: if (declared > 0) declared else null
            if (expectedLength != null && downloaded != expectedLength) {
                throw IOException("响应大小 $downloaded 与声明 $expectedLength 不一致: $url")
            }
            val bytes = output.toByteArray()
            if (expectZip && !isZipMagic(bytes)) {
                throw IOException("响应不是有效的 ZIP 压缩包: $url")
            }
            // 下载完成强制到 100%（分母未知时也保证 UI 走满）。
            onProgress(downloaded, downloaded)
            return bytes
        }

    /** 识别普通归档 / 空归档(EOCD) / 分卷压缩三种 ZIP 头魔数（`PK\x03\x04`、`PK\x05\x06`、`PK\x07\x08`）。 */
    private fun isZipMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        if (bytes[0] != 0x50.toByte() || bytes[1] != 0x4B.toByte()) return false
        return (bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()) ||
            (bytes[2] == 0x05.toByte() && bytes[3] == 0x06.toByte()) ||
            (bytes[2] == 0x07.toByte() && bytes[3] == 0x08.toByte())
    }

    private fun isIndexCacheFresh(lastFetchedAt: Long, now: Long): Boolean =
        lastFetchedAt > 0L && now - lastFetchedAt < INDEX_CACHE_TTL_MS

    private fun logoCacheFile(url: String): File? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.host.isNullOrBlank()) return null
        return File(logoCacheRoot, sha256(url.toByteArray(Charsets.UTF_8)) + ".img")
    }

    /** 读缓存条目：位图解不出来就删掉重来；超过有效期标记为过期但不删，弱网时还能先垫着。 */
    private fun logoCacheEntry(file: File): PluginLogoCacheEntry? {
        if (!file.isFile || file.length() == 0L) return null
        val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { android.graphics.BitmapFactory.decodeFile(file.absolutePath, options) }
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            file.delete()
            return null
        }
        val fresh = System.currentTimeMillis() - file.lastModified() < LOGO_CACHE_TTL_MS
        return PluginLogoCacheEntry(file = file, isFresh = fresh)
    }

    private suspend fun downloadLogo(url: String, file: File) {
        // 图标同样镜像优先，镜像失败直接回源，避免一张图被镜像的偶发 5xx 卡死。
        val bytes = getBytes(mirrorCandidates(url), MAX_LOGO_BYTES, noCache = true)
        val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }
        if (options.outWidth <= 0 || options.outHeight <= 0) throw IOException("插件图标格式无效")
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        try {
            temp.writeBytes(bytes)
            if (!temp.renameTo(file)) throw IOException("无法写入插件图标缓存")
        } finally {
            temp.delete()
        }
    }

    private fun cacheFile(source: PluginIndexSource): File = File(File(cacheRoot, source.id), "index.json")

    private fun writeCache(file: File, bytes: ByteArray) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeBytes(bytes)
        temp.renameTo(file)
    }

    private fun readCache(file: File): PluginIndexDocument? {
        if (!file.isFile) return null
        return runCatching { PluginIndexParser.parse(file.readBytes()) }.getOrNull()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Serializable
    private data class GitHubContent(
        val name: String,
        val path: String,
        val type: String,
        val size: Long = 0
    )

    /**
     * GitHub Release（只声明用得到的字段）。
     *
     * `draft` 必须显式读：草稿 release 的 asset 对外不可下载，混进候选会拿到 404。
     * `prerelease` 不排除：AiCode 生态里有插件只在预发布里发包，排除反而找不到。
     */
    @Serializable
    private data class GitHubRelease(
        @SerialName("tag_name") val tagName: String = "",
        val name: String = "",
        val body: String = "",
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        @SerialName("published_at") val publishedAt: String? = null,
        val assets: List<GitHubAsset> = emptyList()
    )

    /** 仓库指标的磁盘缓存文档：字段与 [PluginRepoStats] 一一对应。 */
    @Serializable
    private data class RepoStatsCacheDoc(
        val fetchedAt: Long,
        val stars: Int? = null,
        val downloads: Long? = null,
        /** 日志是否权威；旧缓存没有这个字段，读回来按「否」处理，下次仍会补拉。 */
        val notesFetched: Boolean = false,
        val releases: List<RepoStatsNoteDoc> = emptyList()
    )

    @Serializable
    private data class RepoStatsNoteDoc(
        val tag: String,
        val title: String? = null,
        val publishedAt: String? = null,
        val body: String = "",
        val prerelease: Boolean = false
    )

    /** 仓库信息：详情页只用到星标数。 */
    @Serializable
    private data class GitHubRepo(
        @SerialName("stargazers_count") val stargazersCount: Int = 0
    )

    /** Release 里的 asset；`browser_download_url` 已含完整多段路径，直接拿来下载。 */
    @Serializable
    private data class GitHubAsset(
        val name: String,
        @SerialName("browser_download_url") val browserDownloadUrl: String,
        val size: Long = 0,
        @SerialName("download_count") val downloadCount: Long = 0
    )

    /** 带状态码的 HTTP 失败：区分「这条来源根本没有该文件」与临时失败。 */
    private class HttpStatusException(val statusCode: Int, url: String) : IOException("HTTP $statusCode: $url")

    private class StoreRankingProbe {
        val lock = Mutex()

        @Volatile
        var missing: Boolean = false
        var lastFailedAt: Long = 0
    }

    @Serializable
    private data class StoreRankingDocument(
        @SerialName("schema_version") val schemaVersion: Int,
        @SerialName("generated_at") val generatedAt: String,
        val plugins: Map<String, StoreRankingEntry>,
        val periods: List<StoreRankingPeriodDocument>
    )

    @Serializable
    private data class StoreRankingPeriodDocument(
        @SerialName("starts_at") val startsAt: String,
        val recommendations: List<String>
    )

    @Serializable
    private data class StoreRankingEntry(
        val score: JsonPrimitive,
        val repository: String,
        val recommendation: List<JsonPrimitive>,
        val stars: Int? = null,
        val downloads: Long? = null,
        @SerialName("latest_release") val latestRelease: StoreRankingLatestRelease? = null
    )

    /**
     * 快照里的最新一版摘要。工作流只放这一条，正文已在生成侧截断；
     * 字段全部给默认值，缺字段的旧快照不会让整份榜单解析失败。
     */
    @Serializable
    private data class StoreRankingLatestRelease(
        val version: String = "",
        val name: String? = null,
        @SerialName("published_at") val publishedAt: String? = null,
        val downloads: Long? = null,
        val notes: String = "",
        val truncated: Boolean = false
    )

    private fun rawUrl(owner: String, repo: String, path: String): String =
        "$GITHUB_RAW/$owner/$repo/$DEFAULT_BRANCH/$path"

    /**
     * 从索引地址推导同仓库的榜单地址：只有 `raw.githubusercontent.com/<owner>/<repo>/...`
     * 与 `github.com/<owner>/<repo>/raw/...` 这两种形态能确定 owner/repo，其余（自建镜像、
     * 用户自加来源）一律不猜。
     */
    private fun storeRankingUrl(indexUrl: String): String? {
        val url = indexUrl.toHttpUrlOrNull() ?: return null
        if (!url.isHttps || url.port != 443 || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        val path = url.pathSegments
        val rawFile = when (url.host) {
            RAW_GITHUB_HOST -> path.size >= 4
            "github.com" -> path.size >= 5 && path[2] == "raw"
            else -> false
        }
        if (!rawFile || path.last().isBlank()) return null
        val (owner, repo) = path
        if (!GITHUB_OWNER.matches(owner) || !GITHUB_REPOSITORY.matches(repo)) return null
        return "https://$RAW_GITHUB_HOST/$owner/$repo/$STORE_RANKING_PATH"
    }

    private fun storeRankingCacheFile(source: PluginIndexSource): File =
        File(File(cacheRoot, source.id), STORE_RANKING_PATH)

    private fun readStoreRankingCache(file: File): PluginStoreRanking? = try {
        file.inputStream().use { input ->
            val size = input.channel.size()
            if (size !in 1L..MAX_INDEX_BYTES) return@use null
            val bytes = ByteArray(size.toInt())
            DataInputStream(input).readFully(bytes)
            if (input.read() == -1) parseStoreRanking(bytes) else null
        }
    } catch (_: IOException) {
        null
    }

    private fun writeStoreRankingCache(file: File, bytes: ByteArray) {
        val dir = requireNotNull(file.parentFile)
        dir.mkdirs()
        val temp = File.createTempFile("${file.name}.", ".tmp", dir)
        try {
            temp.outputStream().use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            if (!temp.renameTo(file)) throw IOException("无法替换插件商店排行缓存")
        } finally {
            temp.delete()
        }
    }

    /**
     * 解析并严格校验榜单：schema 版本、UTC 时间、时段数量与 6 小时边界、插件 id、
     * 仓库形态、热度数值、推荐名单长度。任一不符都整体作废——宁可不显示热榜，
     * 也不把错位的数据当成真榜。
     */
    private fun parseStoreRanking(bytes: ByteArray): PluginStoreRanking? {
        val stats = try {
            PluginIndexJson.decodeFromString<StoreRankingDocument>(
                bytes.decodeToString(throwOnInvalidSequence = true)
            )
        } catch (_: IllegalArgumentException) {
            return null
        } catch (_: CharacterCodingException) {
            return null
        }
        if (stats.schemaVersion != STORE_RANKING_SCHEMA_VERSION ||
            stats.plugins.size > MAX_STORE_RANKING_ENTRIES
        ) return null
        val generatedAt = try {
            OffsetDateTime.parse(stats.generatedAt)
        } catch (_: DateTimeParseException) {
            return null
        }
        if (generatedAt.offset != ZoneOffset.UTC) return null
        val generatedInstant = generatedAt.toInstant()
        val now = Instant.now()
        if (generatedInstant > now.plusMillis(STORE_RANKING_CLOCK_SKEW_MS) ||
            generatedInstant < now.minusMillis(STORE_RANKING_MAX_AGE_MS)
        ) return null
        val periods = parseStoreRankingPeriods(
            stats.periods,
            generatedInstant.epochSecond,
            stats.plugins.keys
        ) ?: return null
        val scores = mutableMapOf<String, Double?>()
        val repositories = mutableMapOf<String, String>()
        val recommendationPriorities = mutableMapOf<String, List<Long>>()
        val metrics = mutableMapOf<String, PluginStoreMetrics>()
        for ((id, entry) in stats.plugins) {
            if (!PluginManifestParser.isValidPluginId(id) || !GITHUB_REPOSITORY_KEY.matches(entry.repository) ||
                entry.recommendation.size != periods.size
            ) return null
            val score = if (entry.score == JsonNull) null else {
                if (entry.score.isString) return null
                val number = entry.score.content.toDoubleOrNull() ?: return null
                if (!number.isFinite() || number < 0.0) return null
                number
            }
            scores[id] = score
            repositories[id] = entry.repository
            val stars = entry.stars?.takeIf { it >= 0 }
            val downloads = entry.downloads?.takeIf { it >= 0L }
            val latest = entry.latestRelease?.toReleaseNote()
            // 旧快照没有这些字段：不写空条目，避免和缓存里的同名榜单不等价。
            if (stars != null || downloads != null || latest != null) {
                metrics[id] = PluginStoreMetrics(stars, downloads, latest)
            }
            recommendationPriorities[id] = entry.recommendation.map { value ->
                val content = value.content
                val priority = content.toLongOrNull() ?: return null
                if (value.isString ||
                    priority !in -MAX_STORE_RECOMMENDATION_PRIORITY..MAX_STORE_RECOMMENDATION_PRIORITY ||
                    (content != priority.toString() && content != "-0")
                ) return null
                priority
            }
        }
        return PluginStoreRanking(
            scores,
            generatedInstant.toEpochMilli(),
            repositories,
            periods,
            recommendationPriorities,
            metrics
        )
    }

    /**
     * 校验时段名单：生成时刻所在时段之前的名额不算（当天已过），因此条数必须正好等于
     * 当天剩余时段数，且首段起点就是生成时刻所在时段，之后每段 +6 小时。
     */
    private fun parseStoreRankingPeriods(
        periods: List<StoreRankingPeriodDocument>,
        generatedAtSeconds: Long,
        pluginIds: Set<String>
    ): List<PluginStoreRankingPeriod>? {
        val elapsedInDay = Math.floorMod(
            generatedAtSeconds - STORE_RANKING_DAY_START_SECONDS,
            STORE_RANKING_PERIOD_SECONDS * STORE_RANKING_PERIODS_PER_DAY
        )
        val elapsedPeriods = (elapsedInDay / STORE_RANKING_PERIOD_SECONDS).toInt()
        if (periods.size != STORE_RANKING_PERIODS_PER_DAY - elapsedPeriods) return null
        val firstStart = generatedAtSeconds - elapsedInDay % STORE_RANKING_PERIOD_SECONDS
        return periods.mapIndexed { index, period ->
            val start = try {
                OffsetDateTime.parse(period.startsAt)
            } catch (_: DateTimeParseException) {
                return null
            }
            val ids = period.recommendations
            if (start.offset != ZoneOffset.UTC || start.nano != 0 ||
                start.toEpochSecond() != firstStart + index * STORE_RANKING_PERIOD_SECONDS ||
                ids.size > MAX_STORE_RANKING_RECOMMENDATIONS ||
                ids.toSet().size != ids.size || !pluginIds.containsAll(ids)
            ) return null
            PluginStoreRankingPeriod(start.toInstant().toEpochMilli(), ids)
        }
    }

    internal companion object {
        const val TAG = "PluginIndexClient"
        const val GITHUB_API = "https://api.github.com"
        const val GITHUB_RAW = "https://raw.githubusercontent.com"
        const val RAW_GITHUB_HOST = "raw.githubusercontent.com"
        val GITHUB_OWNER = Regex("[A-Za-z0-9-]+")
        val GITHUB_REPOSITORY = Regex("[A-Za-z0-9_.-]+")
        val GITHUB_REPOSITORY_KEY = Regex("[a-z0-9_.-]+/[a-z0-9_.-]+")
        const val DEFAULT_BRANCH = "main"
        const val PACKAGES_DIR = "packages"

        /** 榜单在索引仓库的路径：发布在 `data` 分支，与索引同 owner/repo。 */
        private const val STORE_RANKING_PATH = "data/stats.json"
        private const val STORE_RANKING_SCHEMA_VERSION = 3
        private const val STORE_RANKING_REFRESH_MS = 60L * 60 * 1000
        private const val STORE_RANKING_MAX_AGE_MS = 72L * 60 * 60 * 1000
        private const val STORE_RANKING_CLOCK_SKEW_MS = 5L * 60 * 1000

        /** 榜单时段以 UTC 20:00（北京 04:00）为一天起点，每 6 小时一段、共 4 段。 */
        private const val STORE_RANKING_DAY_START_SECONDS = 20L * 60 * 60
        private const val STORE_RANKING_PERIOD_SECONDS = 6L * 60 * 60
        private const val STORE_RANKING_PERIODS_PER_DAY = 4
        private const val MAX_STORE_RANKING_RECOMMENDATIONS = 4
        private const val MAX_STORE_RECOMMENDATION_PRIORITY = 1_000_000_000L

        /** 排行覆盖完整官方索引，因此与索引的插件数量上限一致。 */
        private const val MAX_STORE_RANKING_ENTRIES = 5_000

        /** 进度回调节流间隔，与 ApkDownloader 保持一致。 */
        const val PROGRESS_INTERVAL_MS = 100L
        /** 索引缓存有效期：一小时内重复进商店不再打网络。 */
        const val INDEX_CACHE_TTL_MS = 60L * 60 * 1000
        /** 商店图标本地缓存有效期：过期的先垫旧图，再异步回源。 */
        const val LOGO_CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
        /** 单张商店图标上限，与包内图标同一量级即可。 */
        const val MAX_LOGO_BYTES = 1L * 1024 * 1024

        /** 走镜像加速的 GitHub 域：索引/热榜(RAW)、插件包与 Release 资产、头像、API。 */
        val GITHUB_HOSTS = listOf(
            "github.com",
            "api.github.com",
            "raw.githubusercontent.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com",
            "codeload.github.com",
            "avatars.githubusercontent.com"
        )

        /** Release 回退时一次拉取的 release 数量上限；100 是 GitHub 单页最大允许值。 */
        const val MAX_RELEASES = 100
        /** 发布列表最多翻 3 页（300 条），与上游一致。 */
        const val MAX_RELEASE_PAGES = 3

        /** 仓库指标（星标/下载量/更新日志）内存缓存有效期。 */
        const val REPO_STATS_CACHE_TTL_MS = 60L * 60 * 1000
        /** 发布列表短时缓存有效期：详情页预解析与指标统计共用一份响应。 */
        const val REPO_RELEASES_CACHE_TTL_MS = 5L * 60 * 1000
        /** 只拿到半截指标（缺更新日志）时的重试冷却：避免每次重进详情页都白等一轮超时。 */
        const val REPO_STATS_RETRY_COOLDOWN_MS = 60L * 1000L
        /** 仓库指标磁盘缓存目录（filesDir 下），跨进程重启复用。 */
        private const val REPO_STATS_CACHE_DIR = "plugin-repo-stats"

        /** 更新日志最多展示最近多少条带插件资产的 Release。 */
        const val MAX_RELEASE_NOTES = 20

        /** 解析结果缓存有效期：期间重复点安装 / 检查更新不再请求 GitHub。 */
        const val RELEASE_CACHE_TTL_MS = 5 * 60 * 1000L
        const val MAX_INDEX_BYTES = 2L * 1024 * 1024
        /** 与 [com.aiverse.feature.plugins.data.PluginPackageReader.Limits.maxArchiveBytes] 保持一致。 */
        const val MAX_ARCHIVE_BYTES = 64L * 1024 * 1024
    }
}
