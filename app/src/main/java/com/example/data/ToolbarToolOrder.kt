package com.example.data

enum class ToolbarTool(val label: String) {
    QWERTY("Typing keyboard"),
    QUICK_PASTE("Quick paste"),
    TRACKPAD("Trackpad"),
    EMOJI("Emoji"),
    HANDWRITING("Handwriting"),
    MATH("Math"),
    VOICE("Voice"),
    SCAN("Scanner"),
    HISTORY("Clipboard history"),
    TRANSLATE("Translate EN↔ID"),
    CAPTURE("Screen capture"),
    COMPACT_BAR("Compact bar"),
    OVERLAY("Floating mini-window"),
    COLLAPSE("Collapse keyboard"),
    AI_BADGE("AI / offline status"),
    SETTINGS("Settings"),
}

enum class ClipboardPrompterPosition(val label: String) {
    BELOW_TOOLBAR("Below toolbar"),
    ABOVE_KEYS("Above key pad"),
}

object ToolbarToolOrder {
    val DEFAULT: List<ToolbarTool> = listOf(
        ToolbarTool.QWERTY,
        ToolbarTool.QUICK_PASTE,
        ToolbarTool.TRACKPAD,
        ToolbarTool.EMOJI,
        ToolbarTool.HANDWRITING,
        ToolbarTool.MATH,
        ToolbarTool.VOICE,
        ToolbarTool.SCAN,
        ToolbarTool.HISTORY,
        ToolbarTool.TRANSLATE,
        ToolbarTool.CAPTURE,
        ToolbarTool.COMPACT_BAR,
        ToolbarTool.OVERLAY,
        ToolbarTool.COLLAPSE,
        ToolbarTool.AI_BADGE,
        ToolbarTool.SETTINGS,
    )

    fun decode(value: String?): List<ToolbarTool> {
        val saved = value.orEmpty()
            .split(',')
            .mapNotNull { name -> ToolbarTool.entries.find { it.name == name } }
            .distinct()
        return saved + DEFAULT.filterNot(saved::contains)
    }

    fun move(order: List<ToolbarTool>, tool: ToolbarTool, delta: Int): List<ToolbarTool> {
        if (delta !in -1..1) return order
        val currentIndex = order.indexOf(tool)
        val targetIndex = currentIndex + delta
        if (currentIndex < 0 || targetIndex !in order.indices) return order
        return order.toMutableList().apply {
            add(targetIndex, removeAt(currentIndex))
        }
    }
}
