package com.scrabblelens.app.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PronunciationTest {
    @Test
    fun polishWordsAreRespelled() {
        val expected = mapOf(
            "BAJKI" to "baykee", "ŻÓŁW" to "zhoowv", "CZAS" to "chas", "CHLEB" to "hleb", "NIANIA" to "nyanya",
            "DZIEŃ" to "jen", "CHODZI" to "hojee", "KOT" to "kot", "" to "",
        )
        for ((word, spoken) in expected) assertEquals(spoken, Pronunciation.forEnglish(word))
    }

    @Test
    fun noPolishLetterIsLeft() {
        val spoken = Pronunciation.forEnglish(com.scrabblelens.app.game.Letters.ALPHABET)
        assertTrue(spoken, spoken.all { it in 'a'..'z' })
    }
}
