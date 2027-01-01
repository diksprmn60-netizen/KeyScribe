package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ime.HapticPreset
import com.example.ime.KeyHapticCategory
import com.example.ui.theme.KeyboardThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class KeyboardLayoutMode(val label: String) {
    STANDARD("Standard"),
    SPLIT("Split"),
    FLOATING("Floating"),
}

enum class KeyboardThemeMode(val label: String) {
    AUTO("System"),
    DARK("Obsidian"),
    LIGHT("Paper"),
}

enum class KeyboardWidthMode(val label: String) {
    FULL("Full"),
    ONE_HAND_LEFT("Left Hand"),
    ONE_HAND_RIGHT("Right Hand"),
}

enum class VoiceEngineMode(val label: String, val subtitle: String) {
    ON_DEVICE_ANDROID(
        "On-Device Speech",
        "Android SpeechRecognizer offline streaming with voice commands"
    ),
    AI_POLISHED_SPEECH(
        "On-Device + AI Polish",
        "Streams locally, then cleans punctuation & grammar when Online AI is enabled"
    ),
}

data class KeyboardSettings(
    val layoutMode: KeyboardLayoutMode = KeyboardLayoutMode.STANDARD,
    val themeMode: KeyboardThemeMode = KeyboardThemeMode.DARK,
    val themePreset: KeyboardThemePreset = KeyboardThemePreset.OBSIDIAN,
    val stylePreset: KeyboardStylePreset = KeyboardStylePreset.KEYSCRIBE,
    val keyboardWidthMode: KeyboardWidthMode = KeyboardWidthMode.FULL,
    val keyboardWidthPercent: Int = 100,
    val keyHeightDp: Int = 48,
    val keyFontSizeSp: Int = 18,
    val keyGapDp: Int = 4,
    val keyRowGapDp: Int = 5,
    val keyCornerRadiusDp: Int = 10,
    val toolbarHeightDp: Int = 48,
    val toolbarIconSizeDp: Int = 18,
    val predictionBarHeightDp: Int = 36,
    val bottomRowScalePercent: Int = 100,
    val keyFontBold: Boolean = false,
    val bottomExtraGapDp: Int = 0,
    val landscapeAutoAdjust: Boolean = true,
    val showPredictionBar: Boolean = true,
    val autoExpandShortcuts: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val hapticPreset: HapticPreset = HapticPreset.MEDIUM,
    val hapticsRespectSystem: Boolean = true,
    val hapticLettersIntensity: Int = HapticPreset.MEDIUM.letters,
    val hapticActionsIntensity: Int = HapticPreset.MEDIUM.actions,
    val hapticBackspaceIntensity: Int = HapticPreset.MEDIUM.backspace,
    val hapticSpaceIntensity: Int = HapticPreset.MEDIUM.space,
    val hapticTrackpadIntensity: Int = HapticPreset.MEDIUM.trackpad,
    val hapticExpressionsIntensity: Int = HapticPreset.MEDIUM.expressions,
    val showNumberRow: Boolean = true,
    val autoSwitchStylus: Boolean = true,
    val trackpadSensitivity: Float = 1.0f,
    val showMousePointer: Boolean = true,
    val voiceEngineMode: VoiceEngineMode = VoiceEngineMode.ON_DEVICE_ANDROID,
    val handwritingLanguageTag: String = "id",
    val selectedVoiceLanguages: Set<String> = setOf("en-US"),
    val activeVoiceLanguageTag: String = "en-US",
    val incognitoMode: Boolean = false,
    val onlineAiEnabled: Boolean = false, // Offline-first by default; Online AI strictly optional!
    val autoCheckUpdates: Boolean = true,
    val lastUpdateCheckMs: Long = 0L,
    val updateFeedUrl: String = "",
    val autoCollapseHardware: Boolean = true,
    val autoCollapseUnfocused: Boolean = true,
    val enableSystemOverlay: Boolean = false,
    val enableHardwareShortcuts: Boolean = true,
    val enableAutofillInline: Boolean = true,
    val totalVaultLimitMb: Int = 250,
    val overlayXFraction: Float = 0.92f,
    val overlayYFraction: Float = 0.25f,
    // Full feature visibility customization
    val visibleToolbarModes: Set<String> = DEFAULT_VISIBLE_TOOLBAR_MODES,
    val enabledExpressionTabs: Set<String> = DEFAULT_EXPRESSION_TABS,
    val showEmojiKeyOnQwerty: Boolean = false,
    val showRecentQuickBar: Boolean = true,
    val showToolbarCapture: Boolean = true,
    val showToolbarCompactBar: Boolean = true,
    val showToolbarOverlay: Boolean = true,
    val showToolbarCollapse: Boolean = true,
    val showToolbarAiBadge: Boolean = true,
    val showToolbarSettings: Boolean = true,
    val showToolbarQuickPaste: Boolean = true,
    val showClipboardPrompter: Boolean = true,
    val clipboardPrompterPosition: ClipboardPrompterPosition = ClipboardPrompterPosition.BELOW_TOOLBAR,
    val toolbarToolOrder: List<ToolbarTool> = ToolbarToolOrder.DEFAULT,
    val clipboardHistoryEnabled: Boolean = true,
    val selectedOcrScript: String = "LATIN",
    val encryptScansOnDevice: Boolean = false,
    val autoSaveDownloadsToFolders: Boolean = false,
    val defaultNoteExportFormat: String = "txt",
    val showClipsDownloaderAction: Boolean = true,
    val showClipboardNoteAction: Boolean = true,
    val isLoaded: Boolean = false,
)

