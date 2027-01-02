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

data class AutoCorrectRule(
    val typo: String,
    val replacement: String,
    val enabled: Boolean = true,
)

/**
 * Offline-first repository for customizable smart text abbreviation expansions
 * (e.g., "omg" -> "Oh my goodness", "ygy" -> "Ya guys ya") and exact custom
 * auto-correction replacements (e.g., "yg" -> "yang", "gskn" -> "gaskeun").
 * Persists cleanly in DataStore as JSON with zero schema migration overhead.
 */
class TextShortcutsRepository(private val context: Context) {

    private object Keys {
        val SHORTCUTS_JSON = stringPreferencesKey("shortcuts_json")
        val AUTOCORRECT_JSON = stringPreferencesKey("autocorrect_rules_json")
    }

    val shortcutsFlow: Flow<List<TextShortcut>> = context.shortcutsDataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs ->
            val raw = prefs[Keys.SHORTCUTS_JSON]
            if (raw == null) STARTER_SHORTCUTS else decode(raw)
        }

    val autoCorrectRulesFlow: Flow<List<AutoCorrectRule>> = context.shortcutsDataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs ->
            val raw = prefs[Keys.AUTOCORRECT_JSON]
            if (raw == null) STARTER_AUTOCORRECT_RULES else decodeAutoCorrect(raw)
        }

    suspend fun upsert(
        trigger: String,
        expansion: String,
        enabled: Boolean = true,
        previousTrigger: String? = null,
    ) {
        val cleanTrigger = normalizeTrigger(trigger)
        val cleanExpansion = expansion.trim()
        val oldKey = previousTrigger?.let(::normalizeTrigger)?.takeIf { it.isNotEmpty() }
        if (cleanTrigger.isEmpty() || cleanExpansion.isEmpty()) return
        context.shortcutsDataStore.edit { prefs ->
            val list = (prefs[Keys.SHORTCUTS_JSON]?.let(::decode) ?: STARTER_SHORTCUTS).toMutableList()
            if (oldKey != null && oldKey != cleanTrigger) {
                list.removeAll { it.trigger == oldKey }
            }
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

    suspend fun upsertAutoCorrect(
        typo: String,
        replacement: String,
        enabled: Boolean = true,
        previousTypo: String? = null,
    ) {
        val cleanTypo = normalizeTrigger(typo)
        val cleanReplacement = replacement.trim()
        val oldKey = previousTypo?.let(::normalizeTrigger)?.takeIf { it.isNotEmpty() }
        if (cleanTypo.isEmpty() || cleanReplacement.isEmpty()) return
        context.shortcutsDataStore.edit { prefs ->
            val list = (prefs[Keys.AUTOCORRECT_JSON]?.let(::decodeAutoCorrect) ?: STARTER_AUTOCORRECT_RULES)
                .toMutableList()
            if (oldKey != null && oldKey != cleanTypo) {
                list.removeAll { it.typo == oldKey }
            }
            val existingIdx = list.indexOfFirst { it.typo == cleanTypo }
            val entry = AutoCorrectRule(cleanTypo, cleanReplacement, enabled)
            if (existingIdx >= 0) {
                list[existingIdx] = entry
            } else {
                list.add(0, entry)
            }
            prefs[Keys.AUTOCORRECT_JSON] = encodeAutoCorrect(list)
        }
    }

    suspend fun setAutoCorrectEnabled(typo: String, enabled: Boolean) {
        val clean = normalizeTrigger(typo)
        context.shortcutsDataStore.edit { prefs ->
            val list = (prefs[Keys.AUTOCORRECT_JSON]?.let(::decodeAutoCorrect) ?: STARTER_AUTOCORRECT_RULES).map {
                if (it.typo == clean) it.copy(enabled = enabled) else it
            }
            prefs[Keys.AUTOCORRECT_JSON] = encodeAutoCorrect(list)
        }
    }

    suspend fun deleteAutoCorrect(typo: String) {
        val clean = normalizeTrigger(typo)
        context.shortcutsDataStore.edit { prefs ->
            val list = (prefs[Keys.AUTOCORRECT_JSON]?.let(::decodeAutoCorrect) ?: STARTER_AUTOCORRECT_RULES)
                .filterNot { it.typo == clean }
            prefs[Keys.AUTOCORRECT_JSON] = encodeAutoCorrect(list)
        }
    }

    suspend fun resetAutoCorrectDefaults() {
        context.shortcutsDataStore.edit { prefs ->
            prefs[Keys.AUTOCORRECT_JSON] = encodeAutoCorrect(STARTER_AUTOCORRECT_RULES)
        }
    }

    /**
     * Merges the Gen Z Indonesian slang pack (shortcuts + autocorrect pairs) without
     * overwriting custom entries the user has already saved.
     */
    suspend fun addGenZIndoPack(): Pair<Int, Int> {
        var addedShortcuts = 0
        var addedRules = 0
        context.shortcutsDataStore.edit { prefs ->
            val currentShortcuts = (prefs[Keys.SHORTCUTS_JSON]?.let(::decode) ?: STARTER_SHORTCUTS).toMutableList()
            val existingTriggers = currentShortcuts.mapTo(mutableSetOf()) { it.trigger }
            GENZ_ID_SHORTCUTS.forEach { entry ->
                if (existingTriggers.add(entry.trigger)) {
                    currentShortcuts.add(0, entry)
                    addedShortcuts++
                }
            }
            prefs[Keys.SHORTCUTS_JSON] = encode(currentShortcuts)

            val currentRules = (prefs[Keys.AUTOCORRECT_JSON]?.let(::decodeAutoCorrect) ?: STARTER_AUTOCORRECT_RULES)
                .toMutableList()
            val existingTypos = currentRules.mapTo(mutableSetOf()) { it.typo }
            GENZ_ID_AUTOCORRECT_RULES.forEach { rule ->
                if (existingTypos.add(rule.typo)) {
                    currentRules.add(0, rule)
                    addedRules++
                }
            }
            prefs[Keys.AUTOCORRECT_JSON] = encodeAutoCorrect(currentRules)
        }
        return addedShortcuts to addedRules
    }

    companion object {
        val GENZ_ID_SHORTCUTS: List<TextShortcut> = listOf(
            TextShortcut("ygy", "Ya guys ya"),
            TextShortcut("otw", "On the way, bentar lagi nyampe!"),
            TextShortcut("cmiiw", "Correct me if I'm wrong"),
            TextShortcut("tbl", "Takut banget loh"),
            TextShortcut("gws", "Get well soon, cepat sembuh ya!"),
            TextShortcut("spil", "Spill dong bestie!"),
            TextShortcut("skuy", "Yuk gaskeun sekarang!"),
            TextShortcut("satset", "Sat-set gercep aman!"),
            TextShortcut("mager", "Lagi mager banget nih"),
            TextShortcut("fomo", "Takut ketinggalan tren (FOMO)"),
            TextShortcut("jujur", "Jujurly valid no debat"),
            TextShortcut("info", "Infokan lokasi & jam merapat"),
        )

        val GENZ_ID_AUTOCORRECT_RULES: List<AutoCorrectRule> = listOf(
            AutoCorrectRule("yg", "yang"),
            AutoCorrectRule("dgn", "dengan"),
            AutoCorrectRule("tdk", "tidak"),
            AutoCorrectRule("gk", "nggak"),
            AutoCorrectRule("gmn", "gimana"),
            AutoCorrectRule("knp", "kenapa"),
            AutoCorrectRule("klo", "kalau"),
            AutoCorrectRule("bgt", "banget"),
            AutoCorrectRule("udh", "udah"),
            AutoCorrectRule("blm", "belum"),
            AutoCorrectRule("krn", "karena"),
            AutoCorrectRule("utk", "untuk"),
            AutoCorrectRule("jgn", "jangan"),
            AutoCorrectRule("skrg", "sekarang"),
            AutoCorrectRule("bsk", "besok"),
            AutoCorrectRule("smg", "semoga"),
            AutoCorrectRule("gskn", "gaskeun"),
            AutoCorrectRule("grcep", "gercep"),
            AutoCorrectRule("bstie", "bestie"),
            AutoCorrectRule("sntuy", "santuy"),
            AutoCorrectRule("jjurly", "jujurly"),
            AutoCorrectRule("mksi", "makasih"),
        )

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
        ) + GENZ_ID_SHORTCUTS.filterNot { g ->
            g.trigger in setOf("omg", "omw", "brb", "thx", "ty", "lmk", "fyi", "idk", "addr", "sig", "mksh", "slmt")
        }

        val STARTER_AUTOCORRECT_RULES: List<AutoCorrectRule> = GENZ_ID_AUTOCORRECT_RULES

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

        /**
         * Matches a typed word against enabled custom auto-correction replacement rules.
         */
        fun matchAutoCorrect(word: String, rules: List<AutoCorrectRule>): AutoCorrectRule? {
            if (word.isBlank()) return null
            val key = word.lowercase()
            val hit = rules.firstOrNull { it.enabled && it.typo == key } ?: return null
            val cased = applyCase(word, hit.replacement)
            return hit.copy(replacement = cased)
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

        private fun encodeAutoCorrect(list: List<AutoCorrectRule>): String {
            val arr = JSONArray()
            list.forEach { r ->
                arr.put(
                    JSONObject()
                        .put("k", r.typo)
                        .put("v", r.replacement)
                        .put("on", r.enabled)
                )
            }
            return arr.toString()
        }

        private fun decodeAutoCorrect(raw: String): List<AutoCorrectRule> = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val k = normalizeTrigger(obj.optString("k"))
                    val v = obj.optString("v").trim()
                    if (k.isNotEmpty() && v.isNotEmpty()) {
                        add(AutoCorrectRule(k, v, obj.optBoolean("on", true)))
                    }
                }
            }
        }.getOrDefault(STARTER_AUTOCORRECT_RULES)
    }
}
