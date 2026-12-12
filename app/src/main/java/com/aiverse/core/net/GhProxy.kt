package com.aiverse.core.net

import com.aiverse.BuildConfig
import java.security.MessageDigest
import java.util.Base64
import okhttp3.Interceptor
import okhttp3.Response

/**
 * 自建 GitHub 加速镜像 `gh.qlyyz.xyz` 的签名接入。
 *
 * 镜像按 `BASE + 原始 GitHub 地址` 转发，只服务本项目的仓库，并对 raw / api / Release 下载
 * 校验三个请求头，防止被别人白嫖带宽：
 *
 * | 请求头 | 值 |
 * | --- | --- |
 * | `X-AppId` | 固定 `AiVerse` |
 * | `X-Timestamp` | 秒级 Unix 时间戳（服务端窗口 ±300 秒，依赖设备时间准确） |
 * | `X-Signature` | `Base64(SHA256(AppId + Timestamp + Method + Path + SHA256("")hex + 密钥))` |
 *
 * `Path` 取请求路径（不含查询串），`Method` 大写；密钥只在客户端持有，构建期由
 * `GH_PROXY_SECRET` 注入到 [BuildConfig.GH_PROXY_SECRET]，仓库里没有明文。
 *
 * 接入三件事：[rewrite] 把 GitHub 地址改写成镜像地址，[networkInterceptor] 给发往镜像的每一跳补签名，
 * 两者都不区分「默认镜像」还是「用户手填的镜像」——只要主机名是 [HOST] 就签。
 */
object GhProxy {
    /** 默认镜像前缀：末尾斜杠必需，`BASE + url` 才是合法地址。 */
    const val BASE = "https://gh.qlyyz.xyz/"

    /** 镜像主机名。改写与签名都以它为准，用户手填带/不带尾斜杠均能命中。 */
    const val HOST = "gh.qlyyz.xyz"

    private const val APP_ID = "AiVerse"

    /** 空请求体的 SHA-256（十六进制小写）。插件商店与更新检查都是 GET，body 恒为空。 */
    private val EMPTY_BODY_DIGEST: String = sha256Hex(ByteArray(0))

    /** 密钥为空（本地构建没注入、或 fork PR 拿不到 Secrets）时不签名，请求自然落到直连兜底。 */
    val enabled: Boolean get() = BuildConfig.GH_PROXY_SECRET.isNotBlank()

    /**
     * 把 GitHub 原始地址改写成镜像地址。已是镜像地址、非 http(s)、或未配置时原样返回。
     */
    fun rewrite(url: String): String {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return url
        if (url.startsWith(BASE)) return url
        if (url.contains("://$HOST/")) return url
        return BASE + url
    }

    /** 三个签名头；[nowSeconds] 仅测试注入固定时间用。 */
    fun headers(
        method: String,
        encodedPath: String,
        nowSeconds: Long = System.currentTimeMillis() / 1000
    ): Map<String, String> {
        val timestamp = nowSeconds.toString()
        val payload = APP_ID + timestamp + method.uppercase() + encodedPath + EMPTY_BODY_DIGEST +
            BuildConfig.GH_PROXY_SECRET
        val signature = Base64.getEncoder().encodeToString(sha256(payload.toByteArray()))
        return mapOf(
            "X-AppId" to APP_ID,
            "X-Timestamp" to timestamp,
            "X-Signature" to signature
        )
    }

    /**
     * 给所有发往 [HOST] 的请求补签名。**必须用 `addNetworkInterceptor` 挂载**：
     *
     * 镜像把 Release 资产的 302 也伪造成自家路径（`Location: /https://release-assets...`），
     * 第二跳仍落在 [HOST] 上、但 path 变了、旧签名作废。应用层拦截器每次 Call 只跑一次，
     * 覆盖不到这跳；网络层拦截器逐跳执行，才能现算时间戳与签名（实测二跳 206 正常）。
     *
     * 用 [okhttp3.HttpUrl.encodedPath] 而不是手工拼 path：它和镜像侧 `url.pathname` 是同一段
     * 百分号编码结果，签名才能对上。
     */
    val networkInterceptor: Interceptor = Interceptor { chain ->
        val request = chain.request()
        if (!enabled || request.url.host != HOST) {
            chain.proceed(request)
        } else {
            val builder = request.newBuilder()
            headers(request.method, request.url.encodedPath).forEach { (name, value) ->
                builder.header(name, value)
            }
            chain.proceed(builder.build())
        }
    }

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun sha256Hex(bytes: ByteArray): String =
        sha256(bytes).joinToString("") { "%02x".format(it) }
}
