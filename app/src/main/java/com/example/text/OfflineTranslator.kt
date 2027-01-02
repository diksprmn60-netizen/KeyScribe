package com.example.text

/**
 * Direction mode for the offline EN <-> ID phrase translator.
 */
enum class TranslateDirection(val shortLabel: String, val displayLabel: String) {
    AUTO("AUTO", "Auto EN↔ID"),
    EN_TO_ID("EN→ID", "English → Indonesian"),
    ID_TO_EN("ID→EN", "Indonesian → English"),
}

data class TranslationResult(
    val sourceText: String,
    val translatedText: String,
    val detectedSource: String,
    val targetLanguage: String,
    val matchedEntries: Int,
    val totalTokens: Int,
    val directionUsed: TranslateDirection,
) {
    val coveragePercent: Int
        get() = if (totalTokens <= 0) 0 else ((matchedEntries * 100) / totalTokens).coerceIn(0, 100)
}

/**
 * 100% offline, deterministic EN <-> ID phrase & word translator.
 * Uses longest-match multi-word phrase lookup first, then word-by-word lookup
 * with capitalization and punctuation preservation. Zero network or LLM calls.
 */
object OfflineTranslator {

    private val EN_TO_ID_PHRASES: List<Pair<String, String>> = listOf(
        "thank you very much" to "terima kasih banyak",
        "thank you so much" to "terima kasih banyak",
        "see you tomorrow" to "sampai jumpa besok",
        "see you later" to "sampai jumpa nanti",
        "see you soon" to "sampai ketemu segera",
        "nice to meet you" to "senang bertemu denganmu",
        "how are you" to "apa kabar",
        "good morning" to "selamat pagi",
        "good afternoon" to "selamat siang",
        "good evening" to "selamat malam",
        "good night" to "selamat tidur",
        "happy birthday" to "selamat ulang tahun",
        "on my way" to "sedang di jalan",
        "let me know" to "kabari saya",
        "take care" to "hati-hati di jalan",
        "excuse me" to "permisi",
        "i am sorry" to "saya minta maaf",
        "i'm sorry" to "saya minta maaf",
        "no problem" to "tidak masalah",
        "you are welcome" to "sama-sama",
        "you're welcome" to "sama-sama",
        "have a nice day" to "semoga harimu menyenangkan",
        "please wait" to "mohon tunggu",
        "wait a moment" to "tunggu sebentar",
        "right now" to "sekarang juga",
        "as soon as possible" to "secepat mungkin",
        "thank you" to "terima kasih",
        "got it" to "siap mengerti",
        "i understand" to "saya mengerti",
        "i don't know" to "saya tidak tahu",
        "i do not know" to "saya tidak tahu",
        "i don't understand" to "saya tidak mengerti",
        "can you help me" to "bisa bantu saya",
        "help me" to "bantu saya",
        "how much" to "berapa harganya",
        "where is" to "di mana",
        "what time" to "jam berapa",
        "this morning" to "pagi ini",
        "this afternoon" to "siang ini",
        "this evening" to "malam ini",
        "next week" to "minggu depan",
        "last week" to "minggu lalu",
        "last night" to "tadi malam",
        "of course" to "tentu saja",
        "by the way" to "ngomong-ngomong",
        "for example" to "misalnya",
        "in progress" to "sedang dikerjakan",
        "best regards" to "salam hangat",
        "kind regards" to "salam hormat",
        "attached file" to "file terlampir",
        "please check" to "mohon dicek",
        "please send" to "mohon kirimkan",
        "send me" to "kirimkan ke saya",
        "call me" to "telepon saya",
        "text me" to "chat saya",
        "free time" to "waktu luang",
        "busy right now" to "sedang sibuk sekarang",
        "i agree" to "saya setuju",
        "sounds good" to "kedengarannya bagus",
        "make sure" to "pastikan",
        "keep in touch" to "tetap berkabar",
        "long time no see" to "lama tidak bertemu",
        "look forward to" to "menantikan",
    ).sortedByDescending { it.first.length }

