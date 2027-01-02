package com.example.ime

import com.example.data.ClipboardItemEntity
import com.example.data.ClipboardItemType
import com.example.text.TextShortcut
import org.junit.Assert.assertEquals
import org.junit.Test

class ClipboardDrawerFilterTest {

    private val sampleClips = listOf(
        ClipboardItemEntity(
            id = 1,
            itemType = ClipboardItemType.TEXT.name,
            title = "Home Address",
            textContent = "Jl. Sudirman No. 42, Jakarta",
            isPinned = true,
        ),
        ClipboardItemEntity(
            id = 2,
            itemType = ClipboardItemType.TEXT.name,
            title = "Email Signature",
            textContent = "Best regards, KeyScribe User",
            isPinned = true,
        ),
        ClipboardItemEntity(
            id = 3,
            itemType = ClipboardItemType.TEXT.name,
            title = "Copied Link",
            textContent = "https://example.com/docs",
            isPinned = false,
        ),
        ClipboardItemEntity(
            id = 4,
            itemType = ClipboardItemType.IMAGE.name,
            title = "Screenshot",
            textContent = "",
            isPinned = true,
        ),
    )

    private val sampleTemplates = listOf(
        TextShortcut(trigger = "/hi", expansion = "Halo! Ada yang bisa dibantu?", category = "Replies"),
        TextShortcut(trigger = "/sig", expansion = "Salam hangat,\nTim KeyScribe", category = "Signature"),
    )

    @Test
    fun filtersPinnedAndRecentTextClipsSeparately() {
        val pinned = ClipboardDrawerFilter.filterClips(sampleClips, pinnedOnly = true, query = "")
        val recent = ClipboardDrawerFilter.filterClips(sampleClips, pinnedOnly = false, query = "")

        assertEquals(listOf(1L, 2L), pinned.map { it.id })
        assertEquals(listOf(3L), recent.map { it.id })
    }

    @Test
    fun searchQueryMatchesTitleContentAndTemplates() {
        val pinnedMatch = ClipboardDrawerFilter.filterClips(sampleClips, pinnedOnly = true, query = "jakarta")
        assertEquals(listOf(1L), pinnedMatch.map { it.id })

        val templateMatch = ClipboardDrawerFilter.filterTemplates(sampleTemplates, query = "salam")
        assertEquals(listOf("/sig"), templateMatch.map { it.trigger })

        val triggerMatch = ClipboardDrawerFilter.filterTemplates(sampleTemplates, query = "/hi")
        assertEquals(listOf("/hi"), triggerMatch.map { it.trigger })
    }
}
