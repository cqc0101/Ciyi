package com.gamecollection.games.vocab

/** Accumulates consecutive scroll movement so small reversals do not flash the toolbar. */
internal class WordbookScrollReaction(private val hideDistance: Float, private val showDistance: Float) {
    private var travel = 0f

    fun move(delta: Float, visible: Boolean): Boolean? {
        if (delta == 0f) return null
        if ((travel > 0 && delta < 0) || (travel < 0 && delta > 0)) travel = 0f
        if ((visible && delta > 0) || (!visible && delta < 0)) {
            travel = 0f
            return null
        }
        travel += delta
        if ((visible && travel <= -hideDistance) || (!visible && travel >= showDistance)) {
            travel = 0f
            return !visible
        }
        return null
    }
}

internal fun searchWordbook(words: List<Word>, input: String, acrossBooks: Boolean): List<Word> {
    val query = input.trim()
    if (query.isEmpty()) return words
    if (!acrossBooks) return words.filter {
        it.word.contains(query, ignoreCase = true) || it.definition.contains(query, ignoreCase = true)
    }

    val exact = ArrayList<Word>()
    val prefix = ArrayList<Word>()
    val other = ArrayList<Word>()
    val seen = HashSet<Pair<String, String>>()
    for (word in words) {
        val bucket = when {
            word.word.equals(query, ignoreCase = true) -> exact
            word.word.startsWith(query, ignoreCase = true) -> prefix
            word.word.contains(query, ignoreCase = true) || word.definition.contains(query, ignoreCase = true) -> other
            else -> continue
        }
        if (seen.add(word.word.trim().lowercase() to word.definition.trim())) bucket.add(word)
    }
    return exact + prefix + other
}