    private val ID_TO_EN_PHRASES: List<Pair<String, String>> = listOf(
        "terima kasih banyak" to "thank you very much",
        "sama-sama" to "you're welcome",
        "sama sama" to "you're welcome",
        "sampai jumpa besok" to "see you tomorrow",
        "sampai jumpa nanti" to "see you later",
        "sampai ketemu segera" to "see you soon",
        "sampai jumpa" to "see you",
        "senang bertemu denganmu" to "nice to meet you",
        "apa kabar" to "how are you",
        "selamat pagi" to "good morning",
        "selamat siang" to "good afternoon",
        "selamat sore" to "good afternoon",
        "selamat malam" to "good evening",
        "selamat tidur" to "good night",
        "selamat ulang tahun" to "happy birthday",
        "sedang di jalan" to "on my way",
        "lagi di jalan" to "on my way",
        "kabari saya" to "let me know",
        "kabarin ya" to "let me know",
        "hati-hati di jalan" to "take care",
        "saya minta maaf" to "I am sorry",
        "mohon maaf" to "my apologies",
        "tidak masalah" to "no problem",
        "gak papa" to "no problem",
        "tidak apa-apa" to "it's okay",
        "mohon tunggu" to "please wait",
        "tunggu sebentar" to "wait a moment",
        "sekarang juga" to "right now",
        "secepat mungkin" to "as soon as possible",
        "terima kasih" to "thank you",
        "makasih banyak" to "thank you so much",
        "saya mengerti" to "I understand",
        "saya tidak tahu" to "I don't know",
        "saya tidak mengerti" to "I don't understand",
        "tidak tahu" to "don't know",
        "bisa bantu saya" to "can you help me",
        "bantu saya" to "help me",
        "berapa harganya" to "how much is it",
        "jam berapa" to "what time",
        "di mana" to "where is",
        "pagi ini" to "this morning",
        "siang ini" to "this afternoon",
        "malam ini" to "this evening",
        "minggu depan" to "next week",
        "minggu lalu" to "last week",
        "tadi malam" to "last night",
        "tentu saja" to "of course",
        "ngomong-ngomong" to "by the way",
        "sedang dikerjakan" to "in progress",
        "salam hangat" to "best regards",
        "salam hormat" to "kind regards",
        "mohon dicek" to "please check",
        "mohon kirimkan" to "please send",
        "kirimkan ke saya" to "send me",
        "telepon saya" to "call me",
        "waktu luang" to "free time",
        "saya setuju" to "I agree",
        "lama tidak bertemu" to "long time no see",
        "bisa tolong" to "could you please",
        "sudah selesai" to "already finished",
        "belum selesai" to "not finished yet",
        "nanti saya kabari" to "I'll let you know later",
        "siap laksanakan" to "ready to proceed",
        "kalau boleh tahu" to "if I may ask",
        "sebentar ya" to "just a moment",
    ).sortedByDescending { it.first.length }

