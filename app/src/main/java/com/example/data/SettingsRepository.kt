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
import com.example.ai.GeminiModelPreset
import com.example.ai.GeminiModelRegistry
import com.example.ime.HapticPreset
import com.example.ime.KeyHapticCategory
import com.example.remote.RemoteControllerMode
import com.example.remote.RemoteTargetProfile
import com.example.ui.theme.CustomThemeConfig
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

enum class LandscapeLayoutMode(val label: String) {
    COMPACT_FULL("Full Compact"),
    SPLIT("Split 4-Row"),
    FOLLOW_PORTRAIT("Follow Portrait"),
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
    val landscapeBottomExtraGapDp: Int = 0,
    val keyIconSizeDp: Int = 20,
    val keyboardHorizontalOffsetDp: Int = 0,
    val keyboardVerticalOffsetDp: Int = 0,
    val landscapeAutoAdjust: Boolean = true,
    val landscapeLayoutMode: LandscapeLayoutMode = LandscapeLayoutMode.COMPACT_FULL,
    // Independent saved Landscape layout profile (Portrait uses the base fields above)
    val landscapeKeyHeightDp: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyHeightDp,
    val landscapeKeyboardWidthPercent: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyboardWidthPercent,
    val landscapeToolbarHeightDp: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.toolbarHeightDp,
    val landscapeToolbarIconSizeDp: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.toolbarIconSizeDp,
    val landscapePredictionBarHeightDp: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.predictionBarHeightDp,
    val landscapeKeyGapDp: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyGapDp,
    val landscapeKeyRowGapDp: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyRowGapDp,
    val landscapeKeyCornerRadiusDp: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyCornerRadiusDp,
    val landscapeKeyFontSizeSp: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyFontSizeSp,
    val landscapeKeyIconSizeDp: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyIconSizeDp,
    val landscapeBottomRowScalePercent: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.bottomRowScalePercent,
    val landscapeHorizontalOffsetDp: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.horizontalOffsetDp,
    val landscapeVerticalOffsetDp: Int = OrientationLayoutProfile.DEFAULT_LANDSCAPE.verticalOffsetDp,
    val landscapeShowNumberRow: Boolean = OrientationLayoutProfile.DEFAULT_LANDSCAPE.showNumberRow,
    val landscapeStripOrder: List<KeyboardStrip> = OrientationLayoutProfile.DEFAULT_LANDSCAPE.stripOrder,
    val mathCanvasHeightDp: Int = 180,
    val mathAutoClearOnInsert: Boolean = false,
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
    val selectedVoiceLanguages: Set<String> = setOf("en-US", "id-ID"),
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
    // Reserved for persisting draggable floating-pill coordinates across restarts.
    val overlayXFraction: Float = 0.92f,
    val overlayYFraction: Float = 0.25f,
    // Full feature visibility customization
    val visibleToolbarModes: Set<String> = DEFAULT_VISIBLE_TOOLBAR_MODES,
    val enabledExpressionTabs: Set<String> = DEFAULT_EXPRESSION_TABS,
    val showEmojiKeyOnQwerty: Boolean = false,
    val showRecentQuickBar: Boolean = true,
    val showContextualExpressions: Boolean = true,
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
    val stripOrder: List<KeyboardStrip> = KeyboardStripOrder.DEFAULT,
    val clipboardHistoryEnabled: Boolean = true,
    val selectedOcrScript: String = "LATIN",
    val encryptScansOnDevice: Boolean = false,
    val autoSaveDownloadsToFolders: Boolean = false,
    val defaultNoteExportFormat: String = "txt",
    val showClipsDownloaderAction: Boolean = true,
    val showClipboardNoteAction: Boolean = true,
    val customTheme: CustomThemeConfig = CustomThemeConfig(),
    val savedCustomThemes: List<CustomThemeConfig> = emptyList(),
    val appLanguage: AppLanguage = AppLanguage.ENGLISH,
    val activeLanguages: Set<String> = setOf("en-US", "id-ID"),
    val autocorrectEnabled: Boolean = true,
    val autoApplyAutocorrectOnSpace: Boolean = false,
    val tinyAsrCustomUrl: String = "",
    val preferAiLayoutOnScan: Boolean = false,
    val swipeGesturesEnabled: Boolean = true,
    val backspaceSwipeDeleteWord: Boolean = true,
    val swipeGestureSensitivity: SwipeGestureSensitivity = SwipeGestureSensitivity.BALANCED,
    val swipeLeftAction: SwipeGestureAction = SwipeGestureAction.DELETE_WORD,
    val swipeRightAction: SwipeGestureAction = SwipeGestureAction.NONE,
    val swipeUpAction: SwipeGestureAction = SwipeGestureAction.NONE,
    val swipeDownAction: SwipeGestureAction = SwipeGestureAction.MINIMIZE_ISLAND,
    val remoteProfiles: List<RemoteTargetProfile> = RemoteTargetProfile.DEFAULT_PRESETS,
    val activeRemoteProfileId: String = RemoteTargetProfile.LOCAL_PROFILE_ID,
    val preferredRemoteMode: RemoteControllerMode = RemoteControllerMode.MOUSE,
    val remoteSwapAB: Boolean = false,
    val remoteInvertRightY: Boolean = false,
    val aiModelPresetId: String = GeminiModelPreset.AUTO.id,
    val customAiModelId: String = "",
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
    "TRANSLATE",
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
        val LANDSCAPE_BOTTOM_EXTRA_GAP_DP = intPreferencesKey("landscape_bottom_extra_gap_dp")
        val KEY_ICON_SIZE_DP = intPreferencesKey("key_icon_size_dp")
        val KEYBOARD_OFFSET_X_DP = intPreferencesKey("keyboard_offset_x_dp")
        val KEYBOARD_OFFSET_Y_DP = intPreferencesKey("keyboard_offset_y_dp")
        val STRIP_ORDER = stringPreferencesKey("keyboard_strip_order")
        val STRIP_ORDER_V2_MIGRATED = booleanPreferencesKey("keyboard_strip_order_v2_migrated")
        val LANDSCAPE_AUTO_ADJUST = booleanPreferencesKey("landscape_auto_adjust")
        val LANDSCAPE_LAYOUT_MODE = stringPreferencesKey("landscape_layout_mode")
        val LAND_KEY_HEIGHT_DP = intPreferencesKey("land_key_height_dp")
        val LAND_WIDTH_PCT = intPreferencesKey("land_keyboard_width_percent")
        val LAND_TOOLBAR_HEIGHT_DP = intPreferencesKey("land_toolbar_height_dp")
        val LAND_TOOLBAR_ICON_DP = intPreferencesKey("land_toolbar_icon_size_dp")
        val LAND_PREDICTION_HEIGHT_DP = intPreferencesKey("land_prediction_bar_height_dp")
        val LAND_KEY_GAP_DP = intPreferencesKey("land_key_gap_dp")
        val LAND_KEY_ROW_GAP_DP = intPreferencesKey("land_key_row_gap_dp")
        val LAND_KEY_CORNER_DP = intPreferencesKey("land_key_corner_radius_dp")
        val LAND_KEY_FONT_SP = intPreferencesKey("land_key_font_size_sp")
        val LAND_KEY_ICON_DP = intPreferencesKey("land_key_icon_size_dp")
        val LAND_BOTTOM_ROW_SCALE_PCT = intPreferencesKey("land_bottom_row_scale_pct")
        val LAND_OFFSET_X_DP = intPreferencesKey("land_keyboard_offset_x_dp")
        val LAND_OFFSET_Y_DP = intPreferencesKey("land_keyboard_offset_y_dp")
        val LAND_NUMBER_ROW = booleanPreferencesKey("land_show_number_row")
        val LAND_STRIP_ORDER = stringPreferencesKey("land_keyboard_strip_order")
        val MATH_CANVAS_HEIGHT_DP = intPreferencesKey("math_canvas_height_dp")
        val MATH_AUTO_CLEAR_ON_INSERT = booleanPreferencesKey("math_auto_clear_on_insert")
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
        val SHOW_CONTEXTUAL_EXPRESSIONS = booleanPreferencesKey("show_contextual_expressions")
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
        val CUSTOM_THEME_JSON = stringPreferencesKey("custom_theme_json")
        val SAVED_CUSTOM_THEMES_JSON = stringPreferencesKey("saved_custom_themes_json")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val ACTIVE_LANGUAGES = stringSetPreferencesKey("active_languages")
        val AUTOCORRECT_ENABLED = booleanPreferencesKey("autocorrect_enabled")
        val AUTO_APPLY_AUTOCORRECT_ON_SPACE = booleanPreferencesKey("auto_apply_autocorrect_on_space")
        val TINYASR_CUSTOM_URL = stringPreferencesKey("tinyasr_custom_url")
        val PREFER_AI_LAYOUT_ON_SCAN = booleanPreferencesKey("prefer_ai_layout_on_scan")
        val SWIPE_GESTURES_ENABLED = booleanPreferencesKey("swipe_gestures_enabled")
        val BACKSPACE_SWIPE_DELETE_WORD = booleanPreferencesKey("backspace_swipe_delete_word")
        val SWIPE_GESTURE_SENSITIVITY = stringPreferencesKey("swipe_gesture_sensitivity")
        val SWIPE_LEFT_ACTION = stringPreferencesKey("swipe_left_action")
        val SWIPE_RIGHT_ACTION = stringPreferencesKey("swipe_right_action")
        val SWIPE_UP_ACTION = stringPreferencesKey("swipe_up_action")
        val SWIPE_DOWN_ACTION = stringPreferencesKey("swipe_down_action")
        val REMOTE_PROFILES_JSON = stringPreferencesKey("remote_profiles_json")
        val ACTIVE_REMOTE_PROFILE_ID = stringPreferencesKey("active_remote_profile_id")
        val PREFERRED_REMOTE_MODE = stringPreferencesKey("preferred_remote_mode")
        val REMOTE_SWAP_AB = booleanPreferencesKey("remote_swap_ab")
        val REMOTE_INVERT_RIGHT_Y = booleanPreferencesKey("remote_invert_right_y")
        val AI_MODEL_PRESET_ID = stringPreferencesKey("ai_model_preset_id")
        val CUSTOM_AI_MODEL_ID = stringPreferencesKey("custom_ai_model_id")
    }

    val settingsFlow: Flow<KeyboardSettings> = context.keyScribeDataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs ->
            val selectedLangs = prefs[Keys.SELECTED_VOICE_LANGS]
                ?.takeIf { it.isNotEmpty() }
                ?: setOf("en-US", "id-ID")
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
                keyboardWidthPercent = (prefs[Keys.KEYBOARD_WIDTH_PCT] ?: 100).coerceIn(70, 100),
                keyHeightDp = (prefs[Keys.KEY_HEIGHT_DP] ?: 48).coerceIn(32, 80),
                keyFontSizeSp = (prefs[Keys.KEY_FONT_SP] ?: 18).coerceIn(13, 26),
                keyGapDp = (prefs[Keys.KEY_GAP_DP] ?: 4).coerceIn(2, 12),
                keyRowGapDp = (prefs[Keys.KEY_ROW_GAP_DP] ?: 5).coerceIn(2, 12),
                keyCornerRadiusDp = (prefs[Keys.KEY_CORNER_DP] ?: 10).coerceIn(4, 16),
                toolbarHeightDp = (prefs[Keys.TOOLBAR_HEIGHT_DP] ?: 48).coerceIn(28, 76),
                toolbarIconSizeDp = (prefs[Keys.TOOLBAR_ICON_DP] ?: 18).coerceIn(12, 32),
                predictionBarHeightDp = (prefs[Keys.PREDICTION_BAR_HEIGHT_DP] ?: 36).coerceIn(24, 64),
                bottomRowScalePercent = (prefs[Keys.BOTTOM_ROW_SCALE_PCT] ?: 100).coerceIn(85, 120),
                keyFontBold = prefs[Keys.KEY_FONT_BOLD] ?: false,
                bottomExtraGapDp = (prefs[Keys.BOTTOM_EXTRA_GAP_DP] ?: 0).coerceIn(0, 50),
                landscapeBottomExtraGapDp = (prefs[Keys.LANDSCAPE_BOTTOM_EXTRA_GAP_DP] ?: 0).coerceIn(0, 50),
                keyIconSizeDp = (prefs[Keys.KEY_ICON_SIZE_DP] ?: 20).coerceIn(14, 28),
                keyboardHorizontalOffsetDp = (prefs[Keys.KEYBOARD_OFFSET_X_DP] ?: 0).coerceIn(-48, 48),
                keyboardVerticalOffsetDp = (prefs[Keys.KEYBOARD_OFFSET_Y_DP] ?: 0).coerceIn(0, 40),
                landscapeAutoAdjust = prefs[Keys.LANDSCAPE_AUTO_ADJUST] ?: true,
                landscapeLayoutMode = prefs[Keys.LANDSCAPE_LAYOUT_MODE]?.let { name ->
                    LandscapeLayoutMode.entries.find { it.name == name }
                } ?: LandscapeLayoutMode.COMPACT_FULL,
                landscapeKeyHeightDp = (prefs[Keys.LAND_KEY_HEIGHT_DP] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyHeightDp).coerceIn(24, 58),
                landscapeKeyboardWidthPercent = (prefs[Keys.LAND_WIDTH_PCT] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyboardWidthPercent).coerceIn(65, 100),
                landscapeToolbarHeightDp = (prefs[Keys.LAND_TOOLBAR_HEIGHT_DP] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.toolbarHeightDp).coerceIn(26, 76),
                landscapeToolbarIconSizeDp = (prefs[Keys.LAND_TOOLBAR_ICON_DP] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.toolbarIconSizeDp).coerceIn(12, 32),
                landscapePredictionBarHeightDp = (prefs[Keys.LAND_PREDICTION_HEIGHT_DP] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.predictionBarHeightDp).coerceIn(24, 64),
                landscapeKeyGapDp = (prefs[Keys.LAND_KEY_GAP_DP] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyGapDp).coerceIn(1, 12),
                landscapeKeyRowGapDp = (prefs[Keys.LAND_KEY_ROW_GAP_DP] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyRowGapDp).coerceIn(1, 12),
                landscapeKeyCornerRadiusDp = (prefs[Keys.LAND_KEY_CORNER_DP] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyCornerRadiusDp).coerceIn(4, 16),
                landscapeKeyFontSizeSp = (prefs[Keys.LAND_KEY_FONT_SP] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyFontSizeSp).coerceIn(12, 26),
                landscapeKeyIconSizeDp = (prefs[Keys.LAND_KEY_ICON_DP] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyIconSizeDp).coerceIn(13, 28),
                landscapeBottomRowScalePercent = (prefs[Keys.LAND_BOTTOM_ROW_SCALE_PCT] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.bottomRowScalePercent).coerceIn(85, 125),
                landscapeHorizontalOffsetDp = (prefs[Keys.LAND_OFFSET_X_DP] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.horizontalOffsetDp).coerceIn(-48, 48),
                landscapeVerticalOffsetDp = (prefs[Keys.LAND_OFFSET_Y_DP] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.verticalOffsetDp).coerceIn(0, 40),
                landscapeShowNumberRow = prefs[Keys.LAND_NUMBER_ROW] ?: OrientationLayoutProfile.DEFAULT_LANDSCAPE.showNumberRow,
                landscapeStripOrder = KeyboardStripOrder.decode(prefs[Keys.LAND_STRIP_ORDER]),
                mathCanvasHeightDp = (prefs[Keys.MATH_CANVAS_HEIGHT_DP] ?: 180).coerceIn(120, 360),
                mathAutoClearOnInsert = prefs[Keys.MATH_AUTO_CLEAR_ON_INSERT] ?: false,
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
                stripOrder = KeyboardStripOrder.decodeWithMigration(
                    value = prefs[Keys.STRIP_ORDER],
                    migratedToV2 = prefs[Keys.STRIP_ORDER_V2_MIGRATED] ?: false,
                ),
                enabledExpressionTabs = prefs[Keys.ENABLED_EXPRESSION_TABS]
                    ?.takeIf { it.isNotEmpty() }
                    ?: DEFAULT_EXPRESSION_TABS,
                showEmojiKeyOnQwerty = prefs[Keys.SHOW_EMOJI_KEY_QWERTY] ?: false,
                showRecentQuickBar = prefs[Keys.SHOW_RECENT_QUICK_BAR] ?: true,
                showContextualExpressions = prefs[Keys.SHOW_CONTEXTUAL_EXPRESSIONS] ?: true,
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
                customTheme = CustomThemeConfig.fromJson(prefs[Keys.CUSTOM_THEME_JSON].orEmpty()) ?: CustomThemeConfig(),
                savedCustomThemes = CustomThemeConfig.decodeList(prefs[Keys.SAVED_CUSTOM_THEMES_JSON].orEmpty()),
                appLanguage = AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE]),
                activeLanguages = prefs[Keys.ACTIVE_LANGUAGES]
                    ?.takeIf { it.isNotEmpty() }
                    ?: (selectedLangs + "id-ID"),
                autocorrectEnabled = prefs[Keys.AUTOCORRECT_ENABLED] ?: true,
                autoApplyAutocorrectOnSpace = prefs[Keys.AUTO_APPLY_AUTOCORRECT_ON_SPACE] ?: false,
                tinyAsrCustomUrl = prefs[Keys.TINYASR_CUSTOM_URL] ?: "",
                preferAiLayoutOnScan = prefs[Keys.PREFER_AI_LAYOUT_ON_SCAN] ?: false,
                swipeGesturesEnabled = prefs[Keys.SWIPE_GESTURES_ENABLED] ?: true,
                backspaceSwipeDeleteWord = prefs[Keys.BACKSPACE_SWIPE_DELETE_WORD] ?: true,
                swipeGestureSensitivity = prefs[Keys.SWIPE_GESTURE_SENSITIVITY]?.let { name ->
                    SwipeGestureSensitivity.entries.find { it.name == name }
                } ?: SwipeGestureSensitivity.BALANCED,
                swipeLeftAction = prefs[Keys.SWIPE_LEFT_ACTION]?.let { name ->
                    SwipeGestureAction.entries.find { it.name == name }
                } ?: SwipeGestureAction.DELETE_WORD,
                swipeRightAction = prefs[Keys.SWIPE_RIGHT_ACTION]?.let { name ->
                    SwipeGestureAction.entries.find { it.name == name }
                } ?: SwipeGestureAction.NONE,
                swipeUpAction = prefs[Keys.SWIPE_UP_ACTION]?.let { name ->
                    SwipeGestureAction.entries.find { it.name == name }
                } ?: SwipeGestureAction.NONE,
                swipeDownAction = prefs[Keys.SWIPE_DOWN_ACTION]?.let { name ->
                    SwipeGestureAction.entries.find { it.name == name }
                } ?: SwipeGestureAction.MINIMIZE_ISLAND,
                remoteProfiles = RemoteTargetProfile.decodeList(prefs[Keys.REMOTE_PROFILES_JSON].orEmpty()),
                activeRemoteProfileId = prefs[Keys.ACTIVE_REMOTE_PROFILE_ID]
                    ?: RemoteTargetProfile.LOCAL_PROFILE_ID,
                preferredRemoteMode = prefs[Keys.PREFERRED_REMOTE_MODE]?.let { name ->
                    RemoteControllerMode.entries.find { it.name == name }
                } ?: RemoteControllerMode.MOUSE,
                remoteSwapAB = prefs[Keys.REMOTE_SWAP_AB] ?: false,
                remoteInvertRightY = prefs[Keys.REMOTE_INVERT_RIGHT_Y] ?: false,
                aiModelPresetId = GeminiModelPreset.fromId(prefs[Keys.AI_MODEL_PRESET_ID]).id,
                customAiModelId = GeminiModelRegistry.normalizeModelId(prefs[Keys.CUSTOM_AI_MODEL_ID]),
                isLoaded = true,
            ).also { loaded ->
                GeminiModelRegistry.updateSelection(
                    preset = GeminiModelPreset.fromId(loaded.aiModelPresetId),
                    customModelId = loaded.customAiModelId,
                )
            }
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
            val existing = CustomThemeConfig.fromJson(it[Keys.CUSTOM_THEME_JSON].orEmpty())
            if (existing != null && existing.enabled) {
                it[Keys.CUSTOM_THEME_JSON] = existing.copy(enabled = false).toJsonObject().toString()
            }
        }
    }

    suspend fun setCustomTheme(config: CustomThemeConfig) {
        context.keyScribeDataStore.edit {
            it[Keys.CUSTOM_THEME_JSON] = config.toJsonObject().toString()
        }
    }

    suspend fun setCustomThemeEnabled(enabled: Boolean) {
        context.keyScribeDataStore.edit {
            val current = CustomThemeConfig.fromJson(it[Keys.CUSTOM_THEME_JSON].orEmpty()) ?: CustomThemeConfig()
            it[Keys.CUSTOM_THEME_JSON] = current.copy(enabled = enabled).toJsonObject().toString()
        }
    }

    suspend fun saveCustomThemePreset(config: CustomThemeConfig) {
        context.keyScribeDataStore.edit { prefs ->
            val current = CustomThemeConfig.decodeList(prefs[Keys.SAVED_CUSTOM_THEMES_JSON].orEmpty()).toMutableList()
            val entry = config.copy(
                id = if (config.id == "active" || config.id.isBlank()) "custom_${System.currentTimeMillis()}" else config.id,
                enabled = true,
                name = config.name.trim().ifBlank { "Custom ${current.size + 1}" },
            )
            val existingIdx = current.indexOfFirst { it.id == entry.id || it.name.equals(entry.name, ignoreCase = true) }
            if (existingIdx >= 0) {
                current[existingIdx] = entry
            } else {
                current.add(0, entry)
            }
            prefs[Keys.SAVED_CUSTOM_THEMES_JSON] = CustomThemeConfig.encodeList(current.take(24))
            prefs[Keys.CUSTOM_THEME_JSON] = entry.toJsonObject().toString()
        }
    }

    suspend fun deleteCustomThemePreset(id: String) {
        context.keyScribeDataStore.edit { prefs ->
            val filtered = CustomThemeConfig.decodeList(prefs[Keys.SAVED_CUSTOM_THEMES_JSON].orEmpty())
                .filterNot { it.id == id }
            prefs[Keys.SAVED_CUSTOM_THEMES_JSON] = CustomThemeConfig.encodeList(filtered)
        }
    }

    suspend fun setKeyboardWidthMode(mode: KeyboardWidthMode) {
        context.keyScribeDataStore.edit { it[Keys.WIDTH_MODE] = mode.name }
    }

    suspend fun setKeyboardWidthPercent(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.KEYBOARD_WIDTH_PCT] = value.coerceIn(70, 100)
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
            it[Keys.KEY_HEIGHT_DP] = value.coerceIn(32, 80)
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
            it[Keys.TOOLBAR_HEIGHT_DP] = value.coerceIn(28, 76)
            it[Keys.STYLE_PRESET] = inferStylePreset(it).name
        }
    }

    suspend fun setToolbarIconSizeDp(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.TOOLBAR_ICON_DP] = value.coerceIn(12, 32)
            it[Keys.STYLE_PRESET] = inferStylePreset(it).name
        }
    }

    suspend fun setPredictionBarHeightDp(value: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.PREDICTION_BAR_HEIGHT_DP] = value.coerceIn(24, 64)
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
        context.keyScribeDataStore.edit { it[Keys.BOTTOM_EXTRA_GAP_DP] = value.coerceIn(0, 50) }
    }

    suspend fun setLandscapeBottomExtraGapDp(value: Int) {
        context.keyScribeDataStore.edit { it[Keys.LANDSCAPE_BOTTOM_EXTRA_GAP_DP] = value.coerceIn(0, 50) }
    }

    suspend fun setKeyIconSizeDp(value: Int) {
        context.keyScribeDataStore.edit { it[Keys.KEY_ICON_SIZE_DP] = value.coerceIn(14, 28) }
    }

    suspend fun setKeyboardHorizontalOffsetDp(value: Int) {
        context.keyScribeDataStore.edit { it[Keys.KEYBOARD_OFFSET_X_DP] = value.coerceIn(-48, 48) }
    }

    suspend fun setKeyboardVerticalOffsetDp(value: Int) {
        context.keyScribeDataStore.edit { it[Keys.KEYBOARD_OFFSET_Y_DP] = value.coerceIn(0, 40) }
    }

    suspend fun setStripOrder(order: List<KeyboardStrip>) {
        context.keyScribeDataStore.edit {
            it[Keys.STRIP_ORDER] = KeyboardStripOrder.encode(order)
            it[Keys.STRIP_ORDER_V2_MIGRATED] = true
            // Keep clipboardPrompterPosition in sync for any legacy readers
            val prompterIdx = order.indexOf(KeyboardStrip.PROMPTER)
            val toolbarIdx = order.indexOf(KeyboardStrip.TOOLBAR)
            val predIdx = order.indexOf(KeyboardStrip.PREDICTION)
            it[Keys.CLIPBOARD_PROMPTER_POSITION] = if (prompterIdx > predIdx && predIdx >= 0) {
                ClipboardPrompterPosition.ABOVE_KEYS.name
            } else if (prompterIdx >= toolbarIdx) {
                ClipboardPrompterPosition.BELOW_TOOLBAR.name
            } else {
                ClipboardPrompterPosition.BELOW_TOOLBAR.name
            }
        }
    }

    suspend fun setLandscapeAutoAdjust(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.LANDSCAPE_AUTO_ADJUST] = enabled }
    }

    suspend fun setLandscapeLayoutMode(mode: LandscapeLayoutMode) {
        context.keyScribeDataStore.edit { it[Keys.LANDSCAPE_LAYOUT_MODE] = mode.name }
    }

    suspend fun saveOrientationProfile(isLandscape: Boolean, profile: OrientationLayoutProfile) {
        val safe = profile.clamped(isLandscape)
        context.keyScribeDataStore.edit { prefs ->
            if (isLandscape) {
                prefs[Keys.LAND_KEY_HEIGHT_DP] = safe.keyHeightDp
                prefs[Keys.LAND_WIDTH_PCT] = safe.keyboardWidthPercent
                prefs[Keys.LAND_TOOLBAR_HEIGHT_DP] = safe.toolbarHeightDp
                prefs[Keys.LAND_TOOLBAR_ICON_DP] = safe.toolbarIconSizeDp
                prefs[Keys.LAND_PREDICTION_HEIGHT_DP] = safe.predictionBarHeightDp
                prefs[Keys.LAND_KEY_GAP_DP] = safe.keyGapDp
                prefs[Keys.LAND_KEY_ROW_GAP_DP] = safe.keyRowGapDp
                prefs[Keys.LAND_KEY_CORNER_DP] = safe.keyCornerRadiusDp
                prefs[Keys.LAND_KEY_FONT_SP] = safe.keyFontSizeSp
                prefs[Keys.LAND_KEY_ICON_DP] = safe.keyIconSizeDp
                prefs[Keys.LAND_BOTTOM_ROW_SCALE_PCT] = safe.bottomRowScalePercent
                prefs[Keys.LAND_OFFSET_X_DP] = safe.horizontalOffsetDp
                prefs[Keys.LAND_OFFSET_Y_DP] = safe.verticalOffsetDp
                prefs[Keys.LAND_NUMBER_ROW] = safe.showNumberRow
                prefs[Keys.LAND_STRIP_ORDER] = KeyboardStripOrder.encode(safe.stripOrder)
            } else {
                prefs[Keys.KEY_HEIGHT_DP] = safe.keyHeightDp
                prefs[Keys.KEYBOARD_WIDTH_PCT] = safe.keyboardWidthPercent
                prefs[Keys.TOOLBAR_HEIGHT_DP] = safe.toolbarHeightDp
                prefs[Keys.TOOLBAR_ICON_DP] = safe.toolbarIconSizeDp
                prefs[Keys.PREDICTION_BAR_HEIGHT_DP] = safe.predictionBarHeightDp
                prefs[Keys.KEY_GAP_DP] = safe.keyGapDp
                prefs[Keys.KEY_ROW_GAP_DP] = safe.keyRowGapDp
                prefs[Keys.KEY_CORNER_DP] = safe.keyCornerRadiusDp
                prefs[Keys.KEY_FONT_SP] = safe.keyFontSizeSp
                prefs[Keys.KEY_ICON_SIZE_DP] = safe.keyIconSizeDp
                prefs[Keys.BOTTOM_ROW_SCALE_PCT] = safe.bottomRowScalePercent
                prefs[Keys.KEYBOARD_OFFSET_X_DP] = safe.horizontalOffsetDp
                prefs[Keys.KEYBOARD_OFFSET_Y_DP] = safe.verticalOffsetDp
                prefs[Keys.NUMBER_ROW] = safe.showNumberRow
                prefs[Keys.STRIP_ORDER] = KeyboardStripOrder.encode(safe.stripOrder)
                prefs[Keys.STRIP_ORDER_V2_MIGRATED] = true
            }
        }
    }

    suspend fun resetOrientationLayout(isLandscape: Boolean) {
        val defaultProfile = if (isLandscape) {
            OrientationLayoutProfile.DEFAULT_LANDSCAPE
        } else {
            OrientationLayoutProfile.DEFAULT_PORTRAIT
        }
        saveOrientationProfile(isLandscape, defaultProfile)
    }

    suspend fun copyPortraitLayoutToLandscape(currentSettings: KeyboardSettings) {
        saveOrientationProfile(isLandscape = true, profile = currentSettings.portraitProfile())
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
            it[Keys.LANDSCAPE_BOTTOM_EXTRA_GAP_DP] = 0
            it[Keys.KEY_ICON_SIZE_DP] = 20
            it[Keys.KEYBOARD_OFFSET_X_DP] = 0
            it[Keys.KEYBOARD_OFFSET_Y_DP] = 0
            it[Keys.STRIP_ORDER] = KeyboardStripOrder.encode(KeyboardStripOrder.DEFAULT)
            it[Keys.STRIP_ORDER_V2_MIGRATED] = true
            it[Keys.CLIPBOARD_PROMPTER_POSITION] = ClipboardPrompterPosition.BELOW_TOOLBAR.name
            it[Keys.LANDSCAPE_AUTO_ADJUST] = true
            it[Keys.LANDSCAPE_LAYOUT_MODE] = LandscapeLayoutMode.COMPACT_FULL.name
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

    suspend fun setShowContextualExpressions(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SHOW_CONTEXTUAL_EXPRESSIONS] = enabled }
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
            it[Keys.SHOW_CONTEXTUAL_EXPRESSIONS] = true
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

    /**
     * Updates the App UI language dataset (`assets/i18n/<code>.json`) independently from
     * keyboard typing, voice dictation, and handwriting languages.
     */
    suspend fun setAppLanguage(language: AppLanguage) {
        context.keyScribeDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.code
        }
    }

    suspend fun toggleActiveLanguage(languageTag: String, enabled: Boolean) {
        val clean = languageTag.trim()
        if (clean.isEmpty()) return
        context.keyScribeDataStore.edit { prefs ->
            val current = (prefs[Keys.ACTIVE_LANGUAGES] ?: setOf("en-US", "id-ID")).toMutableSet()
            if (enabled) {
                current.add(clean)
            } else if (current.size > 1) {
                current.remove(clean)
            }
            prefs[Keys.ACTIVE_LANGUAGES] = current

            // Keep voice & handwriting aligned with the active language set
            val voice = (prefs[Keys.SELECTED_VOICE_LANGS] ?: setOf("en-US")).toMutableSet()
            if (enabled) {
                voice.add(clean)
            } else if (voice.size > 1) {
                voice.remove(clean)
            }
            prefs[Keys.SELECTED_VOICE_LANGS] = voice
            val curVoice = prefs[Keys.ACTIVE_VOICE_LANG]
            if (curVoice == null || curVoice !in voice) {
                prefs[Keys.ACTIVE_VOICE_LANG] = voice.first()
            }
            val curHw = prefs[Keys.HANDWRITING_LANG]
            if (curHw == null || current.none { shortLanguageCode(it) == curHw }) {
                prefs[Keys.HANDWRITING_LANG] = shortLanguageCode(current.first())
            }
        }
    }

    suspend fun setAutocorrectEnabled(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.AUTOCORRECT_ENABLED] = enabled }
    }

    suspend fun setAutoApplyAutocorrectOnSpace(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.AUTO_APPLY_AUTOCORRECT_ON_SPACE] = enabled }
    }

    suspend fun setTinyAsrCustomUrl(url: String) {
        context.keyScribeDataStore.edit { it[Keys.TINYASR_CUSTOM_URL] = url.trim() }
    }

    suspend fun setPreferAiLayoutOnScan(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.PREFER_AI_LAYOUT_ON_SCAN] = enabled }
    }

    suspend fun setSwipeGesturesEnabled(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.SWIPE_GESTURES_ENABLED] = enabled }
    }

    suspend fun setBackspaceSwipeDeleteWord(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.BACKSPACE_SWIPE_DELETE_WORD] = enabled }
    }

    suspend fun setSwipeGestureSensitivity(sensitivity: SwipeGestureSensitivity) {
        context.keyScribeDataStore.edit { it[Keys.SWIPE_GESTURE_SENSITIVITY] = sensitivity.name }
    }

    suspend fun setSwipeGestureAction(direction: SwipeGestureDirection, action: SwipeGestureAction) {
        context.keyScribeDataStore.edit { prefs ->
            when (direction) {
                SwipeGestureDirection.LEFT -> prefs[Keys.SWIPE_LEFT_ACTION] = action.name
                SwipeGestureDirection.RIGHT -> prefs[Keys.SWIPE_RIGHT_ACTION] = action.name
                SwipeGestureDirection.UP -> prefs[Keys.SWIPE_UP_ACTION] = action.name
                SwipeGestureDirection.DOWN -> prefs[Keys.SWIPE_DOWN_ACTION] = action.name
            }
        }
    }

    suspend fun resetSwipeGestures() {
        context.keyScribeDataStore.edit { prefs ->
            prefs[Keys.SWIPE_GESTURES_ENABLED] = true
            prefs[Keys.BACKSPACE_SWIPE_DELETE_WORD] = true
            prefs[Keys.SWIPE_GESTURE_SENSITIVITY] = SwipeGestureSensitivity.BALANCED.name
            prefs[Keys.SWIPE_LEFT_ACTION] = SwipeGestureAction.DELETE_WORD.name
            prefs[Keys.SWIPE_RIGHT_ACTION] = SwipeGestureAction.NONE.name
            prefs[Keys.SWIPE_UP_ACTION] = SwipeGestureAction.NONE.name
            prefs[Keys.SWIPE_DOWN_ACTION] = SwipeGestureAction.MINIMIZE_ISLAND.name
        }
    }

    suspend fun upsertRemoteProfile(profile: RemoteTargetProfile) {
        context.keyScribeDataStore.edit { prefs ->
            val current = RemoteTargetProfile.decodeList(prefs[Keys.REMOTE_PROFILES_JSON].orEmpty()).toMutableList()
            val idx = current.indexOfFirst { it.id == profile.id }
            if (idx >= 0) current[idx] = profile else current.add(profile)
            prefs[Keys.REMOTE_PROFILES_JSON] = RemoteTargetProfile.encodeList(current.take(16))
        }
    }

    suspend fun deleteRemoteProfile(profileId: String) {
        context.keyScribeDataStore.edit { prefs ->
            val filtered = RemoteTargetProfile.decodeList(prefs[Keys.REMOTE_PROFILES_JSON].orEmpty())
                .filterNot { it.id == profileId }
            prefs[Keys.REMOTE_PROFILES_JSON] = RemoteTargetProfile.encodeList(
                filtered.ifEmpty { RemoteTargetProfile.DEFAULT_PRESETS }
            )
            if (prefs[Keys.ACTIVE_REMOTE_PROFILE_ID] == profileId) {
                prefs[Keys.ACTIVE_REMOTE_PROFILE_ID] = RemoteTargetProfile.LOCAL_PROFILE_ID
            }
        }
    }

    suspend fun setActiveRemoteProfileId(profileId: String) {
        context.keyScribeDataStore.edit { it[Keys.ACTIVE_REMOTE_PROFILE_ID] = profileId }
    }

    suspend fun setPreferredRemoteMode(mode: RemoteControllerMode) {
        context.keyScribeDataStore.edit { it[Keys.PREFERRED_REMOTE_MODE] = mode.name }
    }

    suspend fun setRemoteGamepadOptions(swapAB: Boolean, invertRightY: Boolean) {
        context.keyScribeDataStore.edit {
            it[Keys.REMOTE_SWAP_AB] = swapAB
            it[Keys.REMOTE_INVERT_RIGHT_Y] = invertRightY
        }
    }

    suspend fun setGeminiModelSelection(preset: GeminiModelPreset, customModelId: String) {
        val normalizedCustom = GeminiModelRegistry.normalizeModelId(customModelId)
        GeminiModelRegistry.updateSelection(preset, normalizedCustom)
        context.keyScribeDataStore.edit {
            it[Keys.AI_MODEL_PRESET_ID] = preset.id
            it[Keys.CUSTOM_AI_MODEL_ID] = normalizedCustom
        }
    }

    suspend fun setMathCanvasHeightDp(heightDp: Int) {
        context.keyScribeDataStore.edit {
            it[Keys.MATH_CANVAS_HEIGHT_DP] = heightDp.coerceIn(120, 360)
        }
    }

    suspend fun setMathAutoClearOnInsert(enabled: Boolean) {
        context.keyScribeDataStore.edit {
            it[Keys.MATH_AUTO_CLEAR_ON_INSERT] = enabled
        }
    }
}
