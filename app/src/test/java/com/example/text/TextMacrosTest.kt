package com.example.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
class TextMacrosTest {

    private val macros = listOf(
        TextShortcut(
            trigger = "/sig",
            expansion = "Best regards,\nAlex\n{{date}}",
            category = MacroCategories.WORK,
            usageCount = 5,
            appendSpace = false,
        ),
        TextShortcut(
            trigger = "/meet",
            expansion = "Are you free on {{day}} at {{time}}?",
            category = MacroCategories.WORK,
            usageCount = 2,
        ),
        TextShortcut(
            trigger = ";mail",
            expansion = "alex@example.com",
            category = MacroCategories.CONTACT,
        ),
        TextShortcut(
            trigger = "/url",
            expansion = "https://KeyScribe.Example/Docs",
            category = MacroCategories.REPLIES,
        ),
        TextShortcut(
            trigger = "/link",
            expansion = "See: {{clipboard}}",
            category = MacroCategories.REPLIES,
        ),
        TextShortcut(
            trigger = "omw",
            expansion = "On my way!",
            category = MacroCategories.REPLIES,
        ),
        TextShortcut(
            trigger = "/off",
            expansion = "Hidden macro",
            enabled = false,
        ),
    )

    @Test
    fun extractMacroTokenPreservesPrefixSymbolsAndHandlesBoundaries() {
        assertEquals("/sig", TextShortcutsRepository.extractMacroTokenBeforeCursor("/sig"))
        assertEquals("/sig", TextShortcutsRepository.extractMacroTokenBeforeCursor("Thanks! /sig"))
        assertEquals(";mail", TextShortcutsRepository.extractMacroTokenBeforeCursor("Reach me at (;mail"))
        assertEquals("@team", TextShortcutsRepository.extractMacroTokenBeforeCursor("hello @team"))
        assertEquals("omw", TextShortcutsRepository.extractMacroTokenBeforeCursor("ok omw"))
        assertEquals("", TextShortcutsRepository.extractMacroTokenBeforeCursor("/sig "))
        assertEquals("", TextShortcutsRepository.extractMacroTokenBeforeCursor(""))
    }

    @Test
    fun resolveMacrosSubstitutesDateTimeDayAndClipboard() {
        val prevTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(2027, Calendar.JANUARY, 15, 9, 5, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val output = TextShortcutsRepository.resolveMacros(
                template = "{{day}} | {{date}} | {{time}} | {{datetime}} | {{clipboard}}",
                clipboardText = "https://example.org",
                nowMillis = cal.timeInMillis,
                locale = Locale.US,
            )
            assertEquals("Friday | 2027-01-15 | 09:05 | 2027-01-15 09:05 | https://example.org", output)
        } finally {
            TimeZone.setDefault(prevTz)
        }
    }

    @Test
    fun resolveMacrosReplacesClipboardWithEmptyWhenBlocked() {
        val resolved = TextShortcutsRepository.resolveMacros(
            template = "Link: {{clipboard}}",
            clipboardText = "",
        )
        assertEquals("Link: ", resolved)
        assertTrue(TextShortcutsRepository.hasDynamicVariables("Date: {{DATE}}"))
        assertFalse(TextShortcutsRepository.hasDynamicVariables("Plain static text"))
    }

    @Test
    fun matchExpansionPreservesCaseForMultilineEmailsUrlsAndTemplates() {
        val sig = TextShortcutsRepository.matchExpansion("/SIG", macros)
        assertNotNull(sig)
        assertEquals("Best regards,\nAlex\n{{date}}", sig?.expansion)
        assertFalse(sig!!.appendSpace)

        val mail = TextShortcutsRepository.matchExpansion(";MAIL", macros)
        assertEquals("alex@example.com", mail?.expansion)

        val url = TextShortcutsRepository.matchExpansion("/URL", macros)
        assertEquals("https://KeyScribe.Example/Docs", url?.expansion)

        val plainUpper = TextShortcutsRepository.matchExpansion("OMW", macros)
        assertEquals("ON MY WAY!", plainUpper?.expansion)

        assertNull(TextShortcutsRepository.matchExpansion("/off", macros))
    }

    @Test
    fun prefixMatchesSupportsSinglePrefixSymbolAndSortsByUsage() {
        val hits = TextShortcutsRepository.prefixMatches("/", macros, limit = 5)
        assertEquals("/sig", hits.first().trigger)
        assertTrue(hits.any { it.trigger == "/meet" })
        assertFalse(hits.any { it.trigger == "/off" })
    }

    @Test
    fun suggestSurfacesPrefixMacrosBeforeWords() {
        val exact = TextPredictionEngine.suggest(
            currentWord = "sig",
            previousWord = "",
            shortcuts = macros,
            rawTokenBeforeCursor = "/sig",
        )
        assertTrue(exact.isNotEmpty())
        assertEquals(SuggestionKind.SHORTCUT, exact.first().kind)
        assertEquals("/sig", exact.first().badge)
        assertEquals(4, exact.first().replaceLength)

        val partial = TextPredictionEngine.suggest(
            currentWord = "",
            previousWord = "",
            shortcuts = macros,
            rawTokenBeforeCursor = "/",
            maxResults = 3,
        )
        assertTrue(partial.isNotEmpty())
        assertEquals("/sig", partial.first().badge)
    }

    @Test
    fun storageJsonDecodesLegacyEntriesAndRoundTripsNewMetadata() {
        val legacyJson = """[{"t":"omw","e":"On my way!","on":true},{"t":"off","e":"No","on":false}]"""
        val legacyDecoded = TextShortcutsRepository.decodeFromStorage(legacyJson)
        assertEquals(2, legacyDecoded.size)
        assertEquals(MacroCategories.GENERAL, legacyDecoded[0].category)
        assertEquals(0, legacyDecoded[0].usageCount)
        assertEquals(0L, legacyDecoded[0].lastUsedAt)
        assertTrue(legacyDecoded[0].appendSpace)
        assertFalse(legacyDecoded[1].enabled)

        val encoded = TextShortcutsRepository.encodeForStorage(macros)
        val roundTripped = TextShortcutsRepository.decodeFromStorage(encoded)
        val sig = roundTripped.first { it.trigger == "/sig" }
        assertEquals(MacroCategories.WORK, sig.category)
        assertEquals(5, sig.usageCount)
        assertFalse(sig.appendSpace)
        assertEquals("Best regards,\nAlex\n{{date}}", sig.expansion)
    }
}
