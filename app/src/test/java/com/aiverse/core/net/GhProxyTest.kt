package com.aiverse.core.net

import com.aiverse.BuildConfig
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Test

class GhProxyTest {

    /** 请求头：AppId / 方案号固定、版本号取 BuildConfig、签名是 SHA-256 的 Base64（32 字节 → 44 字符）。 */
    @Test
    fun headers_carry_app_id_version_and_signature() {
        val headers = GhProxy.headers("get", "/repos/x/y/releases/download/v1/a.apk", nowSeconds = 1765600000L)

        assertEquals("AiVerse", headers["X-AppId"])
        assertEquals(GhProxy.KEY_ID.toString(), headers["X-Key-Id"])
        assertEquals(BuildConfig.VERSION_CODE.toString(), headers["X-App-Version"])
        assertEquals("1765600000", headers["X-Timestamp"])
        assertEquals(32, Base64.getDecoder().decode(headers["X-Signature"]).size)
    }

    /** JVM 单测里没有 so，取密钥必须安静地降级为空串，不能抛 UnsatisfiedLinkError。 */
    @Test
    fun enabled_is_false_without_native_library() {
        assertEquals(false, GhProxy.enabled)
    }
}
