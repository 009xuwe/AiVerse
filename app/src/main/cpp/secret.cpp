#include <jni.h>

namespace {

// 构建期由 Gradle 生成的字节数组：密钥文本按 UTF-8 逐字节异或 0x5A，末尾补 0x00。
// 仓库里没有任何明文，`strings` 也扫不出可读内容。
// 这里只把原始字节交回去，解码在 Kotlin 侧做：密钥可能是任意字符，
// 直接 NewStringUTF 会因非法 UTF-8 触发 JNI abort。
const unsigned char kSecret[] = {
#include "secret_bytes.inc"
};

}  // namespace

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_aiverse_core_net_GhProxy_nativeSecret(JNIEnv *env, jobject /* thiz */) {
    const jsize length = static_cast<jsize>(sizeof(kSecret));
    jbyteArray bytes = env->NewByteArray(length);
    if (bytes != nullptr) {
        env->SetByteArrayRegion(bytes, 0, length,
                                reinterpret_cast<const jbyte *>(kSecret));
    }
    return bytes;
}
