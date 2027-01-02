package com.example.expression

import java.util.Locale

data class ContextualExpressionMatch(
    val item: ExpressionItem,
    val score: Int,
    val matchedTerm: String,
    val isFromInstalledPack: Boolean = true,
)

data class ContextualExpressionResult(
    val triggerQuery: String,
    val matches: List<ContextualExpressionMatch>,
) {
    val isEmpty: Boolean get() = matches.isEmpty()
}

/**
 * Zero-latency, offline-first contextual predictor that recommends matching
 * Emojis, Emoticons (kaomoji), and Stickers from the user's typing context
 * (current word, previous word bigram, ASCII emoticon shortcuts, bilingual
 * English + Indonesian keywords, and Gen Z slang).
 *
 * Strictly skips empty queries and must never be invoked on password/incognito fields.
 */
object ContextualExpressionPredictor {

    /**
     * Maps common typed words/phrases (English, Indonesian, Gen Z slang, ASCII smileys)
     * to canonical keyword tokens found across [ExpressionPackCatalog] labels and keywords.
     */
    private val CONCEPT_SYNONYMS: Map<String, List<String>> = mapOf(
        // Joy / Happy / Smile
        "happy" to listOf("happy", "smile", "joy", "cheer", "glad", "yay"),
        "glad" to listOf("glad", "happy", "smile", "warm"),
        "smile" to listOf("smile", "happy", "grin", "beam", "blush"),
        "grin" to listOf("grin", "smile", "happy"),
        "joy" to listOf("joy", "happy", "laugh", "overjoyed"),
        "cheer" to listOf("cheer", "yay", "happy", "party"),
        "yay" to listOf("yay", "party", "celebrate", "congrats", "hooray"),
        "woohoo" to listOf("woohoo", "yay", "party", "celebrate"),
        "excited" to listOf("excited", "star", "wow", "yay", "hype"),
        "senang" to listOf("happy", "smile", "joy", "cheer"),
        "bahagia" to listOf("happy", "joy", "love", "warm"),
        "gembira" to listOf("happy", "cheer", "yay", "party"),
        "senyum" to listOf("smile", "happy", "blush", "sweet"),
        "seru" to listOf("fun", "party", "happy", "wow", "lit"),
        "asyik" to listOf("happy", "party", "cool", "yay"),
        "asik" to listOf("happy", "party", "cool", "yay"),
        "hepi" to listOf("happy", "smile", "yay"),

        // Laugh / Funny
        "lol" to listOf("lol", "laugh", "funny", "rofl", "haha"),
        "lmao" to listOf("lmao", "lol", "laugh", "funny", "rofl"),
        "rofl" to listOf("rofl", "lol", "laugh", "funny"),
        "haha" to listOf("haha", "laugh", "lol", "funny"),
        "hahaha" to listOf("haha", "laugh", "lol", "funny"),
        "hehe" to listOf("smile", "blush", "wink", "laugh"),
        "funny" to listOf("funny", "laugh", "lol", "rofl"),
        "laugh" to listOf("laugh", "lol", "funny", "haha"),
        "joke" to listOf("funny", "laugh", "lol", "wink"),
        "wkwk" to listOf("lol", "laugh", "funny", "haha"),
        "wkwkwk" to listOf("lol", "laugh", "funny", "haha"),
        "wk" to listOf("lol", "laugh", "haha"),
        "ngakak" to listOf("lol", "rofl", "laugh", "funny"),
        "lucu" to listOf("cute", "funny", "laugh", "sweet", "cat"),
        "kocak" to listOf("funny", "lol", "laugh", "rofl"),
        "gokil" to listOf("awesome", "lit", "wow", "cool", "funny"),
        "receh" to listOf("funny", "laugh", "lol"),
        "xixi" to listOf("smile", "laugh", "sweet", "blush"),

        // Love / Affection / Hug / Kiss
        "love" to listOf("love", "heart", "adore", "cute", "sweet"),
        "lovely" to listOf("love", "heart", "sweet", "bloom"),
        "heart" to listOf("heart", "love", "adore", "crush"),
        "crush" to listOf("crush", "heart", "blush", "love"),
        "adore" to listOf("adore", "heart", "love", "cute"),
        "sweet" to listOf("sweet", "cute", "heart", "love", "blush"),
        "cute" to listOf("cute", "sweet", "cat", "bunny", "heart"),
        "hug" to listOf("hug", "care", "bear", "cuddle", "warm"),
        "hugs" to listOf("hug", "care", "bear", "cuddle"),
        "cuddle" to listOf("cuddle", "hug", "warm", "love"),
        "kiss" to listOf("kiss", "love", "heart", "sweet"),
        "miss" to listOf("heart", "hug", "sad", "care"),
        "babe" to listOf("love", "heart", "kiss", "sweet"),
        "bae" to listOf("love", "heart", "kiss"),
        "cinta" to listOf("love", "heart", "adore", "kiss"),
        "sayang" to listOf("love", "heart", "hug", "sweet", "care"),
        "syg" to listOf("love", "heart", "hug", "sweet"),
        "kangen" to listOf("hug", "heart", "sad", "love"),
        "rindu" to listOf("hug", "heart", "love", "dreamy"),
        "peluk" to listOf("hug", "care", "bear", "warm"),
        "cium" to listOf("kiss", "love", "heart"),
        "bucin" to listOf("love", "heart", "adore", "crush"),
        "salting" to listOf("blush", "shy", "smile", "love"),
        "gemoy" to listOf("cute", "sweet", "bunny", "cat", "heart"),
        "uwu" to listOf("uwu", "cute", "sweet", "love", "heart"),
        "aww" to listOf("cute", "sweet", "heart", "hug"),

        // Thanks / Polite / Respect
        "thanks" to listOf("thanks", "thank", "please", "appreciate", "bow"),
        "thank" to listOf("thank", "thanks", "appreciate", "please"),
        "thx" to listOf("thanks", "thank", "appreciate"),
        "ty" to listOf("thanks", "thank", "appreciate"),
        "tysm" to listOf("thanks", "thank", "heart", "appreciate"),
        "please" to listOf("please", "thanks", "pray", "bow"),
        "pls" to listOf("please", "thanks", "pray"),
        "plz" to listOf("please", "thanks", "pray"),
        "respect" to listOf("respect", "salute", "bow", "clap"),
        "salute" to listOf("salute", "respect", "yes", "on"),
        "welcome" to listOf("welcome", "hello", "smile", "warm"),
        "makasih" to listOf("thanks", "thank", "appreciate", "bow"),
        "makasi" to listOf("thanks", "thank", "appreciate"),
        "mks" to listOf("thanks", "thank"),
        "mksh" to listOf("thanks", "thank"),
        "terima" to listOf("thanks", "thank", "appreciate"),
        "kasih" to listOf("thanks", "thank", "love", "heart"),
        "tolong" to listOf("please", "pray", "thanks", "bow"),
        "mohon" to listOf("please", "pray", "bow", "sorry"),
        "permisi" to listOf("hello", "bow", "polite", "respect"),

        // Greetings / Bye
        "hello" to listOf("hello", "wave", "welcome", "smile"),
        "hey" to listOf("hello", "wave", "smile"),
        "hi" to listOf("hello", "wave", "smile"),
        "halo" to listOf("hello", "wave", "welcome", "smile"),
        "hai" to listOf("hello", "wave", "smile"),
        "bye" to listOf("bye", "wave", "see", "warm"),
        "goodbye" to listOf("bye", "wave", "see"),
        "cya" to listOf("bye", "wave", "see"),
        "dadah" to listOf("bye", "wave", "smile"),
        "morning" to listOf("smile", "warm", "coffee", "shine", "happy"),
        "pagi" to listOf("smile", "warm", "coffee", "shine", "hello"),
        "night" to listOf("sleep", "peaceful", "bedtime", "owl", "nap"),
        "malam" to listOf("sleep", "peaceful", "bedtime", "owl", "nap"),
        "gn" to listOf("sleep", "peaceful", "bedtime", "nap"),
        "gm" to listOf("hello", "smile", "coffee", "warm"),

        // Agree / Ok / Done / Good
        "ok" to listOf("ok", "yes", "thumbs", "nice", "good", "noted"),
        "okay" to listOf("ok", "yes", "thumbs", "nice", "good"),
        "oke" to listOf("ok", "yes", "thumbs", "nice", "good"),
        "yes" to listOf("yes", "ok", "thumbs", "approved", "victory"),
        "yep" to listOf("yes", "ok", "thumbs"),
        "yup" to listOf("yes", "ok", "thumbs"),
        "nice" to listOf("nice", "good", "thumbs", "cool", "awesome"),
        "good" to listOf("good", "nice", "thumbs", "smile", "warm"),
        "great" to listOf("good", "awesome", "lit", "clap", "star"),
        "awesome" to listOf("awesome", "lit", "star", "wow", "cool"),
        "perfect" to listOf("perfect", "ok", "chef", "star", "100"),
        "cool" to listOf("cool", "chill", "shades", "lit", "deal"),
        "chill" to listOf("chill", "relax", "cool", "cozy"),
        "relax" to listOf("relax", "chill", "cozy", "warm"),
        "deal" to listOf("deal", "handshake", "agree", "team"),
        "agree" to listOf("agree", "deal", "yes", "100", "facts"),
        "facts" to listOf("facts", "100", "true", "yes"),
        "true" to listOf("true", "facts", "100", "yes"),
        "done" to listOf("done", "check", "approved", "victory", "nailed"),
        "noted" to listOf("noted", "pin", "salute", "check", "ok"),
        "ready" to listOf("ready", "power", "go", "salute", "focus"),
        "siap" to listOf("salute", "ready", "ok", "yes", "noted"),
        "mantap" to listOf("nice", "fire", "lit", "awesome", "100", "thumbs"),
        "mantul" to listOf("nice", "awesome", "fire", "thumbs"),
        "keren" to listOf("cool", "awesome", "fire", "star", "lit"),
        "bagus" to listOf("good", "nice", "thumbs", "approved"),
        "sip" to listOf("ok", "nice", "thumbs", "yes"),
        "gas" to listOf("go", "launch", "fire", "fast", "lit"),
        "gaskeun" to listOf("go", "launch", "fire", "party", "lit"),
        "santuy" to listOf("chill", "relax", "cool", "cozy"),
        "santai" to listOf("chill", "relax", "cool", "cozy"),
        "slay" to listOf("fire", "star", "shine", "glow", "awesome"),
        "valid" to listOf("facts", "100", "approved", "yes"),

        // Sad / Cry / Sorry / Oops
        "sad" to listOf("sad", "cry", "tears", "sob", "down", "pout"),
        "cry" to listOf("cry", "sad", "tears", "sob"),
        "crying" to listOf("cry", "sad", "tears", "sob"),
        "tears" to listOf("tears", "cry", "sad", "sob"),
        "sorry" to listOf("sorry", "bow", "oops", "hurt", "sad"),
        "oops" to listOf("oops", "sweat", "awkward", "sorry"),
        "apologies" to listOf("sorry", "bow", "respect"),
        "sedih" to listOf("sad", "cry", "tears", "sob", "down"),
        "nangis" to listOf("cry", "sad", "tears", "sob"),
        "galau" to listOf("sad", "sigh", "down", "hurt"),
        "ambyar" to listOf("sad", "cry", "sob", "hurt"),
        "baper" to listOf("sad", "heart", "shy", "pout"),
        "maaf" to listOf("sorry", "bow", "oops", "please"),
        "salah" to listOf("oops", "sorry", "sweat"),

        // Angry / Rage / Flip / Nope
        "angry" to listOf("angry", "furious", "rage", "flip", "hmph"),
        "mad" to listOf("angry", "rage", "furious", "flip"),
        "rage" to listOf("rage", "angry", "flip", "table"),
        "flip" to listOf("flip", "table", "rage", "angry"),
        "annoyed" to listOf("unimpressed", "side", "disapprove", "hmph"),
        "nope" to listOf("nope", "thumbs", "disapprove", "no"),
        "no" to listOf("no", "nope", "thumbs"),
        "marah" to listOf("angry", "furious", "rage", "shout"),
        "kesel" to listOf("angry", "hmph", "unimpressed", "rage"),
        "sebel" to listOf("hmph", "pout", "angry"),
        "benci" to listOf("angry", "disapprove", "nope"),

        // Shrug / Think / Confused / Shock / Wow
        "idk" to listOf("shrug", "dunno", "meh", "think"),
        "dunno" to listOf("dunno", "shrug", "meh", "oh"),
        "shrug" to listOf("shrug", "dunno", "meh"),
        "meh" to listOf("meh", "shrug", "unimpressed"),
        "maybe" to listOf("think", "hmm", "shrug"),
        "hmm" to listOf("think", "hmm", "hmm", "dunno"),
        "think" to listOf("think", "hmm", "idea"),
        "idea" to listOf("idea", "smart", "tip", "star"),
        "bingung" to listOf("think", "hmm", "shrug", "dunno"),
        "kepo" to listOf("peek", "think", "eye", "wink"),
        "wow" to listOf("wow", "star", "shock", "whoa", "mind"),
        "whoa" to listOf("whoa", "wow", "shock", "mind", "gasp"),
        "omg" to listOf("shock", "wow", "gasp", "whoa", "mind"),
        "shock" to listOf("shock", "gasp", "whoa", "wow"),
        "kaget" to listOf("shock", "gasp", "whoa", "wow"),
        "awkward" to listOf("awkward", "sweat", "side"),
        "shy" to listOf("shy", "blush", "sweet"),
        "malu" to listOf("shy", "blush", "sweat"),

        // Sleep / Tired / Break
        "sleep" to listOf("sleep", "nap", "zzz", "asleep", "bedtime", "tired"),
        "sleepy" to listOf("sleepy", "sleep", "drowsy", "nap", "zzz"),
        "tired" to listOf("tired", "sleep", "zzz", "sigh", "exhausted"),
        "nap" to listOf("nap", "sleep", "zzz", "cozy"),
        "zzz" to listOf("zzz", "sleep", "asleep", "nap"),
        "tidur" to listOf("sleep", "asleep", "nap", "zzz", "bedtime"),
        "ngantuk" to listOf("sleepy", "sleep", "drowsy", "nap"),
        "capek" to listOf("tired", "sigh", "sleep", "break"),
        "lelah" to listOf("tired", "sleep", "sigh", "break"),
        "mager" to listOf("sleepy", "chill", "cozy", "nap", "relax"),
        "gabut" to listOf("chill", "meh", "shrug", "sleepy"),
        "bobo" to listOf("sleep", "nap", "bedtime", "peaceful"),

        // Celebrate / Party / Birthday / Win
        "party" to listOf("party", "celebrate", "dance", "yay", "congrats"),
        "celebrate" to listOf("celebrate", "party", "congrats", "cheers", "yay"),
        "congrats" to listOf("congrats", "party", "victory", "champ", "clap"),
        "congratulations" to listOf("congrats", "party", "victory", "champ", "clap"),
        "birthday" to listOf("birthday", "cake", "hbd", "party", "gift"),
        "hbd" to listOf("hbd", "birthday", "cake", "party", "gift"),
        "cake" to listOf("cake", "birthday", "sweet", "party"),
        "gift" to listOf("gift", "present", "heart", "party"),
        "present" to listOf("present", "gift", "heart"),
        "win" to listOf("win", "victory", "trophy", "champ", "nailed"),
        "winner" to listOf("win", "trophy", "champ", "legend"),
        "gg" to listOf("victory", "nice", "clap", "champ", "respect"),
        "cheers" to listOf("cheers", "toast", "party", "drink"),
        "dance" to listOf("dance", "groove", "party", "music", "vibe"),
        "ultah" to listOf("birthday", "cake", "hbd", "party", "gift"),
        "selamat" to listOf("congrats", "party", "victory", "clap", "welcome"),
        "menang" to listOf("win", "victory", "trophy", "champ"),
        "juara" to listOf("champ", "trophy", "win", "star"),
        "pesta" to listOf("party", "celebrate", "dance", "cheers"),
        "hadiah" to listOf("gift", "present", "heart"),

        // Fire / Hype / Music / Magic / Shine
        "fire" to listOf("fire", "lit", "hot", "awesome"),
        "lit" to listOf("lit", "fire", "awesome", "party"),
        "hot" to listOf("hot", "fire", "lit"),
        "music" to listOf("music", "song", "vibe", "dance", "jam"),
        "song" to listOf("song", "music", "vibe", "jam"),
        "vibe" to listOf("vibe", "music", "cool", "chill", "glow"),
        "vibes" to listOf("vibe", "cool", "chill", "glow", "rainbow"),
        "magic" to listOf("magic", "sparkle", "spell", "flutter", "shine"),
        "sparkle" to listOf("sparkle", "shine", "glitter", "glow", "star"),
        "star" to listOf("star", "shine", "sparkle", "starry"),
        "shine" to listOf("shine", "sparkle", "glow", "star"),
        "rainbow" to listOf("rainbow", "happy", "joy", "color"),
        "flower" to listOf("flower", "flowers", "blossom", "bloom", "sweet"),
        "bunga" to listOf("flower", "flowers", "blossom", "bloom"),
        "api" to listOf("fire", "lit", "hot"),
        "musik" to listOf("music", "song", "vibe", "dance"),
        "lagu" to listOf("song", "music", "vibe"),

        // Coffee / Drink / Work / Code / Ship
        "coffee" to listOf("coffee", "break", "warm", "drink"),
        "kopi" to listOf("coffee", "break", "warm", "drink"),
        "ngopi" to listOf("coffee", "chill", "break", "relax"),
        "drink" to listOf("drink", "toast", "cheers", "coffee"),
        "minum" to listOf("drink", "coffee", "cheers"),
        "work" to listOf("work", "coding", "focus", "write", "dev"),
        "kerja" to listOf("work", "focus", "coding", "strong"),
        "code" to listOf("coding", "dev", "debug", "bug", "deploy"),
        "coding" to listOf("coding", "dev", "debug", "focus"),
        "koding" to listOf("coding", "dev", "debug", "focus"),
        "debug" to listOf("debug", "bug", "coding", "dev"),
        "bug" to listOf("bug", "debug", "shock", "rage"),
        "deploy" to listOf("deploy", "launch", "ship", "fast"),
        "ship" to listOf("ship", "launch", "deploy", "fast"),
        "launch" to listOf("launch", "deploy", "ship", "fast"),
        "fast" to listOf("fast", "speed", "bolt", "deploy"),
        "cepat" to listOf("fast", "speed", "bolt"),
        "gercep" to listOf("fast", "speed", "bolt", "ready"),
        "brb" to listOf("brb", "soon", "wait", "break"),
        "wait" to listOf("wait", "soon", "brb"),
        "tunggu" to listOf("wait", "soon", "brb"),
        "strong" to listOf("strong", "flex", "buff", "power"),
        "semangat" to listOf("strong", "you got it", "cheer", "power", "focus", "fire"),
        "write" to listOf("write", "writing", "note", "noted"),
        "file" to listOf("file", "doc", "attached", "note"),
        "doc" to listOf("doc", "file", "attached", "write"),
        "safe" to listOf("safe", "protect", "lock"),
        "growth" to listOf("growth", "chart", "stonks"),
        "cuan" to listOf("stonks", "growth", "win", "fire", "100"),
        "luck" to listOf("luck", "fingers", "star", "sparkle"),
        "berhasil" to listOf("nailed", "victory", "win", "congrats", "done"),

        // Animals / Cute Creatures
        "cat" to listOf("cat", "meow", "neko", "kitten", "purr", "paws"),
        "kitty" to listOf("cat", "kitten", "meow", "neko", "cute"),
        "meow" to listOf("meow", "cat", "neko", "purr"),
        "kucing" to listOf("cat", "meow", "neko", "kitten", "purr"),
        "dog" to listOf("dog", "puppy", "doggo", "woof"),
        "puppy" to listOf("puppy", "dog", "doggo", "woof"),
        "anjing" to listOf("dog", "puppy", "doggo", "woof"),
        "bear" to listOf("bear", "hug", "care", "soft"),
        "beruang" to listOf("bear", "hug", "soft"),
        "bunny" to listOf("bunny", "cute", "hug", "rabbit"),
        "rabbit" to listOf("bunny", "cute", "hug"),
        "kelinci" to listOf("bunny", "cute", "hug"),
        "panda" to listOf("panda", "chill", "cozy", "bear"),
        "fox" to listOf("fox", "clever", "smart"),
        "frog" to listOf("frog", "hop", "ribbit"),
        "owl" to listOf("owl", "night", "late"),
        "penguin" to listOf("penguin", "cold", "waddle"),
        "bird" to listOf("bird", "angel", "float"),
        "duck" to listOf("duck", "cute"),
        "butterfly" to listOf("butterfly", "flutter", "magic"),
        "angel" to listOf("angel", "bless", "sweet"),

        // Food / Fruit
        "strawberry" to listOf("berry", "fruit", "sweet"),
        "berry" to listOf("berry", "fruit", "sweet"),
        "fruit" to listOf("fruit", "berry", "sweet"),
        "makan" to listOf("sweet", "cake", "berry", "warm"),
        "lapar" to listOf("cake", "sweet", "sad", "pout"),

        // Classic ASCII emoticon triggers
        ":)" to listOf("smile", "happy", "warm"),
        ":-)" to listOf("smile", "happy", "warm"),
        ":d" to listOf("laugh", "big smile", "grin", "cheer"),
        ":-d" to listOf("laugh", "big smile", "grin"),
        ";)" to listOf("wink", "flirt", "smug"),
        ";-)" to listOf("wink", "flirt", "smug"),
        ":(" to listOf("sad", "pout", "down", "hurt"),
        ":-(" to listOf("sad", "pout", "down"),
        ":'(" to listOf("cry", "tears", "sob", "sad"),
        "<3" to listOf("heart", "love", "adore", "kiss"),
        "xd" to listOf("xd", "laugh", "haha", "lol"),
        ":/" to listOf("awkward", "meh", "shrug", "sweat"),
        ":o" to listOf("shock", "gasp", "whoa", "wow"),
        "o_o" to listOf("shock", "stare", "awkward"),
        "t_t" to listOf("tears", "cry", "sad"),
    )

