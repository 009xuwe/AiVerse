#include <jni.h>

namespace {

// 构建期由 Gradle 生成的字节数组，末尾带 0x00；仓库里没有任何明文。
// 以 unsigned char 存放而不是字符串字面量，`strings` 扫不出可读内容。
const unsigned char kSecret[] = {
#include "secret_bytes.inc"
};

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_aiverse_core_net_GhProxy_nativeSecret(JNIEnv *env, jobject /* thiz */) {
    return env->NewStringUTF(reinterpret_cast<const char *>(kSecret));
}
