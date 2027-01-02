package com.example.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserDictionaryGenZTest {

    private val customRules = listOf(
        AutoCorrectRule("yg", "yang", enabled = true),
        AutoCorrectRule("gskn", "gaskeun", enabled = true),
        AutoCorrectRule("bgt", "banget", enabled = true),
        AutoCorrectRule("off", "disabled", enabled = false),
    )

    @Test
    fun customAutoCorrectMatchesCaseInsensitivelyAndPreservesCasing() {
        assertEquals("yang", TextShortcutsRepository.matchAutoCorrect("yg", customRules)?.replacement)
        assertEquals("Yang", TextShortcutsRepository.matchAutoCorrect("Yg", customRules)?.replacement)
        assertEquals("GASKEUN", TextShortcutsRepository.matchAutoCorrect("GSKN", customRules)?.replacement)
        assertNull(TextShortcutsRepository.matchAutoCorrect("off", customRules))
    }

    @Test
    fun bestAutoCorrectAndSuggestApplyCustomReplacementsEvenForTwoLetterShorthand() {
        val fix = TextPredictionEngine.bestAutoCorrect(
            currentWord = "yg",
            activeLanguages = setOf("id-ID"),
            customAutoCorrectRules = customRules,
        )
        assertNotNull(fix)
        assertEquals("yang", fix?.text)
        assertEquals(SuggestionKind.AUTOCORRECT, fix?.kind)
        assertEquals("dict", fix?.sourceLanguage)

        val suggestions = TextPredictionEngine.suggest(
            currentWord = "gskn",
            previousWord = "",
            shortcuts = emptyList(),
            activeLanguages = setOf("id-ID"),
            autocorrectEnabled = true,
            customAutoCorrectRules = customRules,
        )
        assertTrue(suggestions.isNotEmpty())
        assertEquals(SuggestionKind.AUTOCORRECT, suggestions.first().kind)
        assertEquals("gaskeun", suggestions.first().text)
    }

    @Test
    fun genZIndoSlangLexiconAndBigramsWorkInIndonesian() {
        val completions = TextPredictionEngine.suggest(
            currentWord = "gask",
            previousWord = "",
            shortcuts = emptyList(),
            activeLanguages = setOf("id-ID"),
        )
        assertTrue(completions.any { it.text == "gaskeun" })

        val nextAfterSpill = TextPredictionEngine.suggest(
            currentWord = "",
            previousWord = "spill",
            shortcuts = emptyList(),
            activeLanguages = setOf("id-ID"),
        )
        assertTrue(nextAfterSpill.any { it.text == "dong" || it.text == "bestie" })

        val genZHit = TextShortcutsRepository.matchExpansion("ygy", TextShortcutsRepository.GENZ_ID_SHORTCUTS)
        assertEquals("Ya guys ya", genZHit?.expansion)
    }
}
