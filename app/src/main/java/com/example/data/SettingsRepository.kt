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
    val hapticsEnabled: Boolean = true,
    val showNumberRow: Boolean = true,
    val autoSwitchStylus: Boolean = true,
    val trackpadSensitivity: Float = 1.0f,
    val trackpadHeightDp: Int = 198,
    val trackpadWidthFraction: Float = 1.0f,
    val voiceEngineMode: VoiceEngineMode = VoiceEngineMode.ON_DEVICE_ANDROID,
    val handwritingLanguageTag: String = "en-US",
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
    val showEmojiKeyOnQwerty: Boolean = true,
    val showRecentQuickBar: Boolean = true,
    val showToolbarCapture: Boolean = true,
    val showToolbarCompactBar: Boolean = true,
    val showToolbarOverlay: Boolean = true,
    val showToolbarCollapse: Boolean = true,
    val showToolbarAiBadge: Boolean = true,
    val showToolbarSettings: Boolean = true,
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
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val NUMBER_ROW = booleanPreferencesKey("show_number_row")
        val AUTO_STYLUS = booleanPreferencesKey("auto_switch_stylus")
        val TRACKPAD_SENSITIVITY = floatPreferencesKey("trackpad_sensitivity")
        val TRACKPAD_HEIGHT_DP = intPreferencesKey("trackpad_height_dp")
        val TRACKPAD_WIDTH_FRACTION = floatPreferencesKey("trackpad_width_fraction")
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
        val ENABLED_EXPRESSION_TABS = stringSetPreferencesKey("enabled_expression_tabs")
        val SHOW_EMOJI_KEY_QWERTY = booleanPreferencesKey("show_emoji_key_qwerty")
        val SHOW_RECENT_QUICK_BAR = booleanPreferencesKey("show_recent_quick_bar")
        val SHOW_TOOLBAR_CAPTURE = booleanPreferencesKey("show_toolbar_capture")
        val SHOW_TOOLBAR_COMPACT = booleanPreferencesKey("show_toolbar_compact_bar")
        val SHOW_TOOLBAR_OVERLAY = booleanPreferencesKey("show_toolbar_overlay")
        val SHOW_TOOLBAR_COLLAPSE = booleanPreferencesKey("show_toolbar_collapse")
        val SHOW_TOOLBAR_AI_BADGE = booleanPreferencesKey("show_toolbar_ai_badge")
        val SHOW_TOOLBAR_SETTINGS = booleanPreferencesKey("show_toolbar_settings")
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
                hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
                showNumberRow = prefs[Keys.NUMBER_ROW] ?: true,
                autoSwitchStylus = prefs[Keys.AUTO_STYLUS] ?: true,
                trackpadSensitivity = (prefs[Keys.TRACKPAD_SENSITIVITY] ?: 1.0f).coerceIn(0.5f, 2.0f),
                trackpadHeightDp = (prefs[Keys.TRACKPAD_HEIGHT_DP] ?: 198).coerceIn(140, 280),
                trackpadWidthFraction = (prefs[Keys.TRACKPAD_WIDTH_FRACTION] ?: 1.0f).coerceIn(0.65f, 1.0f),
                voiceEngineMode = prefs[Keys.VOICE_ENGINE]?.let { name ->
                    VoiceEngineMode.entries.find { it.name == name }
                } ?: VoiceEngineMode.ON_DEVICE_ANDROID,
                handwritingLanguageTag = prefs[Keys.HANDWRITING_LANG] ?: "en-US",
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
                enabledExpressionTabs = prefs[Keys.ENABLED_EXPRESSION_TABS]
                    ?.takeIf { it.isNotEmpty() }
                    ?: DEFAULT_EXPRESSION_TABS,
                showEmojiKeyOnQwerty = prefs[Keys.SHOW_EMOJI_KEY_QWERTY] ?: true,
                showRecentQuickBar = prefs[Keys.SHOW_RECENT_QUICK_BAR] ?: true,
                showToolbarCapture = prefs[Keys.SHOW_TOOLBAR_CAPTURE] ?: true,
                showToolbarCompactBar = prefs[Keys.SHOW_TOOLBAR_COMPACT] ?: true,
                showToolbarOverlay = prefs[Keys.SHOW_TOOLBAR_OVERLAY] ?: true,
                showToolbarCollapse = prefs[Keys.SHOW_TOOLBAR_COLLAPSE] ?: true,
                showToolbarAiBadge = prefs[Keys.SHOW_TOOLBAR_AI_BADGE] ?: true,
                showToolbarSettings = prefs[Keys.SHOW_TOOLBAR_SETTINGS] ?: true,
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
        context.keyScribeDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.keyScribeDataStore.edit { it[Keys.HAPTICS] = enabled }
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

    suspend fun setTrackpadHeightDp(value: Int) {
        context.keyScribeDataStore.edit { it[Keys.TRACKPAD_HEIGHT_DP] = value.coerceIn(140, 280) }
    }

    suspend fun setTrackpadWidthFraction(value: Float) {
        context.keyScribeDataStore.edit { it[Keys.TRACKPAD_WIDTH_FRACTION] = value.coerceIn(0.65f, 1.0f) }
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
            it[Keys.SHOW_EMOJI_KEY_QWERTY] = true
            it[Keys.SHOW_RECENT_QUICK_BAR] = true
            it[Keys.SHOW_TOOLBAR_CAPTURE] = true
            it[Keys.SHOW_TOOLBAR_COMPACT] = true
            it[Keys.SHOW_TOOLBAR_OVERLAY] = true
            it[Keys.SHOW_TOOLBAR_COLLAPSE] = true
            it[Keys.SHOW_TOOLBAR_AI_BADGE] = true
            it[Keys.SHOW_TOOLBAR_SETTINGS] = true
            it[Keys.SHOW_CLIPS_DOWNLOADER] = true
            it[Keys.SHOW_CLIPBOARD_NOTE] = true
        }
    }
}
