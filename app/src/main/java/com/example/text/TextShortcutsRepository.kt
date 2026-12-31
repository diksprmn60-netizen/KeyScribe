package com.example.text

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.shortcutsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "keyscribe_shortcuts"
)

data class TextShortcut(
    val trigger: String,
    val expansion: String,
    val enabled: Boolean = true,
)

/**
 * Offline-first repository for customizable smart text abbreviation expansions
 * (e.g., "omg" -> "Oh my goodness", "addr" -> user's saved address).
 * Persists cleanly in DataStore as JSON with zero schema migration overhead.
 */
class TextShortcutsRepository(private val context: Context) {

    private object Keys {
        val SHORTCUTS_JSON = stringPreferencesKey("shortcuts_json")
    }

    val shortcutsFlow: Flow<List<TextShortcut>> = context.shortcutsDataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs ->
            val raw = prefs[Keys.SHORTCUTS_JSON]
            if (raw == null) STARTER_SHORTCUTS else decode(raw)
        }

    suspend fun upsert(trigger: String, expansion: String, enabled: Boolean = true) {
        val cleanTrigger = normalizeTrigger(trigger)
        val cleanExpansion = expansion.trim()
        if (cleanTrigger.isEmpty() || cleanExpansion.isEmpty()) return
        context.shortcutsDataStore.edit { prefs ->
            val list = (prefs[Keys.SHORTCUTS_JSON]?.let(::decode) ?: STARTER_SHORTCUTS).toMutableList()
            val existingIdx = list.indexOfFirst { it.trigger == cleanTrigger }
            val entry = TextShortcut(cleanTrigger, cleanExpansion, enabled)
            if (existingIdx >= 0) {
                list[existingIdx] = entry
            } else {
                list.add(0, entry)
            }
            prefs[Keys.SHORTCUTS_JSON] = encode(list)
        }
    }

    suspend fun setEnabled(trigger: String, enabled: Boolean) {
        val clean = normalizeTrigger(trigger)
        context.shortcutsDataStore.edit { prefs ->
            val list = (prefs[Keys.SHORTCUTS_JSON]?.let(::decode) ?: STARTER_SHORTCUTS).map {
                if (it.trigger == clean) it.copy(enabled = enabled) else it
            }
            prefs[Keys.SHORTCUTS_JSON] = encode(list)
        }
    }

    suspend fun delete(trigger: String) {
        val clean = normalizeTrigger(trigger)
        context.shortcutsDataStore.edit { prefs ->
            val list = (prefs[Keys.SHORTCUTS_JSON]?.let(::decode) ?: STARTER_SHORTCUTS)
                .filterNot { it.trigger == clean }
            prefs[Keys.SHORTCUTS_JSON] = encode(list)
        }
    }

    suspend fun resetDefaults() {
        context.shortcutsDataStore.edit { prefs ->
            prefs[Keys.SHORTCUTS_JSON] = encode(STARTER_SHORTCUTS)
        }
    }

    companion object {
        val STARTER_SHORTCUTS: List<TextShortcut> = listOf(
            TextShortcut("omg", "Oh my goodness"),
            TextShortcut("omw", "On my way!"),
            TextShortcut("brb", "Be right back"),
            TextShortcut("thx", "Thank you so much!"),
            TextShortcut("ty", "Thank you!"),
            TextShortcut("lmk", "Let me know!"),
            TextShortcut("fyi", "For your information"),
            TextShortcut("idk", "I don't know"),
            TextShortcut("addr", "123 Main Street, City"),
            TextShortcut("sig", "Best regards,"),
            TextShortcut("mksh", "Terima kasih banyak!"),
            TextShortcut("slmt", "Selamat pagi!"),
        )

        fun normalizeTrigger(raw: String): String =
            raw.trim().lowercase().replace(Regex("\\s+"), "")

        /**
         * Matches a typed word against enabled shortcuts and mirrors the user's casing
         * ("OMG" -> ALL CAPS, "Omg" -> Capitalized, "omg" -> exact expansion).
         */
        fun matchExpansion(word: String, shortcuts: List<TextShortcut>): TextShortcut? {
            if (word.isBlank()) return null
            val key = word.lowercase()
            val hit = shortcuts.firstOrNull { it.enabled && it.trigger == key } ?: return null
            val cased = applyCase(word, hit.expansion)
            return hit.copy(expansion = cased)
        }

        fun prefixMatches(prefix: String, shortcuts: List<TextShortcut>, limit: Int = 2): List<TextShortcut> {
            val clean = prefix.trim().lowercase()
            if (clean.length < 2) return emptyList()
            return shortcuts
                .asSequence()
                .filter { it.enabled && it.trigger.startsWith(clean) && it.trigger != clean }
                .take(limit)
                .map { it.copy(expansion = applyCase(prefix, it.expansion)) }
                .toList()
        }

        private fun applyCase(typed: String, expansion: String): String {
            if (typed.length >= 2 && typed.all { it.isUpperCase() || !it.isLetter() } && typed.any { it.isLetter() }) {
                return expansion.uppercase()
            }
            if (typed.firstOrNull()?.isUpperCase() == true) {
                return expansion.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
            return expansion
        }

        private fun encode(list: List<TextShortcut>): String {
            val arr = JSONArray()
            list.forEach { s ->
                arr.put(
                    JSONObject()
                        .put("t", s.trigger)
                        .put("e", s.expansion)
                        .put("on", s.enabled)
                )
            }
            return arr.toString()
        }

        private fun decode(raw: String): List<TextShortcut> = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val t = normalizeTrigger(obj.optString("t"))
                    val e = obj.optString("e").trim()
                    if (t.isNotEmpty() && e.isNotEmpty()) {
                        add(TextShortcut(t, e, obj.optBoolean("on", true)))
                    }
                }
            }
        }.getOrDefault(STARTER_SHORTCUTS)
    }
}
