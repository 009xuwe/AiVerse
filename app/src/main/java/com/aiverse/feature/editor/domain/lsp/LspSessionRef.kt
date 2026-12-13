package com.aiverse.feature.editor.domain.lsp

/**
 * 当前文档的语言服务会话句柄。
 *
 * 会话是异步打开的（要先起容器进程、握手），而编辑器语言对象在组合时就建好了，
 * 所以用这个可变句柄让语言层在每次补全时读当前值：会话晚到也能生效，关掉就自动失效。
 */
class LspSessionRef {

    @Volatile
    var current: LspSession? = null
        private set

    fun attach(session: LspSession) {
        current = session
    }

    fun detach() {
        current?.close()
        current = null
    }
}
