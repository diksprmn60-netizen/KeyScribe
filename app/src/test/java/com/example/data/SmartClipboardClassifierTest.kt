package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartClipboardClassifierTest {

    @Test
    fun classifiesLinksEmailsPhonesCodeAndText() {
        assertEquals(SmartSnippetKind.LINK, SmartClipboardClassifier.classify("https://github.com/diksprmn60-netizen/KeyScribe"))
        assertEquals(SmartSnippetKind.LINK, SmartClipboardClassifier.classify("www.example.com/docs"))
        assertEquals(SmartSnippetKind.EMAIL, SmartClipboardClassifier.classify("hello@example.com"))
        assertEquals(SmartSnippetKind.PHONE, SmartClipboardClassifier.classify("+62 812-3456-7890"))
        assertEquals(SmartSnippetKind.CODE, SmartClipboardClassifier.classify("val greeting = \"hi\"\nprintln(greeting);"))
        assertEquals(SmartSnippetKind.CODE, SmartClipboardClassifier.classify("{\"ok\": true}"))
        assertEquals(SmartSnippetKind.TEXT, SmartClipboardClassifier.classify("Meeting moved to 3 PM tomorrow in Room B"))
    }

    @Test
    fun extractDomainAndSmartTitleWorkCleanly() {
        assertEquals("github.com", SmartClipboardClassifier.extractDomain("https://www.github.com/user/repo?tab=stars"))
        assertEquals("github.com", SmartClipboardClassifier.smartTitle("https://github.com/user/repo"))
        assertEquals("hello@example.com", SmartClipboardClassifier.smartTitle("hello@example.com"))
        assertEquals("First line of note", SmartClipboardClassifier.smartTitle("First line of note\nSecond line"))
    }

    @Test
    fun formatRelativeAgeFormatsBucketsAccurately() {
        val now = 1_000_000_000L
        assertEquals("now", SmartClipboardClassifier.formatRelativeAge(now - 10_000L, now))
        assertEquals("5m", SmartClipboardClassifier.formatRelativeAge(now - 5 * 60_000L, now))
        assertEquals("3h", SmartClipboardClassifier.formatRelativeAge(now - 3 * 3_600_000L, now))
        assertEquals("2d", SmartClipboardClassifier.formatRelativeAge(now - 2 * 86_400_000L, now))
        assertEquals("3w", SmartClipboardClassifier.formatRelativeAge(now - 21 * 86_400_000L, now))
    }

    @Test
    fun matchesFilterAndAvailableFiltersReflectSavedContent() {
        val linkItem = ClipboardItemEntity(id = 1, itemType = ClipboardItemType.TEXT.name, title = "github.com", textContent = "https://github.com/test")
        val emailItem = ClipboardItemEntity(id = 2, itemType = ClipboardItemType.TEXT.name, title = "a@b.com", textContent = "a@b.com")
        val textItem = ClipboardItemEntity(id = 3, itemType = ClipboardItemType.TEXT.name, title = "Note", textContent = "Buy coffee beans")

        val available = SmartClipboardClassifier.availableFilters(listOf(linkItem, emailItem, textItem))
        assertTrue(ClipManagerFilter.LINKS in available)
        assertTrue(ClipManagerFilter.EMAILS in available)
        assertFalse(ClipManagerFilter.PHONES in available)
        assertFalse(ClipManagerFilter.CODE in available)

        assertTrue(SmartClipboardClassifier.matchesFilter(linkItem, ClipManagerFilter.LINKS, ""))
        assertFalse(SmartClipboardClassifier.matchesFilter(textItem, ClipManagerFilter.LINKS, ""))
        assertTrue(SmartClipboardClassifier.matchesFilter(emailItem, ClipManagerFilter.ALL, "email"))
        assertTrue(SmartClipboardClassifier.matchesFilter(textItem, ClipManagerFilter.TEXT, "coffee"))
    }
}
