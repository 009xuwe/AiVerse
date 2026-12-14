package com.aiverse.core.net

import com.aiverse.BuildConfig
import com.aiverse.core.util.FileLogger
import java.security.MessageDigest
import java.util.Base64
import okhttp3.Interceptor
import okhttp3.Response

/**
 * 自建 GitHub 加速镜像 `gh-proxy.xyz` 的接入。
 *
 * 镜像按 `BASE + 原始 GitHub 地址` 转发。
 */
object GhProxy {
    /** 默认镜像前缀：末尾斜杠必需，`BASE + url` 才是合法地址。 */
    const val BASE = "https://gh-proxy.xyz/"

    /** 镜像主机名。地址改写以它为准，用户手填带/不带尾斜杠均能命中。 */
    const val HOST = "gh-proxy.xyz"

    private const val TAG = "GhProxy"

    private const val APP_ID = "AiVerse"

    private val EMPTY_BODY_DIGEST: String = sha256Hex(ByteArray(0))

    /** 与 Gradle 的 writeGhProxySecretInc 保持一致：so 里的字节用它异或过。 */
    private const val SECRET_MASK = 0x5A

    /**
     * 密钥只存在于 libaiverse_secret.so，通过 JNI 取一次就缓存，Java 层不落常量。
     * so 里存的是「密钥文本 UTF-8 字节逐字节异或 0x5A」，末尾带一个 0x00，
     * 所以必须自己解码：密钥可能是任意字符，不能当 UTF-8 字符串直接取。
     * 加载失败（ABI 不匹配、被系统拦截、debug 包没编 so）按未配置处理，请求走直连。
     */
    private val secret: String by lazy {
        val value = runCatching {
            System.loadLibrary("aiverse_secret")
            val raw = nativeSecret()
            if (raw.size <= 1) {
                ""
            } else {
                String(
                    ByteArray(raw.size - 1) { index ->
                        (raw[index].toInt() xor SECRET_MASK).toByte()
                    },
                    Charsets.UTF_8,
                )
            }
        }.getOrDefault("")
        // 诊断用：首次联网前能一眼看出密钥是注入了还是空的，避免把「直连」当「镜像失败」。
        // 这里只写状态，绝不写密钥内容，连长度也不写：日志会落盘到能直接翻看的目录。
        FileLogger.i(
            TAG,
            if (value.isBlank()) "镜像密钥未注入：GitHub 请求将直连，镜像域名不可用"
            else "镜像密钥已注入：命中 ${HOST} 的请求会带签名头",
        )
        value
    }

    /** 未配置时跳过，请求走直连。 */
    val enabled: Boolean get() = secret.isNotBlank()

    /**
     * 把 GitHub 原始地址改写成镜像地址。已是镜像地址、非 http(s)、或未配置时原样返回。
     */
    fun rewrite(url: String): String {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return url
        if (url.startsWith(BASE)) return url
        if (url.contains("://$HOST/")) return url
        return BASE + url
    }

    /** 请求头；[nowSeconds] 仅测试注入固定时间用。 */
    fun headers(
        method: String,
        encodedPath: String,
        nowSeconds: Long = System.currentTimeMillis() / 1000
    ): Map<String, String> {
        val timestamp = nowSeconds.toString()
        val payload = APP_ID + timestamp + method.uppercase() + encodedPath + EMPTY_BODY_DIGEST + secret
        val signature = Base64.getEncoder().encodeToString(sha256(payload.toByteArray()))
        return mapOf(
            "X-AppId" to APP_ID,
            // 版本号随请求发出：服务端据此挑选验签用的密钥，也用于版本白名单。
            "X-App-Version" to BuildConfig.VERSION_CODE.toString(),
            "X-Timestamp" to timestamp,
            "X-Signature" to signature
        )
    }

    /**
     * 给所有发往 [HOST] 的请求加头。**必须用 `addNetworkInterceptor` 挂载**：
     * Release 资产下载会二次跳转，第二跳 path 已经变了，应用层拦截器每次 Call 只跑一次，
     * 覆盖不到；网络层拦截器逐跳执行才有效。
     */
    val networkInterceptor: Interceptor = Interceptor { chain ->
        val request = chain.request()
        val viaMirror = enabled && request.url.host == HOST
        val startedAt = System.currentTimeMillis()
        val response = if (!viaMirror) {
            chain.proceed(request)
        } else {
            val builder = request.newBuilder()
            headers(request.method, request.url.encodedPath).forEach { (name, value) ->
                builder.header(name, value)
            }
            chain.proceed(builder.build())
        }
        // 逐跳记录实际走的通道：镜像 / 直连，以及这一跳的状态码与耗时。
        FileLogger.i(
            TAG,
            "网络 ${if (viaMirror) "镜像" else "直连"} ${request.url.host}${request.url.encodedPath}" +
                " → ${response.code} ${System.currentTimeMillis() - startedAt}ms",
        )
        response
    }

    private external fun nativeSecret(): ByteArray

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun sha256Hex(bytes: ByteArray): String =
        sha256(bytes).joinToString("") { "%02x".format(it) }
}
