package com.example.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPredictionEngineTest {

    @Test
    fun damerauLevenshteinHandlesAdjacentTransposition() {
        assertEquals(1, TextPredictionEngine.damerauLevenshtein("hte", "the"))
        assertEquals(1, TextPredictionEngine.damerauLevenshtein("teirma", "terima"))
        assertEquals(0, TextPredictionEngine.damerauLevenshtein("halo", "halo"))
    }

    @Test
    fun bestAutoCorrectPreservesCapitalizationAndFixesIndonesianOrEnglish() {
        val enFix = TextPredictionEngine.bestAutoCorrect(
            currentWord = "Teh",
            activeLanguages = setOf("en-US"),
        )
        assertNotNull(enFix)
        assertEquals("The", enFix?.text)
        assertEquals(SuggestionKind.AUTOCORRECT, enFix?.kind)
        assertTrue(enFix?.isBestFix == true)

        val idFix = TextPredictionEngine.bestAutoCorrect(
            currentWord = "Teirma",
            activeLanguages = setOf("id-ID"),
        )
        assertNotNull(idFix)
        assertEquals("Terima", idFix?.text)
        assertEquals("id", idFix?.sourceLanguage)
    }

    @Test
    fun bestAutoCorrectReturnsNullForValidWordInActiveLanguages() {
        val fix = TextPredictionEngine.bestAutoCorrect(
            currentWord = "terima",
            activeLanguages = setOf("en-US", "id-ID"),
        )
        assertNull(fix)
    }

    @Test
    fun suggestFiltersByActiveLanguages() {
        val idOnly = TextPredictionEngine.suggest(
            currentWord = "ter",
            previousWord = "",
            shortcuts = emptyList(),
            activeLanguages = setOf("id-ID"),
            maxResults = 5,
        )
        assertTrue(idOnly.any { it.text.equals("terima", ignoreCase = true) })

        val enOnly = TextPredictionEngine.suggest(
            currentWord = "ter",
            previousWord = "",
            shortcuts = emptyList(),
            activeLanguages = setOf("en-US"),
            maxResults = 5,
        )
        assertTrue(enOnly.none { it.text.equals("terima", ignoreCase = true) })
    }

    @Test
    fun suggestReturnsNextWordHintsWhenCurrentWordEmpty() {
        val next = TextPredictionEngine.suggest(
            currentWord = "",
            previousWord = "terima",
            shortcuts = emptyList(),
            activeLanguages = setOf("en-US", "id-ID"),
            maxResults = 4,
        )
        assertTrue(next.any { it.text.equals("kasih", ignoreCase = true) })
        assertTrue(next.all { it.kind == SuggestionKind.NEXT_WORD })
    }
}
