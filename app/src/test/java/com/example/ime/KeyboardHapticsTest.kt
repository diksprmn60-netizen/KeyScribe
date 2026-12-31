package com.example.ime

import android.os.VibrationEffect
import com.example.data.KeyboardSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardHapticsTest {

    @Test
    fun zeroIntensityReturnsNullForEveryCategory() {
        KeyHapticCategory.entries.forEach { category ->
            assertNull(
                "Expected null pulse at 0% for $category",
                computeHapticPulse(category, intensityPercent = 0, hasAmplitudeControl = true),
            )
            assertNull(
                "Expected null pulse at 0% fallback for $category",
                computeHapticPulse(category, intensityPercent = 0, hasAmplitudeControl = false),
            )
        }
    }

    @Test
    fun amplitudeAndDurationIncreaseMonotonicallyWithIntensity() {
        val light = computeHapticPulse(KeyHapticCategory.LETTERS, 25, hasAmplitudeControl = true)!!
        val medium = computeHapticPulse(KeyHapticCategory.LETTERS, 50, hasAmplitudeControl = true)!!
        val strong = computeHapticPulse(KeyHapticCategory.LETTERS, 100, hasAmplitudeControl = true)!!

        assertTrue(light.amplitude < medium.amplitude)
        assertTrue(medium.amplitude < strong.amplitude)
        assertEquals(255, strong.amplitude)
        assertTrue(light.durationMs <= medium.durationMs)
        assertTrue(medium.durationMs <= strong.durationMs)
    }

    @Test
    fun fixedMotorFallbackUsesDefaultAmplitudeAndScalesDuration() {
        val light = computeHapticPulse(KeyHapticCategory.BACKSPACE, 20, hasAmplitudeControl = false)!!
        val strong = computeHapticPulse(KeyHapticCategory.BACKSPACE, 100, hasAmplitudeControl = false)!!

        assertEquals(VibrationEffect.DEFAULT_AMPLITUDE, light.amplitude)
        assertEquals(VibrationEffect.DEFAULT_AMPLITUDE, strong.amplitude)
        assertTrue(light.durationMs < strong.durationMs)
    }

    @Test
    fun backspaceRepeatIsSofterAndShorterThanInitialTap() {
        val initial = computeHapticPulse(KeyHapticCategory.BACKSPACE, 80, hasAmplitudeControl = true)!!
        val repeat = computeHapticPulse(KeyHapticCategory.BACKSPACE_REPEAT, 80, hasAmplitudeControl = true)!!

        assertTrue(repeat.amplitude < initial.amplitude)
        assertTrue(repeat.durationMs < initial.durationMs)
    }

    @Test
    fun presetInferMatchesExactTiersAndReturnsCustomOtherwise() {
        assertEquals(
            HapticPreset.LIGHT,
            HapticPreset.infer(25, 38, 42, 32, 20, 30),
        )
        assertEquals(
            HapticPreset.MEDIUM,
            HapticPreset.infer(45, 65, 70, 55, 35, 50),
        )
        assertEquals(
            HapticPreset.STRONG,
            HapticPreset.infer(80, 95, 100, 88, 65, 82),
        )
        assertEquals(
            HapticPreset.OFF,
            HapticPreset.infer(0, 0, 0, 0, 0, 0),
        )
        assertEquals(
            HapticPreset.CUSTOM,
            HapticPreset.infer(46, 65, 70, 55, 35, 50),
        )
    }

    @Test
    fun intensityForRoutesAllCategoriesToMatchingSettings() {
        val settings = KeyboardSettings(
            hapticLettersIntensity = 20,
            hapticActionsIntensity = 40,
            hapticBackspaceIntensity = 60,
            hapticSpaceIntensity = 50,
            hapticTrackpadIntensity = 30,
            hapticExpressionsIntensity = 70,
        )
        assertEquals(20, settings.hapticIntensityFor(KeyHapticCategory.LETTERS))
        assertEquals(40, settings.hapticIntensityFor(KeyHapticCategory.ACTIONS))
        assertEquals(60, settings.hapticIntensityFor(KeyHapticCategory.BACKSPACE))
        assertEquals(60, settings.hapticIntensityFor(KeyHapticCategory.BACKSPACE_REPEAT))
        assertEquals(50, settings.hapticIntensityFor(KeyHapticCategory.SPACE))
        assertEquals(30, settings.hapticIntensityFor(KeyHapticCategory.TRACKPAD_TICK))
        assertEquals(30, settings.hapticIntensityFor(KeyHapticCategory.TRACKPAD_CLICK))
        assertEquals(50, settings.hapticIntensityFor(KeyHapticCategory.LONG_PRESS))
        assertEquals(70, settings.hapticIntensityFor(KeyHapticCategory.EXPRESSION))
        assertNotNull(computeHapticPulse(KeyHapticCategory.EXPRESSION, 70, true))
    }
}