    private val PHRASE_SYNONYMS: Map<String, List<String>> = mapOf(
        "good morning" to listOf("smile", "warm", "coffee", "shine", "happy"),
        "good night" to listOf("sleep", "peaceful", "bedtime", "nap", "owl"),
        "thank you" to listOf("thanks", "thank", "appreciate", "bow", "heart"),
        "terima kasih" to listOf("thanks", "thank", "appreciate", "bow", "heart"),
        "love you" to listOf("love", "heart", "kiss", "hug", "adore"),
        "happy birthday" to listOf("birthday", "cake", "hbd", "party", "gift"),
        "selamat ulang" to listOf("birthday", "cake", "hbd", "party", "gift"),
        "ulang tahun" to listOf("birthday", "cake", "hbd", "party", "gift"),
        "selamat pagi" to listOf("smile", "warm", "coffee", "hello"),
        "selamat malam" to listOf("sleep", "peaceful", "bedtime", "nap"),
        "selamat siang" to listOf("smile", "warm", "hello"),
        "selamat sore" to listOf("smile", "warm", "relax"),
        "apa kabar" to listOf("hello", "smile", "wave", "warm"),
        "let's go" to listOf("go", "victory", "launch", "fire", "yay"),
        "lets go" to listOf("go", "victory", "launch", "fire", "yay"),
        "mind blown" to listOf("mind", "shock", "wow", "whoa"),
        "table flip" to listOf("flip", "table", "rage", "angry"),
        "deal with" to listOf("deal", "cool", "shades", "smug"),
        "nice job" to listOf("nice", "good", "thumbs", "clap", "approved"),
        "well done" to listOf("nice", "clap", "trophy", "victory", "approved"),
        "good job" to listOf("nice", "clap", "thumbs", "approved"),
        "good luck" to listOf("luck", "fingers", "star", "sparkle"),
        "on it" to listOf("salute", "ready", "ok", "yes"),
        "see you" to listOf("bye", "wave", "see"),
        "see ya" to listOf("bye", "wave", "see"),
        "hati hati" to listOf("care", "hug", "warm", "safe"),
        "maaf ya" to listOf("sorry", "bow", "oops"),
    )

