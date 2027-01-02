package com.example.data

enum class KeyboardStrip(val label: String, val shortLabel: String) {
    TOOLBAR("Toolbar", "Toolbar"),
    PROMPTER("Clipboard Prompter", "Prompter"),
    PREDICTION("Predictive Input", "Predict"),
    KEYBOARD("Keyboard", "Keys"),
}

object KeyboardStripOrder {
    /**
     * Top-to-bottom stack order matching user request:
     * Predictive Input -> Clipboard Prompter (Paste) -> Toolbar -> Keyboard.
     */
    val DEFAULT: List<KeyboardStrip> = listOf(
        KeyboardStrip.PREDICTION,
        KeyboardStrip.PROMPTER,
        KeyboardStrip.TOOLBAR,
        KeyboardStrip.KEYBOARD,
    )

    val LEGACY_DEFAULT: List<KeyboardStrip> = listOf(
        KeyboardStrip.TOOLBAR,
        KeyboardStrip.PROMPTER,
        KeyboardStrip.PREDICTION,
        KeyboardStrip.KEYBOARD,
    )

    fun decode(value: String?): List<KeyboardStrip> {
        val saved = value.orEmpty()
            .split(',')
            .mapNotNull { name -> KeyboardStrip.entries.find { it.name == name.trim() } }
            .distinct()
        return saved + DEFAULT.filterNot(saved::contains)
    }

    fun decodeWithMigration(value: String?, migratedToV2: Boolean): List<KeyboardStrip> {
        val decoded = decode(value)
        return if (!migratedToV2 && (value.isNullOrBlank() || decoded == LEGACY_DEFAULT)) {
            DEFAULT
        } else {
            decoded
        }
    }

    fun encode(order: List<KeyboardStrip>): String {
        val normalized = (order.distinct() + DEFAULT.filterNot(order::contains))
        return normalized.joinToString(",") { it.name }
    }

    fun swap(order: List<KeyboardStrip>, fromIndex: Int, toIndex: Int): List<KeyboardStrip> {
        if (fromIndex == toIndex) return order
        if (fromIndex !in order.indices || toIndex !in order.indices) return order
        return order.toMutableList().apply {
            val item = removeAt(fromIndex)
            add(toIndex, item)
        }
    }

    fun moveBy(order: List<KeyboardStrip>, strip: KeyboardStrip, delta: Int): List<KeyboardStrip> {
        val from = order.indexOf(strip)
        if (from < 0) return order
        val to = (from + delta).coerceIn(0, order.lastIndex)
        return swap(order, from, to)
    }
}