    private val EN_TO_ID_WORDS: Map<String, String> = mapOf(
        "i" to "saya",
        "me" to "saya",
        "my" to "saya",
        "we" to "kami",
        "us" to "kami",
        "our" to "kami",
        "you" to "kamu",
        "your" to "kamu",
        "they" to "mereka",
        "them" to "mereka",
        "their" to "mereka",
        "he" to "dia",
        "him" to "dia",
        "she" to "dia",
        "her" to "dia",
        "it" to "itu",
        "this" to "ini",
        "that" to "itu",
        "these" to "ini",
        "those" to "itu",
        "here" to "di sini",
        "there" to "di sana",
        "hello" to "halo",
        "hi" to "hai",
        "hey" to "hai",
        "bye" to "sampai jumpa",
        "goodbye" to "selamat tinggal",
        "yes" to "ya",
        "no" to "tidak",
        "not" to "tidak",
        "maybe" to "mungkin",
        "please" to "tolong",
        "thanks" to "makasih",
        "sorry" to "maaf",
        "okay" to "oke",
        "ok" to "oke",
        "sure" to "tentu",
        "great" to "hebat",
        "good" to "bagus",
        "bad" to "buruk",
        "nice" to "bagus",
        "happy" to "senang",
        "sad" to "sedih",
        "angry" to "marah",
        "tired" to "capek",
        "hungry" to "lapar",
        "thirsty" to "haus",
        "busy" to "sibuk",
        "free" to "luang",
        "ready" to "siap",
        "done" to "selesai",
        "finished" to "selesai",
        "open" to "buka",
        "close" to "tutup",
        "start" to "mulai",
        "stop" to "berhenti",
        "send" to "kirim",
        "receive" to "terima",
        "check" to "cek",
        "save" to "simpan",
        "delete" to "hapus",
        "edit" to "ubah",
        "copy" to "salin",
        "paste" to "tempel",
        "share" to "bagikan",
        "download" to "unduh",
        "upload" to "unggah",
        "update" to "perbarui",
        "help" to "bantu",
        "wait" to "tunggu",
        "come" to "datang",
        "go" to "pergi",
        "home" to "rumah",
        "office" to "kantor",
        "work" to "kerja",
        "meeting" to "rapat",
        "schedule" to "jadwal",
        "project" to "proyek",
        "task" to "tugas",
        "report" to "laporan",
        "document" to "dokumen",
        "file" to "berkas",
        "message" to "pesan",
        "email" to "surel",
        "phone" to "telepon",
        "number" to "nomor",
        "address" to "alamat",
        "name" to "nama",
        "password" to "kata sandi",
        "account" to "akun",
        "settings" to "pengaturan",
        "language" to "bahasa",
        "voice" to "suara",
        "keyboard" to "papan ketik",
        "translate" to "terjemahkan",
        "today" to "hari ini",
        "tomorrow" to "besok",
        "yesterday" to "kemarin",
        "now" to "sekarang",
        "later" to "nanti",
        "soon" to "segera",
        "always" to "selalu",
        "never" to "tidak pernah",
        "sometimes" to "kadang-kadang",
        "morning" to "pagi",
        "afternoon" to "siang",
        "evening" to "malam",
        "night" to "malam",
        "day" to "hari",
        "week" to "minggu",
        "month" to "bulan",
        "year" to "tahun",
        "time" to "waktu",
        "minute" to "menit",
        "hour" to "jam",
        "money" to "uang",
        "price" to "harga",
        "pay" to "bayar",
        "buy" to "beli",
        "sell" to "jual",
        "food" to "makanan",
        "eat" to "makan",
        "drink" to "minum",
        "water" to "air",
        "coffee" to "kopi",
        "tea" to "teh",
        "lunch" to "makan siang",
        "dinner" to "makan malam",
        "breakfast" to "sarapan",
        "friend" to "teman",
        "family" to "keluarga",
        "mother" to "ibu",
        "father" to "ayah",
        "brother" to "saudara",
        "sister" to "saudari",
        "school" to "sekolah",
        "study" to "belajar",
        "learn" to "belajar",
        "read" to "baca",
        "write" to "tulis",
        "speak" to "bicara",
        "listen" to "dengar",
        "know" to "tahu",
        "think" to "pikir",
        "want" to "mau",
        "need" to "perlu",
        "like" to "suka",
        "love" to "cinta",
        "have" to "punya",
        "make" to "buat",
        "give" to "beri",
        "take" to "ambil",
        "see" to "lihat",
        "look" to "lihat",
        "find" to "cari",
        "ask" to "tanya",
        "answer" to "jawab",
        "question" to "pertanyaan",
        "problem" to "masalah",
        "solution" to "solusi",
        "important" to "penting",
        "fast" to "cepat",
        "slow" to "lambat",
        "easy" to "mudah",
        "hard" to "sulit",
        "big" to "besar",
        "small" to "kecil",
        "new" to "baru",
        "old" to "lama",
        "hot" to "panas",
        "cold" to "dingin",
        "near" to "dekat",
        "far" to "jauh",
        "left" to "kiri",
        "right" to "kanan",
        "up" to "atas",
        "down" to "bawah",
        "and" to "dan",
        "or" to "atau",
        "but" to "tapi",
        "because" to "karena",
        "with" to "dengan",
        "without" to "tanpa",
        "for" to "untuk",
        "from" to "dari",
        "to" to "ke",
        "in" to "di",
        "at" to "di",
        "on" to "pada",
        "about" to "tentang",
        "very" to "sangat",
        "really" to "benar-benar",
        "already" to "sudah",
        "still" to "masih",
        "also" to "juga",
        "again" to "lagi",
        "only" to "hanya",
        "all" to "semua",
        "many" to "banyak",
        "more" to "lebih",
        "less" to "kurang",
        "can" to "bisa",
        "will" to "akan",
        "should" to "sebaiknya",
        "must" to "harus",
        "what" to "apa",
        "who" to "siapa",
        "where" to "di mana",
        "when" to "kapan",
        "why" to "kenapa",
        "how" to "bagaimana",
    )

