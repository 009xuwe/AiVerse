cmake_minimum_required(VERSION 3.22.1)

project(aiverse_secret CXX)

# 镜像签名密钥：构建期由 Gradle 生成 secret_bytes.inc（十六进制字符转成字节数组 + 结尾 0x00），
# 只在这个 .so 里存在，dex / resources 里不留痕迹。
add_library(aiverse_secret SHARED secret.cpp)

if(NOT DEFINED GH_PROXY_INC_DIR)
    message(FATAL_ERROR "GH_PROXY_INC_DIR 未设置：需要指向 build/generated/ghproxy")
endif()

target_include_directories(aiverse_secret PRIVATE ${GH_PROXY_INC_DIR})

set_target_properties(aiverse_secret PROPERTIES
    CXX_STANDARD 17
    CXX_STANDARD_REQUIRED ON
)

# 默认导出符号会带 JNI 名字提示，strip 掉调试信息，减少静态分析线索。
set_target_properties(aiverse_secret PROPERTIES
    LINK_FLAGS "-s"
)
