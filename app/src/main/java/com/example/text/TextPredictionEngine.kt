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
import org.json.JSONObject
import java.io.IOException

private val Context.predictionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "keyscribe_predictions"
)

enum class SuggestionKind {
    SHORTCUT,
    WORD,
    NEXT_WORD,
}

data class SuggestionCandidate(
    val text: String,
    val kind: SuggestionKind,
    val replaceLength: Int = 0,
    val badge: String = "",
)

/**
 * Lightweight, zero-latency offline word prediction & completion engine
 * covering everyday English & Bahasa Indonesia plus locally learned word frequency
 * (strictly disabled on password and incognito fields).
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
            // Cap stored dictionary to keep DataStore compact & instant
            val trimmed = if (map.size > 400) {
                map.entries.sortedByDescending { it.value }.take(350).associate { it.key to it.value }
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
            "dinner", "water", "music", "movie", "photo", "video", "keyboard", "android", "settings", "battery",
            "friend", "family", "brother", "sister", "mother", "father", "team", "company", "start", "finish",
            "question", "answer", "problem", "solution", "perfect", "beautiful", "welcome", "congratulations",
            "understand", "remember", "important", "available", "together", "everything", "something", "anything",
        )

        private val ID_WORDS = listOf(
            "yang", "dan", "di", "ke", "dari", "ini", "itu", "untuk", "dengan", "tidak", "ada", "akan", "sudah",
            "bisa", "juga", "saya", "aku", "kamu", "kita", "kami", "mereka", "dia", "nya", "ya", "aja", "dong",
            "nih", "sih", "lah", "kalo", "kalau", "tapi", "tetapi", "karena", "atau", "lagi", "baru", "masih",
            "mau", "ingin", "harus", "perlu", "boleh", "bukan", "belum", "banget", "sekali", "lebih", "paling",
            "sangat", "semua", "banyak", "sedikit", "baik", "bagus", "keren", "mantap", "siap", "oke", "halo",
            "hai", "selamat", "pagi", "siang", "sore", "malam", "terima", "kasih", "makasih", "sama", "maaf",
            "permisi", "tolong", "apa", "kabar", "siapa", "kapan", "dimana", "kenapa", "mengapa", "bagaimana",
            "gimana", "dimana", "sekarang", "besok", "nanti", "kemarin", "hari", "minggu", "bulan", "tahun",
            "rumah", "kantor", "sekolah", "jalan", "alamat", "nomor", "pesan", "kirim", "buka", "simpan", "hapus",
            "tunggu", "sebentar", "datang", "pulang", "makan", "minum", "kopi", "tidur", "kerja", "belajar",
            "teman", "keluarga", "ibu", "ayah", "kakak", "adik", "waktu", "tempat", "uang", "harga", "benar",
            "salah", "mudah", "susah", "cepat", "lama", "besar", "kecil", "tinggi", "dekat", "jauh", "senang",
        )

        private val ALL_WORDS: List<String> = (EN_WORDS + ID_WORDS).distinct()

        private val BIGRAMS: Map<String, List<String>> = mapOf(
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
            "selamat" to listOf("pagi", "siang", "sore"),
            "terima" to listOf("kasih", "beres"),
            "apa" to listOf("kabar", "aja", "itu"),
            "sama" to listOf("sama", "kamu", "aku"),
            "lagi" to listOf("di", "apa", "kerja"),
            "sudah" to listOf("sampai", "makan", "oke"),
            "mau" to listOf("tanya", "ke", "makan"),
            "tolong" to listOf("kirim", "cek", "bantu"),
            "mohon" to listOf("maaf", "tunggu", "bantu"),
            "tunggu" to listOf("sebentar", "ya", "bentar"),
        )

        /**
         * Produces up to 4 crisp candidates (shortcut expansion first, then completions/next-word).
         */
        fun suggest(
            currentWord: String,
            previousWord: String,
            shortcuts: List<TextShortcut>,
            learnedWords: Map<String, Int> = emptyMap(),
            maxResults: Int = 4,
        ): List<SuggestionCandidate> {
            val out = mutableListOf<SuggestionCandidate>()
            val seen = mutableSetOf<String>()

            fun push(candidate: SuggestionCandidate) {
                val key = candidate.text.lowercase()
                if (out.size < maxResults && seen.add(key)) {
                    out.add(candidate)
                }
            }

            if (currentWord.isNotEmpty()) {
                // 1. Exact shortcut expansion takes top slot!
                val exact = TextShortcutsRepository.matchExpansion(currentWord, shortcuts)
                if (exact != null) {
                    push(
                        SuggestionCandidate(
                            text = exact.expansion,
                            kind = SuggestionKind.SHORTCUT,
                            replaceLength = currentWord.length,
                            badge = exact.trigger,
                        )
                    )
                }
                // 2. Prefix shortcut hints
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
                // 3. Learned + curated prefix completions
                val lower = currentWord.lowercase()
                val matchCapital = currentWord.first().isUpperCase()
                val learnedHits = learnedWords.entries
                    .filter { it.key.startsWith(lower) && it.key != lower }
                    .sortedByDescending { it.value }
                    .map { it.key }
                val baseHits = ALL_WORDS.filter { it.startsWith(lower) && it != lower }
                (learnedHits + baseHits).forEach { w ->
                    val display = if (matchCapital) w.replaceFirstChar { it.titlecase() } else w
                    push(
                        SuggestionCandidate(
                            text = display,
                            kind = SuggestionKind.WORD,
                            replaceLength = currentWord.length,
                        )
                    )
                }
            } else {
                // Next-word predictions right after Space
                val prev = previousWord.lowercase().trim()
                val hits = BIGRAMS[prev] ?: listOf("the", "I", "terima", "selamat")
                hits.forEach { w ->
                    push(SuggestionCandidate(text = w, kind = SuggestionKind.NEXT_WORD, replaceLength = 0))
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