    private val ID_TO_EN_WORDS: Map<String, String> = mapOf(
        "saya" to "I",
        "aku" to "I",
        "gue" to "I",
        "gw" to "I",
        "kamu" to "you",
        "anda" to "you",
        "lu" to "you",
        "lo" to "you",
        "kami" to "we",
        "kita" to "we",
        "mereka" to "they",
        "dia" to "he/she",
        "ini" to "this",
        "itu" to "that",
        "halo" to "hello",
        "hai" to "hi",
        "ya" to "yes",
        "iya" to "yes",
        "tidak" to "no",
        "nggak" to "no",
        "gak" to "not",
        "bukan" to "not",
        "belum" to "not yet",
        "sudah" to "already",
        "udah" to "already",
        "mungkin" to "maybe",
        "tolong" to "please",
        "mohon" to "please",
        "permisi" to "excuse me",
        "maaf" to "sorry",
        "makasih" to "thanks",
        "terima" to "receive",
        "kasih" to "give",
        "oke" to "okay",
        "siap" to "ready",
        "tentu" to "sure",
        "bagus" to "good",
        "baik" to "good",
        "hebat" to "great",
        "keren" to "cool",
        "mantap" to "awesome",
        "buruk" to "bad",
        "senang" to "happy",
        "sedih" to "sad",
        "marah" to "angry",
        "capek" to "tired",
        "lelah" to "tired",
        "lapar" to "hungry",
        "haus" to "thirsty",
        "sibuk" to "busy",
        "luang" to "free",
        "selesai" to "done",
        "buka" to "open",
        "tutup" to "close",
        "mulai" to "start",
        "berhenti" to "stop",
        "kirim" to "send",
        "cek" to "check",
        "simpan" to "save",
        "hapus" to "delete",
        "ubah" to "edit",
        "salin" to "copy",
        "tempel" to "paste",
        "bagikan" to "share",
        "unduh" to "download",
        "unggah" to "upload",
        "perbarui" to "update",
        "bantu" to "help",
        "tunggu" to "wait",
        "sebentar" to "a moment",
        "datang" to "come",
        "pergi" to "go",
        "pulang" to "go home",
        "rumah" to "home",
        "kantor" to "office",
        "kerja" to "work",
        "rapat" to "meeting",
        "jadwal" to "schedule",
        "proyek" to "project",
        "tugas" to "task",
        "laporan" to "report",
        "dokumen" to "document",
        "berkas" to "file",
        "pesan" to "message",
        "surel" to "email",
        "telepon" to "phone",
        "nomor" to "number",
        "alamat" to "address",
        "nama" to "name",
        "akun" to "account",
        "pengaturan" to "settings",
        "bahasa" to "language",
        "suara" to "voice",
        "terjemahkan" to "translate",
        "besok" to "tomorrow",
        "kemarin" to "yesterday",
        "sekarang" to "now",
        "nanti" to "later",
        "segera" to "soon",
        "selalu" to "always",
        "pagi" to "morning",
        "siang" to "afternoon",
        "sore" to "afternoon",
        "malam" to "night",
        "hari" to "day",
        "minggu" to "week",
        "bulan" to "month",
        "tahun" to "year",
        "waktu" to "time",
        "menit" to "minute",
        "jam" to "hour",
        "uang" to "money",
        "harga" to "price",
        "bayar" to "pay",
        "beli" to "buy",
        "jual" to "sell",
        "makanan" to "food",
        "makan" to "eat",
        "minum" to "drink",
        "air" to "water",
        "kopi" to "coffee",
        "teh" to "tea",
        "sarapan" to "breakfast",
        "teman" to "friend",
        "keluarga" to "family",
        "ibu" to "mother",
        "ayah" to "father",
        "sekolah" to "school",
        "belajar" to "study",
        "baca" to "read",
        "tulis" to "write",
        "bicara" to "speak",
        "dengar" to "listen",
        "tahu" to "know",
        "pikir" to "think",
        "mau" to "want",
        "ingin" to "want",
        "perlu" to "need",
        "butuh" to "need",
        "suka" to "like",
        "cinta" to "love",
        "punya" to "have",
        "buat" to "make",
        "beri" to "give",
        "ambil" to "take",
        "lihat" to "see",
        "cari" to "find",
        "tanya" to "ask",
        "jawab" to "answer",
        "pertanyaan" to "question",
        "masalah" to "problem",
        "solusi" to "solution",
        "penting" to "important",
        "cepat" to "fast",
        "lambat" to "slow",
        "mudah" to "easy",
        "sulit" to "hard",
        "susah" to "hard",
        "besar" to "big",
        "kecil" to "small",
        "baru" to "new",
        "lama" to "old",
        "panas" to "hot",
        "dingin" to "cold",
        "dekat" to "near",
        "jauh" to "far",
        "kiri" to "left",
        "kanan" to "right",
        "atas" to "up",
        "bawah" to "down",
        "dan" to "and",
        "atau" to "or",
        "tapi" to "but",
        "tetapi" to "but",
        "karena" to "because",
        "dengan" to "with",
        "tanpa" to "without",
        "untuk" to "for",
        "dari" to "from",
        "ke" to "to",
        "di" to "in",
        "pada" to "on",
        "tentang" to "about",
        "sangat" to "very",
        "banget" to "really",
        "masih" to "still",
        "juga" to "also",
        "lagi" to "again",
        "hanya" to "only",
        "cuma" to "only",
        "semua" to "all",
        "banyak" to "many",
        "lebih" to "more",
        "kurang" to "less",
        "bisa" to "can",
        "akan" to "will",
        "harus" to "must",
        "sebaiknya" to "should",
        "yang" to "that",
        "apa" to "what",
        "siapa" to "who",
        "dimana" to "where",
        "kapan" to "when",
        "kenapa" to "why",
        "mengapa" to "why",
        "bagaimana" to "how",
        "gimana" to "how",
        "sedang" to "currently",
        "mager" to "lazy",
        "gercep" to "quick",
        "santuy" to "relaxed",
        "otw" to "on the way",
    )

