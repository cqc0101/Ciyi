@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package com.gamecollection.games.vocab

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import kotlin.io.encoding.Base64
import java.util.Locale

internal class MizuSyncException(message: String) : Exception(message)

internal class MizuFirebaseConfig(val projectId: String, val apiKey: String) {
    init {
        if (!projectPattern.matches(projectId) || !keyPattern.matches(apiKey)) {
            throw MizuSyncException("配置缺少有效的 projectId 或 apiKey。")
        }
    }

    fun asJson() = JSONObject().put("projectId", projectId).put("apiKey", apiKey)

    companion object {
        private val projectPattern = Regex("[a-z][a-z0-9-]{2,59}")
        private val keyPattern = Regex("[A-Za-z0-9_-]{8,128}")
        private val privateKey = Regex("private_key|-----BEGIN|service_account", RegexOption.IGNORE_CASE)

        fun parse(text: String): MizuFirebaseConfig {
            val value = text.trim().trimStart('\uFEFF').trim()
            if (value.length > 12_000 || privateKey.containsMatchIn(value)) {
                throw MizuSyncException("请导入 Mizu 使用的网页 firebaseConfig。")
            }
            val json = try { JSONObject(value) } catch (_: JSONException) { null }
            if (json != null) return fromJson(json)

            val candidates = Regex("\\{[^{}]*}").findAll(value).mapNotNull { block ->
                val project = readQuotedField(block.value, "projectId") ?: return@mapNotNull null
                val key = readQuotedField(block.value, "apiKey") ?: return@mapNotNull null
                if (projectPattern.matches(project) && keyPattern.matches(key)) project to key else null
            }.toSet()
            if (candidates.size != 1) {
                throw MizuSyncException("请粘贴一份包含 projectId 和 apiKey 的网页 Firebase 配置。")
            }
            val (project, key) = candidates.single()
            return MizuFirebaseConfig(project, key)
        }

        fun fromJson(json: JSONObject) = MizuFirebaseConfig(
            json.opt("projectId") as? String ?: "",
            json.opt("apiKey") as? String ?: ""
        )

        private fun readQuotedField(block: String, name: String): String? {
            val matches = Regex("""(?:^|[\s{,])(?:["']$name["']|$name)\s*:\s*(?:"([^"]*)"|'([^']*)')""")
                .findAll(block).toList()
            val match = matches.singleOrNull() ?: return null
            return match.groups[1]?.value ?: match.groups[2]?.value
        }
    }
}

internal data class MizuCloudBook(val id: String, val name: String, val words: List<Word>)
internal data class MizuCloudLibrary(val books: List<MizuCloudBook>, val customBooksMessage: String? = null)

internal object MizuFirebaseProtocol {
    const val PERSONAL = "personal"
    const val SHARED_PATH = "mizuSync"
    const val BOOKS_PATH = "mizuWebBooks"
    private const val WORD_LIMIT = 1_500
    private const val PAYLOAD_LIMIT = 1_000_000
    private const val PROJECT_BOOK_LABEL = "我的单词本"
    private val customId = Regex("custom-[a-z0-9-]{1,64}")
    private val reservedNames = setOf(PROJECT_BOOK_LABEL, "四级", "六级", "雅思", "托福", "gre")

    fun decodePayload(fields: JSONObject): String {
        val version = fields.optJSONObject("schemaVersion")?.opt("integerValue")?.toString()
        val encoded = fields.optJSONObject("payload")?.opt("bytesValue") as? String
        if (version != "1" || encoded == null || encoded.length > 4 * ((PAYLOAD_LIMIT + 2) / 3)) invalid()
        try {
            val bytes = Base64.decode(encoded)
            if (bytes.size > PAYLOAD_LIMIT) invalid()
            return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: IllegalArgumentException) {
            invalid()
        } catch (_: CharacterCodingException) {
            invalid()
        }
    }

    fun encodeFields(payload: String): JSONObject {
        val bytes = payload.toByteArray(Charsets.UTF_8)
        if (bytes.size > PAYLOAD_LIMIT) throw MizuSyncException("合并后超过 Mizu 的云端存储容量。")
        return JSONObject()
            .put("schemaVersion", JSONObject().put("integerValue", "1"))
            .put("payload", JSONObject().put("bytesValue", Base64.encode(bytes)))
    }

    fun personal(payload: String?): MizuCloudBook = formatChecked {
        val words = readWords(snapshot(payload).getJSONArray("Words"))
        MizuCloudBook(PERSONAL, PROJECT_BOOK_LABEL, words)
    }

