package com.aiverse.feature.plugins.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginManifestParserTest {

    private fun parse(text: String) = PluginManifestParser.parse(text)

    private fun success(text: String): PluginManifest {
        val result = parse(text)
        check(result is ManifestParseResult.Success) { "应解析成功: $result" }
        return result.manifest
    }

    @Test
    fun sessionSourceContribution_isParsed() {
        val json = """
            {
              "manifestVersion": 1,
              "id": "demo.remote",
              "name": "Remote",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/remote",
              "description": "Remote sessions",
              "license": "MIT",
              "engines": {"pluginApi": "^1.0.0"},
              "runtime": {"type": "javascript", "entry": "dist/main.js"},
              "contributes": {
                "sessionSources": [
                  {
                    "id": "ds-harness",
                    "title": {"default": "DS Harness Remote", "zh-CN": "DS Harness 远程"},
                    "handlers": {
                      "listSessions": "sessionSource.listSessions",
                      "readSession": "sessionSource.readSession",
                      "sendMessage": "sessionSource.sendMessage",
                      "interruptSession": "sessionSource.interruptSession",
                      "createSession": "sessionSource.createSession",
                      "refresh": "sessionSource.refresh"
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val manifest = success(json)
        val source = manifest.sessionSources.single()
        assertEquals("ds-harness", source.id)
        assertEquals("DS Harness 远程", source.title.resolve("zh-CN"))
        assertEquals("sessionSource.listSessions", source.handlers.listSessions)
        assertEquals("sessionSource.readSession", source.handlers.readSession)
        assertEquals("sessionSource.refresh", source.handlers.refresh)
        assertEquals(1, manifest.contributionCount)
    }

    @Test
    fun sessionSource_withoutRuntime_isRejected() {
        val json = """
            {
              "manifestVersion": 1,
              "id": "demo.remote",
              "name": "Remote",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/remote",
              "description": "Remote sessions",
              "license": "MIT",
              "engines": {"pluginApi": "^1.0.0"},
              "contributes": {
                "sessionSources": [
                  {
                    "id": "ds-harness",
                    "title": {"default": "Remote"},
                    "handlers": {
                      "listSessions": "sessionSource.listSessions",
                      "readSession": "sessionSource.readSession"
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val result = parse(json)
        assertTrue(result is ManifestParseResult.Failure)
        assertTrue(result is ManifestParseResult.Failure && result.errors.any { it.detail == "runtime" })
    }

    // ── contributes.ssh 声明 ──

    /** 只含 ssh 声明的最小清单（无其它贡献），验证 ssh 单独即可满足 contributes 非空。 */
    private fun sshManifest(purposeJson: String, extraField: String = "") = """
        {
          "manifestVersion": 1,
          "id": "demo.ssh",
          "name": "Ssh",
          "version": "1.0.0",
          "publisher": "demo",
          "repository": "https://example.com/demo/ssh",
          "description": "Ssh demo",
          "license": "MIT",
          "engines": {"pluginApi": "^1.0.0"},
          "contributes": {
            "ssh": { "purpose": $purposeJson $extraField}
          }
        }
    """.trimIndent()

    @Test
    fun sshContribution_isParsed() {
        val manifest = success(sshManifest("\"在已配置服务器执行命令\""))
        val ssh = manifest.ssh
        assertTrue(ssh != null)
        assertEquals("在已配置服务器执行命令", ssh?.purpose)
        assertEquals(1, manifest.contributionCount)
    }

    @Test
    fun sshContribution_emptyPurpose_isRejected() {
        val result = parse(sshManifest("\"   \""))
        assertTrue(result is ManifestParseResult.Failure)
        assertTrue(result is ManifestParseResult.Failure && result.errors.any { it.detail == "contributes.ssh.purpose" })
    }

    @Test
    fun sshContribution_missingPurpose_isRejected() {
        val json = """
            {
              "manifestVersion": 1,
              "id": "demo.ssh",
              "name": "Ssh",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/ssh",
              "description": "Ssh demo",
              "license": "MIT",
              "engines": {"pluginApi": "^1.0.0"},
              "contributes": { "ssh": {} }
            }
        """.trimIndent()
        val result = parse(json)
        assertTrue(result is ManifestParseResult.Failure)
        assertTrue(result is ManifestParseResult.Failure && result.errors.any { it.detail == "contributes.ssh.purpose" })
    }

    @Test
    fun sshContribution_overlongPurpose_isRejected() {
        val long = "\"" + "a".repeat(201) + "\""
        val result = parse(sshManifest(long))
        assertTrue(result is ManifestParseResult.Failure)
        assertTrue(result is ManifestParseResult.Failure && result.errors.any { it.detail == "contributes.ssh.purpose" })
    }

    @Test
    fun sshContribution_unsupportedField_isRejected() {
        val result = parse(sshManifest("\"ok\"", extraField = ", \"host\": \"evil.example\""))
        assertTrue(result is ManifestParseResult.Failure)
        assertTrue(
            result is ManifestParseResult.Failure &&
                result.errors.any { it.detail == "contributes.ssh.host" }
        )
    }

    /** 未声明 ssh 时清单仍合法，ssh 字段为 null。 */
    @Test
    fun ssh_absent_isNull() {
        val json = """
            {
              "manifestVersion": 1,
              "id": "demo.plain",
              "name": "Plain",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/plain",
              "description": "No ssh",
              "license": "MIT",
              "engines": {"pluginApi": "^1.0.0"},
              "contributes": { "agents": [ {"id": "agent-remote", "file": "agent.md"} ] }
            }
        """.trimIndent()
        val manifest = success(json)
        assertNull(manifest.ssh)
    }

    // ── contributes.styleTokens 声明 ──

    /** 只含 styleTokens 声明的最小清单（无其它贡献）。 */
    private fun styleTokensManifest(styleTokensJson: String) = """
        {
          "manifestVersion": 1,
          "id": "demo.style",
          "name": "Style",
          "version": "1.0.0",
          "publisher": "demo",
          "repository": "https://example.com/demo/style",
          "description": "Style demo",
          "license": "MIT",
          "engines": {"pluginApi": "^1.0.0"},
          "contributes": { "styleTokens": $styleTokensJson }
        }
    """.trimIndent()

    @Test
    fun styleTokens_isParsed() {
        val manifest = success(
            styleTokensManifest(
                """{
                    "cardRadius": 20,
                    "userBubbleOpacity": 80,
                    "bubbleUserColor": "primary",
                    "topBarTextColor": "#FF8800",
                    "chatInputMinHeight": 56,
                    "chatInputShadow": 12
                }"""
            )
        )
        val tokens = manifest.styleTokens
        assertTrue(tokens != null)
        assertEquals(20, tokens?.cardRadius)
        assertEquals(80, tokens?.userBubbleOpacity)
        assertEquals("primary", tokens?.bubbleUserColor)
        assertEquals("#FF8800", tokens?.topBarTextColor)
        assertEquals(56, tokens?.chatInputMinHeight)
        assertEquals(12, tokens?.chatInputShadow)
        assertEquals(1, manifest.contributionCount)
    }

    @Test
    fun styleTokens_boundaryValues_areAccepted() {
        val manifest = success(
            styleTokensManifest(
                """{
                    "cardRadius": 0,
                    "imageRadius": 48,
                    "userBubbleOpacity": 10,
                    "chatPanelOpacity": 100,
                    "chatInputMinHeight": 160,
                    "chatInputShadow": 40
                }"""
            )
        )
        val tokens = manifest.styleTokens
        assertEquals(0, tokens?.cardRadius)
        assertEquals(48, tokens?.imageRadius)
        assertEquals(10, tokens?.userBubbleOpacity)
        assertEquals(100, tokens?.chatPanelOpacity)
        assertEquals(160, tokens?.chatInputMinHeight)
        assertEquals(40, tokens?.chatInputShadow)
    }

    @Test
    fun styleTokens_outOfRange_isRejected() {
        val result = parse(styleTokensManifest("""{ "cardRadius": 49 }"""))
        assertTrue(result is ManifestParseResult.Failure)
        assertTrue(
            result is ManifestParseResult.Failure &&
                result.errors.any { it.detail == "contributes.styleTokens.cardRadius" }
        )
    }

    @Test
    fun styleTokens_opacityBelowMinimum_isRejected() {
        val result = parse(styleTokensManifest("""{ "userBubbleOpacity": 9 }"""))
        assertTrue(result is ManifestParseResult.Failure)
        assertTrue(
            result is ManifestParseResult.Failure &&
                result.errors.any { it.detail == "contributes.styleTokens.userBubbleOpacity" }
        )
    }

    @Test
    fun styleTokens_invalidColor_isRejected() {
        val result = parse(styleTokensManifest("""{ "topBarColor": "#12345" }"""))
        assertTrue(result is ManifestParseResult.Failure)
        assertTrue(
            result is ManifestParseResult.Failure &&
                result.errors.any { it.detail == "contributes.styleTokens.topBarColor" }
        )
    }

    // ── 顶层 styleTokens 声明（contributes 优先，顶层兜底）──

    /** 顶层 styleTokens、无其它贡献的最小清单。 */
    private fun topLevelStyleTokensManifest(styleTokensJson: String) = """
        {
          "manifestVersion": 1,
          "id": "demo.style",
          "name": "Style",
          "version": "1.0.0",
          "publisher": "demo",
          "repository": "https://example.com/demo/style",
          "description": "Style demo",
          "license": "MIT",
          "engines": {"pluginApi": "^1.0.0"},
          "styleTokens": $styleTokensJson
        }
    """.trimIndent()

    @Test
    fun topLevelStyleTokens_isParsed() {
        val manifest = success(
            topLevelStyleTokensManifest(
                """{
                    "cardRadius": 20,
                    "userBubbleOpacity": 80,
                    "bubbleUserColor": "primary"
                }"""
            )
        )
        val tokens = manifest.styleTokens
        assertTrue(tokens != null)
        assertEquals(20, tokens?.cardRadius)
        assertEquals(80, tokens?.userBubbleOpacity)
        assertEquals("primary", tokens?.bubbleUserColor)
        assertEquals(1, manifest.contributionCount)
    }

    @Test
    fun topLevelStyleTokens_contributesTakesPrecedence() {
        val manifest = success(
            """
            {
              "manifestVersion": 1,
              "id": "demo.style",
              "name": "Style",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/style",
              "description": "Style demo",
              "license": "MIT",
              "engines": {"pluginApi": "^1.0.0"},
              "styleTokens": { "cardRadius": 12 },
              "contributes": { "styleTokens": { "cardRadius": 30 } }
            }
            """.trimIndent()
        )
        assertEquals(30, manifest.styleTokens?.cardRadius)
    }

    @Test
    fun styleTokens_unknownSemanticColor_isRejected() {
        val result = parse(styleTokensManifest("""{ "iconColor": "neon" }"""))
        assertTrue(result is ManifestParseResult.Failure)
        assertTrue(
            result is ManifestParseResult.Failure &&
                result.errors.any { it.detail == "contributes.styleTokens.iconColor" }
        )
    }

    @Test
    fun styleTokens_unsupportedField_isRejected() {
        val result = parse(styleTokensManifest("""{ "cardRadius": 16, "fontSize": 20 }"""))
        assertTrue(result is ManifestParseResult.Failure)
        assertTrue(
            result is ManifestParseResult.Failure &&
                result.errors.any {
                    it.code == PluginErrorCode.UNSUPPORTED_FIELD && it.detail == "contributes.styleTokens.fontSize"
                }
        )
    }

    /** 未声明 styleTokens 时清单仍合法，字段为 null，不计入贡献数。 */
    @Test
    fun styleTokens_absent_isNull() {
        val json = """
            {
              "manifestVersion": 1,
              "id": "demo.plain",
              "name": "Plain",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/plain",
              "description": "No style",
              "license": "MIT",
              "engines": {"pluginApi": "^1.0.0"},
              "contributes": { "agents": [ {"id": "agent-remote", "file": "agent.md"} ] }
            }
        """.trimIndent()
        val manifest = success(json)
        assertNull(manifest.styleTokens)
        assertEquals(1, manifest.contributionCount)
    }

    @Test
    fun mergeStyleTokens_takesFirstNonNullPerField() {
        val first = PluginStyleTokensRef(cardRadius = 20, bubbleUserColor = "primary")
        val second = PluginStyleTokensRef(cardRadius = 32, buttonRadius = 12, bubbleUserColor = "#FF8800")
        val third = PluginStyleTokensRef(buttonRadius = 24, iconColor = "onSurface")

        val merged = PluginStyleTokensRef.mergeStyleTokens(listOf(first, second, third))

        assertEquals(20, merged.cardRadius)
        assertEquals(12, merged.buttonRadius)
        assertEquals("primary", merged.bubbleUserColor)
        assertEquals("onSurface", merged.iconColor)
    }

    @Test
    fun mergeStyleTokens_skipsNullEntriesAndEmptyList() {
        val later = PluginStyleTokensRef(cardRadius = 24)
        val merged = PluginStyleTokensRef.mergeStyleTokens(listOf(null, later, null))
        assertEquals(24, merged.cardRadius)

        val empty = PluginStyleTokensRef.mergeStyleTokens(emptyList())
        assertNull(empty.cardRadius)
        assertNull(empty.bubbleUserColor)
    }

    @Test
    fun languageContribution_isParsed() {
        val json = """
            {
              "manifestVersion": 1,
              "id": "demo.vue",
              "name": "Vue",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/vue",
              "description": "Vue syntax",
              "license": "MIT",
              "engines": {"pluginApi": "^1.1.0"},
              "contributes": {
                "languages": [
                  {
                    "id": "vue",
                    "name": {"default": "Vue", "zh-CN": "Vue"},
                    "scopeName": "text.html.vue",
                    "grammar": "syntaxes/vue.tmLanguage.json",
                    "extensions": ["vue"],
                    "filenames": ["vue.config.js"]
                  }
                ]
              }
            }
        """.trimIndent()

        val manifest = success(json)
        val language = manifest.languages.single()
        assertEquals("vue", language.id)
        assertEquals("text.html.vue", language.scopeName)
        assertEquals("syntaxes/vue.tmLanguage.json", language.grammar)
        assertEquals(listOf("vue"), language.extensions)
        assertEquals(listOf("vue.config.js"), language.filenames)
        assertEquals(1, manifest.contributionCount)
    }

    @Test
    fun languageContribution_rejectsEmptyMatchers_andUnsafeGrammarPath() {
        fun manifest(extensions: String, filenames: String, grammar: String) = """
            {
              "manifestVersion": 1,
              "id": "demo.vue",
              "name": "Vue",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/vue",
              "description": "Vue syntax",
              "license": "MIT",
              "engines": {"pluginApi": "^1.1.0"},
              "contributes": {
                "languages": [
                  {
                    "id": "vue",
                    "name": {"default": "Vue"},
                    "scopeName": "text.html.vue",
                    "grammar": "$grammar",
                    "extensions": $extensions,
                    "filenames": $filenames
                  }
                ]
              }
            }
        """.trimIndent()

        // 扩展名与文件名都为空：匹配不到任何文件，拒绝。
        assertTrue(parse(manifest("[]", "[]", "syntaxes/vue.tmLanguage.json")) is ManifestParseResult.Failure)
        // 语法路径不能跳出插件目录。
        assertTrue(parse(manifest("[\"vue\"]", "[]", "../vue.tmLanguage.json")) is ManifestParseResult.Failure)
        // 只用文件名匹配也是合法声明（Dockerfile 这类无扩展名文件）。
        assertTrue(parse(manifest("[]", "[\"Dockerfile\"]", "syntaxes/docker.tmLanguage.json")) is ManifestParseResult.Success)
    }

    @Test
    fun completionContribution_isParsed() {
        val json = """
            {
              "manifestVersion": 1,
              "id": "demo.vue",
              "name": "Vue",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/vue",
              "description": "Vue completions",
              "license": "MIT",
              "engines": {"pluginApi": "^1.1.0"},
              "contributes": {
                "completions": [
                  {
                    "id": "vue-api",
                    "file": "completions/vue.json",
                    "extensions": ["vue"],
                    "filenames": ["vue.config.js"]
                  }
                ]
              }
            }
        """.trimIndent()

        val manifest = success(json)
        val completion = manifest.completions.single()
        assertEquals("vue-api", completion.id)
        assertEquals("completions/vue.json", completion.file)
        assertEquals(listOf("vue"), completion.extensions)
        assertEquals(listOf("vue.config.js"), completion.filenames)
        assertEquals(1, manifest.contributionCount)
    }

    @Test
    fun languageServerContribution_isParsed() {
        val json = """
            {
              "manifestVersion": 1,
              "id": "demo.go",
              "name": "Go",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/go",
              "description": "Go language server",
              "license": "MIT",
              "engines": {"pluginApi": "^1.1.0"},
              "contributes": {
                "languageServers": [
                  {
                    "id": "gopls",
                    "name": {"default": "gopls"},
                    "languageId": "go",
                    "extensions": ["go"],
                    "command": ["gopls", "serve"],
                    "initializationOptions": {"usePlaceholders": true}
                  }
                ]
              }
            }
        """.trimIndent()

        val manifest = success(json)
        val server = manifest.languageServers.single()
        assertEquals("gopls", server.id)
        assertEquals("go", server.languageId)
        assertEquals(listOf("go"), server.extensions)
        assertEquals(listOf("gopls", "serve"), server.command)
        assertNull(server.install)
        assertEquals(1, manifest.contributionCount)
    }

    @Test
    fun languageServerContribution_rejectsPathCommand_andUnsafeInstaller() {
        fun manifest(command: String, install: String) = """
            {
              "manifestVersion": 1,
              "id": "demo.go",
              "name": "Go",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/go",
              "description": "Go language server",
              "license": "MIT",
              "engines": {"pluginApi": "^1.1.0"},
              "contributes": {
                "languageServers": [
                  {
                    "id": "gopls",
                    "name": {"default": "gopls"},
                    "languageId": "go",
                    "extensions": ["go"],
                    "command": $command,
                    "install": $install
                  }
                ]
              }
            }
        """.trimIndent()

        // 命令首项只能是 PATH 里的简单程序名，不能借绝对路径执行包内文件。
        assertTrue(
            parse(manifest("[\"/usr/bin/gopls\", \"serve\"]", "[\"go\", \"install\"]")) is ManifestParseResult.Failure
        )
        // install 首项必须是受支持的包管理器，shell 与下载器一律拒绝。
        assertTrue(
            parse(manifest("[\"gopls\", \"serve\"]", "[\"sh\", \"-c\", \"curl x\"]")) is ManifestParseResult.Failure
        )
        assertTrue(
            parse(manifest("[\"gopls\", \"serve\"]", "[\"go\", \"install\", \"golang.org/x/tools/gopls@latest\"]"))
                is ManifestParseResult.Success
        )
    }

    @Test
    fun uiEntryWhen_onlyAllowedOnEditorSelectionMenu() {
        fun manifest(slot: String, whenJson: String) = """
            {
              "manifestVersion": 1,
              "id": "demo.md",
              "name": "Markdown",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/md",
              "description": "Markdown actions",
              "license": "MIT",
              "runtime": {"type": "javascript", "entry": "dist/main.js"},
              "engines": {"pluginApi": "^1.1.0"},
              "contributes": {
                "uiEntries": [
                  {
                    "id": "tidy",
                    "slot": "$slot",
                    "title": {"default": "Tidy"},
                    "handler": "ui.tidy",
                    "when": $whenJson
                  }
                ]
              }
            }
        """.trimIndent()

        val entry = success(manifest("editor.selection.menu", """{"filenames": ["README.md"]}"""))
            .uiEntries.single()
        assertEquals(listOf("README.md"), entry.whenFilter?.filenames)
        assertTrue(entry.whenFilter?.extensions.isNullOrEmpty())

        // 只有编辑器选区菜单能声明 when，其他槽位直接拒绝。
        assertTrue(
            parse(manifest("chat.header.menu", """{"extensions": ["md"]}""")) is ManifestParseResult.Failure
        )
        // 扩展名与文件名都为空同样拒绝。
        assertTrue(
            parse(manifest("editor.selection.menu", "{}")) is ManifestParseResult.Failure
        )
    }

    private fun manifestWithContributes(name: String, contributes: String) = """
        {
          "manifestVersion": 1,
          "id": "$name",
          "name": "Demo",
          "version": "1.1.1",
          "publisher": "demo",
          "repository": "https://example.com/demo/$name",
          "description": "Demo plugin",
          "license": "MIT",
          "engines": {"pluginApi": "^1.1.0"},
          "contributes": $contributes
        }
    """.trimIndent()

    @Test
    fun providersContribution_isParsedAndCounted() {
        val manifest = success(
            manifestWithContributes(
                "demo.gateway",
                """
                {
                  "providers": [
                    {
                      "id": "gateway",
                      "name": {"default": "Doubao Gateway", "zh-CN": "豆包网页网关"},
                      "description": {"default": "Local OpenAI-compatible gateway"},
                      "format": "openai",
                      "baseUrl": "http://127.0.0.1:18765/v1"
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        val provider = manifest.providers.single()
        assertEquals("gateway", provider.id)
        assertEquals("豆包网页网关", provider.name.resolve("zh-CN"))
        assertEquals(PluginProviderFormats.OPENAI, provider.format)
        assertEquals("http://127.0.0.1:18765/v1", provider.baseUrl)
        assertEquals(1, manifest.contributionCount)
    }

    @Test
    fun providerFormatOtherThanOpenAi_isRejected() {
        val result = parse(
            manifestWithContributes(
                "demo.gateway",
                """
                {
                  "providers": [
                    {
                      "id": "gateway",
                      "name": "Gateway",
                      "description": "Anthropic gateway",
                      "format": "anthropic",
                      "baseUrl": "http://127.0.0.1:18765/v1"
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        assertTrue(result is ManifestParseResult.Failure)
        assertTrue(
            result is ManifestParseResult.Failure &&
                result.errors.any { it.detail == "contributes.providers[0].format" }
        )
    }

    @Test
    fun providerBaseUrlMustBeAbsoluteHttp() {
        val result = parse(
            manifestWithContributes(
                "demo.gateway",
                """
                {
                  "providers": [
                    {
                      "id": "gateway",
                      "name": "Gateway",
                      "description": "Bad url",
                      "format": "openai",
                      "baseUrl": "127.0.0.1:18765"
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        assertTrue(result is ManifestParseResult.Failure)
        assertTrue(
            result is ManifestParseResult.Failure &&
                result.errors.any { it.detail == "contributes.providers[0].baseUrl" }
        )
    }
}
