package com.example.text

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.shortLanguageCode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.io.IOException
import kotlin.math.min

private val Context.predictionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "keyscribe_predictions"
)

enum class SuggestionKind {
    SHORTCUT,
    AUTOCORRECT,
    WORD,
    NEXT_WORD,
}

data class SuggestionCandidate(
    val text: String,
    val kind: SuggestionKind,
    val replaceLength: Int = 0,
    val badge: String = "",
    val isBestFix: Boolean = false,
    val sourceLanguage: String = "",
)

/**
 * Lightweight, zero-latency offline multi-language word prediction, next-word bigram,
 * and fuzzy Damerau-Levenshtein autocorrect engine blended across the user's active
 * language profile (strictly disabled on password and incognito fields).
 */
class TextPredictionEngine(private val context: Context) {

    private object Keys {
        val USER_WORDS_JSON = stringPreferencesKey("user_word_freq_json")
    }

    val learnedWordsFlow: Flow<Map<String, Int>> = context.predictionDataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> decodeFreq(prefs[Keys.USER_WORDS_JSON].orEmpty()) }

    suspend fun recordWord(rawWord: String) {
        val w = rawWord.trim().lowercase()
        if (w.length < 2 || w.length > 28 || !w.all { it.isLetter() || it == '\'' || it == '-' }) return
        context.predictionDataStore.edit { prefs ->
            val map = decodeFreq(prefs[Keys.USER_WORDS_JSON].orEmpty()).toMutableMap()
            map[w] = (map[w] ?: 0) + 1
            val trimmed = if (map.size > 500) {
                map.entries.sortedByDescending { it.value }.take(420).associate { it.key to it.value }
            } else {
                map
            }
            prefs[Keys.USER_WORDS_JSON] = encodeFreq(trimmed)
        }
    }

    companion object {
        private val EN_WORDS = listOf(
            "the", "be", "to", "of", "and", "in", "that", "have", "it", "for", "not", "on", "with", "he", "as", "you",
            "do", "at", "this", "but", "his", "by", "from", "they", "we", "say", "her", "she", "or", "an", "will", "my",
            "one", "all", "would", "there", "their", "what", "so", "up", "out", "if", "about", "who", "get", "which",
            "go", "me", "when", "make", "can", "like", "time", "no", "just", "him", "know", "take", "people", "into",
            "year", "your", "good", "some", "could", "them", "see", "other", "than", "then", "now", "look", "only",
            "come", "its", "over", "think", "also", "back", "after", "use", "two", "how", "our", "work", "first",
            "well", "way", "even", "new", "want", "because", "any", "these", "give", "day", "most", "us", "hello",
            "hey", "thanks", "thank", "please", "sorry", "great", "awesome", "sure", "okay", "nice", "happy", "love",
            "today", "tomorrow", "tonight", "morning", "afternoon", "evening", "night", "weekend", "meeting", "call",
            "message", "email", "address", "phone", "number", "project", "update", "ready", "done", "check", "send",
            "share", "later", "soon", "here", "where", "very", "really", "always", "never", "maybe", "going", "need",
            "should", "before", "while", "during", "help", "wait", "home", "office", "school", "coffee", "lunch",
            "dinner", "water", "music", "movie", "photo", "video", "key", "keyboard", "android", "settings", "battery",
            "friend", "family", "brother", "sister", "mother", "father", "team", "company", "start", "finish",
            "question", "answer", "problem", "solution", "perfect", "beautiful", "welcome", "congratulations",
            "understand", "remember", "important", "available", "together", "everything", "something", "anything",
            "document", "table", "chart", "scanner", "report", "invoice", "receipt", "summary", "language", "voice",
        )

        private val ID_WORDS = listOf(
            "yang", "dan", "di", "ke", "dari", "ini", "itu", "untuk", "dengan", "tidak", "ada", "akan", "sudah",
            "bisa", "juga", "saya", "aku", "kamu", "kita", "kami", "mereka", "dia", "nya", "ya", "aja", "dong",
            "nih", "sih", "lah", "kalo", "kalau", "tapi", "tetapi", "karena", "atau", "lagi", "baru", "masih",
            "mau", "ingin", "harus", "perlu", "boleh", "bukan", "belum", "banget", "sekali", "lebih", "paling",
            "sangat", "semua", "banyak", "sedikit", "baik", "bagus", "keren", "mantap", "siap", "oke", "halo",
            "hai", "selamat", "pagi", "siang", "sore", "malam", "terima", "kasih", "makasih", "sama", "maaf",
            "permisi", "tolong", "apa", "kabar", "siapa", "kapan", "dimana", "kenapa", "mengapa", "bagaimana",
            "gimana", "sekarang", "besok", "nanti", "kemarin", "hari", "minggu", "bulan", "tahun", "rumah",
            "kantor", "sekolah", "jalan", "alamat", "nomor", "pesan", "kirim", "buka", "simpan", "hapus",
            "tunggu", "sebentar", "datang", "pulang", "makan", "minum", "kopi", "tidur", "kerja", "belajar",
            "teman", "keluarga", "ibu", "ayah", "kakak", "adik", "waktu", "tempat", "uang", "harga", "benar",
            "salah", "mudah", "susah", "cepat", "lama", "besar", "kecil", "tinggi", "dekat", "jauh", "senang",
            "dokumen", "laporan", "tabel", "grafik", "bahasa", "suara", "tulisan", "tangan", "matematika", "catatan",
            "mohon", "bantu", "cek", "sampai", "berangkat", "rapat", "jadwal", "penting", "selesai", "mulai",
            // Gen Z Indonesian kekinian lexicon
            "gue", "gw", "lo", "lu", "bestie", "besti", "slay", "vibes", "spill", "gas", "gaskeun", "gercep",
            "satset", "mager", "baper", "gabut", "kepo", "santuy", "santay", "cuan", "fomo", "healing", "ghosting",
            "bucin", "halu", "julid", "pansos", "receh", "salting", "savage", "flexing", "cringe", "valid", "relate",
            "skena", "kalcer", "jaksel", "jujurly", "literally", "sebenernya", "pokoknya", "gokil", "pecah", "parah",
            "kocak", "mantul", "ambyar", "gemoy", "skuy", "kuy", "ngab", "nongki", "ngopi", "mabar", "sabi",
            "gacor", "cuss", "redflag", "greenflag", "overthinking", "burnout", "selfreward", "checkout", "racun",
            "worthit", "rekomen", "infokan", "merapat", "nggak", "udah", "belom", "gitu", "gini", "kayak", "asli",
            "nodebat", "wfc", "wfh", "ootd", "ngabuburit", "staycation",
        )

        private val ES_WORDS = listOf(
            "hola", "gracias", "por", "favor", "buenos", "dias", "tardes", "noches", "como", "estas", "muy", "bien",
            "estoy", "para", "con", "una", "uno", "que", "pero", "mas", "donde", "cuando", "ahora", "mañana", "hoy",
            "trabajo", "casa", "amigo", "familia", "tiempo", "documento", "tabla", "foto", "mensaje", "enviar",
        )

        private val FR_WORDS = listOf(
            "bonjour", "merci", "beaucoup", "salut", "comment", "allez", "vous", "nous", "avec", "pour", "dans",
            "mais", "plus", "bien", "tres", "demain", "aujourd", "maison", "travail", "ami", "famille", "message",
            "document", "tableau", "envoyer", "demande", "temps", "toujours", "jamais", "peut", "etre",
        )

        private val DE_WORDS = listOf(
            "hallo", "danke", "bitte", "guten", "morgen", "abend", "wie", "geht", "sehr", "gut", "nicht", "und",
            "oder", "aber", "auch", "noch", "schon", "heute", "morgen", "arbeit", "haus", "freund", "familie",
            "nachricht", "senden", "dokument", "tabelle", "sprache", "immer", "gerne", "vielen",
        )

        private val DICTIONARIES: Map<String, List<String>> = mapOf(
            "en" to EN_WORDS,
            "id" to ID_WORDS,
            "es" to ES_WORDS,
            "fr" to FR_WORDS,
            "de" to DE_WORDS,
        )

        private val BIGRAMS_BY_LANG: Map<String, Map<String, List<String>>> = mapOf(
            "en" to mapOf(
                "how" to listOf("are", "about", "is"),
                "thank" to listOf("you", "god", "heavens"),
                "thanks" to listOf("for", "so", "a"),
                "i" to listOf("am", "will", "think"),
                "i'm" to listOf("on", "sorry", "going"),
                "see" to listOf("you", "ya", "later"),
                "good" to listOf("morning", "night", "luck"),
                "have" to listOf("a", "to", "you"),
                "can" to listOf("you", "we", "i"),
                "will" to listOf("be", "send", "check"),
                "please" to listOf("send", "let", "check"),
                "on" to listOf("my", "the", "it"),
                "my" to listOf("way", "friend", "phone"),
                "be" to listOf("right", "there", "careful"),
                "let" to listOf("me", "us", "him"),
                "me" to listOf("know", "too", "check"),
                "send" to listOf("me", "the", "it"),
                "are" to listOf("you", "we", "they"),
            ),
            "id" to mapOf(
                "selamat" to listOf("pagi", "siang", "sore", "malam"),
                "terima" to listOf("kasih", "beres"),
                "apa" to listOf("kabar", "aja", "itu"),
                "sama" to listOf("sama", "kamu", "aku"),
                "lagi" to listOf("di", "apa", "kerja"),
                "sudah" to listOf("sampai", "makan", "selesai"),
                "mau" to listOf("tanya", "ke", "makan"),
                "tolong" to listOf("kirim", "cek", "bantu"),
                "mohon" to listOf("maaf", "tunggu", "bantu"),
                "tunggu" to listOf("sebentar", "ya", "bentar"),
                "saya" to listOf("sudah", "mau", "akan"),
                "tidak" to listOf("apa-apa", "bisa", "ada"),
                "belum" to listOf("bisa", "sempat", "ada"),
                "bisa" to listOf("bantu", "kirim", "tolong"),
                "spill" to listOf("dong", "bestie", "infonya"),
                "jujurly" to listOf("keren", "banget", "valid"),
                "mager" to listOf("banget", "nih", "parah"),
                "gaskeun" to listOf("bestie", "nongki", "mabar"),
                "bucin" to listOf("banget", "parah", "nih"),
                "valid" to listOf("banget", "nodebat", "parah"),
                "literally" to listOf("keren", "banget", "relate"),
                "vibes" to listOf("positif", "skena", "santuy"),
                "gue" to listOf("otw", "mager", "jujurly"),
            ),
            "es" to mapOf(
                "buenos" to listOf("dias", "tardes"),
                "por" to listOf("favor"),
                "muchas" to listOf("gracias"),
                "como" to listOf("estas"),
            ),
            "fr" to mapOf(
                "merci" to listOf("beaucoup"),
                "comment" to listOf("allez"),
                "s'il" to listOf("vous"),
            ),
            "de" to mapOf(
                "guten" to listOf("morgen", "abend"),
                "vielen" to listOf("danke"),
                "wie" to listOf("geht"),
            ),
        )

        private val DEFAULT_NEXT_BY_LANG: Map<String, List<String>> = mapOf(
            "en" to listOf("the", "I", "please", "thanks"),
            "id" to listOf("yang", "terima", "selamat", "saya"),
            "es" to listOf("hola", "gracias", "por"),
            "fr" to listOf("bonjour", "merci", "vous"),
            "de" to listOf("hallo", "danke", "bitte"),
        )

        private fun activeWordPool(activeLanguages: Set<String>): List<Pair<String, String>> {
            val codes = activeLanguages.map { shortLanguageCode(it) }.distinct()
                .ifEmpty { listOf("en", "id") }
            val result = mutableListOf<Pair<String, String>>()
            val seen = mutableSetOf<String>()
            codes.forEach { code ->
                val words = DICTIONARIES[code] ?: return@forEach
                words.forEach { w ->
                    if (seen.add(w)) result.add(w to code)
                }
            }
            if (result.isEmpty()) {
                EN_WORDS.forEach { result.add(it to "en") }
                ID_WORDS.forEach { if (seen.add(it)) result.add(it to "id") }
            }
            return result
        }

        private fun matchCase(template: String, word: String): String = when {
            template.length > 1 && template.all { it.isUpperCase() } -> word.uppercase()
            template.firstOrNull()?.isUpperCase() == true -> word.replaceFirstChar { it.titlecase() }
            else -> word
        }

        /**
         * Fast Damerau-Levenshtein distance supporting adjacent transpositions (e.g. `hte` ↔ `the`).
         */
        fun damerauLevenshtein(a: String, b: String): Int {
            val la = a.length
            val lb = b.length
            if (la == 0) return lb
            if (lb == 0) return la
            val dp = Array(la + 1) { IntArray(lb + 1) }
            for (i in 0..la) dp[i][0] = i
            for (j in 0..lb) dp[0][j] = j
            for (i in 1..la) {
                for (j in 1..lb) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    var value = min(
                        min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                        dp[i - 1][j - 1] + cost,
                    )
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                        value = min(value, dp[i - 2][j - 2] + 1)
                    }
                    dp[i][j] = value
                }
            }
            return dp[la][lb]
        }

        /**
         * Returns the strongest fuzzy autocorrect candidate if [currentWord] looks misspelled
         * against the active languages + learned user dictionary.
         */
        fun bestAutoCorrect(
            currentWord: String,
            activeLanguages: Set<String> = setOf("en-US", "id-ID"),
            learnedWords: Map<String, Int> = emptyMap(),
            customAutoCorrectRules: List<AutoCorrectRule> = emptyList(),
        ): SuggestionCandidate? {
            if (currentWord.length < 2 || !currentWord.all { it.isLetter() || it == '\'' }) return null
            val customMatch = TextShortcutsRepository.matchAutoCorrect(currentWord, customAutoCorrectRules)
            if (customMatch != null) {
                return SuggestionCandidate(
                    text = customMatch.replacement,
                    kind = SuggestionKind.AUTOCORRECT,
                    replaceLength = currentWord.length,
                    badge = "dict",
                    isBestFix = true,
                    sourceLanguage = "dict",
                )
            }
            if (currentWord.length < 3) return null
            val lower = currentWord.lowercase()
            val pool = activeWordPool(activeLanguages)
            val wordSet = pool.mapTo(mutableSetOf()) { it.first }
            if (lower in wordSet || lower in learnedWords.keys) return null

            val maxDist = if (lower.length <= 5) 1 else 2
            var bestWord: String? = null
            var bestLang = ""
            var bestScore = Int.MAX_VALUE

            // Prefer learned words slightly by giving -1 bonus on tie-breakers
            learnedWords.forEach { (w, freq) ->
                if (kotlin.math.abs(w.length - lower.length) <= maxDist) {
                    val d = damerauLevenshtein(lower, w)
                    if (d in 1..maxDist) {
                        val score = d * 100 - min(freq, 20)
                        if (score < bestScore) {
                            bestScore = score
                            bestWord = w
                            bestLang = "user"
                        }
                    }
                }
            }

            pool.forEach { (w, lang) ->
                if (kotlin.math.abs(w.length - lower.length) <= maxDist) {
                    val d = damerauLevenshtein(lower, w)
                    if (d in 1..maxDist) {
                        val firstMatchBonus = if (w.first() == lower.first()) -8 else 0
                        val score = d * 100 + firstMatchBonus + kotlin.math.abs(w.length - lower.length) * 4
                        if (score < bestScore) {
                            bestScore = score
                            bestWord = w
                            bestLang = lang
                        }
                    }
                }
            }

            val winner = bestWord ?: return null
            return SuggestionCandidate(
                text = matchCase(currentWord, winner),
                kind = SuggestionKind.AUTOCORRECT,
                replaceLength = currentWord.length,
                isBestFix = true,
                sourceLanguage = bestLang,
            )
        }

        /**
         * Produces up to [maxResults] ranked suggestions blended across [activeLanguages]:
         * 1. Exact/prefix shortcut expansions
         * 2. Highlighted fuzzy autocorrect fix (when [autocorrectEnabled] is true)
         * 3. Learned + curated prefix completions
         * 4. Context-aware next-word bigram hints when [currentWord] is empty
         */
        fun suggest(
            currentWord: String,
            previousWord: String,
            shortcuts: List<TextShortcut>,
            learnedWords: Map<String, Int> = emptyMap(),
            activeLanguages: Set<String> = setOf("en-US", "id-ID"),
            autocorrectEnabled: Boolean = true,
            maxResults: Int = 4,
            customAutoCorrectRules: List<AutoCorrectRule> = emptyList(),
            rawTokenBeforeCursor: String = "",
        ): List<SuggestionCandidate> {
            val out = mutableListOf<SuggestionCandidate>()
            val seen = mutableSetOf<String>()

            fun push(candidate: SuggestionCandidate) {
                val key = candidate.text.lowercase()
                if (out.size < maxResults && seen.add(key)) {
                    out.add(candidate)
                }
            }

            val macroToken = rawTokenBeforeCursor.trim()
            if (macroToken.isNotEmpty() && TextShortcutsRepository.hasPrefixSymbol(macroToken)) {
                val exactMacro = TextShortcutsRepository.matchExpansion(macroToken, shortcuts)
                if (exactMacro != null) {
                    push(
                        SuggestionCandidate(
                            text = exactMacro.expansion,
                            kind = SuggestionKind.SHORTCUT,
                            replaceLength = macroToken.length,
                            badge = exactMacro.trigger,
                            isBestFix = true,
                        )
                    )
                }
                TextShortcutsRepository.prefixMatches(macroToken, shortcuts, limit = maxResults).forEach { m ->
                    push(
                        SuggestionCandidate(
                            text = m.expansion,
                            kind = SuggestionKind.SHORTCUT,
                            replaceLength = macroToken.length,
                            badge = m.trigger,
                        )
                    )
                }
                if (out.isNotEmpty()) return out
            }

            if (currentWord.isNotEmpty()) {
                // 1. Exact shortcut expansion
                val exact = TextShortcutsRepository.matchExpansion(currentWord, shortcuts)
                if (exact != null) {
                    push(
                        SuggestionCandidate(
                            text = exact.expansion,
                            kind = SuggestionKind.SHORTCUT,
                            replaceLength = currentWord.length,
                            badge = exact.trigger,
                            isBestFix = true,
                        )
                    )
                }

                // 2. Highlighted custom auto-correction or fuzzy typo fix
                if (autocorrectEnabled) {
                    bestAutoCorrect(
                        currentWord = currentWord,
                        activeLanguages = activeLanguages,
                        learnedWords = learnedWords,
                        customAutoCorrectRules = customAutoCorrectRules,
                    )?.let { push(it) }
                }

                // 3. Prefix shortcut hints
                TextShortcutsRepository.prefixMatches(currentWord, shortcuts, limit = 1).forEach { s ->
                    push(
                        SuggestionCandidate(
                            text = s.expansion,
                            kind = SuggestionKind.SHORTCUT,
                            replaceLength = currentWord.length,
                            badge = s.trigger,
                        )
                    )
                }

                // 4. Learned + active-language prefix completions
                val lower = currentWord.lowercase()
                val learnedHits = learnedWords.entries
                    .filter { it.key.startsWith(lower) && it.key != lower }
                    .sortedByDescending { it.value }
                    .map { it.key to "user" }
                val baseHits = activeWordPool(activeLanguages)
                    .filter { it.first.startsWith(lower) && it.first != lower }
                val hasBest = out.any { it.isBestFix }
                (learnedHits + baseHits).forEachIndexed { idx, (w, lang) ->
                    push(
                        SuggestionCandidate(
                            text = matchCase(currentWord, w),
                            kind = SuggestionKind.WORD,
                            replaceLength = currentWord.length,
                            isBestFix = !hasBest && idx == 0 && out.isEmpty(),
                            sourceLanguage = lang,
                        )
                    )
                }
            } else {
                // Next-word predictions right after Space across all active languages
                val prev = previousWord.lowercase().trim()
                val codes = activeLanguages.map { shortLanguageCode(it) }.distinct()
                    .ifEmpty { listOf("en", "id") }
                var foundBigram = false
                codes.forEach { code ->
                    val hits = BIGRAMS_BY_LANG[code]?.get(prev).orEmpty()
                    if (hits.isNotEmpty()) {
                        foundBigram = true
                        hits.forEach { w ->
                            push(
                                SuggestionCandidate(
                                    text = w,
                                    kind = SuggestionKind.NEXT_WORD,
                                    replaceLength = 0,
                                    sourceLanguage = code,
                                )
                            )
                        }
                    }
                }
                if (!foundBigram || out.size < 2) {
                    codes.forEach { code ->
                        DEFAULT_NEXT_BY_LANG[code].orEmpty().forEach { w ->
                            push(
                                SuggestionCandidate(
                                    text = w,
                                    kind = SuggestionKind.NEXT_WORD,
                                    replaceLength = 0,
                                    sourceLanguage = code,
                                )
                            )
                        }
                    }
                }
            }
            return out
        }

        private fun encodeFreq(map: Map<String, Int>): String {
            val obj = JSONObject()
            map.forEach { (k, v) -> obj.put(k, v) }
            return obj.toString()
        }

        private fun decodeFreq(raw: String): Map<String, Int> {
            if (raw.isBlank()) return emptyMap()
            return runCatching {
                val obj = JSONObject(raw)
                val map = mutableMapOf<String, Int>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    map[k] = obj.optInt(k, 1)
                }
                map
            }.getOrDefault(emptyMap())
        }
    }
}