    private val EN_STOPWORDS = setOf(
        "the", "is", "are", "am", "was", "were", "be", "to", "of", "and", "in", "for",
        "on", "with", "you", "your", "my", "me", "we", "our", "they", "have", "please",
        "thank", "thanks", "good", "morning", "tomorrow", "later", "need", "want", "will",
        "can", "this", "that", "how", "what", "where", "when", "why", "sorry", "hello",
    )

    private val ID_STOPWORDS = setOf(
        "yang", "dan", "di", "ke", "dari", "ini", "itu", "untuk", "dengan", "tidak",
        "saya", "aku", "kamu", "kita", "kami", "bisa", "sudah", "belum", "akan", "tolong",
        "mohon", "terima", "kasih", "makasih", "selamat", "pagi", "siang", "malam", "besok",
        "nanti", "apa", "kabar", "siapa", "kapan", "dimana", "kenapa", "gimana", "gak", "nggak",
        "udah", "banget", "lagi", "sedang", "mau", "harus", "sama", "maaf",
    )

    /**
     * Detects whether [text] is predominantly Indonesian ("id") or English ("en").
     */
    fun detectLanguage(text: String): String {
        val tokens = tokenizeWords(text.lowercase())
        if (tokens.isEmpty()) return "en"
        var enScore = 0
        var idScore = 0
        for (token in tokens) {
            if (token in EN_STOPWORDS) enScore += 2
            else if (token in EN_TO_ID_WORDS) enScore += 1
            if (token in ID_STOPWORDS) idScore += 2
            else if (token in ID_TO_EN_WORDS) idScore += 1
        }
        return if (idScore > enScore) "id" else "en"
    }

