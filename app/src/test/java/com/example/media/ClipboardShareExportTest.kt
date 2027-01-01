package com.example.media

import com.example.data.ClipboardItemEntity
import com.example.data.ClipboardItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardShareExportTest {
    @Test
    fun singleTextClipSharesItsOriginalBody() {
        val item = ClipboardItemEntity(
            itemType = ClipboardItemType.TEXT.name,
            title = "A note",
            textContent = "Keep this paragraph.",
        )

        assertEquals("Keep this paragraph.", buildClipboardShareText(listOf(item)))
    }

    @Test
    fun multipleTextAndMediaClipsKeepTitlesAndContentInExportSummary() {
        val text = ClipboardItemEntity(
            itemType = ClipboardItemType.TEXT.name,
            title = "Meeting",
            textContent = "Bring the notes.",
        )
        val image = ClipboardItemEntity(
            itemType = ClipboardItemType.IMAGE.name,
            title = "Board photo",
            mimeType = "image/jpeg",
            sizeBytes = 2048,
        )

        val body = buildClipboardShareText(listOf(text, image))

        assertTrue(body.contains("Meeting\nBring the notes."))
        assertTrue(body.contains("Board photo\n[Image attachment · image/jpeg · 2048 bytes]"))
    }
}
