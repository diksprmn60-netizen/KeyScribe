package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardStripOrderTest {
    @Test
    fun defaultOrderMatchesPredictionPrompterToolbarKeyboard() {
        assertEquals(
            listOf(
                KeyboardStrip.PREDICTION,
                KeyboardStrip.PROMPTER,
                KeyboardStrip.TOOLBAR,
                KeyboardStrip.KEYBOARD,
            ),
            KeyboardStripOrder.DEFAULT,
        )
    }

    @Test
    fun decodesEmptyOrCorruptValueToDefaultOrder() {
        assertEquals(KeyboardStripOrder.DEFAULT, KeyboardStripOrder.decode(null))
        assertEquals(KeyboardStripOrder.DEFAULT, KeyboardStripOrder.decode("UNKNOWN,INVALID"))
    }

    @Test
    fun migratesLegacyDefaultOnlyOnceWithoutOverwritingCustomOrder() {
        val legacyEncoded = KeyboardStripOrder.encode(KeyboardStripOrder.LEGACY_DEFAULT)
        assertEquals(
            KeyboardStripOrder.DEFAULT,
            KeyboardStripOrder.decodeWithMigration(legacyEncoded, migratedToV2 = false),
        )
        assertEquals(
            KeyboardStripOrder.LEGACY_DEFAULT,
            KeyboardStripOrder.decodeWithMigration(legacyEncoded, migratedToV2 = true),
        )
        val custom = listOf(
            KeyboardStrip.TOOLBAR,
            KeyboardStrip.KEYBOARD,
            KeyboardStrip.PROMPTER,
            KeyboardStrip.PREDICTION,
        )
        assertEquals(
            custom,
            KeyboardStripOrder.decodeWithMigration(KeyboardStripOrder.encode(custom), migratedToV2 = false),
        )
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
                KeyboardStrip.TOOLBAR,
                KeyboardStrip.PREDICTION,
                KeyboardStrip.KEYBOARD,
            ),
            swapped,
        )
        val movedUp = KeyboardStripOrder.moveBy(KeyboardStripOrder.DEFAULT, KeyboardStrip.TOOLBAR, -1)
        assertEquals(
            listOf(
                KeyboardStrip.PREDICTION,
                KeyboardStrip.TOOLBAR,
                KeyboardStrip.PROMPTER,
                KeyboardStrip.KEYBOARD,
            ),
            movedUp,
        )
        assertEquals(
            KeyboardStripOrder.DEFAULT,
            KeyboardStripOrder.moveBy(KeyboardStripOrder.DEFAULT, KeyboardStrip.PREDICTION, -1),
        )
    }
}