val DEFAULT_VISIBLE_TOOLBAR_MODES: Set<String> = setOf(
    "EMOJI",
    "TRACKPAD",
    "HANDWRITING",
    "MATH",
    "VOICE",
    "SCAN",
    "HISTORY",
)

val DEFAULT_EXPRESSION_TABS: Set<String> = setOf(
    "EMOJI",
    "STICKER",
    "EMOTICON",
)

private val Context.keyScribeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "keyscribe_settings"
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val LAYOUT_MODE = stringPreferencesKey("layout_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val STYLE_PRESET = stringPreferencesKey("style_preset")
        val WIDTH_MODE = stringPreferencesKey("keyboard_width_mode")
        val KEYBOARD_WIDTH_PCT = intPreferencesKey("keyboard_width_percent")
        val KEY_HEIGHT_DP = intPreferencesKey("key_height_dp")
        val KEY_FONT_SP = intPreferencesKey("key_font_size_sp")
        val KEY_GAP_DP = intPreferencesKey("key_gap_dp")
        val KEY_ROW_GAP_DP = intPreferencesKey("key_row_gap_dp")
        val KEY_CORNER_DP = intPreferencesKey("key_corner_radius_dp")
        val TOOLBAR_HEIGHT_DP = intPreferencesKey("toolbar_height_dp")
        val TOOLBAR_ICON_DP = intPreferencesKey("toolbar_icon_size_dp")
        val PREDICTION_BAR_HEIGHT_DP = intPreferencesKey("prediction_bar_height_dp")
        val BOTTOM_ROW_SCALE_PCT = intPreferencesKey("bottom_row_scale_pct")
        val KEY_FONT_BOLD = booleanPreferencesKey("key_font_bold")
        val BOTTOM_EXTRA_GAP_DP = intPreferencesKey("bottom_extra_gap_dp")
        val LANDSCAPE_AUTO_ADJUST = booleanPreferencesKey("landscape_auto_adjust")
        val SHOW_PREDICTION_BAR = booleanPreferencesKey("show_prediction_bar")
        val AUTO_EXPAND_SHORTCUTS = booleanPreferencesKey("auto_expand_shortcuts")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val HAPTIC_PRESET = stringPreferencesKey("haptic_preset")
        val HAPTICS_RESPECT_SYSTEM = booleanPreferencesKey("haptics_respect_system")
        val HAPTIC_LETTERS = intPreferencesKey("haptic_letters_intensity")
        val HAPTIC_ACTIONS = intPreferencesKey("haptic_actions_intensity")
        val HAPTIC_BACKSPACE = intPreferencesKey("haptic_backspace_intensity")
        val HAPTIC_SPACE = intPreferencesKey("haptic_space_intensity")
        val HAPTIC_TRACKPAD = intPreferencesKey("haptic_trackpad_intensity")
        val HAPTIC_EXPRESSIONS = intPreferencesKey("haptic_expressions_intensity")
        val NUMBER_ROW = booleanPreferencesKey("show_number_row")
        val AUTO_STYLUS = booleanPreferencesKey("auto_switch_stylus")
        val TRACKPAD_SENSITIVITY = floatPreferencesKey("trackpad_sensitivity")
        val SHOW_MOUSE_POINTER = booleanPreferencesKey("show_mouse_pointer")
        val VOICE_ENGINE = stringPreferencesKey("voice_engine_mode")
        val HANDWRITING_LANG = stringPreferencesKey("handwriting_lang")
        val SELECTED_VOICE_LANGS = stringSetPreferencesKey("selected_voice_languages")
        val ACTIVE_VOICE_LANG = stringPreferencesKey("active_voice_language")
        val INCOGNITO = booleanPreferencesKey("incognito_mode")
        val ONLINE_AI_ENABLED = booleanPreferencesKey("online_ai_enabled")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val UPDATE_FEED_URL = stringPreferencesKey("update_feed_url")
        val AUTO_COLLAPSE_HARDWARE = booleanPreferencesKey("auto_collapse_hardware")
        val AUTO_COLLAPSE_UNFOCUSED = booleanPreferencesKey("auto_collapse_unfocused")
        val ENABLE_SYSTEM_OVERLAY = booleanPreferencesKey("enable_system_overlay")
        val ENABLE_HARDWARE_SHORTCUTS = booleanPreferencesKey("enable_hardware_shortcuts")
        val ENABLE_AUTOFILL_INLINE = booleanPreferencesKey("enable_autofill_inline")
        val TOTAL_VAULT_LIMIT_MB = intPreferencesKey("total_vault_limit_mb")
        val OVERLAY_X_FRAC = floatPreferencesKey("overlay_x_fraction")
        val OVERLAY_Y_FRAC = floatPreferencesKey("overlay_y_fraction")
        val VISIBLE_TOOLBAR_MODES = stringSetPreferencesKey("visible_toolbar_modes")
        val TOOLBAR_TOOL_ORDER = stringPreferencesKey("toolbar_tool_order")
        val ENABLED_EXPRESSION_TABS = stringSetPreferencesKey("enabled_expression_tabs")
        val SHOW_EMOJI_KEY_QWERTY = booleanPreferencesKey("show_emoji_key_qwerty")
        val SHOW_RECENT_QUICK_BAR = booleanPreferencesKey("show_recent_quick_bar")
        val SHOW_TOOLBAR_CAPTURE = booleanPreferencesKey("show_toolbar_capture")
        val SHOW_TOOLBAR_COMPACT = booleanPreferencesKey("show_toolbar_compact_bar")
        val SHOW_TOOLBAR_OVERLAY = booleanPreferencesKey("show_toolbar_overlay")
        val SHOW_TOOLBAR_COLLAPSE = booleanPreferencesKey("show_toolbar_collapse")
        val SHOW_TOOLBAR_AI_BADGE = booleanPreferencesKey("show_toolbar_ai_badge")
        val SHOW_TOOLBAR_SETTINGS = booleanPreferencesKey("show_toolbar_settings")
        val SHOW_TOOLBAR_QUICK_PASTE = booleanPreferencesKey("show_toolbar_quick_paste")
        val SHOW_CLIPBOARD_PROMPTER = booleanPreferencesKey("show_clipboard_prompter")
        val CLIPBOARD_PROMPTER_POSITION = stringPreferencesKey("clipboard_prompter_position")
        val CLIPBOARD_HISTORY_ENABLED = booleanPreferencesKey("clipboard_history_enabled")
        val SELECTED_OCR_SCRIPT = stringPreferencesKey("selected_ocr_script")
        val ENCRYPT_SCANS_ON_DEVICE = booleanPreferencesKey("encrypt_scans_on_device")
        val AUTO_SAVE_DOWNLOADS = booleanPreferencesKey("auto_save_downloads_to_folders")
        val DEFAULT_NOTE_FORMAT = stringPreferencesKey("default_note_export_format")
        val SHOW_CLIPS_DOWNLOADER = booleanPreferencesKey("show_clips_downloader_action")
        val SHOW_CLIPBOARD_NOTE = booleanPreferencesKey("show_clipboard_note_action")
    }

    val settingsFlow: Flow<KeyboardSettings> = context.keyScribeDataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs ->
            val selectedLangs = prefs[Keys.SELECTED_VOICE_LANGS]
                ?.takeIf { it.isNotEmpty() }
                ?: setOf("en-US")
            val activeLang = prefs[Keys.ACTIVE_VOICE_LANG]
                ?.takeIf { it.isNotBlank() && it in selectedLangs }
                ?: selectedLangs.first()

            KeyboardSettings(
                layoutMode = prefs[Keys.LAYOUT_MODE]?.let { name ->
                    KeyboardLayoutMode.entries.find { it.name == name }
                } ?: KeyboardLayoutMode.STANDARD,
                themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                    KeyboardThemeMode.entries.find { it.name == name }
                } ?: KeyboardThemeMode.DARK,
                themePreset = prefs[Keys.THEME_PRESET]?.let { name ->
                    KeyboardThemePreset.entries.find { it.name == name }
                } ?: run {
                    when (prefs[Keys.THEME_MODE]) {
                        KeyboardThemeMode.LIGHT.name -> KeyboardThemePreset.PAPER
                        KeyboardThemeMode.AUTO.name -> KeyboardThemePreset.AUTO
                        else -> KeyboardThemePreset.OBSIDIAN
                    }
                },
                stylePreset = prefs[Keys.STYLE_PRESET]?.let { name ->
                    KeyboardStylePreset.entries.find { it.name == name }
                } ?: KeyboardStylePreset.KEYSCRIBE,
                keyboardWidthMode = prefs[Keys.WIDTH_MODE]?.let { name ->
                    KeyboardWidthMode.entries.find { it.name == name }
                } ?: KeyboardWidthMode.FULL,
                keyboardWidthPercent = (prefs[Keys.KEYBOARD_WIDTH_PCT] ?: 100).coerceIn(80, 100),
                keyHeightDp = (prefs[Keys.KEY_HEIGHT_DP] ?: 48).coerceIn(40, 72),
                keyFontSizeSp = (prefs[Keys.KEY_FONT_SP] ?: 18).coerceIn(13, 26),
                keyGapDp = (prefs[Keys.KEY_GAP_DP] ?: 4).coerceIn(2, 12),
                keyRowGapDp = (prefs[Keys.KEY_ROW_GAP_DP] ?: 5).coerceIn(2, 12),
                keyCornerRadiusDp = (prefs[Keys.KEY_CORNER_DP] ?: 10).coerceIn(4, 16),
                toolbarHeightDp = (prefs[Keys.TOOLBAR_HEIGHT_DP] ?: 48).coerceIn(36, 64),
                toolbarIconSizeDp = (prefs[Keys.TOOLBAR_ICON_DP] ?: 18).coerceIn(14, 26),
                predictionBarHeightDp = (prefs[Keys.PREDICTION_BAR_HEIGHT_DP] ?: 36).coerceIn(28, 48),
                bottomRowScalePercent = (prefs[Keys.BOTTOM_ROW_SCALE_PCT] ?: 100).coerceIn(85, 120),
                keyFontBold = prefs[Keys.KEY_FONT_BOLD] ?: false,
                bottomExtraGapDp = (prefs[Keys.BOTTOM_EXTRA_GAP_DP] ?: 0).coerceIn(0, 32),
                landscapeAutoAdjust = prefs[Keys.LANDSCAPE_AUTO_ADJUST] ?: true,
                showPredictionBar = prefs[Keys.SHOW_PREDICTION_BAR] ?: true,
                autoExpandShortcuts = prefs[Keys.AUTO_EXPAND_SHORTCUTS] ?: true,
                hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
                hapticPreset = prefs[Keys.HAPTIC_PRESET]?.let { name ->
                    HapticPreset.entries.find { it.name == name }
                } ?: HapticPreset.MEDIUM,
                hapticsRespectSystem = prefs[Keys.HAPTICS_RESPECT_SYSTEM] ?: true,
                hapticLettersIntensity = (prefs[Keys.HAPTIC_LETTERS] ?: HapticPreset.MEDIUM.letters).coerceIn(0, 100),
                hapticActionsIntensity = (prefs[Keys.HAPTIC_ACTIONS] ?: HapticPreset.MEDIUM.actions).coerceIn(0, 100),
                hapticBackspaceIntensity = (prefs[Keys.HAPTIC_BACKSPACE] ?: HapticPreset.MEDIUM.backspace).coerceIn(0, 100),
                hapticSpaceIntensity = (prefs[Keys.HAPTIC_SPACE] ?: HapticPreset.MEDIUM.space).coerceIn(0, 100),
                hapticTrackpadIntensity = (prefs[Keys.HAPTIC_TRACKPAD] ?: HapticPreset.MEDIUM.trackpad).coerceIn(0, 100),
                hapticExpressionsIntensity = (prefs[Keys.HAPTIC_EXPRESSIONS] ?: HapticPreset.MEDIUM.expressions).coerceIn(0, 100),
                showNumberRow = prefs[Keys.NUMBER_ROW] ?: true,
                autoSwitchStylus = prefs[Keys.AUTO_STYLUS] ?: true,
                trackpadSensitivity = prefs[Keys.TRACKPAD_SENSITIVITY] ?: 1.0f,
                showMousePointer = prefs[Keys.SHOW_MOUSE_POINTER] ?: true,
                voiceEngineMode = prefs[Keys.VOICE_ENGINE]?.let { name ->
                    VoiceEngineMode.entries.find { it.name == name }
                } ?: VoiceEngineMode.ON_DEVICE_ANDROID,
                handwritingLanguageTag = prefs[Keys.HANDWRITING_LANG] ?: "id",
                selectedVoiceLanguages = selectedLangs,
                activeVoiceLanguageTag = activeLang,
                incognitoMode = prefs[Keys.INCOGNITO] ?: false,
                onlineAiEnabled = prefs[Keys.ONLINE_AI_ENABLED] ?: false,
                autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
                lastUpdateCheckMs = prefs[Keys.LAST_UPDATE_CHECK_MS] ?: 0L,
                updateFeedUrl = prefs[Keys.UPDATE_FEED_URL] ?: "",
                autoCollapseHardware = prefs[Keys.AUTO_COLLAPSE_HARDWARE] ?: true,
                autoCollapseUnfocused = prefs[Keys.AUTO_COLLAPSE_UNFOCUSED] ?: true,
                enableSystemOverlay = prefs[Keys.ENABLE_SYSTEM_OVERLAY] ?: false,
                enableHardwareShortcuts = prefs[Keys.ENABLE_HARDWARE_SHORTCUTS] ?: true,
                enableAutofillInline = prefs[Keys.ENABLE_AUTOFILL_INLINE] ?: true,
                totalVaultLimitMb = (prefs[Keys.TOTAL_VAULT_LIMIT_MB] ?: 250).coerceIn(50, 2000),
                overlayXFraction = (prefs[Keys.OVERLAY_X_FRAC] ?: 0.92f).coerceIn(0f, 1f),
                overlayYFraction = (prefs[Keys.OVERLAY_Y_FRAC] ?: 0.25f).coerceIn(0.05f, 0.9f),
                visibleToolbarModes = prefs[Keys.VISIBLE_TOOLBAR_MODES] ?: DEFAULT_VISIBLE_TOOLBAR_MODES,
                toolbarToolOrder = ToolbarToolOrder.decode(prefs[Keys.TOOLBAR_TOOL_ORDER]),
                enabledExpressionTabs = prefs[Keys.ENABLED_EXPRESSION_TABS]
                    ?.takeIf { it.isNotEmpty() }
                    ?: DEFAULT_EXPRESSION_TABS,
                showEmojiKeyOnQwerty = prefs[Keys.SHOW_EMOJI_KEY_QWERTY] ?: false,
                showRecentQuickBar = prefs[Keys.SHOW_RECENT_QUICK_BAR] ?: true,
                showToolbarCapture = prefs[Keys.SHOW_TOOLBAR_CAPTURE] ?: true,
                showToolbarCompactBar = prefs[Keys.SHOW_TOOLBAR_COMPACT] ?: true,
                showToolbarOverlay = prefs[Keys.SHOW_TOOLBAR_OVERLAY] ?: true,
                showToolbarCollapse = prefs[Keys.SHOW_TOOLBAR_COLLAPSE] ?: true,
                showToolbarAiBadge = prefs[Keys.SHOW_TOOLBAR_AI_BADGE] ?: true,
                showToolbarSettings = prefs[Keys.SHOW_TOOLBAR_SETTINGS] ?: true,
                showToolbarQuickPaste = prefs[Keys.SHOW_TOOLBAR_QUICK_PASTE] ?: true,
                showClipboardPrompter = prefs[Keys.SHOW_CLIPBOARD_PROMPTER] ?: true,
                clipboardPrompterPosition = prefs[Keys.CLIPBOARD_PROMPTER_POSITION]?.let { name ->
                    ClipboardPrompterPosition.entries.find { it.name == name }
                } ?: ClipboardPrompterPosition.BELOW_TOOLBAR,
                clipboardHistoryEnabled = prefs[Keys.CLIPBOARD_HISTORY_ENABLED] ?: true,
                selectedOcrScript = prefs[Keys.SELECTED_OCR_SCRIPT] ?: "LATIN",
                encryptScansOnDevice = prefs[Keys.ENCRYPT_SCANS_ON_DEVICE] ?: false,
                autoSaveDownloadsToFolders = prefs[Keys.AUTO_SAVE_DOWNLOADS] ?: false,
                defaultNoteExportFormat = prefs[Keys.DEFAULT_NOTE_FORMAT] ?: "txt",
                showClipsDownloaderAction = prefs[Keys.SHOW_CLIPS_DOWNLOADER] ?: true,
                showClipboardNoteAction = prefs[Keys.SHOW_CLIPBOARD_NOTE] ?: true,
                isLoaded = true,
            )
        }

    suspend fun setLayoutMode(mode: KeyboardLayoutMode) {
        context.keyScribeDataStore.edit { it[Keys.LAYOUT_MODE] = mode.name }
    }

    suspend fun setThemeMode(mode: KeyboardThemeMode) {
        context.keyScribeDataStore.edit {
            it[Keys.THEME_MODE] = mode.name
            it[Keys.THEME_PRESET] = when (mode) {
                KeyboardThemeMode.AUTO -> KeyboardThemePreset.AUTO.name
                KeyboardThemeMode.LIGHT -> KeyboardThemePreset.PAPER.name
                KeyboardThemeMode.DARK -> KeyboardThemePreset.OBSIDIAN.name
            }
        }
    }

    suspend fun setThemePreset(preset: KeyboardThemePreset) {
        context.keyScribeDataStore.edit {
            it[Keys.THEME_PRESET] = preset.name
            it[Keys.THEME_MODE] = when (preset) {
                KeyboardThemePreset.AUTO -> KeyboardThemeMode.AUTO.name
                KeyboardThemePreset.PAPER -> KeyboardThemeMode.LIGHT.name
                else -> KeyboardThemeMode.DARK.name
            }
        }
    }

    suspend fun setKeyboardWidthMode(mode: KeyboardWidthMode) {
        context.keyScribeDataStore.edit { it[Keys.WIDTH_MODE] = mode.name }
    }

    suspend fun setKeyboardWidthPercent(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.KEYBOARD_WIDTH_PCT] = value.coerceIn(80, 100)
            it[Keys.STYLE_PRESET] = inferStylePreset(it).name
        }
    }

    private fun inferStylePreset(prefs: androidx.datastore.preferences.core.MutablePreferences): KeyboardStylePreset =
        KeyboardStylePreset.infer(
            keyHeightDp = prefs[Keys.KEY_HEIGHT_DP] ?: 48,
            keyFontSizeSp = prefs[Keys.KEY_FONT_SP] ?: 18,
            keyGapDp = prefs[Keys.KEY_GAP_DP] ?: 4,
            keyRowGapDp = prefs[Keys.KEY_ROW_GAP_DP] ?: 5,
            keyCornerRadiusDp = prefs[Keys.KEY_CORNER_DP] ?: 10,
            toolbarHeightDp = prefs[Keys.TOOLBAR_HEIGHT_DP] ?: 48,
            toolbarIconSizeDp = prefs[Keys.TOOLBAR_ICON_DP] ?: 18,
            predictionBarHeightDp = prefs[Keys.PREDICTION_BAR_HEIGHT_DP] ?: 36,
            bottomRowScalePercent = prefs[Keys.BOTTOM_ROW_SCALE_PCT] ?: 100,
            keyboardWidthPercent = prefs[Keys.KEYBOARD_WIDTH_PCT] ?: 100,
        )

    suspend fun applyStylePreset(preset: KeyboardStylePreset) {
        if (preset == KeyboardStylePreset.CUSTOM) return
        context.keyScribeDataStore.edit {
            it[Keys.STYLE_PRESET] = preset.name
            it[Keys.KEYBOARD_WIDTH_PCT] = preset.keyboardWidthPercent
            it[Keys.KEY_HEIGHT_DP] = preset.keyHeightDp
            it[Keys.KEY_FONT_SP] = preset.keyFontSizeSp
            it[Keys.KEY_GAP_DP] = preset.keyGapDp
            it[Keys.KEY_ROW_GAP_DP] = preset.keyRowGapDp
            it[Keys.KEY_CORNER_DP] = preset.keyCornerRadiusDp
            it[Keys.TOOLBAR_HEIGHT_DP] = preset.toolbarHeightDp
            it[Keys.TOOLBAR_ICON_DP] = preset.toolbarIconSizeDp
            it[Keys.PREDICTION_BAR_HEIGHT_DP] = preset.predictionBarHeightDp
            it[Keys.BOTTOM_ROW_SCALE_PCT] = preset.bottomRowScalePercent
            it[Keys.NUMBER_ROW] = preset.showNumberRow
            it[Keys.KEY_FONT_BOLD] = preset.keyFontBold
        }
    }

    suspend fun setKeyHeightDp(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.KEY_HEIGHT_DP] = value.coerceIn(40, 72)
            it[Keys.STYLE_PRESET] = inferStylePreset(it).name
        }
    }

    suspend fun setKeyFontSizeSp(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.KEY_FONT_SP] = value.coerceIn(13, 26)
            it[Keys.STYLE_PRESET] = inferStylePreset(it).name
        }
    }

    suspend fun setKeyGapDp(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.KEY_GAP_DP] = value.coerceIn(2, 12)
            it[Keys.STYLE_PRESET] = inferStylePreset(it).name
        }
    }

    suspend fun setKeyRowGapDp(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.KEY_ROW_GAP_DP] = value.coerceIn(2, 12)
            it[Keys.STYLE_PRESET] = inferStylePreset(it).name
        }
    }

    suspend fun setKeyCornerRadiusDp(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.KEY_CORNER_DP] = value.coerceIn(4, 16)
            it[Keys.STYLE_PRESET] = inferStylePreset(it).name
        }
    }

    suspend fun setToolbarHeightDp(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.TOOLBAR_HEIGHT_DP] = value.coerceIn(36, 64)
            it[Keys.STYLE_PRESET] = inferStylePreset(it).name
        }
    }

    suspend fun setToolbarIconSizeDp(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.TOOLBAR_ICON_DP] = value.coerceIn(14, 26)
            it[Keys.STYLE_PRESET] = inferStylePreset(it).name
        }
    }

    suspend fun setPredictionBarHeightDp(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.PREDICTION_BAR_HEIGHT_DP] = value.coerceIn(28, 48)
            it[Keys.STYLE_PRESET] = inferStylePreset(it).name
        }
    }

    suspend fun setBottomRowScalePercent(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.BOTTOM_ROW_SCALE_PCT] = value.coerceIn(85, 120)
            it[Keys.STYLE_PRESET] = inferStylePreset(it).name
        }
    }

    suspend fun setKeyFontBold(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.KEY_FONT_BOLD] = enabled }
    }

    suspend fun setBottomExtraGapDp(value: Int) {
        context.keyScribeDataStore.edit { it[Keys.BOTTOM_EXTRA_GAP_DP] = value.coerceIn(0, 32) }
    }

    suspend fun setLandscapeAutoAdjust(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.LANDSCAPE_AUTO_ADJUST] = enabled }
    }

    suspend fun setShowPredictionBar(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_PREDICTION_BAR] = enabled }
    }

    suspend fun setAutoExpandShortcuts(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.AUTO_EXPAND_SHORTCUTS] = enabled }
    }

    suspend fun resetKeypadSizeAndLayout() {
        context.keyScribeDataStore.edit {
            val d = KeyboardStylePreset.KEYSCRIBE
            it[Keys.WIDTH_MODE] = KeyboardWidthMode.FULL.name
            it[Keys.STYLE_PRESET] = d.name
            it[Keys.KEYBOARD_WIDTH_PCT] = d.keyboardWidthPercent
            it[Keys.KEY_HEIGHT_DP] = d.keyHeightDp
            it[Keys.KEY_FONT_SP] = d.keyFontSizeSp
            it[Keys.KEY_GAP_DP] = d.keyGapDp
            it[Keys.KEY_ROW_GAP_DP] = d.keyRowGapDp
            it[Keys.KEY_CORNER_DP] = d.keyCornerRadiusDp
            it[Keys.TOOLBAR_HEIGHT_DP] = d.toolbarHeightDp
            it[Keys.TOOLBAR_ICON_DP] = d.toolbarIconSizeDp
            it[Keys.PREDICTION_BAR_HEIGHT_DP] = d.predictionBarHeightDp
            it[Keys.BOTTOM_ROW_SCALE_PCT] = d.bottomRowScalePercent
            it[Keys.KEY_FONT_BOLD] = d.keyFontBold
            it[Keys.NUMBER_ROW] = d.showNumberRow
            it[Keys.BOTTOM_EXTRA_GAP_DP] = 0
            it[Keys.LANDSCAPE_AUTO_ADJUST] = true
        }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.HAPTICS] = enabled }
    }

    suspend fun setHapticsRespectSystem(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.HAPTICS_RESPECT_SYSTEM] = enabled }
    }

    suspend fun applyHapticPreset(preset: HapticPreset) {
        context.keyScribeDataStore.edit { prefs ->
            prefs[Keys.HAPTIC_PRESET] = preset.name
            if (preset != HapticPreset.CUSTOM) {
                prefs[Keys.HAPTIC_LETTERS] = preset.letters
                prefs[Keys.HAPTIC_ACTIONS] = preset.actions
                prefs[Keys.HAPTIC_BACKSPACE] = preset.backspace
                prefs[Keys.HAPTIC_SPACE] = preset.space
                prefs[Keys.HAPTIC_TRACKPAD] = preset.trackpad
                prefs[Keys.HAPTIC_EXPRESSIONS] = preset.expressions
            }
        }
    }

    suspend fun setHapticCategoryIntensity(category: KeyHapticCategory, intensity: Int) {
        val clamped = intensity.coerceIn(0, 100)
        context.keyScribeDataStore.edit { prefs ->
            when (category) {
                KeyHapticCategory.LETTERS -> prefs[Keys.HAPTIC_LETTERS] = clamped
                KeyHapticCategory.ACTIONS,
                KeyHapticCategory.LONG_PRESS,
                -> prefs[Keys.HAPTIC_ACTIONS] = clamped
                KeyHapticCategory.BACKSPACE,
                KeyHapticCategory.BACKSPACE_REPEAT,
                -> prefs[Keys.HAPTIC_BACKSPACE] = clamped
                KeyHapticCategory.SPACE -> prefs[Keys.HAPTIC_SPACE] = clamped
                KeyHapticCategory.TRACKPAD_TICK,
                KeyHapticCategory.TRACKPAD_CLICK,
                -> prefs[Keys.HAPTIC_TRACKPAD] = clamped
                KeyHapticCategory.EXPRESSION -> prefs[Keys.HAPTIC_EXPRESSIONS] = clamped
            }
            val inferred = HapticPreset.infer(
                letters = prefs[Keys.HAPTIC_LETTERS] ?: HapticPreset.MEDIUM.letters,
                actions = prefs[Keys.HAPTIC_ACTIONS] ?: HapticPreset.MEDIUM.actions,
                backspace = prefs[Keys.HAPTIC_BACKSPACE] ?: HapticPreset.MEDIUM.backspace,
                space = prefs[Keys.HAPTIC_SPACE] ?: HapticPreset.MEDIUM.space,
                trackpad = prefs[Keys.HAPTIC_TRACKPAD] ?: HapticPreset.MEDIUM.trackpad,
                expressions = prefs[Keys.HAPTIC_EXPRESSIONS] ?: HapticPreset.MEDIUM.expressions,
            )
            prefs[Keys.HAPTIC_PRESET] = inferred.name
        }
    }

    suspend fun resetHapticsToDefaults() {
        context.keyScribeDataStore.edit { prefs ->
            prefs[Keys.HAPTICS] = true
            prefs[Keys.HAPTICS_RESPECT_SYSTEM] = true
            prefs[Keys.HAPTIC_PRESET] = HapticPreset.MEDIUM.name
            prefs[Keys.HAPTIC_LETTERS] = HapticPreset.MEDIUM.letters
            prefs[Keys.HAPTIC_ACTIONS] = HapticPreset.MEDIUM.actions
            prefs[Keys.HAPTIC_BACKSPACE] = HapticPreset.MEDIUM.backspace
            prefs[Keys.HAPTIC_SPACE] = HapticPreset.MEDIUM.space
            prefs[Keys.HAPTIC_TRACKPAD] = HapticPreset.MEDIUM.trackpad
            prefs[Keys.HAPTIC_EXPRESSIONS] = HapticPreset.MEDIUM.expressions
        }
    }

    suspend fun setShowNumberRow(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.NUMBER_ROW] = enabled }
    }

    suspend fun setAutoSwitchStylus(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.AUTO_STYLUS] = enabled }
    }

    suspend fun setTrackpadSensitivity(value: Float) {
        context.keyScribeDataStore.edit { it[Keys.TRACKPAD_SENSITIVITY] = value.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setShowMousePointer(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_MOUSE_POINTER] = enabled }
    }

    suspend fun setVoiceEngineMode(mode: VoiceEngineMode) {
        context.keyScribeDataStore.edit { it[Keys.VOICE_ENGINE] = mode.name }
    }

    suspend fun setHandwritingLanguage(tag: String) {
        context.keyScribeDataStore.edit { it[Keys.HANDWRITING_LANG] = tag }
    }

    suspend fun setVoiceLanguageSelected(tag: String, selected: Boolean) {
        context.keyScribeDataStore.edit { prefs ->
            val current = prefs[Keys.SELECTED_VOICE_LANGS]?.toMutableSet() ?: mutableSetOf("en-US")
            if (selected) {
                current.add(tag)
            } else if (current.size > 1) {
                current.remove(tag)
            }
            prefs[Keys.SELECTED_VOICE_LANGS] = current
            val active = prefs[Keys.ACTIVE_VOICE_LANG]
            if (active == null || active !in current) {
                prefs[Keys.ACTIVE_VOICE_LANG] = current.first()
            }
        }
    }

    suspend fun setActiveVoiceLanguage(tag: String) {
        context.keyScribeDataStore.edit { prefs ->
            val current = prefs[Keys.SELECTED_VOICE_LANGS]?.toMutableSet() ?: mutableSetOf("en-US")
            current.add(tag)
            prefs[Keys.SELECTED_VOICE_LANGS] = current
            prefs[Keys.ACTIVE_VOICE_LANG] = tag
        }
    }

    suspend fun setIncognitoMode(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.INCOGNITO] = enabled }
    }

    suspend fun setOnlineAiEnabled(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.ONLINE_AI_ENABLED] = enabled }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setLastUpdateCheckMs(ts: Long) {
        context.keyScribeDataStore.edit { it[Keys.LAST_UPDATE_CHECK_MS] = ts }
    }

    suspend fun setUpdateFeedUrl(url: String) {
        context.keyScribeDataStore.edit { it[Keys.UPDATE_FEED_URL] = url.trim() }
    }

    suspend fun setAutoCollapseHardware(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.AUTO_COLLAPSE_HARDWARE] = enabled }
    }

    suspend fun setAutoCollapseUnfocused(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.AUTO_COLLAPSE_UNFOCUSED] = enabled }
    }

    suspend fun setEnableSystemOverlay(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.ENABLE_SYSTEM_OVERLAY] = enabled }
    }

    suspend fun setEnableHardwareShortcuts(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.ENABLE_HARDWARE_SHORTCUTS] = enabled }
    }

    suspend fun setEnableAutofillInline(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.ENABLE_AUTOFILL_INLINE] = enabled }
    }

    suspend fun setTotalVaultLimitMb(limitMb: Int) {
        context.keyScribeDataStore.edit { it[Keys.TOTAL_VAULT_LIMIT_MB] = limitMb.coerceIn(50, 2000) }
    }

    suspend fun setOverlayPosition(xFraction: Float, yFraction: Float) {
        context.keyScribeDataStore.edit {
            it[Keys.OVERLAY_X_FRAC] = xFraction.coerceIn(0f, 1f)
            it[Keys.OVERLAY_Y_FRAC] = yFraction.coerceIn(0.05f, 0.9f)
        }
    }

    suspend fun setToolbarModeVisible(modeKey: String, visible: Boolean) {
        context.keyScribeDataStore.edit { prefs ->
            val current = (prefs[Keys.VISIBLE_TOOLBAR_MODES] ?: DEFAULT_VISIBLE_TOOLBAR_MODES).toMutableSet()
            if (visible) current.add(modeKey) else current.remove(modeKey)
            prefs[Keys.VISIBLE_TOOLBAR_MODES] = current
        }
    }

    suspend fun moveToolbarTool(tool: ToolbarTool, delta: Int) {
        context.keyScribeDataStore.edit { prefs ->
            val current = ToolbarToolOrder.decode(prefs[Keys.TOOLBAR_TOOL_ORDER])
            val reordered = ToolbarToolOrder.move(current, tool, delta)
            prefs[Keys.TOOLBAR_TOOL_ORDER] = reordered.joinToString(",") { it.name }
        }
    }

    suspend fun setExpressionTabEnabled(tabKey: String, enabled: Boolean) {
        context.keyScribeDataStore.edit { prefs ->
            val current = (prefs[Keys.ENABLED_EXPRESSION_TABS] ?: DEFAULT_EXPRESSION_TABS).toMutableSet()
            if (enabled) {
                current.add(tabKey)
            } else if (current.size > 1) {
                current.remove(tabKey)
            }
            prefs[Keys.ENABLED_EXPRESSION_TABS] = current
        }
    }

    suspend fun setShowEmojiKeyOnQwerty(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_EMOJI_KEY_QWERTY] = enabled }
    }

    suspend fun setShowRecentQuickBar(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_RECENT_QUICK_BAR] = enabled }
    }

    suspend fun setShowToolbarCapture(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_TOOLBAR_CAPTURE] = enabled }
    }

    suspend fun setShowToolbarCompactBar(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_TOOLBAR_COMPACT] = enabled }
    }

    suspend fun setShowToolbarOverlay(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_TOOLBAR_OVERLAY] = enabled }
    }

    suspend fun setShowToolbarCollapse(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_TOOLBAR_COLLAPSE] = enabled }
    }

    suspend fun setShowToolbarAiBadge(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_TOOLBAR_AI_BADGE] = enabled }
    }

    suspend fun setShowToolbarSettings(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_TOOLBAR_SETTINGS] = enabled }
    }

    suspend fun setShowToolbarQuickPaste(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_TOOLBAR_QUICK_PASTE] = enabled }
    }

    suspend fun setShowClipboardPrompter(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_CLIPBOARD_PROMPTER] = enabled }
    }

    suspend fun setClipboardPrompterPosition(position: ClipboardPrompterPosition) {
        context.keyScribeDataStore.edit { it[Keys.CLIPBOARD_PROMPTER_POSITION] = position.name }
    }

    suspend fun setClipboardHistoryEnabled(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.CLIPBOARD_HISTORY_ENABLED] = enabled }
    }

    suspend fun setSelectedOcrScript(scriptName: String) {
        context.keyScribeDataStore.edit { it[Keys.SELECTED_OCR_SCRIPT] = scriptName }
    }

    suspend fun setEncryptScansOnDevice(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.ENCRYPT_SCANS_ON_DEVICE] = enabled }
    }

    suspend fun setAutoSaveDownloadsToFolders(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.AUTO_SAVE_DOWNLOADS] = enabled }
    }

    suspend fun setDefaultNoteExportFormat(format: String) {
        val clean = if (format.lowercase() == "md") "md" else "txt"
        context.keyScribeDataStore.edit { it[Keys.DEFAULT_NOTE_FORMAT] = clean }
    }

    suspend fun setShowClipsDownloaderAction(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_CLIPS_DOWNLOADER] = enabled }
    }

    suspend fun setShowClipboardNoteAction(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_CLIPBOARD_NOTE] = enabled }
    }

    suspend fun resetToolbarCustomization() {
        context.keyScribeDataStore.edit {
            it[Keys.VISIBLE_TOOLBAR_MODES] = DEFAULT_VISIBLE_TOOLBAR_MODES
            it[Keys.ENABLED_EXPRESSION_TABS] = DEFAULT_EXPRESSION_TABS
            it[Keys.SHOW_EMOJI_KEY_QWERTY] = false
            it[Keys.SHOW_RECENT_QUICK_BAR] = true
            it[Keys.SHOW_TOOLBAR_CAPTURE] = true
            it[Keys.SHOW_TOOLBAR_COMPACT] = true
            it[Keys.SHOW_TOOLBAR_OVERLAY] = true
            it[Keys.SHOW_TOOLBAR_COLLAPSE] = true
            it[Keys.SHOW_TOOLBAR_AI_BADGE] = true
            it[Keys.SHOW_TOOLBAR_SETTINGS] = true
            it[Keys.SHOW_TOOLBAR_QUICK_PASTE] = true
            it[Keys.SHOW_CLIPBOARD_PROMPTER] = true
            it[Keys.SHOW_CLIPS_DOWNLOADER] = true
            it[Keys.SHOW_CLIPBOARD_NOTE] = true
        }
    }
}
