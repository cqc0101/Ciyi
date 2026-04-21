package com.gamecollection.games.vocab

import android.content.Context
import androidx.compose.runtime.Immutable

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
    val category: String = "CET4" // CET4, CET6, KAOYAN
)

class VocabManager {
    
    // 从 Assets 读取并解析 TXT 文件
    fun loadWordsFromAssets(context: Context, category: String): List<Word> {
        val fileName = when(category) {
            "CET4" -> "cet4.txt"
            "CET6" -> "cet6.txt"
            "KAOYAN" -> "kaoyan.txt"
            else -> "cet4.txt"
        }
        
        return try {
            context.assets.open(fileName).bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    if (line.isBlank()) return@mapNotNull null
                    // 尝试多种分隔符：空格、制表符、竖线、冒号
                    val parts = line.split(Regex("[\\s|:：]+"), 2)
                    if (parts.size >= 2) {
                        Word(parts[0].trim(), parts[1].trim(), category)
                    } else null
                }.toList()
            }
        } catch (e: Exception) {
            // 如果读取失败，返回一个空列表或兜底词库
            emptyList()
        }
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
