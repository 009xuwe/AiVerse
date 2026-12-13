package com.aiverse.feature.editor.domain.lsp

import io.github.rosemoe.sora.lang.Language
import io.github.rosemoe.sora.lang.completion.CompletionHelper
import io.github.rosemoe.sora.lang.completion.CompletionItem
import io.github.rosemoe.sora.lang.completion.CompletionPublisher
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.text.CharPosition
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.text.ContentReference
import io.github.rosemoe.sora.widget.CodeEditor

/**
 * 在 TextMate 语言之上叠一层语言服务补全。
 *
 * 语法分析、着色、缩进全部仍由 [base] 负责，这里只劫持补全：先让 TextMate 把词表与文档标识符
 * 塞进 publisher，再向语言服务要一份语义候选追加进去。语言服务不可用（没装容器、进程挂了、
 * 超时）时什么都不做，编辑体验与没装这个能力时完全一致。
 */
class LspCompletionLanguage(
    private val base: TextMateLanguage,
    private val sessionProvider: () -> LspSession?
) : Language by base {

    /** 词表随插件启停、切换文件变化：转给底层语言，旧实例上也要能刷新。 */
    fun setCompleterKeywords(words: Array<String>) {
        runCatching { base.setCompleterKeywords(words) }
    }

    override fun requireAutoComplete(
        content: ContentReference,
        position: CharPosition,
        publisher: CompletionPublisher,
        extraArguments: android.os.Bundle
    ) {
        // 词表与文档内标识符先入座，语义候选再补在后面。
        runCatching { base.requireAutoComplete(content, position, publisher, extraArguments) }
        val session = sessionProvider() ?: return
        // 服务端没声明补全能力时只保留词表，不再发无用请求。
        if (!session.canComplete) return
        val prefix = runCatching {
            CompletionHelper.computePrefix(content, position, PREFIX_CHECKER)
        }.getOrDefault("")
        val items = runCatching { session.complete(position.line, position.column) }.getOrDefault(emptyList())
        if (items.isEmpty()) return
        val replaceLength = prefix.length
        runCatching {
            publisher.addItems(items.map { LspSoraCompletionItem(it, replaceLength) })
        }
    }

    private companion object {
        val PREFIX_CHECKER = CompletionHelper.PrefixChecker { ch ->
            ch.isLetterOrDigit() || ch == '_' || ch == '$'
        }
    }
}

/**
 * 一条语言服务候选：点选时把光标前的标识符前缀替换成 server 给的文本。
 *
 * 只做纯文本插入，不支持 snippet 占位：多光标、占位符跳转这类能力不在本轮范围内。
 */
private class LspSoraCompletionItem(
    private val item: LspCompletion,
    private val replaceLength: Int
) : CompletionItem(item.label, item.detail) {

    override fun performCompletion(editor: CodeEditor, text: Content, line: Int, column: Int) {
        val start = (column - replaceLength).coerceAtLeast(0)
        text.replace(line, start, line, column, item.insertText)
    }
}
