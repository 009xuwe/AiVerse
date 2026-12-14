package com.aiverse.core.net

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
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
 *
 * 密钥不再是 so 里一段可读常量：见 [attach] 与 `src/main/cpp/secret.cpp`——
 * native 侧把片段拼回原文密钥，再和「APK 签名证书指纹 + versionCode + 派生标签」
 * 做 HMAC-SHA256 派生出真正用于签名的 key。派生标签必须与 Worker 侧一致。
 */
object GhProxy {
    /** 默认镜像前缀：末尾斜杠必需，`BASE + url` 才是合法地址。 */
    const val BASE = "https://gh-proxy.xyz/"

    /** 镜像主机名。地址改写以它为准，用户手填带/不带尾斜杠均能命中。 */
    const val HOST = "gh-proxy.xyz"

    /**
     * 密钥方案编号：Worker 按它选派生规则与验签密钥（旧包不带这个头，走旧密钥）。
     * 升级派生方式时递增；老 keyId 在服务端下架即可让旧包失效。
     */
    const val KEY_ID = 2

    private const val TAG = "GhProxy"

    private const val APP_ID = "AiVerse"

    private val EMPTY_BODY_DIGEST: String = sha256Hex(ByteArray(0))

    /** 派生后的密钥（64 位十六进制文本）；[attach] 完成前为空，请求自动走直连。 */
    @Volatile
    private var key: String = ""

    /**
     * 请求头里的版本号。必须与派生时喂给 native 的 versionCode 是**同一个值**，
     * 否则服务端复算的 key 对不上。未 attach（如 JVM 单测）时退回 BuildConfig，
     * 此时 key 为空、不会真的发镜像请求。
     */
    @Volatile
    private var appVersion: Int = BuildConfig.VERSION_CODE

    @Volatile
    private var attached = false

    /**
     * 装载 so 并派生密钥，必须在任何镜像请求之前调用（见 [com.aiverse.AIEditorApp.onCreate]）。
     *
     * 派生输入取**运行期**的包签名证书指纹与 versionCode，不用 BuildConfig：
     * 重新签名或改版本号重打包都会派生出不同 key，服务端直接 401。
     * 任一步失败（so 缺失、ABI 不匹配、证书读不到）按未配置处理，安静退回直连。
     */
    fun attach(context: Context) {
        if (attached) return
        attached = true
        val derived = runCatching {
            val manager = context.packageManager
            val packageName = context.packageName
            val signer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.apkContentsSigners?.firstOrNull()
            } else {
                legacySigner(manager, packageName)
            }
            val certFingerprint = MessageDigest.getInstance("SHA-256")
                .digest((signer ?: error("APK 无签名信息")).toByteArray())
            val versionCode = versionCodeOf(manager, packageName)
            System.loadLibrary("aiverse_secret")
            val raw = nativeSign(versionCode, certFingerprint)
            appVersion = versionCode
            if (raw.size <= 1) "" else String(raw, Charsets.US_ASCII)
        }.onFailure {
            FileLogger.w(TAG, "镜像密钥不可用（${it.javaClass.simpleName}）：GitHub 请求将直连")
        }.getOrDefault("")
        key = derived
        // 诊断用：首次联网前能一眼看出密钥是派生了还是空的，避免把「直连」当「镜像失败」。
        // 这里只写状态，绝不写密钥内容，连长度也不写：日志会落盘到能直接翻看的目录。
        FileLogger.i(
            TAG,
            if (derived.isBlank()) "镜像密钥未注入：GitHub 请求将直连，镜像域名不可用"
            else "镜像密钥已派生（keyId=$KEY_ID）：命中 $HOST 的请求会带签名头",
        )
    }

    /** 与 [attach] 里的派生输入保持同一来源：都取运行期包信息，不取 BuildConfig。 */
    private fun versionCodeOf(manager: PackageManager, packageName: String): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.getPackageInfo(packageName, 0).longVersionCode.toInt()
        } else {
            legacyVersionCode(manager, packageName)
        }

    @Suppress("DEPRECATION")
    private fun legacyVersionCode(manager: PackageManager, packageName: String): Int =
        manager.getPackageInfo(packageName, 0).versionCode

    @Suppress("DEPRECATION")
    private fun legacySigner(manager: PackageManager, packageName: String): Signature? =
        manager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()

    /** 未配置时跳过，请求走直连。 */
    val enabled: Boolean get() = key.isNotBlank()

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
        val payload = APP_ID + timestamp + method.uppercase() + encodedPath + EMPTY_BODY_DIGEST + key
        val signature = Base64.getEncoder().encodeToString(sha256(payload.toByteArray()))
        return mapOf(
            "X-AppId" to APP_ID,
            // 方案号随请求发出，供服务端挑派生规则；它不进签名 payload ——
            // 换成别的值只会让服务端算出对不上的 key，验签照样失败。
            "X-Key-Id" to KEY_ID.toString(),
            // 版本号随请求发出：服务端据此复算派生 key，也用于版本白名单。
            // 取运行期包信息（见 appVersion），与喂给 native 的值同源。
            "X-App-Version" to appVersion.toString(),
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

    /** native 侧：拼装片段 → 派生 → 返回 64 字节十六进制文本（未配置时返回空数组）。 */
    private external fun nativeSign(versionCode: Int, certFingerprint: ByteArray): ByteArray

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun sha256Hex(bytes: ByteArray): String =
        sha256(bytes).joinToString("") { "%02x".format(it) }
}
