package com.gamecollection.games.vocab

import android.content.Context
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale
import kotlin.random.Random

@Immutable
data class Word(
    val word: String,
    val definition: String,
    val source: String = "内置"
)

data class VocabState(
    val words: List<Word> = emptyList(),
    val currentQuizWord: Word? = null,
    val options: List<String> = emptyList(),
    val isAnswered: Boolean = false,
    val selectedOption: String? = null,
    val isCorrect: Boolean? = null,
    val score: Int = 0,
    val category: String = "CET4" 
)

class VocabManager {
    
    private val separator = Regex("[|:：]| {2,}")
    private val whitespace = Regex("\\s+")

    fun loadWordsFromAssets(context: Context, category: String): List<Word> {
        val fileName = when (category) {
            "CET6" -> "cet6.txt"
            "KAOYAN" -> "kaoyan.txt"
            else -> "cet4.txt"
        }
        return context.assets.open(fileName).bufferedReader().useLines { lines ->
            lines.mapNotNull { parseLine(it, category) }.toList()
        }
    }

    fun parseTxtContent(content: String, source: String): List<Word> =
        content.lineSequence().mapNotNull { parseLine(it, source) }.toList()

    private fun parseLine(raw: String, source: String): Word? {
        val line = raw.trim().trimStart('\uFEFF')
        val tab = line.indexOf('\t')
        val explicit = line.indexOfFirst { it == '|' || it == ':' || it == '：' }
        val match = if (tab >= 0) null else separator.find(line)
        val start = if (tab >= 0 && (explicit < 0 || explicit > tab)) tab
            else if (tab >= 0) explicit else match?.range?.first ?: line.indexOf(' ')
        if (start <= 0) return null
        val end = match?.range?.last?.plus(1) ?: start + 1
        val word = line.substring(0, start).trim()
        val definition = line.substring(end).trim().trimStart('|', ':', '：').trim()
        if (word.isEmpty() || definition.isEmpty() || word.any { it in '\u4E00'..'\u9FFF' }) return null
        return Word(word, definition, source)
    }

    fun parseImportedContent(content: String, displayName: String?, mimeType: String?): List<Word> {
        val clean = content.trimStart().trimStart('\uFEFF').trimStart()
        val json = displayName?.endsWith(".json", ignoreCase = true) == true ||
            mimeType?.contains("json", ignoreCase = true) == true || clean.startsWith('[') || clean.startsWith('{')
        return if (json) parseJsonContent(clean, "自定义") else parseTxtContent(clean, "自定义")
    }

    /**
     * 极致 JSON 兼容性：支持扁平、嵌套及各类字段名
     */
    fun parseJsonContent(content: String, source: String): List<Word> {
        val list = mutableListOf<Word>()
        try {
            val tokener = JSONTokener(content)
            val root = tokener.nextValue()
            
            val jsonArray = when (root) {
                is JSONArray -> root
                is JSONObject -> {
                    // 如果根节点是对象，尝试寻找名为 words, list, data 等的数组字段
                    root.optJSONArray("words") ?: root.optJSONArray("Words") ?: root.optJSONArray("list")
                        ?: root.optJSONArray("data") ?: JSONArray().put(root)
                }
                else -> return emptyList()
            }

            for (i in 0 until jsonArray.length()) {
                val item = jsonArray.optJSONObject(i) ?: continue
                
                // 1. 提取单词字段 (智能识别常用键名)
                val word = item.optString("word")
                    .ifEmpty { item.optString("Word") }
                    .ifEmpty { item.optString("name") }
                    .ifEmpty { item.optString("key") }
                
                if (word.isEmpty()) continue

                // 2. 提取释义字段 (处理嵌套 translations 数组)
                var definition = ""
                val translations = item.optJSONArray("translations")
                
                if (translations != null && translations.length() > 0) {
                    val defs = mutableListOf<String>()
                    for (j in 0 until translations.length()) {
                        val transObj = translations.optJSONObject(j) ?: continue
                        val t = transObj.optString("translation")
                        val type = transObj.optString("type")
                        if (t.isNotEmpty()) {
                            defs.add(if (type.isNotEmpty()) "[$type] $t" else t)
                        }
                    }
                    definition = defs.joinToString("; ")
                }
                
                // 3. 兜底字段提取 (definition, trans, explanation等)
                if (definition.isEmpty()) {
                    definition = item.optString("definition")
                        .ifEmpty { item.optString("Meaning") }
                        .ifEmpty { item.optString("meaning") }
                        .ifEmpty { item.optString("translation") }
                        .ifEmpty { item.optString("trans") }
                        .ifEmpty { item.optString("desc") }
                }

                if (word.isNotBlank() && (definition.isNotBlank() || item.opt("Meaning") is String) &&
                    word != "null" && definition != "null") {
                    list.add(Word(word.trim(), definition.trim(), source))
                }
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return list
    }

    fun prepareQuiz(words: List<Word>): QuizBank {
        val definitions = ArrayList<String>()
        val terms = LinkedHashMap<String, MutableSet<Int>>()
        val definitionIds = HashMap<String, Int>()
        val records = ArrayList<QuizEntry>()
        for (word in words) {
            val term = normalize(word.word)
            val meaning = normalize(word.definition)
            if (term.isEmpty() || meaning.isEmpty()) continue
            val id = definitionIds.getOrPut(meaning) {
                definitions.add(word.definition.trim())
                definitionIds.size
            }
            if (terms.getOrPut(term) { mutableSetOf() }.add(id)) {
                records.add(QuizEntry(word, term))
            }
        }
        val byTerm = terms.mapValues { (_, ids) -> ids.sorted().toIntArray() }
        val valid = records.filter { definitions.size - byTerm.getValue(it.term).size >= 3 }
        return QuizBank(words, definitions, byTerm, valid)
    }

    fun generateQuiz(allWords: List<Word>): VocabState = generateQuiz(prepareQuiz(allWords))

    fun generateQuiz(bank: QuizBank, previous: Word? = null, random: Random = Random.Default): VocabState {
        if (bank.entries.isEmpty()) return VocabState(words = bank.words)
        var index = random.nextInt(bank.entries.size)
        if (bank.entries.size > 1 && bank.entries[index].word == previous) {
            index = (index + random.nextInt(1, bank.entries.size)) % bank.entries.size
        }
        val entry = bank.entries[index]
        val excluded = bank.excluded.getValue(entry.term)
        val available = bank.definitions.size - excluded.size
        val ranks = LinkedHashSet<Int>(3)
        // Floyd sampling uses exactly three draws even when only three distractors exist.
        for (i in available - 3 until available) {
            val draw = random.nextInt(i + 1)
            if (!ranks.add(draw)) ranks.add(i)
        }
        val options = ranks.map { rank ->
            var id = rank
            for (blocked in excluded) {
                if (blocked > id) break
                id++
            }
            bank.definitions[id]
        } + entry.word.definition
        return VocabState(words = bank.words, currentQuizWord = entry.word, options = options.shuffled(random))
    }

    private fun normalize(text: String): String = whitespace.replace(text.trim(), " ").lowercase(Locale.ROOT)
}

internal data class QuizEntry(val word: Word, val term: String)

class QuizBank internal constructor(
    val words: List<Word>,
    internal val definitions: List<String>,
    internal val excluded: Map<String, IntArray>,
    internal val entries: List<QuizEntry>
)
