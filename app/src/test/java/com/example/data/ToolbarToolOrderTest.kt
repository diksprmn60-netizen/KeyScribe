package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ToolbarToolOrderTest {
    @Test
    fun decodeRestoresMissingToolsAndDropsUnknownOrDuplicateEntries() {
        assertEquals(
            listOf(ToolbarTool.MATH) + ToolbarToolOrder.DEFAULT.filterNot { it == ToolbarTool.MATH },
            ToolbarToolOrder.decode("MATH,UNKNOWN,MATH"),
        )
    }

    @Test
    fun moveReordersToolsAndKeepsItemsInsideBounds() {
        val moved = ToolbarToolOrder.move(ToolbarToolOrder.DEFAULT, ToolbarTool.EMOJI, -1)
        assertEquals(ToolbarTool.EMOJI, moved[2])
        assertEquals(ToolbarTool.QUICK_PASTE, moved[1])
        assertEquals(ToolbarToolOrder.DEFAULT, ToolbarToolOrder.move(ToolbarToolOrder.DEFAULT, ToolbarTool.QWERTY, -1))
    }
}
