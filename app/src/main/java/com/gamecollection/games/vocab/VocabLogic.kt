package com.gamecollection.games.vocab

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
    val category: String = "CET4"
)

class VocabManager {
    fun getBuiltInCET4(): List<Word> {
        return listOf(
            Word("Abandon", "放弃，遗弃"),
            Word("Ability", "能力，才干"),
            Word("Abolish", "废除，取消"),
            Word("Abstract", "抽象的，摘要"),
            Word("Abundant", "丰富的，充裕的"),
            Word("Academic", "学术的，学院的"),
            Word("Accelerate", "加速，促进"),
            Word("Access", "接近，入口"),
            Word("Accomplish", "完成，实现"),
            Word("Account", "账目，说明"),
            Word("Accumulate", "积累，堆积"),
            Word("Accurate", "准确的，精确的"),
            Word("Achieve", "达到，完成"),
            Word("Acknowledge", "承认，告知收到"),
            Word("Acquire", "获得，学到"),
            Word("Adapt", "使适应，改装"),
            Word("Adequate", "足够的，适当的"),
            Word("Adjust", "调整，调节"),
            Word("Adopt", "采用，收养"),
            Word("Advance", "前进，提升")
        )
    }

    fun getBuiltInCET6(): List<Word> {
        return listOf(
            Word("Ambiguous", "模棱两可的"),
            Word("Analogy", "类比，类推"),
            Word("Apparatus", "器械，设备"),
            Word("Arbitrary", "随意的，专断的"),
            Word("Ascribe", "把...归因于"),
            Word("Augment", "扩大，增加"),
            Word("Authentic", "真正的，可靠的"),
            Word("Belligerent", "好战的，交战中的"),
            Word("Benevolent", "仁慈的，好慈善的"),
            Word("Chronicle", "编年史，记事"),
            Word("Coherent", "连贯的，一致的"),
            Word("Collaborate", "协作，配合"),
            Word("Compile", "汇编，编辑"),
            // ... 可以后续添加更多
        )
    }

    fun generateQuiz(allWords: List<Word>): VocabState {
        if (allWords.size < 4) return VocabState(words = allWords)
        val correctWord = allWords.random()
        val distractors = allWords.filter { it != correctWord }.shuffled().take(3).map { it.definition }
        val options = (distractors + correctWord.definition).shuffled()
        return VocabState(
            words = allWords,
            currentQuizWord = correctWord,
            options = options
        )
    }
}
