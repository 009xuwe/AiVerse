package com.aiverse.feature.editor.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorCompletionsTest {

    @Test
    fun pythonKeywords_includeImportAndDef() {
        val words = EditorCompletions.wordsFor("source.python")
        assertTrue(words.contains("import"))
        assertTrue(words.contains("def"))
        assertTrue(words.contains("self"))
    }

    @Test
    fun unknownScope_isEmpty() {
        assertEquals(emptyList<String>(), EditorCompletions.wordsFor("source.unknown"))
        assertEquals(emptyList<String>(), EditorCompletions.wordsFor(null))
    }

    @Test
    fun typescript_extendsJavascriptWords() {
        val ts = EditorCompletions.wordsFor("source.ts")
        assertTrue(ts.contains("interface"))
        assertTrue(ts.contains("function"))
    }
}