    private val ASCII_TRIGGERS = setOf(":)", ":-)", ":d", ":-d", ";)", ";-)", ":(", ":-(", ":'(", "<3", "xd", ":/", ":o", "o_o", "t_t")

    /**
     * Predicts context-aware emojis, emoticons, and stickers matching [currentWord]
     * and [previousWord]. Results are balanced across [enabledCategories] so all
     * relevant expression types surface together in the keyboard suggestion strip.
     */
    fun predict(
        currentWord: String,
        previousWord: String,
        availableItems: List<ExpressionItem>,
        installedItemIds: Set<String> = emptySet(),
        recentItemIds: Set<String> = emptySet(),
        enabledCategories: Set<ExpressionCategory> = ExpressionCategory.entries.toSet(),
        maxResults: Int = 8,
    ): ContextualExpressionResult {
        if (enabledCategories.isEmpty() || availableItems.isEmpty() || maxResults <= 0) {
            return ContextualExpressionResult(triggerQuery = "", matches = emptyList())
        }

        val curr = currentWord.trim().lowercase(Locale.ROOT)
        val prev = previousWord.trim().lowercase(Locale.ROOT)
        val phrase = "$prev $curr".trim()

        // 1. Check multi-word phrase trigger first
        val phraseTokens = PHRASE_SYNONYMS[phrase]
            ?: if (curr.isEmpty()) PHRASE_SYNONYMS[prev] else null

        // 2. Choose primary query token (prefer active typing word; fall back to previous word after Space)
        val effectiveQuery = when {
            curr.isNotEmpty() && (curr.length >= 2 || curr in ASCII_TRIGGERS) -> curr
            curr.isEmpty() && prev.isNotEmpty() && (prev.length >= 2 || prev in ASCII_TRIGGERS) -> prev
            else -> if (phraseTokens != null) phrase else return ContextualExpressionResult("", emptyList())
        }

        val expandedTokens = linkedSetOf<String>()
        val isPhraseMatch = phraseTokens != null
        val triggerLabel = if (isPhraseMatch) phrase else effectiveQuery

        if (phraseTokens != null) {
            expandedTokens.addAll(phraseTokens)
        }
        CONCEPT_SYNONYMS[effectiveQuery]?.let { expandedTokens.addAll(it) }

        // Allow prefix lookup on concept synonyms while typing (min 3 chars) for responsive predictions
        val allowPrefix = effectiveQuery.length >= 3 && effectiveQuery !in ASCII_TRIGGERS
        if (allowPrefix && expandedTokens.isEmpty()) {
            CONCEPT_SYNONYMS.entries
                .asSequence()
                .filter { (k, _) -> k.length > effectiveQuery.length && k.startsWith(effectiveQuery) }
                .take(3)
                .forEach { (_, targets) -> expandedTokens.addAll(targets) }
        }

        val scored = mutableListOf<ContextualExpressionMatch>()
        val seenDisplays = mutableSetOf<String>()

        for (item in availableItems) {
            if (item.category !in enabledCategories) continue

            val labelLower = item.label.lowercase(Locale.ROOT)
            val keywordsLower = item.keywords.lowercase(Locale.ROOT)
            val searchable = "$labelLower $keywordsLower"
            val itemTokens = searchable
                .split(TOKEN_SPLIT_REGEX)
                .filter { it.length >= 2 }

            var score = 0
            var matched = ""

            // Direct exact label / keyword match against typed word
            if (effectiveQuery.length >= 2 && effectiveQuery !in ASCII_TRIGGERS) {
                when {
                    labelLower == effectiveQuery -> {
                        score = maxOf(score, 130)
                        matched = effectiveQuery
                    }
                    itemTokens.contains(effectiveQuery) -> {
                        score = maxOf(score, 115)
                        matched = effectiveQuery
                    }
                    allowPrefix && itemTokens.any { it.startsWith(effectiveQuery) } -> {
                        score = maxOf(score, 84)
                        matched = effectiveQuery
                    }
                }
            }

            // Phrase synonym match (e.g. "good morning", "happy birthday", "terima kasih")
            if (phraseTokens != null) {
                phraseTokens.forEachIndexed { idx, token ->
                    if (tokenMatchesItem(token, labelLower, searchable, itemTokens)) {
                        val candidateScore = 128 - (idx * 6).coerceAtMost(24)
                        if (candidateScore > score) {
                            score = candidateScore
                            matched = phrase
                        }
                    }
                }
            }

            // Concept / bilingual synonym match
            if (expandedTokens.isNotEmpty()) {
                expandedTokens.forEachIndexed { idx, token ->
                    if (tokenMatchesItem(token, labelLower, searchable, itemTokens)) {
                        val candidateScore = 110 - (idx * 5).coerceAtMost(25)
                        if (candidateScore > score) {
                            score = candidateScore
                            matched = effectiveQuery
                        }
                    }
                }
            }

            if (score <= 0) continue

            // Mild tie-breaking boosts for installed packs, user recents, and rich stickers
            val isInstalled = installedItemIds.isEmpty() || item.id in installedItemIds
            if (isInstalled) score += 8
            if (item.id in recentItemIds) score += 10
            if (item.isCustomMedia) score += 6
            if (item.hasBundledArt) score += 5

            val dedupeKey = "${item.category.name}:${item.display.lowercase(Locale.ROOT)}"
            if (!seenDisplays.add(dedupeKey)) continue

            scored.add(
                ContextualExpressionMatch(
                    item = item,
                    score = score,
                    matchedTerm = matched.ifBlank { triggerLabel },
                    isFromInstalledPack = isInstalled,
                )
            )
        }

        if (scored.isEmpty()) {
            return ContextualExpressionResult(triggerQuery = "", matches = emptyList())
        }

        val sorted = scored.sortedByDescending { it.score }

        // Balance categories in the visible front slots: Emoji -> Sticker -> Emoticon
        val preferredOrder = listOf(
            ExpressionCategory.EMOJI,
            ExpressionCategory.STICKER,
            ExpressionCategory.EMOTICON,
        )
        val byCategory = preferredOrder.associateWith { cat ->
            sorted.filter { it.item.category == cat }.toMutableList()
        }

        val balanced = mutableListOf<ContextualExpressionMatch>()
        val usedIds = mutableSetOf<String>()

        // Round 1 & 2: interleave top matches from each enabled category so all three appear immediately
        repeat(2) {
            for (cat in preferredOrder) {
                val list = byCategory[cat] ?: continue
                val next = list.firstOrNull { it.item.id !in usedIds } ?: continue
                balanced.add(next)
                usedIds.add(next.item.id)
                if (balanced.size >= maxResults) {
                    return ContextualExpressionResult(triggerQuery = triggerLabel, matches = balanced)
                }
            }
        }

        // Fill remaining slots strictly by highest relevance score
        for (candidate in sorted) {
            if (balanced.size >= maxResults) break
            if (usedIds.add(candidate.item.id)) {
                balanced.add(candidate)
            }
        }

        return ContextualExpressionResult(
            triggerQuery = triggerLabel,
            matches = balanced,
        )
    }

    private fun tokenMatchesItem(
        token: String,
        labelLower: String,
        searchable: String,
        itemTokens: List<String>,
    ): Boolean {
        if (token.contains(' ')) return searchable.contains(token)
        if (labelLower == token) return true
        return itemTokens.contains(token)
    }

    private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9']+")
}
