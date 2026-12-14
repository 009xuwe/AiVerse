cmake_minimum_required(VERSION 3.22.1)

project(aiverse_secret CXX)

# 镜像签名密钥：构建期由 Gradle 生成两块头文件 ——
#   secret_fragments.inc  密钥拆成若干长度不一的片段，各段异或各自掩码
#   decoy_bytes.inc       等长伪密钥 + 一大块伪随机垃圾（只为了让静态扫描没有唯一解）
# 只在这个 .so 里存在，dex / resources 里不留痕迹。
add_library(aiverse_secret SHARED secret.cpp)

# 头文件目录：优先用 -D / 环境变量覆盖，否则按仓库布局推算 app/build/generated/ghproxy
# （Gradle 的 writeGhProxySecretInc 生成；Kotlin DSL 的 cmake 块无法传 arguments）。
if(NOT DEFINED GH_PROXY_INC_DIR AND DEFINED ENV{GH_PROXY_INC_DIR})
    set(GH_PROXY_INC_DIR "$ENV{GH_PROXY_INC_DIR}")
endif()
if(NOT DEFINED GH_PROXY_INC_DIR)
    get_filename_component(GH_PROXY_INC_DIR
        "${CMAKE_CURRENT_LIST_DIR}/../../../build/generated/ghproxy" ABSOLUTE)
endif()
if(NOT EXISTS "${GH_PROXY_INC_DIR}/secret_fragments.inc")
    message(FATAL_ERROR "找不到 ${GH_PROXY_INC_DIR}/secret_fragments.inc：需要先跑 writeGhProxySecretInc，"
        "自定义 buildDir 时用 -DGH_PROXY_INC_DIR 或环境变量指定目录")
endif()

target_include_directories(aiverse_secret PRIVATE ${GH_PROXY_INC_DIR})

set_target_properties(aiverse_secret PROPERTIES
    CXX_STANDARD 17
    CXX_STANDARD_REQUIRED ON
)

# 默认导出符号会带 JNI 名字提示：隐藏所有符号，只留显式 default 可见性（JNI_OnLoad）；
# 顺便按体积优化 —— 这个 so 只在进程启动时算一次派生，不值得展开内联。
target_compile_options(aiverse_secret PRIVATE
    -fvisibility=hidden
    -fno-exceptions
    -fno-rtti
    -Os
)

# strip 掉调试信息与符号表，减少静态分析线索。
set_target_properties(aiverse_secret PROPERTIES
    LINK_FLAGS "-s"
)
