package com.example

import com.example.data.ClipboardAutoSavePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardAutoSaveLogicTest {

    @Test
    fun disabledHistorySkipsCopy() {
        val action = ClipboardAutoSavePolicy.decide(
            rawText = "Meeting notes at 3pm",
            historyEnabled = false,
            isSensitive = false,
            existingMatchId = null,
        )
        assertEquals(ClipboardAutoSavePolicy.Action.Skip, action)
    }

    @Test
    fun sensitiveClipIsAlwaysSkipped() {
        val action = ClipboardAutoSavePolicy.decide(
            rawText = "OTP 948201",
            historyEnabled = true,
            isSensitive = true,
            existingMatchId = null,
        )
        assertEquals(ClipboardAutoSavePolicy.Action.Skip, action)
    }

    @Test
    fun blankOrWhitespaceClipIsSkipped() {
        val action = ClipboardAutoSavePolicy.decide(
            rawText = "   \n\t  ",
            historyEnabled = true,
            isSensitive = false,
            existingMatchId = null,
        )
        assertEquals(ClipboardAutoSavePolicy.Action.Skip, action)
    }

    @Test
    fun duplicateClipBumpsExistingTimestamp() {
        val action = ClipboardAutoSavePolicy.decide(
            rawText = "  https://example.com  ",
            historyEnabled = true,
            isSensitive = false,
            existingMatchId = 42L,
        )
        assertEquals(ClipboardAutoSavePolicy.Action.BumpExisting(42L), action)
    }

    @Test
    fun freshClipInsertsTrimmedText() {
        val action = ClipboardAutoSavePolicy.decide(
            rawText = "  Invoice #INV-2026-009  \n",
            historyEnabled = true,
            isSensitive = false,
            existingMatchId = null,
        )
        assertTrue(action is ClipboardAutoSavePolicy.Action.InsertNew)
        assertEquals("Invoice #INV-2026-009", (action as ClipboardAutoSavePolicy.Action.InsertNew).cleanText)
    }
}
