package com.example.text

import com.example.data.KeyboardSettings
import com.example.expression.ExpressionCategory
import com.example.expression.ExpressionPackCatalog
import com.example.ime.extractWordContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPredictionAndShortcutsTest {

    private val shortcuts = listOf(
        TextShortcut("omg", "Oh my goodness", enabled = true),
        TextShortcut("omw", "On my way!", enabled = true),
        TextShortcut("addr", "42 Jalan Merdeka, Jakarta", enabled = true),
        TextShortcut("off", "Should not expand", enabled = false),
    )

    @Test
    fun exactShortcutMirrorsUserCasing() {
        assertEquals("Oh my goodness", TextShortcutsRepository.matchExpansion("omg", shortcuts)?.expansion)
        assertEquals("Oh my goodness", TextShortcutsRepository.matchExpansion("Omg", shortcuts)?.expansion)
        assertEquals("OH MY GOODNESS", TextShortcutsRepository.matchExpansion("OMG", shortcuts)?.expansion)
    }

    @Test
    fun disabledShortcutDoesNotExpand() {
        assertNull(TextShortcutsRepository.matchExpansion("off", shortcuts))
    }

    @Test
    fun prefixShortcutMatchesReturnEnabledPartialHits() {
        val hits = TextShortcutsRepository.prefixMatches("om", shortcuts, limit = 2)
        assertEquals(2, hits.size)
        assertEquals("omg", hits[0].trigger)
        assertEquals("omw", hits[1].trigger)
    }

    @Test
    fun suggestPlacesExactShortcutFirstThenCompletions() {
        val results = TextPredictionEngine.suggest(
            currentWord = "omg",
            previousWord = "hello",
            shortcuts = shortcuts,
            maxResults = 4,
        )
        assertTrue(results.isNotEmpty())
        assertEquals(SuggestionKind.SHORTCUT, results.first().kind)
        assertEquals("Oh my goodness", results.first().text)
        assertEquals(3, results.first().replaceLength)
    }

    @Test
    fun suggestPrioritizesLearnedWordsAndSupportsIndonesian() {
        val learned = mapOf("keyscribe" to 12, "keyboarding" to 2)
        val en = TextPredictionEngine.suggest(
            currentWord = "key",
            previousWord = "",
            shortcuts = emptyList(),
            learnedWords = learned,
        )
        assertEquals("keyscribe", en.first().text)

        val idNext = TextPredictionEngine.suggest(
            currentWord = "",
            previousWord = "terima",
            shortcuts = emptyList(),
        )
        assertEquals("kasih", idNext.first().text)
    }

    @Test
    fun extractWordContextHandlesTypingAndBoundaries() {
        assertEquals("" to "", extractWordContext(""))
        assertEquals("hello" to "wo", extractWordContext("hello wo"))
        assertEquals("hello" to "", extractWordContext("hello "))
        assertEquals("selamat" to "pa", extractWordContext("Hi, selamat pa"))
        assertEquals("pagi" to "", extractWordContext("Selamat pagi! "))
    }

    @Test
    fun expressionCatalogHasFiftyPacksIncludingDieCutAndNanoBananaGifs() {
        assertEquals(13, ExpressionPackCatalog.EMOJI_PACKS.size)
        assertEquals(24, ExpressionPackCatalog.STICKER_PACKS.size)
        assertEquals(13, ExpressionPackCatalog.EMOTICON_PACKS.size)
        assertEquals(50, ExpressionPackCatalog.ALL_PACKS.size)

        val nanoPacks = ExpressionPackCatalog.STICKER_PACKS.filter { it.id.startsWith("sticker_nanobanana_") }
        assertEquals(8, nanoPacks.size)
        nanoPacks.forEach { pack ->
            assertTrue("Expected animated Nano Banana pack ${pack.id}", pack.isAnimated)
            assertTrue("Expected bundled artwork in ${pack.id}", pack.items.any { it.hasBundledArt })
        }
        val dieCutPacks = ExpressionPackCatalog.STICKER_PACKS.filter { it.id.startsWith("sticker_tg_") }
        assertEquals(6, dieCutPacks.size)
        assertEquals(3, dieCutPacks.count { it.isAnimated })
        assertEquals(3, dieCutPacks.count { !it.isAnimated })
        dieCutPacks.forEach { pack ->
            assertEquals("Expected 4 unique poses in ${pack.id}", 4, pack.items.size)
            assertTrue("Expected die-cut bundled art in ${pack.id}", pack.items.all { it.isDieCut && it.hasBundledArt })
        }
        listOf(
            "sticker_nanobanana_kantoran",
            "sticker_nanobanana_kuliahan",
            "sticker_nanobanana_korporat",
            "sticker_nanobanana_pengangguran",
        ).forEach { id ->
            val pack = ExpressionPackCatalog.findPack(id)
            assertNotNull("Missing Indonesian sticker pack $id", pack)
            assertTrue("Expected animated GIF pack $id", pack!!.isAnimated)
            assertTrue("Expected bundled Nano Banana art in $id", pack.items.any { it.hasBundledArt })
        }
        assertNotNull(ExpressionPackCatalog.findPack("emoji_tropical"))
        assertNotNull(ExpressionPackCatalog.findPack("emoticon_anime"))
    }

    @Test
    fun defaultSettingsKeepEmojiIconInTopToolbarOnly() {
        val defaults = KeyboardSettings()
        assertFalse(defaults.showEmojiKeyOnQwerty)
        assertTrue(defaults.showPredictionBar)
        assertTrue(defaults.autoExpandShortcuts)
        assertTrue(defaults.landscapeAutoAdjust)
    }
}
