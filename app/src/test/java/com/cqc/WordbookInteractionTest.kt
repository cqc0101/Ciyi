package com.cqc

import com.gamecollection.games.vocab.Word
import com.gamecollection.games.vocab.WordbookScrollReaction
import com.gamecollection.games.vocab.searchWordbook
import org.junit.Assert.*
import org.junit.Test

class WordbookInteractionTest {
    @Test fun scrollAccumulatesMovementAndSuppressesSmallReversals() {
        val motion = WordbookScrollReaction(hideDistance = 23f, showDistance = 15f)
        assertNull(motion.move(-12f, visible = true))
        assertNull(motion.move(2f, visible = true))
        assertNull(motion.move(-12f, visible = true))
        assertEquals(false, motion.move(-11f, visible = true))
        assertNull(motion.move(10f, visible = false))
        assertNull(motion.move(-1f, visible = false))
        assertNull(motion.move(9f, visible = false))
        assertEquals(true, motion.move(6f, visible = false))
    }

    @Test fun wordbookSearchMatchesWordsAndMeaningsWithoutChangingLocalOrder() {
        val words = listOf(Word("pineapple", "菠萝"), Word("Apple", "苹果"), Word("pear", "梨"))
        assertEquals(listOf("pineapple", "Apple"), searchWordbook(words, " APPLE ", false).map { it.word })
        assertEquals(listOf("Apple"), searchWordbook(words, "苹果", false).map { it.word })
        assertSame(words, searchWordbook(words, " ", false))
    }

    @Test fun acrossBooksRanksHeadwordsAndKeepsDistinctDefinitions() {
        val words = listOf(
            Word("pineapple", "菠萝"), Word("applesauce", "苹果酱"), Word("Apple", "苹果", "云端"),
            Word("apple", "苹果", "四级"), Word("apple", "苹果树", "六级")
        )
        assertEquals(listOf("Apple", "apple", "applesauce", "pineapple"),
            searchWordbook(words, "apple", true).map { it.word })
        assertEquals("云端", searchWordbook(words, "apple", true).first().source)
    }
}

