package com.example.ime

import org.junit.Assert.assertEquals
import org.junit.Test

class T9MultiTapTest {

    @Test
    fun gridRows_matchesClassicTwelveKeyPhonePad() {
        assertEquals(4, T9MultiTap.GRID_ROWS.size)
        assertEquals(listOf("1", "2", "3"), T9MultiTap.GRID_ROWS[0].map { it.primary })
        assertEquals(listOf("4", "5", "6"), T9MultiTap.GRID_ROWS[1].map { it.primary })
        assertEquals(listOf("7", "8", "9"), T9MultiTap.GRID_ROWS[2].map { it.primary })
        assertEquals(listOf("*", "0", "#"), T9MultiTap.GRID_ROWS[3].map { it.primary })
    }

    @Test
    fun resolveChar_cyclesLettersAndWrapsAround() {
        val key2 = T9MultiTap.GRID_ROWS[0][1] // abc2
        assertEquals("a", T9MultiTap.resolveChar(key2, 0, T9InputMode.LOWER))
        assertEquals("b", T9MultiTap.resolveChar(key2, 1, T9InputMode.LOWER))
        assertEquals("c", T9MultiTap.resolveChar(key2, 2, T9InputMode.LOWER))
        assertEquals("2", T9MultiTap.resolveChar(key2, 3, T9InputMode.LOWER))
        assertEquals("a", T9MultiTap.resolveChar(key2, 4, T9InputMode.LOWER))
    }

    @Test
    fun resolveChar_respectsTitleUpperAndNumbersModes() {
        val key7 = T9MultiTap.GRID_ROWS[2][0] // pqrs7
        assertEquals("P", T9MultiTap.resolveChar(key7, 0, T9InputMode.TITLE))
        assertEquals("S", T9MultiTap.resolveChar(key7, 3, T9InputMode.UPPER))
        assertEquals("7", T9MultiTap.resolveChar(key7, 0, T9InputMode.NUMBERS))
        assertEquals("7", T9MultiTap.resolveChar(key7, 2, T9InputMode.NUMBERS))
    }

    @Test
    fun inputMode_cyclesThroughAllFourModes() {
        assertEquals(T9InputMode.LOWER, T9InputMode.TITLE.next())
        assertEquals(T9InputMode.UPPER, T9InputMode.LOWER.next())
        assertEquals(T9InputMode.NUMBERS, T9InputMode.UPPER.next())
        assertEquals(T9InputMode.TITLE, T9InputMode.NUMBERS.next())
    }
}
