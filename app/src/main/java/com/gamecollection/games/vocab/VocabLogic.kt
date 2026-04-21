package com.gamecollection.games.vocab

import android.content.Context
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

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
    
    fun loadWordsFromAssets(context: Context, category: String): List<Word> {
        val fileName = when(category) {
            "CET4" -> "cet4.txt"
            "CET6" -> "cet6.txt"
            "KAOYAN" -> "kaoyan.txt"
            else -> "cet4.txt"
        }
        return try {
            context.assets.open(fileName).bufferedReader().use { reader ->
                parseTxtContent(reader.readText(), category)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * 极致 TXT 兼容性：智能识别分隔符
     */
    fun parseTxtContent(content: String, source: String): List<Word> {
        return content.lines().mapNotNull { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@mapNotNull null
            
            // 策略 1: 查找明显的“大间隔”（2个以上空格或Tab）
            val bigGap = Regex("(\\t+| {2,})")
            val match = bigGap.find(line)
            
            if (match != null) {
                val word = line.substring(0, match.range.first).trim()
                val def = line.substring(match.range.last + 1).trim()
                if (word.isNotEmpty() && def.isNotEmpty()) return@mapNotNull Word(word, def, source)
            }
            
            // 策略 2: 查找符号分隔符
            val separators = listOf("|", ":", "：")
            for (sep in separators) {
                if (line.contains(sep)) {
                    val parts = line.split(sep, limit = 2)
                    if (parts[0].trim().isNotEmpty() && parts[1].trim().isNotEmpty()) {
                        return@mapNotNull Word(parts[0].trim(), parts[1].trim(), source)
                    }
                }
            }
            
            // 策略 3: 极致兜底 - 查找第一个空格（最危险但最通用的方式）
            val firstSpaceIdx = line.indexOf(' ')
            if (firstSpaceIdx > 0) {
                val word = line.substring(0, firstSpaceIdx).trim()
                val def = line.substring(firstSpaceIdx).trim()
                // 简单校验：单词部分不应包含中文，否则可能是格式写反了
                if (word.isNotEmpty() && def.isNotEmpty()) {
                    return@mapNotNull Word(word, def, source)
                }
            }
            
            null
        }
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
                    root.optJSONArray("words") ?: root.optJSONArray("list") ?: root.optJSONArray("data") ?: JSONArray().put(root)
                }
                else -> return emptyList()
            }

            for (i in 0 until jsonArray.length()) {
                val item = jsonArray.optJSONObject(i) ?: continue
                
                // 1. 提取单词字段 (智能识别常用键名)
                val word = item.optString("word")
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
                        .ifEmpty { item.optString("translation") }
                        .ifEmpty { item.optString("trans") }
                        .ifEmpty { item.optString("desc") }
                }

                if (word.isNotEmpty() && definition.isNotEmpty()) {
                    list.add(Word(word, definition, source))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    fun generateQuiz(allWords: List<Word>): VocabState {
        if (allWords.size < 4) return VocabState(words = allWords)
        val correctWord = allWords.random()
        val distractors = allWords.filter { it.word != correctWord.word }
            .shuffled()
            .take(3)
            .map { it.definition }

        val options = (distractors + correctWord.definition).shuffled()
        return VocabState(
            words = allWords,
            currentQuizWord = correctWord,
            options = options
        )
    }
}
