package com.example.ime

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.data.KeyboardSettings
import kotlin.math.roundToInt

/**
 * Preset haptic feel curves across all KeyScribe keyboard, trackpad, and expression surfaces.
 */
enum class HapticPreset(
    val label: String,
    val letters: Int,
    val actions: Int,
    val backspace: Int,
    val space: Int,
    val trackpad: Int,
    val expressions: Int,
) {
    OFF("Off", 0, 0, 0, 0, 0, 0),
    LIGHT("Light", 25, 38, 42, 32, 20, 30),
    MEDIUM("Medium", 45, 65, 70, 55, 35, 50),
    STRONG("Strong", 80, 95, 100, 88, 65, 82),
    CUSTOM("Custom", 45, 65, 70, 55, 35, 50);

    companion object {
        val selectablePresets: List<HapticPreset> = listOf(OFF, LIGHT, MEDIUM, STRONG, CUSTOM)

        fun infer(
            letters: Int,
            actions: Int,
            backspace: Int,
            space: Int,
            trackpad: Int,
            expressions: Int,
        ): HapticPreset {
            return listOf(OFF, LIGHT, MEDIUM, STRONG).firstOrNull { preset ->
                preset.letters == letters &&
                    preset.actions == actions &&
                    preset.backspace == backspace &&
                    preset.space == space &&
                    preset.trackpad == trackpad &&
                    preset.expressions == expressions
            } ?: CUSTOM
        }
    }
}

/**
 * Distinct tactile categories for key presses, repeat actions, trackpad ticks, and expressions.
 */
enum class KeyHapticCategory(val label: String) {
    LETTERS("Letters"),
    ACTIONS("Actions"),
    BACKSPACE("Backspace"),
    SPACE("Space"),
    BACKSPACE_REPEAT("Backspace Repeat"),
    TRACKPAD_TICK("Trackpad Tick"),
    TRACKPAD_CLICK("Trackpad Click"),
    LONG_PRESS("Long Press"),
    EXPRESSION("Expressions");

    companion object {
        val sliderCategories: List<KeyHapticCategory> = listOf(
            LETTERS,
            ACTIONS,
            BACKSPACE,
            SPACE,
            TRACKPAD_TICK,
            EXPRESSION,
        )
    }
}

data class HapticPulseSpec(
    val durationMs: Long,
    val amplitude: Int,
)

/**
 * Maps a category + 0..100 user intensity percentage into a concrete pulse duration & amplitude.
 * Pure function so it can be unit-tested cleanly without physical vibration hardware.
 */
fun computeHapticPulse(
    category: KeyHapticCategory,
    intensityPercent: Int,
    hasAmplitudeControl: Boolean,
): HapticPulseSpec? {
    val pct = intensityPercent.coerceIn(0, 100)
    if (pct == 0) return null

    val (minMs, maxMs, ampScale) = when (category) {
        KeyHapticCategory.LETTERS -> Triple(6L, 18L, 1.0f)
        KeyHapticCategory.ACTIONS -> Triple(9L, 22L, 1.0f)
        KeyHapticCategory.BACKSPACE -> Triple(10L, 24L, 1.0f)
        KeyHapticCategory.BACKSPACE_REPEAT -> Triple(5L, 12L, 0.55f)
        KeyHapticCategory.SPACE -> Triple(8L, 20L, 1.0f)
        KeyHapticCategory.TRACKPAD_TICK -> Triple(4L, 10L, 0.85f)
        KeyHapticCategory.TRACKPAD_CLICK -> Triple(8L, 18L, 1.0f)
        KeyHapticCategory.LONG_PRESS -> Triple(16L, 34L, 1.0f)
        KeyHapticCategory.EXPRESSION -> Triple(7L, 18L, 1.0f)
    }

    val fraction = pct / 100f
    val durationMs = (minMs + (maxMs - minMs) * fraction).roundToInt().toLong().coerceAtLeast(1L)
    val amplitude = if (hasAmplitudeControl) {
        (fraction * ampScale * 255f).roundToInt().coerceIn(1, 255)
    } else {
        VibrationEffect.DEFAULT_AMPLITUDE
    }
    return HapticPulseSpec(durationMs = durationMs, amplitude = amplitude)
}

