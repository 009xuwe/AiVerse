#include <jni.h>

#include <cstddef>
#include <cstdint>
#include <cstring>

// 自建镜像 gh-proxy.xyz 的签名密钥：so 里不存在「整段可读的 key」。
//
//   1. 构建期把密钥拆成若干**长度不一**的片段，每段各自异或不同掩码（secret_fragments.inc）；
//   2. 运行期在栈上拼装，再和「包签名证书指纹 + versionCode + 派生标签」做 HMAC-SHA256
//      派生出真正用于签名的 key（二进制 → 十六进制文本交回 Kotlin）；
//   3. 同一份 so 里塞进一块伪随机垃圾和三个等长伪密钥（decoy_bytes.inc），
//      让「扫 so 里唯一那段随机字节」的脚本只能扫到一堆候选。
//
// 这不是密码学意义上的保护：客户端要自己算签名，密钥就一定能被提取出来。
// 这里买到的只是「提取成本」——从一条 readelf 抬到要读懂这套拆分与派生；
// 真正的止损手段是服务端的 keyId 吊销（见 GhProxy.KEY_ID）与短期票据。

namespace {

// ─────────────────────────── SHA-256 / HMAC ───────────────────────────
// 不依赖 libcrypto：Android 没有公开的 OpenSSL 头，为这点逻辑链一份第三方库不划算。

constexpr uint32_t kSha256K[64] = {
    0x428a2f98u, 0x71374491u, 0xb5c0fbcfu, 0xe9b5dba5u, 0x3956c25bu, 0x59f111f1u, 0x923f82a4u, 0xab1c5ed5u,
    0xd807aa98u, 0x12835b01u, 0x243185beu, 0x550c7dc3u, 0x72be5d74u, 0x80deb1feu, 0x9bdc06a7u, 0xc19bf174u,
    0xe49b69c1u, 0xefbe4786u, 0x0fc19dc6u, 0x240ca1ccu, 0x2de92c6fu, 0x4a7484aau, 0x5cb0a9dcu, 0x76f988dau,
    0x983e5152u, 0xa831c66du, 0xb00327c8u, 0xbf597fc7u, 0xc6e00bf3u, 0xd5a79147u, 0x06ca6351u, 0x14292967u,
    0x27b70a85u, 0x2e1b2138u, 0x4d2c6dfcu, 0x53380d13u, 0x650a7354u, 0x766a0abbu, 0x81c2c92eu, 0x92722c85u,
    0xa2bfe8a1u, 0xa81a664bu, 0xc24b8b70u, 0xc76c51a3u, 0xd192e819u, 0xd6990624u, 0xf40e3585u, 0x106aa070u,
    0x19a4c116u, 0x1e376c08u, 0x2748774cu, 0x34b0bcb5u, 0x391c0cb3u, 0x4ed8aa4au, 0x5b9cca4fu, 0x682e6ff3u,
    0x748f82eeu, 0x78a5636fu, 0x84c87814u, 0x8cc70208u, 0x90befffau, 0xa4506cebu, 0xbef9a3f7u, 0xc67178f2u,
};

inline uint32_t rotr(uint32_t x, int n) { return (x >> n) | (x << (32 - n)); }

void sha256(const uint8_t* msg, size_t len, uint8_t out[32]) {
    uint32_t h[8] = {
        0x6a09e667u, 0xbb67ae85u, 0x3c6ef372u, 0xa54ff53au,
        0x510e527fu, 0x9b05688cu, 0x1f83d9abu, 0x5be0cd19u,
    };

    auto compress = [&h](const uint8_t* p) {
        uint32_t w[64];
        for (int i = 0; i < 16; ++i) {
            w[i] = (static_cast<uint32_t>(p[i * 4]) << 24) |
                   (static_cast<uint32_t>(p[i * 4 + 1]) << 16) |
                   (static_cast<uint32_t>(p[i * 4 + 2]) << 8) |
                   static_cast<uint32_t>(p[i * 4 + 3]);
        }
        for (int i = 16; i < 64; ++i) {
            const uint32_t s0 = rotr(w[i - 15], 7) ^ rotr(w[i - 15], 18) ^ (w[i - 15] >> 3);
            const uint32_t s1 = rotr(w[i - 2], 17) ^ rotr(w[i - 2], 19) ^ (w[i - 2] >> 10);
            w[i] = w[i - 16] + s0 + w[i - 7] + s1;
        }
        uint32_t a = h[0], b = h[1], c = h[2], d = h[3];
        uint32_t e = h[4], f = h[5], g = h[6], hh = h[7];
        for (int i = 0; i < 64; ++i) {
            const uint32_t s1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
            const uint32_t ch = (e & f) ^ ((~e) & g);
            const uint32_t t1 = hh + s1 + ch + kSha256K[i] + w[i];
            const uint32_t s0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
            const uint32_t mj = (a & b) ^ (a & c) ^ (b & c);
            const uint32_t t2 = s0 + mj;
            hh = g; g = f; f = e; e = d + t1;
            d = c; c = b; b = a; a = t1 + t2;
        }
        h[0] += a; h[1] += b; h[2] += c; h[3] += d;
        h[4] += e; h[5] += f; h[6] += g; h[7] += hh;
    };

    size_t off = 0;
    while (len - off >= 64) {
        compress(msg + off);
        off += 64;
    }

    uint8_t tail[128];
    memset(tail, 0, sizeof(tail));
    const size_t rem = len - off;
    if (rem > 0) memcpy(tail, msg + off, rem);
    tail[rem] = 0x80;
    const size_t blocks = (rem < 56) ? 64 : 128;
    const uint64_t bits = static_cast<uint64_t>(len) * 8u;
    for (int i = 0; i < 8; ++i) {
        tail[blocks - 1 - i] = static_cast<uint8_t>(bits >> (8 * i));
    }
    compress(tail);
    if (blocks == 128) compress(tail + 64);

    for (int i = 0; i < 8; ++i) {
        out[i * 4] = static_cast<uint8_t>(h[i] >> 24);
        out[i * 4 + 1] = static_cast<uint8_t>(h[i] >> 16);
        out[i * 4 + 2] = static_cast<uint8_t>(h[i] >> 8);
        out[i * 4 + 3] = static_cast<uint8_t>(h[i]);
    }
}

/** 只服务于派生输入（≤ 64 字节），一次性拼完整块，不做流式。 */
void hmacSha256(const uint8_t* key, size_t keyLen, const uint8_t* msg, size_t msgLen, uint8_t out[32]) {
    uint8_t k[64];
    memset(k, 0, sizeof(k));
    if (keyLen > sizeof(k)) {
        sha256(key, keyLen, k);
    } else if (keyLen > 0) {
        memcpy(k, key, keyLen);
    }

    uint8_t pad[64];
    uint8_t buf[128];
    for (int i = 0; i < 64; ++i) pad[i] = static_cast<uint8_t>(k[i] ^ 0x36);
    memcpy(buf, pad, 64);
    if (msgLen > 0) memcpy(buf + 64, msg, msgLen);

    uint8_t inner[32];
    sha256(buf, 64 + msgLen, inner);

    for (int i = 0; i < 64; ++i) pad[i] = static_cast<uint8_t>(k[i] ^ 0x5c);
    memcpy(buf, pad, 64);
    memcpy(buf + 64, inner, 32);
    sha256(buf, 96, out);
}

/** 擦干净，并挡住「擦完又被当死代码优化掉」。 */
void wipe(void* p, size_t n) {
    volatile uint8_t* v = static_cast<volatile uint8_t*>(p);
    while (n-- > 0) *v++ = 0;
    asm volatile("" ::: "memory");
}

// ─────────────────────────── 片段拼装 ───────────────────────────

/** 一个密钥片段：数据、长度、自己的掩码。掩码与数据分开存，靠结构体串起来。 */
struct GhFrag {
    const uint8_t* data;
    uint8_t len;
    uint8_t mask;
};

// 构建期生成（见 :app:writeGhProxySecretInc）。没配置密钥时只有一个长度 0 的空片段。
#include "secret_fragments.inc"
// 等长伪密钥 + 一大块伪随机垃圾，只为让静态扫描找不到「唯一那段随机字节」。
#include "decoy_bytes.inc"

/**
 * 在栈上把片段拼回原始密钥。逐字节读、逐字节异或，掩码走 volatile，
 * 避免编译器把片段折成常量又重新写回 .rodata（那样等于没拆）。
 */
size_t assemble(uint8_t* out, size_t cap) {
    size_t n = 0;
    const size_t count = sizeof(kFrags) / sizeof(kFrags[0]);
    for (size_t i = 0; i < count; ++i) {
        const GhFrag& frag = kFrags[i];
        if (frag.data == nullptr || frag.len == 0) continue;
        const volatile uint8_t* p = frag.data;
        volatile uint8_t mask = frag.mask;
        for (uint8_t j = 0; j < frag.len && n < cap; ++j) {
            out[n++] = static_cast<uint8_t>(p[j] ^ mask);
        }
    }
    return n;
}

// ─────────────────────────── 垃圾数据 ───────────────────────────

/** 对噪声数据做一圈无意义的混合：唯一目的是让 kDecoy* 不被链接器丢掉。 */
__attribute__((noinline)) uint32_t churn(const uint8_t* p, size_t n, uint32_t seed) {
    uint32_t acc = seed | 1u;
    for (size_t i = 0; i < n; ++i) {
        acc = ((acc << 5) | (acc >> 27)) ^ (acc >> 3) ^ p[i];
        acc *= 0x9E3779B9u;
    }
    return acc;
}

__attribute__((noinline, used)) uint32_t decoyScatter(uint32_t seed) {
    uint32_t acc = churn(kDecoyBig, sizeof(kDecoyBig), seed);
    acc ^= churn(kDecoyKeyA, sizeof(kDecoyKeyA), acc);
    acc ^= churn(kDecoyKeyB, sizeof(kDecoyKeyB), acc);
    acc ^= churn(kDecoyKeyC, sizeof(kDecoyKeyC), acc);
    return acc;
}

// ─────────────────────────── 派生与 JNI ───────────────────────────

/**
 * 派生标签：native 与 Worker 两侧必须逐字一致。改标签等于换一代密钥，
 * 老包会全部 401 —— 所以它带方案号 v2，与 GhProxy.KEY_ID 对应。
 */
constexpr char kDeriveLabel[] = "AiVerse|gh-proxy|v2";

/**
 * key = hex( HMAC-SHA256(原文密钥, 证书指纹(32) || versionCode(4 大端) || 标签) )
 *
 * 绑证书指纹的意义：换签名重新打包会派生出完全不同的 key，服务端直接 401；
 * 想继续白嫖就得保留原签名，门槛从「重打一次包」变成「拿不到私钥就没办法」。
 */
jbyteArray deriveKey(JNIEnv* env, jint versionCode, jbyteArray certSha) {
    uint8_t root[128];
    const size_t rootLen = assemble(root, sizeof(root));

    // 垃圾数据在派生路径上真被走一遍：既保住符号，也不至于让调用关系一眼看穿。
    if (decoyScatter(static_cast<uint32_t>(rootLen)) == 0xDEADBEEFu) {
        wipe(root, sizeof(root));
        return env->NewByteArray(0);
    }

    if (rootLen == 0 || certSha == nullptr || env->GetArrayLength(certSha) != 32) {
        wipe(root, sizeof(root));
        return env->NewByteArray(0);
    }

    uint8_t msg[64];
    env->GetByteArrayRegion(certSha, 0, 32, reinterpret_cast<jbyte*>(msg));
    size_t off = 32;
    msg[off++] = static_cast<uint8_t>((versionCode >> 24) & 0xFF);
    msg[off++] = static_cast<uint8_t>((versionCode >> 16) & 0xFF);
    msg[off++] = static_cast<uint8_t>((versionCode >> 8) & 0xFF);
    msg[off++] = static_cast<uint8_t>(versionCode & 0xFF);
    const size_t labelLen = sizeof(kDeriveLabel) - 1;
    memcpy(msg + off, kDeriveLabel, labelLen);
    off += labelLen;

    uint8_t digest[32];
    hmacSha256(root, rootLen, msg, off, digest);

    // 回给 Kotlin 的是十六进制文本：签名 payload 是字符串拼接，二进制会破坏编码。
    jbyteArray result = env->NewByteArray(64);
    if (result != nullptr) {
        jbyte* dst = env->GetByteArrayElements(result, nullptr);
        if (dst != nullptr) {
            static const char kHex[] = "0123456789abcdef";
            for (int i = 0; i < 32; ++i) {
                dst[i * 2] = static_cast<jbyte>(kHex[digest[i] >> 4]);
                dst[i * 2 + 1] = static_cast<jbyte>(kHex[digest[i] & 0x0F]);
            }
            env->ReleaseByteArrayElements(result, dst, 0);
        }
    }

    wipe(root, sizeof(root));
    wipe(msg, sizeof(msg));
    wipe(digest, sizeof(digest));
    return result;
}

jbyteArray nativeSign(JNIEnv* env, jclass /* clazz */, jint versionCode, jbyteArray certSha) {
    return deriveKey(env, versionCode, certSha);
}

// 不导出 Java_com_aiverse_core_net_GhProxy_xxx 这种一眼能定位的符号：
// 走 JNI_OnLoad 动态注册，符号表里只剩一个 JNI_OnLoad。
const JNINativeMethod kMethods[] = {
    {"nativeSign", "(I[B)[B", reinterpret_cast<void*>(nativeSign)},
};

}  // namespace

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* /* reserved */) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK || env == nullptr) {
        return JNI_ERR;
    }
    jclass clazz = env->FindClass("com/aiverse/core/net/GhProxy");
    if (clazz == nullptr) {
        return JNI_ERR;
    }
    if (env->RegisterNatives(clazz, kMethods, 1) != JNI_OK) {
        return JNI_ERR;
    }
    return JNI_VERSION_1_6;
}
