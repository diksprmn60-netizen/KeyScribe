package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardStripOrderTest {
    @Test
    fun decodesEmptyOrCorruptValueToDefaultOrder() {
        assertEquals(KeyboardStripOrder.DEFAULT, KeyboardStripOrder.decode(null))
        assertEquals(KeyboardStripOrder.DEFAULT, KeyboardStripOrder.decode("UNKNOWN,INVALID"))
    }

    @Test
    fun roundTripsEncodedCustomOrderWithoutDuplicates() {
        val custom = listOf(
            KeyboardStrip.PREDICTION,
            KeyboardStrip.KEYBOARD,
            KeyboardStrip.PROMPTER,
            KeyboardStrip.TOOLBAR,
        )
        val encoded = KeyboardStripOrder.encode(custom)
        assertEquals(custom, KeyboardStripOrder.decode(encoded))
    }

    @Test
    fun backfillsMissingStripsAndRemovesDuplicates() {
        val decoded = KeyboardStripOrder.decode("PROMPTER,PROMPTER,TOOLBAR")
        assertEquals(
            listOf(
                KeyboardStrip.PROMPTER,
                KeyboardStrip.TOOLBAR,
                KeyboardStrip.PREDICTION,
                KeyboardStrip.KEYBOARD,
            ),
            decoded,
        )
    }

    @Test
    fun swapsAndMovesStripsSafely() {
        val swapped = KeyboardStripOrder.swap(KeyboardStripOrder.DEFAULT, 0, 2)
        assertEquals(
            listOf(
                KeyboardStrip.PROMPTER,
                KeyboardStrip.PREDICTION,
                KeyboardStrip.TOOLBAR,
                KeyboardStrip.KEYBOARD,
            ),
            swapped,
        )
        val movedUp = KeyboardStripOrder.moveBy(KeyboardStripOrder.DEFAULT, KeyboardStrip.PREDICTION, -1)
        assertEquals(
            listOf(
                KeyboardStrip.TOOLBAR,
                KeyboardStrip.PREDICTION,
                KeyboardStrip.PROMPTER,
                KeyboardStrip.KEYBOARD,
            ),
            movedUp,
        )
        assertEquals(
            KeyboardStripOrder.DEFAULT,
            KeyboardStripOrder.moveBy(KeyboardStripOrder.DEFAULT, KeyboardStrip.TOOLBAR, -1),
        )
    }
}
