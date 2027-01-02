package com.example.expression

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextualExpressionPredictorTest {

    private val allCatalogItems: List<ExpressionItem> =
        ExpressionPackCatalog.ALL_PACKS.flatMap { it.items }

    @Test
    fun happyWordReturnsBalancedEmojiStickerAndEmoticon() {
        val result = ContextualExpressionPredictor.predict(
            currentWord = "happy",
            previousWord = "",
            availableItems = allCatalogItems,
            maxResults = 8,
        )

        assertFalse(result.isEmpty)
        assertEquals("happy", result.triggerQuery)
        val categories = result.matches.take(3).map { it.item.category }.toSet()
        assertTrue("Expected Emoji in top 3 matches: $categories", ExpressionCategory.EMOJI in categories)
        assertTrue("Expected Sticker in top 3 matches: $categories", ExpressionCategory.STICKER in categories)
        assertTrue("Expected Emoticon in top 3 matches: $categories", ExpressionCategory.EMOTICON in categories)
    }

    @Test
    fun indonesianKeywordsPredictAcrossAllCategories() {
        val result = ContextualExpressionPredictor.predict(
            currentWord = "makasih",
            previousWord = "",
            availableItems = allCatalogItems,
            maxResults = 6,
        )

        assertFalse(result.isEmpty)
        assertEquals("makasih", result.triggerQuery)
        val categories = result.matches.map { it.item.category }.toSet()
        assertTrue(ExpressionCategory.EMOJI in categories)
        assertTrue(ExpressionCategory.EMOTICON in categories)
        assertTrue(ExpressionCategory.STICKER in categories)
    }

    @Test
    fun multiWordPhraseMatchesBigramContext() {
        val result = ContextualExpressionPredictor.predict(
            currentWord = "birthday",
            previousWord = "happy",
            availableItems = allCatalogItems,
            maxResults = 6,
        )

        assertFalse(result.isEmpty)
        assertEquals("happy birthday", result.triggerQuery)
        assertTrue(result.matches.any { it.item.keywords.contains("birthday") || it.item.keywords.contains("cake") || it.item.keywords.contains("hbd") })
    }

    @Test
    fun previousWordPredictsRightAfterSpace() {
        val result = ContextualExpressionPredictor.predict(
            currentWord = "",
            previousWord = "coffee",
            availableItems = allCatalogItems,
            maxResults = 6,
        )

        assertFalse(result.isEmpty)
        assertEquals("coffee", result.triggerQuery)
        assertTrue(result.matches.any { it.item.category == ExpressionCategory.EMOTICON })
    }

    @Test
    fun asciiShortcutPredictsMatchingMood() {
        val heart = ContextualExpressionPredictor.predict(
            currentWord = "<3",
            previousWord = "",
            availableItems = allCatalogItems,
            maxResults = 6,
        )
        assertFalse(heart.isEmpty)
        assertTrue(heart.matches.any { it.item.keywords.contains("heart") || it.item.keywords.contains("love") })
    }

    @Test
    fun partialPrefixPredictsWhileTyping() {
        val result = ContextualExpressionPredictor.predict(
            currentWord = "lov",
            previousWord = "",
            availableItems = allCatalogItems,
            maxResults = 6,
        )

        assertFalse(result.isEmpty)
        assertTrue(result.matches.any { it.item.keywords.contains("love") })
    }

    @Test
    fun enabledCategoriesFilterExcludesDisabledTypes() {
        val result = ContextualExpressionPredictor.predict(
            currentWord = "love",
            previousWord = "",
            availableItems = allCatalogItems,
            enabledCategories = setOf(ExpressionCategory.EMOTICON),
            maxResults = 6,
        )

        assertFalse(result.isEmpty)
        assertTrue(result.matches.all { it.item.category == ExpressionCategory.EMOTICON })
    }

    @Test
    fun emptyOrSingleNonShortcutCharReturnsNoMatches() {
        val empty = ContextualExpressionPredictor.predict(
            currentWord = "",
            previousWord = "",
            availableItems = allCatalogItems,
        )
        val singleLetter = ContextualExpressionPredictor.predict(
            currentWord = "a",
            previousWord = "",
            availableItems = allCatalogItems,
        )
        assertTrue(empty.isEmpty)
        assertTrue(singleLetter.isEmpty)
    }

    @Test
    fun customStickerParticipatesAndGetsBoosted() {
        val customSticker = ExpressionItem(
            id = "custom_sticker_kopi_1",
            packId = "custom_pack",
            category = ExpressionCategory.STICKER,
            display = "NGOPSKUY",
            label = "NGOPSKUY",
            keywords = "coffee kopi chill",
            customFilePath = "/tmp/ngopskuy.png",
        )
        val result = ContextualExpressionPredictor.predict(
            currentWord = "kopi",
            previousWord = "",
            availableItems = listOf(customSticker) + allCatalogItems,
            installedItemIds = setOf(customSticker.id),
            recentItemIds = setOf(customSticker.id),
            maxResults = 6,
        )

        assertFalse(result.isEmpty)
        assertTrue(result.matches.any { it.item.id == customSticker.id })
    }
}
