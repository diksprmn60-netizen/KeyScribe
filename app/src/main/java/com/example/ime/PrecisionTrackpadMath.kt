package com.example.ime

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class CursorStepUnit(val label: String) {
    CHAR("Char"),
    WORD("Word"),
    LINE("Line"),
}

enum class PrecisionAxisLock {
    NONE,
    HORIZONTAL,
    VERTICAL,
}

data class TrackpadStepResult(
    val dxSteps: Int,
    val dySteps: Int,
    val remainderX: Float,
    val remainderY: Float,
    val axisLock: PrecisionAxisLock,
)

/**
 * Pure-Kotlin precision cursor movement, velocity acceleration, soft axis locking,
 * and word/line text-boundary helpers shared by the in-keyboard Trackpad, QWERTY
 * Spacebar scrub, System IME service, and Playground editor.
 */
object PrecisionTrackpadMath {

    /**
     * Computes a velocity-based acceleration multiplier so slow careful drags remain
     * ultra-precise while quick flicks travel smoothly across long lines/paragraphs.
     */
    fun accelerationFactor(deltaSpeedPx: Float, userSensitivity: Float): Float {
        val base = userSensitivity.coerceIn(0.4f, 2.5f)
        val boost = when {
            deltaSpeedPx < 6f -> 0.78f   // micro-damping for single-char precision
            deltaSpeedPx < 16f -> 1.0f
            deltaSpeedPx < 30f -> 1.38f
            deltaSpeedPx < 50f -> 1.85f
            else -> 2.35f
        }
        return base * boost
    }

    /**
     * Softly locks movement to the dominant axis when a swipe is clearly horizontal or
     * vertical, preventing accidental line jumps while scrubbing inside a single line.
     */
    fun detectAxisLock(
        absTotalX: Float,
        absTotalY: Float,
        currentLock: PrecisionAxisLock = PrecisionAxisLock.NONE,
        dominanceRatio: Float = 2.2f,
        unlockThresholdPx: Float = 28f,
    ): PrecisionAxisLock {
        val maxAbs = max(absTotalX, absTotalY)
        if (maxAbs < 6f) return currentLock
        return when (currentLock) {
            PrecisionAxisLock.HORIZONTAL -> {
                if (absTotalY > unlockThresholdPx && absTotalY > absTotalX * 0.75f) PrecisionAxisLock.NONE
                else PrecisionAxisLock.HORIZONTAL
            }
            PrecisionAxisLock.VERTICAL -> {
                if (absTotalX > unlockThresholdPx && absTotalX > absTotalY * 0.75f) PrecisionAxisLock.NONE
                else PrecisionAxisLock.VERTICAL
            }
            PrecisionAxisLock.NONE -> when {
                absTotalX >= absTotalY * dominanceRatio -> PrecisionAxisLock.HORIZONTAL
                absTotalY >= absTotalX * dominanceRatio -> PrecisionAxisLock.VERTICAL
                else -> PrecisionAxisLock.NONE
            }
        }
    }

    /**
     * Integrates a raw pointer delta into discrete cursor steps with remainder preservation,
     * soft axis locking, and velocity acceleration.
     */
    fun accumulateSteps(
        rawDeltaX: Float,
        rawDeltaY: Float,
        prevAccX: Float,
        prevAccY: Float,
        stepSizeX: Float,
        stepSizeY: Float,
        userSensitivity: Float,
        currentLock: PrecisionAxisLock = PrecisionAxisLock.NONE,
        useAcceleration: Boolean = true,
    ): TrackpadStepResult {
        val safeStepX = stepSizeX.coerceAtLeast(4f)
        val safeStepY = stepSizeY.coerceAtLeast(6f)
        val nextLock = detectAxisLock(abs(rawDeltaX), abs(rawDeltaY), currentLock)
        val filteredX = if (nextLock == PrecisionAxisLock.VERTICAL) 0f else rawDeltaX
        val filteredY = if (nextLock == PrecisionAxisLock.HORIZONTAL) 0f else rawDeltaY

        val speed = abs(filteredX) + abs(filteredY)
        val gain = if (useAcceleration) accelerationFactor(speed, userSensitivity) else userSensitivity.coerceIn(0.4f, 2.5f)
        // `stepSizeX/Y` callers already divide by userSensitivity, so strip base sensitivity when using acceleration.
        val relativeGain = if (useAcceleration) gain / userSensitivity.coerceIn(0.4f, 2.5f) else 1f

        val accX = prevAccX + filteredX * relativeGain
        val accY = prevAccY + filteredY * relativeGain

        val dx = (accX / safeStepX).toInt()
        val dy = (accY / safeStepY).toInt()

        return TrackpadStepResult(
            dxSteps = dx,
            dySteps = dy,
            remainderX = accX - dx * safeStepX,
            remainderY = accY - dy * safeStepY,
            axisLock = nextLock,
        )
    }

    private fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_' || c == '\''

    /**
     * Returns the (start, end) character indices of the word surrounding or immediately
     * adjacent to [cursorIndex]. Returns `cursor to cursor` on blank/empty text.
     */
    fun findWordBounds(text: CharSequence, cursorIndex: Int): Pair<Int, Int> {
        val len = text.length
        if (len == 0) return 0 to 0
        val pos = cursorIndex.coerceIn(0, len)

        var anchor = when {
            pos < len && isWordChar(text[pos]) -> pos
            pos > 0 && isWordChar(text[pos - 1]) -> pos - 1
            else -> return pos to pos
        }
        var start = anchor
        var end = anchor + 1
        while (start > 0 && isWordChar(text[start - 1])) start--
        while (end < len && isWordChar(text[end])) end++
        return start to end
    }

    /**
     * Computes the new cursor index after jumping [directionSteps] words left (`< 0`) or right (`> 0`).
     */
    fun moveByWord(text: CharSequence, cursorIndex: Int, directionSteps: Int): Int {
        val len = text.length
        var pos = cursorIndex.coerceIn(0, len)
        if (directionSteps == 0 || len == 0) return pos
        val steps = abs(directionSteps)
        repeat(steps) {
            pos = if (directionSteps > 0) {
                var i = pos
                while (i < len && !isWordChar(text[i])) i++
                while (i < len && isWordChar(text[i])) i++
                i
            } else {
                var i = pos
                while (i > 0 && !isWordChar(text[i - 1])) i--
                while (i > 0 && isWordChar(text[i - 1])) i--
                i
            }
        }
        return pos.coerceIn(0, len)
    }

    /**
     * Computes the start or end index of the line containing [cursorIndex].
     */
    fun moveToLineBoundary(text: CharSequence, cursorIndex: Int, toEnd: Boolean): Int {
        val len = text.length
        val pos = cursorIndex.coerceIn(0, len)
        if (len == 0) return 0
        return if (!toEnd) {
            var i = pos
            while (i > 0 && text[i - 1] != '\n') i--
            i
        } else {
            var i = pos
            while (i < len && text[i] != '\n') i++
            i
        }
    }

    /**
     * Safely formats a selection length pill string.
     */
    fun selectionCountLabel(start: Int, end: Int): String? {
        val count = abs(max(start, end) - min(start, end))
        if (count <= 0) return null
        return if (count == 1) "1 char selected" else "$count chars selected"
    }
}