    fun custom(payload: String?): List<MizuCloudBook> = formatChecked {
        readCustom(JSONArray(payload ?: "[]"))
    }

    fun mergePersonal(payload: String?, incoming: List<Word>): Merge = formatChecked {
        val document = snapshot(payload)
        val list = document.getJSONArray("Words")
        val added = append(list, incoming)
        Merge(added, if (added == 0) payload else document.toString(), MizuCloudBook(PERSONAL, PROJECT_BOOK_LABEL, readWords(list)))
    }

    fun mergeCustom(payload: String?, bookId: String, incoming: List<Word>): Merge = formatChecked {
        val document = JSONArray(payload ?: "[]")
        val books = readCustom(document)
        val index = books.indexOfFirst { it.id == bookId }
        if (index < 0) throw MizuSyncException("该自建词本已不存在，请重新同步并选择。")
        val list = document.getJSONObject(index).getJSONArray("words")
        val added = append(list, incoming)
        Merge(added, if (added == 0) payload else document.toString(), books[index].copy(words = readWords(list)))
    }

    data class Merge(val added: Int, val payload: String?, val book: MizuCloudBook)

    private fun snapshot(payload: String?): JSONObject {
        val root = JSONObject(payload ?: DEFAULT_SNAPSHOT)
        if (root.optJSONObject("Appearance") == null || root.optJSONObject("Display") == null ||
            root.optJSONArray("Todos") == null || root.optJSONArray("Words") == null) invalid()
        return root
    }

    private fun readCustom(data: JSONArray): List<MizuCloudBook> {
        val ids = HashSet<String>()
        val names = HashSet<String>()
        return List(data.length()) { index ->
            val book = data.getJSONObject(index)
            val id = book.opt("id") as? String ?: invalid()
            val name = book.opt("name") as? String ?: invalid()
            if (!customId.matches(id) || name.isBlank() || name.length > 36 || !ids.add(id) ||
                normalize(name) in reservedNames || !names.add(normalize(name))) invalid()
            MizuCloudBook(id, name, readWords(book.getJSONArray("words")))
        }
    }

    private fun readWords(data: JSONArray): List<Word> {
        if (data.length() > WORD_LIMIT) invalid()
        return List(data.length()) { index ->
            val item = data.getJSONObject(index)
            val word = item.opt("Word") as? String ?: invalid()
            val meaning = item.opt("Meaning") as? String ?: invalid()
            if (word.isBlank() || word.length > 80 || meaning.length > 200) invalid()
            Word(word, meaning, "Firebase")
        }
    }

    private fun append(target: JSONArray, incoming: List<Word>): Int {
        val known = readWords(target).mapTo(HashSet()) { normalize(it.word) }
        val added = ArrayList<Word>()
        for (entry in incoming) {
            val word = entry.word.trim()
            val meaning = entry.definition.trim()
            if (word.isEmpty() || word.length > 80 || meaning.length > 200) {
                throw MizuSyncException("云端词条要求词头最多 80 字符，释义最多 200 字符，请检查导入文件。")
            }
            if (known.add(normalize(word))) added.add(Word(word, meaning))
            if (target.length() + added.size > WORD_LIMIT) {
                throw MizuSyncException("合并后会超过 $WORD_LIMIT 条，云端词条未更改。")
            }
        }
        for (item in added) target.put(JSONObject().put("Word", item.word).put("Meaning", item.definition))
        return added.size
    }

    private fun normalize(name: String) = name.trim().lowercase(Locale.ROOT)
    private fun invalid(): Nothing = throw MizuSyncException("云端词本格式不受支持，请检查 Mizu 版本。")

    private inline fun <T> formatChecked(block: () -> T): T = try {
        block()
    } catch (_: JSONException) {
        invalid()
    }

    // Matches the initial shared snapshot produced by Mizu Web.
    private val DEFAULT_SNAPSHOT = """
        {
          "Appearance": {
            "Theme": "light", "Scale": 1, "GlassOpacity": 0.62, "CornerRadius": 30,
            "TextScale": 1, "TextWeight": 400, "CompactMode": false, "SmoothResize": true
          },
          "Display": {
            "Order": [8,0,1,2,9,3,4,5,7,6], "Visible": [0,1,7], "TodoRows": 4,
            "HideCompletedTodos": true, "WordRows": 1, "WordColumns": 1, "WordSpacing": 8,
            "MeaningFontSize": 12, "HideMeaning": false, "RandomWords": false, "WordMinutes": 1
          },
          "Todos": [],
          "Words": []
        }
    """.trimIndent()
}
