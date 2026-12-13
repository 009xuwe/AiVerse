package com.aiverse.feature.agent.domain.role

import android.util.Base64
import com.aiverse.feature.agent.domain.model.Role
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * 酒馆角色卡（SillyTavern character card）的读写。
 *
 * 支持三档格式：
 * - V1：字段直接铺在根对象上（`name` / `description` / `first_mes` …）；
 * - V2：`{ "spec": "chara_card_v2", "spec_version": "2.0", "data": { … } }`；
 * - V3：`{ "spec": "chara_card_v3", "spec_version": "3.0", "data": { … } }`，字段是 V2 的超集。
 *
 * 文件既可以是纯 JSON，也可以是内嵌 `chara` / `ccv3` 文本块的 PNG 卡（酒馆默认就是 PNG）。
 * 本应用的角色只有「名称 / 简介 / 身份正文 / 标签 / 头像」五个槽位，卡片里其余字段（性格、场景、
 * 开场白、示例对话、系统提示等）会按小标题并入身份正文，导入后不丢信息，导出时再带回卡片字段。
 */
object CharacterCardCodec {

    /** 导入结果：可直接落库的角色字段。 */
    data class ParsedCard(
        val name: String,
        val description: String,
        val identityPrompt: String,
        val tags: List<String>,
        /** PNG 卡内嵌的头像图片字节；JSON 卡或没有头像时为 null。 */
        val avatarPng: ByteArray?
    ) {
        // ByteArray 参与 equals/hashCode 只为语义完整，实际比较少用。
        override fun equals(other: Any?): Boolean =
            other is ParsedCard &&
                name == other.name &&
                description == other.description &&
                identityPrompt == other.identityPrompt &&
                tags == other.tags &&
                (avatarPng?.contentEquals(other.avatarPng) ?: (other.avatarPng == null))

        override fun hashCode(): Int = name.hashCode() * 31 + identityPrompt.hashCode()
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    /** 按文件名与内容判断是否像角色卡；编辑器里据此决定走卡片解析还是纯文本导入。 */
    fun looksLikeCard(bytes: ByteArray, fileName: String?): Boolean {
        if (isPng(bytes)) return true
        val lower = fileName?.lowercase().orEmpty()
        if (lower.endsWith(".json")) return true
        val head = runCatching { String(bytes, 0, minOf(bytes.size, 4096), Charsets.UTF_8) }.getOrDefault("")
        return head.trimStart().startsWith("{") && (head.contains("\"spec\"") || head.contains("\"first_mes\""))
    }

    /**
     * 解析卡片：PNG 先抽内嵌文本块，JSON 直接读。无法识别时返回 null。
     */
    fun parse(bytes: ByteArray, fileName: String? = null): ParsedCard? {
        val root = if (isPng(bytes)) {
            readPngCardJson(bytes)
        } else {
            readJson(bytes)
        } ?: return null
        return toCard(root, avatarPng = if (isPng(bytes)) bytes else null)
    }

    private fun isPng(bytes: ByteArray): Boolean =
        bytes.size > PNG_SIGNATURE.size && PNG_SIGNATURE.indices.all { bytes[it] == PNG_SIGNATURE[it] }

    private fun readJson(bytes: ByteArray): JsonObject? = runCatching {
        json.parseToJsonElement(String(bytes, Charsets.UTF_8)).jsonObject
    }.getOrNull()

    /**
     * 从 PNG 的 `tEXt` / `iTXt` 块里抽卡片 JSON。
     * 酒馆写的是未压缩 tEXt，关键字 `ccv3`（V3/V2）或 `chara`（旧版），值是 Base64 后的 JSON。
     */
    private fun readPngCardJson(bytes: ByteArray): JsonObject? {
        var offset = PNG_SIGNATURE.size
        var fallback: JsonObject? = null
        while (offset + 8 <= bytes.size) {
            val length = readInt(bytes, offset)
            if (length < 0 || offset + 12 + length > bytes.size) break
            val type = String(bytes, offset + 4, 4, Charsets.US_ASCII)
            val dataStart = offset + 8
            if (type == "tEXt" || type == "iTXt") {
                val chunk = bytes.copyOfRange(dataStart, dataStart + length)
                val zero = chunk.indexOf(0)
                if (zero > 0) {
                    val keyword = String(chunk, 0, zero, Charsets.ISO_8859_1)
                    if (keyword == "ccv3" || keyword == "chara") {
                        // iTXt 在关键字后还有压缩标志与语言标记，这里只处理未压缩的纯文本载荷。
                        val payloadStart = if (type == "tEXt") {
                            zero + 1
                        } else {
                            val rest = chunk.copyOfRange(zero + 1, chunk.size)
                            val marker = rest.indexOf(0)
                            if (marker < 0) -1 else marker + 1
                        }
                        if (payloadStart in 1 until chunk.size) {
                            val payload = String(chunk, payloadStart, chunk.size - payloadStart, Charsets.ISO_8859_1)
                            val decoded = runCatching {
                                json.parseToJsonElement(
                                    String(Base64.decode(payload.trim(), Base64.DEFAULT), Charsets.UTF_8)
                                ).jsonObject
                            }.getOrNull()
                            if (decoded != null) {
                                // ccv3 优先于 chara，但两者通常一致；先记住第一个可解析的。
                                if (keyword == "ccv3") return decoded
                                if (fallback == null) fallback = decoded
                            }
                        }
                    }
                }
            }
            offset = dataStart + length + 4
        }
        return fallback
    }

    private fun readInt(bytes: ByteArray, at: Int): Int =
        ((bytes[at].toInt() and 0xFF) shl 24) or
            ((bytes[at + 1].toInt() and 0xFF) shl 16) or
            ((bytes[at + 2].toInt() and 0xFF) shl 8) or
            (bytes[at + 3].toInt() and 0xFF)

    /** 统一 V1 / V2 / V3 到同一份字段上。 */
    private fun toCard(root: JsonObject, avatarPng: ByteArray?): ParsedCard? {
        val spec = root.str("spec").lowercase()
        val data = root["data"] as? JsonObject
        val body = when {
            data != null -> data
            else -> root
        }
        val name = body.str("name").ifBlank { root.str("name") }
        val description = body.str("description")
        val personality = body.str("personality")
        val scenario = body.str("scenario")
        val firstMes = body.str("first_mes")
        val mesExample = body.str("mes_example")
        val systemPrompt = body.str("system_prompt")
        val postHistory = body.str("post_history_instructions")
        val creatorNotes = body.str("creator_notes").ifBlank { root.str("creatorcomment") }
        val alternate = body["alternate_greetings"].stringList()
        val tags = body["tags"].stringList().ifEmpty { root["tags"].stringList() }

        if (name.isBlank() && description.isBlank() && firstMes.isBlank()) return null

        val promptSections = buildList {
            description.takeIf { it.isNotBlank() }?.let { add("【角色描述】\n$it") }
            personality.takeIf { it.isNotBlank() }?.let { add("【性格】\n$it") }
            scenario.takeIf { it.isNotBlank() }?.let { add("【场景】\n$it") }
            firstMes.takeIf { it.isNotBlank() }?.let { add("【开场白】\n$it") }
            if (alternate.isNotEmpty()) {
                add("【其他开场白】\n" + alternate.joinToString("\n---\n"))
            }
            mesExample.takeIf { it.isNotBlank() }?.let { add("【示例对话】\n$it") }
            systemPrompt.takeIf { it.isNotBlank() }?.let { add("【系统提示】\n$it") }
            postHistory.takeIf { it.isNotBlank() }?.let { add("【历史后置指令】\n$it") }
        }

        val blurb = creatorNotes.lineSequence().firstOrNull { it.isNotBlank() }
            ?: description.lineSequence().firstOrNull { it.isNotBlank() }
            ?: ""

        return ParsedCard(
            name = name.trim().ifBlank { "未命名角色" },
            description = blurb.trim().take(80),
            identityPrompt = promptSections.joinToString("\n\n"),
            tags = tags,
            avatarPng = avatarPng
        )
    }

    private fun JsonObject.str(key: String): String =
        runCatching { (this[key] as? JsonPrimitive)?.content.orEmpty() }.getOrDefault("")

    private fun JsonElement?.stringList(): List<String> = when (this) {
        is JsonArray -> mapNotNull { (it as? JsonPrimitive)?.content?.trim() }.filter { it.isNotEmpty() }
        is JsonPrimitive -> content.removePrefix("[").removeSuffix("]")
            .split(',')
            .map { it.trim().trim('"') }
            .filter { it.isNotEmpty() }
        else -> emptyList()
    }

    /**
     * 把角色导出成卡片 JSON。默认 V3（V2 的超集，酒馆和多数前端都认），[v3] 为 false 时输出 V2。
     * 身份正文回填到 `system_prompt`，简介回填到 `creator_notes`，其余槽位空着由导入方自行补。
     */
    fun export(role: Role, v3: Boolean = true): String {
        val nowSeconds = System.currentTimeMillis() / 1000
        val data = buildJsonObject {
            put("name", role.name)
            put("description", role.description)
            put("personality", "")
            put("scenario", "")
            put("first_mes", "")
            put("mes_example", "")
            put("creator_notes", role.description)
            put("system_prompt", role.identityPrompt)
            put("post_history_instructions", "")
            put("alternate_greetings", buildJsonArray {})
            put("tags", buildJsonArray { role.tags.forEach { add(JsonPrimitive(it)) } })
            put("creator", "AiVerse")
            put("character_version", "1.0")
            put("extensions", buildJsonObject {})
            if (v3) {
                put("nickname", "")
                put("creator_notes_multilingual", buildJsonObject {})
                put("source", buildJsonArray {})
                put("group_only_greetings", buildJsonArray {})
                put("creation_date", nowSeconds)
                put("modification_date", nowSeconds)
                put("assets", buildJsonArray {})
            }
        }
        val root = buildJsonObject {
            put("spec", if (v3) "chara_card_v3" else "chara_card_v2")
            put("spec_version", if (v3) "3.0" else "2.0")
            put("data", data)
            // 顶层再铺一份 V1 字段：老版本读取器只认扁平结构，带上不占多少体积。
            put("name", role.name)
            put("description", role.description)
            put("personality", "")
            put("scenario", "")
            put("first_mes", "")
            put("mes_example", "")
            put("tags", buildJsonArray { role.tags.forEach { add(JsonPrimitive(it)) } })
        }
        return Json { prettyPrint = true }.encodeToString(JsonElement.serializer(), root)
    }

    /** 供卡片文件名用：去掉路径非法字符。 */
    fun safeFileName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "character" }
}
