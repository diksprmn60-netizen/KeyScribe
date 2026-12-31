package com.example.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardPrompterHelperTest {

    @Test
    fun previewText_flattensWhitespaceAndTruncatesLongClips() {
        val multiline = ClipboardSnapshot(
            text = "Hello\n   world\tfrom   KeyScribe",
            signature = "1:100",
        )
        assertEquals("Hello world from KeyScribe", ClipboardPrompterHelper.previewText(multiline))

        val longText = "a".repeat(80)
        val preview = ClipboardPrompterHelper.previewText(
            ClipboardSnapshot(text = longText, signature = "2:200"),
            maxChars = 20,
        )
        assertTrue(preview.length <= 20)
        assertTrue(preview.endsWith("…"))
    }

    @Test
    fun previewText_masksSensitiveClips() {
        val sensitive = ClipboardSnapshot(
            text = "super-secret-value-1234",
            signature = "3:300",
            isSensitive = true,
        )
        assertEquals("Sensitive clip · tap to paste", ClipboardPrompterHelper.previewText(sensitive))
    }

    @Test
    fun shouldShow_hidesOnPasswordEmptyOrAfterPasteAndReappearsOnNewCopy() {
        val clip1 = ClipboardSnapshot(
            text = "Meet at 5pm",
            signature = ClipboardPrompterHelper.buildSignature("Meet at 5pm", 1000L),
        )
        // Fresh copy shows
        assertTrue(ClipboardPrompterHelper.shouldShow(clip1, dismissedSignature = null, isPasswordField = false))
        // Password field suppresses prompter
        assertFalse(ClipboardPrompterHelper.shouldShow(clip1, dismissedSignature = null, isPasswordField = true))
        // After pasting or dismissing, exact same clip stays hidden
        assertFalse(ClipboardPrompterHelper.shouldShow(clip1, dismissedSignature = clip1.signature, isPasswordField = false))
        // Copying the same text again later with a new timestamp shows the prompter again
        val clip2 = ClipboardSnapshot(
            text = "Meet at 5pm",
            signature = ClipboardPrompterHelper.buildSignature("Meet at 5pm", 2000L),
        )
        assertTrue(ClipboardPrompterHelper.shouldShow(clip2, dismissedSignature = clip1.signature, isPasswordField = false))
        // Empty clip never shows
        assertFalse(
            ClipboardPrompterHelper.shouldShow(
                ClipboardSnapshot(text = "   ", signature = "4:400"),
                dismissedSignature = null,
                isPasswordField = false,
            )
        )
    }
}
