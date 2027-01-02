package com.example.text

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.shortcutsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "keyscribe_shortcuts"
)

object MacroCategories {
    const val GENERAL = "General"
    const val REPLIES = "Replies"
    const val WORK = "Work"
    const val CONTACT = "Contact"
    const val SLANG = "Slang"
    const val CUSTOM = "Custom"

    val ALL: List<String> = listOf(GENERAL, REPLIES, WORK, CONTACT, SLANG, CUSTOM)
}

data class MacroPlaceholder(
    val token: String,
    val label: String,
)

data class TextShortcut(
    val trigger: String,
    val expansion: String,
    val enabled: Boolean = true,
    val category: String = MacroCategories.GENERAL,
    val usageCount: Int = 0,
    val lastUsedAt: Long = 0L,
    val appendSpace: Boolean = true,
)

data class AutoCorrectRule(
    val typo: String,
    val replacement: String,
    val enabled: Boolean = true,
)

/**
 * Offline-first repository for customizable Quick Text Snippets / Macros
 * (e.g., "omg" -> "Oh my goodness", "/sig" -> multi-line signature with {{date}})
 * and exact custom auto-correction replacements (e.g., "yg" -> "yang").
 * Persists cleanly in DataStore as JSON with full backwards compatibility for legacy entries.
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
        category: String = MacroCategories.GENERAL,
        appendSpace: Boolean = true,
    ) {
        val cleanTrigger = normalizeTrigger(trigger).take(MAX_TRIGGER_LENGTH)
        val cleanExpansion = expansion.trim().take(MAX_EXPANSION_LENGTH)
        val cleanCategory = normalizeCategory(category)
        val oldKey = previousTrigger?.let(::normalizeTrigger)?.takeIf { it.isNotEmpty() }
        if (cleanTrigger.isEmpty() || cleanExpansion.isEmpty()) return
        context.shortcutsDataStore.edit { prefs ->
            val list = (prefs[Keys.SHORTCUTS_JSON]?.let(::decode) ?: STARTER_SHORTCUTS).toMutableList()
            val preserved = list.firstOrNull { it.trigger == (oldKey ?: cleanTrigger) }
            if (oldKey != null && oldKey != cleanTrigger) {
                list.removeAll { it.trigger == oldKey }
            }
            val existingIdx = list.indexOfFirst { it.trigger == cleanTrigger }
            val entry = TextShortcut(
                trigger = cleanTrigger,
                expansion = cleanExpansion,
                enabled = enabled,
                category = cleanCategory,
                usageCount = preserved?.usageCount ?: 0,
                lastUsedAt = preserved?.lastUsedAt ?: 0L,
                appendSpace = appendSpace,
            )
            if (existingIdx >= 0) {
                list[existingIdx] = entry
            } else {
                list.add(0, entry)
            }
            prefs[Keys.SHORTCUTS_JSON] = encode(list)
        }
    }

    suspend fun recordUsed(trigger: String, nowMillis: Long = System.currentTimeMillis()) {
        val clean = normalizeTrigger(trigger)
        if (clean.isEmpty()) return
        context.shortcutsDataStore.edit { prefs ->
            val list = (prefs[Keys.SHORTCUTS_JSON]?.let(::decode) ?: STARTER_SHORTCUTS).map {
                if (it.trigger == clean) {
                    it.copy(usageCount = it.usageCount + 1, lastUsedAt = nowMillis)
                } else {
                    it
                }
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

    suspend fun addStarterMacroPack(): Int {
        var added = 0
        context.shortcutsDataStore.edit { prefs ->
            val list = (prefs[Keys.SHORTCUTS_JSON]?.let(::decode) ?: STARTER_SHORTCUTS).toMutableList()
            val existing = list.mapTo(mutableSetOf()) { it.trigger }
            STARTER_MACRO_PACK.asReversed().forEach { macro ->
                if (existing.add(macro.trigger)) {
                    list.add(0, macro)
                    added++
                }
            }
            prefs[Keys.SHORTCUTS_JSON] = encode(list)
        }
        return added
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

    suspend fun getShortcutsSnapshot(): List<TextShortcut> = shortcutsFlow.first()

    suspend fun getAutoCorrectSnapshot(): List<AutoCorrectRule> = autoCorrectRulesFlow.first()

    /**
     * Merges imported shortcuts and auto-correct rules from a backup file.
     * Existing triggers/typos are updated in place; new entries are prepended.
     */
    suspend fun importShortcutsAndRules(
        incomingShortcuts: List<TextShortcut>,
        incomingRules: List<AutoCorrectRule>,
    ): Pair<Int, Int> {
        var shortcutCount = 0
        var ruleCount = 0
        context.shortcutsDataStore.edit { prefs ->
            if (incomingShortcuts.isNotEmpty()) {
                val list = (prefs[Keys.SHORTCUTS_JSON]?.let(::decode) ?: STARTER_SHORTCUTS).toMutableList()
                incomingShortcuts.forEach { raw ->
                    val trigger = normalizeTrigger(raw.trigger).take(MAX_TRIGGER_LENGTH)
                    val expansion = raw.expansion.trim().take(MAX_EXPANSION_LENGTH)
                    if (trigger.isNotEmpty() && expansion.isNotEmpty()) {
                        val normalized = raw.copy(
                            trigger = trigger,
                            expansion = expansion,
                            category = normalizeCategory(raw.category),
                        )
                        val idx = list.indexOfFirst { it.trigger == trigger }
                        if (idx >= 0) list[idx] = normalized else list.add(0, normalized)
                        shortcutCount++
                    }
                }
                prefs[Keys.SHORTCUTS_JSON] = encode(list)
            }
            if (incomingRules.isNotEmpty()) {
                val rules = (prefs[Keys.AUTOCORRECT_JSON]?.let(::decodeAutoCorrect) ?: STARTER_AUTOCORRECT_RULES)
                    .toMutableList()
                incomingRules.forEach { raw ->
                    val typo = normalizeTrigger(raw.typo)
                    val replacement = raw.replacement.trim()
                    if (typo.isNotEmpty() && replacement.isNotEmpty()) {
                        val normalized = raw.copy(typo = typo, replacement = replacement)
                        val idx = rules.indexOfFirst { it.typo == typo }
                        if (idx >= 0) rules[idx] = normalized else rules.add(0, normalized)
                        ruleCount++
                    }
                }
                prefs[Keys.AUTOCORRECT_JSON] = encodeAutoCorrect(rules)
            }
        }
        return shortcutCount to ruleCount
    }

    companion object {
        const val MAX_TRIGGER_LENGTH = 24
        const val MAX_EXPANSION_LENGTH = 1000

        private val PREFIX_SYMBOLS = setOf('/', ';', ':', '@', '!', '#')
        private val VARIABLE_REGEX = Regex("\\{\\{(date|time|datetime|day|clipboard)\\}\\}", RegexOption.IGNORE_CASE)

        val MACRO_PLACEHOLDERS: List<MacroPlaceholder> = listOf(
            MacroPlaceholder("{{date}}", "Date"),
            MacroPlaceholder("{{time}}", "Time"),
            MacroPlaceholder("{{datetime}}", "Date & Time"),
            MacroPlaceholder("{{day}}", "Weekday"),
            MacroPlaceholder("{{clipboard}}", "Clipboard"),
        )

        val STARTER_MACRO_PACK: List<TextShortcut> = listOf(
            TextShortcut(
                trigger = "/sig",
                expansion = "Best regards,\nKeyScribe User\nSent on {{date}}",
                category = MacroCategories.WORK,
                appendSpace = false,
            ),
            TextShortcut(
                trigger = "/meet",
                expansion = "Hi! Thanks for reaching out. Are you available to meet on {{day}} at {{time}}?",
                category = MacroCategories.WORK,
            ),
            TextShortcut(
                trigger = "/followup",
                expansion = "Just following up on my previous message from {{date}}. Let me know when you have a moment!",
                category = MacroCategories.WORK,
            ),
            TextShortcut(
                trigger = "/thanks",
                expansion = "Thank you so much for your help! Really appreciate it.",
                category = MacroCategories.REPLIES,
            ),
            TextShortcut(
                trigger = "/busy",
                expansion = "Sorry, I'm in the middle of something right now. I'll reply as soon as I'm free!",
                category = MacroCategories.REPLIES,
            ),
            TextShortcut(
                trigger = "/addr",
                expansion = "123 Main Street, Apt 4B\nCity, Postal Code",
                category = MacroCategories.CONTACT,
                appendSpace = false,
            ),
            TextShortcut(
                trigger = "/link",
                expansion = "Here is the link: {{clipboard}}",
                category = MacroCategories.REPLIES,
                appendSpace = true,
            ),
            TextShortcut(
                trigger = "/today",
                expansion = "{{day}}, {{date}} {{time}}",
                category = MacroCategories.GENERAL,
                appendSpace = true,
            ),
            TextShortcut(
                trigger = "/halo",
                expansion = "Halo! Terima kasih sudah menghubungi. Ada yang bisa saya bantu hari ini?",
                category = MacroCategories.REPLIES,
            ),
        )

        val GENZ_ID_SHORTCUTS: List<TextShortcut> = listOf(
            TextShortcut("ygy", "Ya guys ya", category = MacroCategories.SLANG),
            TextShortcut("otw", "On the way, bentar lagi nyampe!", category = MacroCategories.SLANG),
            TextShortcut("cmiiw", "Correct me if I'm wrong", category = MacroCategories.SLANG),
            TextShortcut("tbl", "Takut banget loh", category = MacroCategories.SLANG),
            TextShortcut("gws", "Get well soon, cepat sembuh ya!", category = MacroCategories.SLANG),
            TextShortcut("spil", "Spill dong bestie!", category = MacroCategories.SLANG),
            TextShortcut("skuy", "Yuk gaskeun sekarang!", category = MacroCategories.SLANG),
            TextShortcut("satset", "Sat-set gercep aman!", category = MacroCategories.SLANG),
            TextShortcut("mager", "Lagi mager banget nih", category = MacroCategories.SLANG),
            TextShortcut("fomo", "Takut ketinggalan tren (FOMO)", category = MacroCategories.SLANG),
            TextShortcut("jujur", "Jujurly valid no debat", category = MacroCategories.SLANG),
            TextShortcut("info", "Infokan lokasi & jam merapat", category = MacroCategories.SLANG),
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
            TextShortcut("omg", "Oh my goodness", category = MacroCategories.GENERAL),
            TextShortcut("omw", "On my way!", category = MacroCategories.REPLIES),
            TextShortcut("brb", "Be right back", category = MacroCategories.REPLIES),
            TextShortcut("thx", "Thank you so much!", category = MacroCategories.REPLIES),
            TextShortcut("ty", "Thank you!", category = MacroCategories.REPLIES),
            TextShortcut("lmk", "Let me know!", category = MacroCategories.REPLIES),
            TextShortcut("fyi", "For your information", category = MacroCategories.WORK),
            TextShortcut("idk", "I don't know", category = MacroCategories.GENERAL),
            TextShortcut("addr", "123 Main Street, City", category = MacroCategories.CONTACT),
            TextShortcut("sig", "Best regards,", category = MacroCategories.WORK),
            TextShortcut("mksh", "Terima kasih banyak!", category = MacroCategories.REPLIES),
            TextShortcut("slmt", "Selamat pagi!", category = MacroCategories.REPLIES),
        ) + GENZ_ID_SHORTCUTS.filterNot { g ->
            g.trigger in setOf("omg", "omw", "brb", "thx", "ty", "lmk", "fyi", "idk", "addr", "sig", "mksh", "slmt")
        }

        val STARTER_AUTOCORRECT_RULES: List<AutoCorrectRule> = GENZ_ID_AUTOCORRECT_RULES

        fun normalizeTrigger(raw: String): String =
            raw.trim().lowercase().replace(Regex("\\s+"), "")

        fun normalizeCategory(raw: String?): String {
            val cleaned = raw?.trim().orEmpty()
            return MacroCategories.ALL.firstOrNull { it.equals(cleaned, ignoreCase = true) }
                ?: MacroCategories.GENERAL
        }

        fun hasPrefixSymbol(token: String): Boolean =
            token.firstOrNull() in PREFIX_SYMBOLS

        fun hasDynamicVariables(template: String): Boolean =
            VARIABLE_REGEX.containsMatchIn(template)

        /**
         * Extracts the contiguous non-whitespace token immediately before the cursor,
         * preserving macro prefix characters such as `/`, `;`, `:`, `@`, `!`, and `#`.
         * Returns empty string when text ends with whitespace.
         */
        fun extractMacroTokenBeforeCursor(textBeforeCursor: String): String {
            if (textBeforeCursor.isEmpty() || textBeforeCursor.last().isWhitespace()) return ""
            var idx = textBeforeCursor.length - 1
            while (idx >= 0 && !textBeforeCursor[idx].isWhitespace()) {
                idx--
            }
            val raw = textBeforeCursor.substring(idx + 1)
            // Trim outer sentence punctuation like leading '(' or trailing ',' while keeping macro prefixes
            val trimmedStart = raw.trimStart { it in "([{\"'“‘" }
            return trimmedStart.trimEnd { it in ".,!?)]}\"'”’" }.ifEmpty { raw }
        }

        /**
         * Resolves dynamic placeholders inside a macro expansion (`{{date}}`, `{{time}}`,
         * `{{datetime}}`, `{{day}}`, `{{clipboard}}`) locally with zero network calls.
         */
        fun resolveMacros(
            template: String,
            clipboardText: String = "",
            nowMillis: Long = System.currentTimeMillis(),
            locale: Locale = Locale.getDefault(),
        ): String {
            if (!hasDynamicVariables(template)) return template
            val now = Date(nowMillis)
            val dateStr = SimpleDateFormat("yyyy-MM-dd", locale).format(now)
            val timeStr = SimpleDateFormat("HH:mm", locale).format(now)
            val dateTimeStr = SimpleDateFormat("yyyy-MM-dd HH:mm", locale).format(now)
            val dayStr = SimpleDateFormat("EEEE", locale).format(now)
            return VARIABLE_REGEX.replace(template) { m ->
                when (m.groupValues[1].lowercase(Locale.ROOT)) {
                    "date" -> dateStr
                    "time" -> timeStr
                    "datetime" -> dateTimeStr
                    "day" -> dayStr
                    "clipboard" -> clipboardText
                    else -> m.value
                }
            }
        }

        /**
         * Matches a typed word or prefix macro trigger against enabled shortcuts and mirrors
         * the user's casing safely (never shouting across multi-line, URL, email, or template expansions).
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
            if (clean.isEmpty()) return emptyList()
            val minLen = if (hasPrefixSymbol(clean)) 1 else 2
            if (clean.length < minLen) return emptyList()
            return shortcuts
                .asSequence()
                .filter { it.enabled && it.trigger.startsWith(clean) && it.trigger != clean }
                .sortedWith(compareByDescending<TextShortcut> { it.usageCount }.thenBy { it.trigger })
                .take(limit)
                .map { it.copy(expansion = applyCase(prefix, it.expansion)) }
                .toList()
        }

        private fun shouldPreserveExpansionCase(expansion: String): Boolean {
            if (expansion.contains('\n')) return true
            if (hasDynamicVariables(expansion)) return true
            if (expansion.contains("http://", ignoreCase = true) ||
                expansion.contains("https://", ignoreCase = true) ||
                expansion.contains("www.", ignoreCase = true)
            ) return true
            if (expansion.contains('@')) return true
            return false
        }

        private fun applyCase(typed: String, expansion: String): String {
            if (hasPrefixSymbol(typed) || shouldPreserveExpansionCase(expansion)) {
                return expansion
            }
            if (typed.length >= 2 && typed.all { it.isUpperCase() || !it.isLetter() } && typed.any { it.isLetter() }) {
                return expansion.uppercase()
            }
            if (typed.firstOrNull()?.isUpperCase() == true) {
                return expansion.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
            return expansion
        }

        internal fun encodeForStorage(list: List<TextShortcut>): String = encode(list)

        internal fun decodeFromStorage(raw: String): List<TextShortcut> = decode(raw)

        private fun encode(list: List<TextShortcut>): String {
            val arr = JSONArray()
            list.forEach { s ->
                arr.put(
                    JSONObject()
                        .put("t", s.trigger)
                        .put("e", s.expansion)
                        .put("on", s.enabled)
                        .put("cat", s.category)
                        .put("use", s.usageCount)
                        .put("last", s.lastUsedAt)
                        .put("sp", s.appendSpace)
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
                        add(
                            TextShortcut(
                                trigger = t,
                                expansion = e,
                                enabled = obj.optBoolean("on", true),
                                category = normalizeCategory(obj.optString("cat", MacroCategories.GENERAL)),
                                usageCount = obj.optInt("use", 0).coerceAtLeast(0),
                                lastUsedAt = obj.optLong("last", 0L).coerceAtLeast(0L),
                                appendSpace = obj.optBoolean("sp", true),
                            )
                        )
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
