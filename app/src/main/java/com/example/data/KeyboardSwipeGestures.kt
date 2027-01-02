package com.example.data

import kotlin.math.abs

enum class SwipeGestureDirection(val label: String) {
    LEFT("Swipe Left"),
    RIGHT("Swipe Right"),
    UP("Swipe Up"),
    DOWN("Swipe Down"),
}

enum class SwipeGestureAction(
    val label: String,
    val description: String,
) {
    NONE("Off", "Do nothing for this swipe direction"),
    DELETE_WORD("Delete last word", "Deletes the whole word before the cursor"),
    CLEAR_LINE("Clear current line", "Clears text back to the start of the line"),
    MINIMIZE_ISLAND("Minimize to Dynamic Island", "Collapses keyboard into the top notch overlay"),
    COMPACT_BAR("Compact Live Bar", "Shrinks keyboard to the slim quick-action bar"),
    CURSOR_WORD_LEFT("Jump cursor left", "Moves cursor 5 characters to the left"),
    CURSOR_WORD_RIGHT("Jump cursor right", "Moves cursor 5 characters to the right"),
    QUICK_PASTE("Quick paste clipboard", "Pastes your latest copied text immediately"),
    UNDO("Undo last edit", "Sends Undo to the active text field"),
    TOGGLE_CAPS("Toggle Caps / Shift", "Cycles Shift / Caps Lock on the keys"),
    OPEN_VOICE("Open Voice Dictation", "Jumps straight to voice speech recognition"),
    OPEN_MATH("Open Math Solver", "Jumps straight to the Math Solver canvas"),
    OPEN_SCAN("Open Smart Scanner", "Launches QR, Photo, Barcode & PDF scanner"),
    OPEN_HISTORY("Open Clipboard Vault", "Opens saved clips, notes & media"),
    TOGGLE_ONE_HAND("Cycle One-Handed Mode", "Cycles Full, Left Hand, and Right Hand width"),
}

enum class SwipeGestureSensitivity(
    val label: String,
    val triggerDistanceDp: Float,
) {
    PRECISE("Long", 88f),
    BALANCED("Medium", 64f),
    RESPONSIVE("Short", 44f),
}

object SwipeGestureDetectorLogic {
    /**
     * Resolves whether a single-finger drag delta (dx, dy) in pixels qualifies as a directional
     * swipe given [triggerDistancePx]. Returns null while still ambiguous or below threshold.
     */
    fun resolveDirection(
        dx: Float,
        dy: Float,
        triggerDistancePx: Float,
        axisDominanceRatio: Float = 1.25f,
    ): SwipeGestureDirection? {
        val absX = abs(dx)
        val absY = abs(dy)
        if (absX >= triggerDistancePx && absX >= absY * axisDominanceRatio) {
            return if (dx < 0f) SwipeGestureDirection.LEFT else SwipeGestureDirection.RIGHT
        }
        if (absY >= triggerDistancePx && absY >= absX * axisDominanceRatio) {
            return if (dy < 0f) SwipeGestureDirection.UP else SwipeGestureDirection.DOWN
        }
        return null
    }
}