    /**
     * Translates [text] offline using longest-match phrases followed by word tokens.
     * Unknown words/names/numbers are preserved as-is.
     */
    fun translate(
        text: String,
        direction: TranslateDirection = TranslateDirection.AUTO,
    ): TranslationResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            val target = if (direction == TranslateDirection.ID_TO_EN) "en" else "id"
            val source = if (target == "id") "en" else "id"
            return TranslationResult(
                sourceText = "",
                translatedText = "",
                detectedSource = source,
                targetLanguage = target,
                matchedEntries = 0,
                totalTokens = 0,
                directionUsed = if (direction == TranslateDirection.AUTO) TranslateDirection.EN_TO_ID else direction,
            )
        }

        val resolvedDirection = when (direction) {
            TranslateDirection.AUTO -> {
                if (detectLanguage(trimmed) == "id") TranslateDirection.ID_TO_EN
                else TranslateDirection.EN_TO_ID
            }
            else -> direction
        }

        val sourceLang = if (resolvedDirection == TranslateDirection.EN_TO_ID) "en" else "id"
        val targetLang = if (resolvedDirection == TranslateDirection.EN_TO_ID) "id" else "en"
        val phrases = if (resolvedDirection == TranslateDirection.EN_TO_ID) EN_TO_ID_PHRASES else ID_TO_EN_PHRASES
        val words = if (resolvedDirection == TranslateDirection.EN_TO_ID) EN_TO_ID_WORDS else ID_TO_EN_WORDS

        val lineResults = trimmed.split('\n').map { line ->
            translateLine(line, phrases, words)
        }
        val combinedText = lineResults.joinToString("\n") { it.text }
        val matched = lineResults.sumOf { it.matched }
        val total = lineResults.sumOf { it.total }

        return TranslationResult(
            sourceText = trimmed,
            translatedText = combinedText,
            detectedSource = sourceLang,
            targetLanguage = targetLang,
            matchedEntries = matched,
            totalTokens = total,
            directionUsed = resolvedDirection,
        )
    }

    private data class LineTranslation(val text: String, val matched: Int, val total: Int)

    private data class WordSpan(val start: Int, val end: Int, val raw: String, val lower: String)

    private fun translateLine(
        line: String,
        phrases: List<Pair<String, String>>,
        words: Map<String, String>,
    ): LineTranslation {
        val spans = extractWordSpans(line)
        if (spans.isEmpty()) return LineTranslation(line, 0, 0)

        val out = StringBuilder()
        var cursor = 0
        var i = 0
        var matchedCount = 0

        while (i < spans.size) {
            val currentSpan = spans[i]
            out.append(line.substring(cursor, currentSpan.start))

            var phraseMatched = false
            for ((srcPhrase, dstPhrase) in phrases) {
                val pWords = srcPhrase.split(' ')
                if (i + pWords.size <= spans.size) {
                    var ok = true
                    for (k in pWords.indices) {
                        if (spans[i + k].lower != pWords[k]) {
                            ok = false
                            break
                        }
                    }
                    if (ok && hasOnlyWhitespaceBetween(line, spans, i, i + pWords.size - 1)) {
                        val lastSpan = spans[i + pWords.size - 1]
                        val originalSlice = line.substring(currentSpan.start, lastSpan.end)
                        out.append(applyCasing(originalSlice, dstPhrase))
                        cursor = lastSpan.end
                        i += pWords.size
                        matchedCount += pWords.size
                        phraseMatched = true
                        break
                    }
                }
            }

            if (!phraseMatched) {
                val replacement = words[currentSpan.lower]
                if (replacement != null) {
                    out.append(applyCasing(currentSpan.raw, replacement))
                    matchedCount += 1
                } else {
                    out.append(currentSpan.raw)
                }
                cursor = currentSpan.end
                i += 1
            }
        }

        if (cursor < line.length) {
            out.append(line.substring(cursor))
        }
        return LineTranslation(out.toString(), matchedCount, spans.size)
    }

    private fun hasOnlyWhitespaceBetween(
        line: String,
        spans: List<WordSpan>,
        fromIdx: Int,
        toIdx: Int,
    ): Boolean {
        for (k in fromIdx until toIdx) {
            val gap = line.substring(spans[k].end, spans[k + 1].start)
            if (gap.any { !it.isWhitespace() }) return false
        }
        return true
    }

    private fun extractWordSpans(line: String): List<WordSpan> {
        val result = mutableListOf<WordSpan>()
        var idx = 0
        while (idx < line.length) {
            if (isWordChar(line[idx])) {
                val start = idx
                while (idx < line.length && isWordChar(line[idx])) idx++
                val raw = line.substring(start, idx)
                result.add(WordSpan(start, idx, raw, raw.lowercase()))
            } else {
                idx++
            }
        }
        return result
    }

    private fun isWordChar(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '\'' || ch == '-'

    private fun tokenizeWords(lower: String): List<String> =
        extractWordSpans(lower).map { it.lower }

    private fun applyCasing(source: String, target: String): String {
        if (source.isEmpty() || target.isEmpty()) return target
        val letters = source.filter { it.isLetter() }
        if (letters.isEmpty()) return target
        return when {
            letters.length > 1 && letters.all { it.isUpperCase() } -> target.uppercase()
            source.first().isUpperCase() -> target.replaceFirstChar { it.uppercase() }
            else -> target
        }
    }
}