fun KeyboardSettings.hapticIntensityFor(category: KeyHapticCategory): Int = when (category) {
    KeyHapticCategory.LETTERS -> hapticLettersIntensity
    KeyHapticCategory.ACTIONS -> hapticActionsIntensity
    KeyHapticCategory.BACKSPACE,
    KeyHapticCategory.BACKSPACE_REPEAT,
    -> hapticBackspaceIntensity
    KeyHapticCategory.SPACE -> hapticSpaceIntensity
    KeyHapticCategory.TRACKPAD_TICK,
    KeyHapticCategory.TRACKPAD_CLICK,
    -> hapticTrackpadIntensity
    KeyHapticCategory.LONG_PRESS -> maxOf(hapticActionsIntensity, hapticSpaceIntensity)
    KeyHapticCategory.EXPRESSION -> hapticExpressionsIntensity
}

/**
 * Centralized tactile engine backed by Android VibratorManager / Vibrator and VibrationEffect.
 * Respects system touch-haptic toggle and Silent ringer mode when enabled by the user,
 * and gracefully falls back to duration-scaled pulses on devices without amplitude control.
 */
class KeyboardHapticController(private val context: Context) {

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    val hasVibrator: Boolean
        get() = vibrator?.hasVibrator() == true

    val hasAmplitudeControl: Boolean
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { vibrator?.hasAmplitudeControl() == true }.getOrDefault(false)
        } else {
            false
        }

    private var lastTrackpadTickMs: Long = 0L
    private var lastRepeatTickMs: Long = 0L

    fun isSystemAllowed(): Boolean {
        val systemHapticsOn = runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1,
            ) != 0
        }.getOrDefault(true)
        if (!systemHapticsOn) return false

        val ringerMode = runCatching {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audio?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        }.getOrDefault(AudioManager.RINGER_MODE_NORMAL)

        return ringerMode != AudioManager.RINGER_MODE_SILENT
    }

    fun perform(
        category: KeyHapticCategory,
        settings: KeyboardSettings,
    ) {
        if (!settings.hapticsEnabled) return
        val intensity = settings.hapticIntensityFor(category)
        if (intensity <= 0) return
        if (settings.hapticsRespectSystem && !isSystemAllowed()) return

        val now = SystemClock.elapsedRealtime()
        when (category) {
            KeyHapticCategory.TRACKPAD_TICK -> {
                if (now - lastTrackpadTickMs < TRACKPAD_COOLDOWN_MS) return
                lastTrackpadTickMs = now
            }
            KeyHapticCategory.BACKSPACE_REPEAT -> {
                if (now - lastRepeatTickMs < REPEAT_COOLDOWN_MS) return
                lastRepeatTickMs = now
            }
            else -> Unit
        }

        dispatch(category, intensity)
    }

    fun preview(
        category: KeyHapticCategory,
        intensityPercent: Int,
        respectSystem: Boolean,
    ) {
        if (intensityPercent <= 0) return
        if (respectSystem && !isSystemAllowed()) return
        dispatch(category, intensityPercent)
    }

    private fun dispatch(category: KeyHapticCategory, intensityPercent: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val spec = computeHapticPulse(
            category = category,
            intensityPercent = intensityPercent,
            hasAmplitudeControl = hasAmplitudeControl,
        ) ?: return

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = VibrationEffect.createOneShot(spec.durationMs, spec.amplitude)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_TOUCH)
                        .build()
                    v.vibrate(effect, attrs)
                } else {
                    @Suppress("DEPRECATION")
                    val audioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    @Suppress("DEPRECATION")
                    v.vibrate(effect, audioAttrs)
                }
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(spec.durationMs)
            }
        }
    }

    companion object {
        private const val TRACKPAD_COOLDOWN_MS = 28L
        private const val REPEAT_COOLDOWN_MS = 40L
    }
}

@Composable
fun rememberKeyboardHapticController(): KeyboardHapticController {
    val context = LocalContext.current
    return remember(context.applicationContext) {
        KeyboardHapticController(context.applicationContext)
    }
}
