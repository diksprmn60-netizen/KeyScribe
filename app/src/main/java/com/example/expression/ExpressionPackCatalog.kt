package com.example.expression

import com.example.R

/**
 * Curated catalog of 40 downloadable expression packs:
 * - 13 Emoji packs
 * - 14 Sticker packs (static PNG & animated GIF including Nano Banana art)
 * - 13 Emoticon (kaomoji) packs
 * Starter pack in each category is pre-installed offline so the picker works immediately.
 */
object ExpressionPackCatalog {

    private fun emojiPack(
        id: String,
        title: String,
        subtitle: String,
        accent: Long,
        starter: Boolean = false,
        entries: List<Pair<String, String>>,
    ): ExpressionPack = ExpressionPack(
        id = id,
        category = ExpressionCategory.EMOJI,
        title = title,
        subtitle = subtitle,
        isAnimated = false,
        isStarter = starter,
        accentColorHex = accent,
        items = entries.mapIndexed { idx, (glyph, meta) ->
            val parts = meta.split("|")
            val lbl = parts.firstOrNull()?.trim().orEmpty()
            val kw = parts.getOrNull(1)?.trim().orEmpty()
            ExpressionItem(
                id = "${id}_$idx",
                packId = id,
                category = ExpressionCategory.EMOJI,
                display = glyph,
                label = lbl,
                keywords = "$lbl $kw".lowercase(),
            )
        },
    )

    private fun stickerPack(
        id: String,
        title: String,
        subtitle: String,
        accent: Long,
        animated: Boolean,
        starter: Boolean = false,
        entries: List<StickerSpec>,
    ): ExpressionPack = ExpressionPack(
        id = id,
        category = ExpressionCategory.STICKER,
        title = title,
        subtitle = subtitle,
        isAnimated = animated,
        isStarter = starter,
        accentColorHex = accent,
        items = entries.mapIndexed { idx, s ->
            ExpressionItem(
                id = "${id}_$idx",
                packId = id,
                category = ExpressionCategory.STICKER,
                display = s.caption,
                label = s.caption,
                keywords = "${s.caption} ${s.keywords}".lowercase(),
                animated = animated,
                motion = if (animated) s.motion else StickerMotion.NONE,
                bgColorHex = s.bg,
                accentColorHex = s.accent,
                stickerSymbol = s.symbol,
                drawableResId = s.drawableResId,
            )
        },
    )

    private fun emoticonPack(
        id: String,
        title: String,
        subtitle: String,
        accent: Long,
        starter: Boolean = false,
        entries: List<Pair<String, String>>,
    ): ExpressionPack = ExpressionPack(
        id = id,
        category = ExpressionCategory.EMOTICON,
        title = title,
        subtitle = subtitle,
        isAnimated = false,
        isStarter = starter,
        accentColorHex = accent,
        items = entries.mapIndexed { idx, (kaomoji, label) ->
            ExpressionItem(
                id = "${id}_$idx",
                packId = id,
                category = ExpressionCategory.EMOTICON,
                display = kaomoji,
                label = label,
                keywords = "$label kaomoji emoticon".lowercase(),
            )
        },
    )

    private data class StickerSpec(
        val symbol: String,
        val caption: String,
        val bg: Long,
        val accent: Long,
        val motion: StickerMotion = StickerMotion.NONE,
        val keywords: String = "",
        val drawableResId: Int = 0,
    )

    // ─── 10 EMOJI PACKS ───────────────────────────────────────────────────────
    val EMOJI_PACKS: List<ExpressionPack> = listOf(
        emojiPack(
            id = "emoji_core",
            title = "Everyday Faces",
            subtitle = "Smiles, laughs, winks & classic reactions",
            accent = 0xFFFBBF24,
            starter = true,
            entries = listOf(
                "😀" to "Grin|happy smile", "😃" to "Big Smile|joy", "😄" to "Laugh|happy",
                "😁" to "Beam|teeth", "😆" to "XD|haha", "😅" to "Sweat Smile|phew",
                "🤣" to "ROFL|lol funny", "😂" to "Tears Joy|lol cry", "🙂" to "Slight Smile|ok",
                "😉" to "Wink|flirt", "😊" to "Blush|warm", "😍" to "Heart Eyes|love",
                "🥰" to "Adore|hearts", "😘" to "Kiss|love", "😎" to "Cool|shades",
                "🤩" to "Star Struck|wow", "🥳" to "Party|celebrate", "🤔" to "Think|hmm",
                "😴" to "Sleep|zzz", "😭" to "Sob|cry sad",
            ),
        ),
        emojiPack(
            id = "emoji_hands",
            title = "Hands & Gestures",
            subtitle = "Thumbs, waves, claps & sign vibes",
            accent = 0xFF38BDF8,
            entries = listOf(
                "👍" to "Thumbs Up|yes ok", "👎" to "Thumbs Down|no", "👏" to "Clap|bravo",
                "🙌" to "Raise Hands|yay", "🤝" to "Handshake|deal", "🙏" to "Please|thanks pray",
                "✌️" to "Peace|victory", "🤞" to "Fingers Crossed|luck", "👌" to "OK|perfect",
                "🤌" to "Pinch|chef kiss", "👋" to "Wave|hello bye", "💪" to "Strong|flex",
                "🫡" to "Salute|respect", "🫶" to "Heart Hands|love", "✍️" to "Write|note",
                "☝️" to "Point Up|one", "👉" to "Point Right|next", "👈" to "Point Left|back",
            ),
        ),
        emojiPack(
            id = "emoji_hearts",
            title = "Hearts & Vibes",
            subtitle = "Colorful hearts, hugs & romance icons",
            accent = 0xFFF43F5E,
            entries = listOf(
                "❤️" to "Red Heart|love", "🧡" to "Orange Heart|warm", "💛" to "Yellow Heart|friend",
                "💚" to "Green Heart|nature", "💙" to "Blue Heart|calm", "💜" to "Purple Heart|vibe",
                "🖤" to "Black Heart|dark", "🤍" to "White Heart|pure", "🩷" to "Pink Heart|cute",
                "🩵" to "Light Blue|sky", "💕" to "Two Hearts|sweet", "💞" to "Revolving Hearts|love",
                "💓" to "Beating Heart|crush", "💖" to "Sparkle Heart|shine", "💘" to "Arrow Heart|cupid",
                "💝" to "Gift Heart|present", "🤗" to "Hug|care", "💐" to "Bouquet|flowers",
            ),
        ),
        emojiPack(
            id = "emoji_animals",
            title = "Animals & Nature",
            subtitle = "Pets, wildlife, flowers & forest friends",
            accent = 0xFF34D399,
            entries = listOf(
                "🐶" to "Dog|puppy pet", "🐱" to "Cat|kitty pet", "🐼" to "Panda|cute",
                "🦊" to "Fox|clever", "🦁" to "Lion|brave", "🐸" to "Frog|ribbit",
                "🐧" to "Penguin|cold", "🦉" to "Owl|wise", "🦋" to "Butterfly|pretty",
                "🐝" to "Bee|buzz", "🐢" to "Turtle|slow", "🐬" to "Dolphin|ocean",
                "🌸" to "Blossom|sakura", "🌻" to "Sunflower|bright", "🌿" to "Leaf|herb",
                "🍀" to "Clover|luck", "🌵" to "Cactus|desert", "🌳" to "Tree|park",
            ),
        ),
        emojiPack(
            id = "emoji_food",
            title = "Food & Drinks",
            subtitle = "Coffee, snacks, sushi & sweet treats",
            accent = 0xFFFB923C,
            entries = listOf(
                "☕" to "Coffee|espresso", "🍵" to "Tea|matcha", "🧋" to "Boba|bubble tea",
                "🍕" to "Pizza|slice", "🍔" to "Burger|lunch", "🍟" to "Fries|snack",
                "🌮" to "Taco|mexican", "🍣" to "Sushi|japanese", "🍜" to "Ramen|noodles",
                "🥗" to "Salad|fresh", "🥐" to "Croissant|bakery", "🍩" to "Donut|sweet",
                "🍰" to "Cake|birthday", "🍦" to "Ice Cream|cold", "🍓" to "Strawberry|berry",
                "🥑" to "Avocado|toast", "🍿" to "Popcorn|movie", "🥤" to "Drink|soda",
            ),
        ),
        emojiPack(
            id = "emoji_travel",
            title = "Travel & Places",
            subtitle = "Flights, rides, cities & adventures",
            accent = 0xFF0EA5E9,
            entries = listOf(
                "✈️" to "Plane|flight", "🚀" to "Rocket|launch", "🚗" to "Car|drive",
                "🚆" to "Train|rail", "🚲" to "Bike|cycle", "🛵" to "Scooter|ride",
                "🗺️" to "Map|route", "🧭" to "Compass|north", "🏖️" to "Beach|vacation",
                "🏔️" to "Mountain|hike", "🏕️" to "Camp|tent", "🏙️" to "City|skyline",
                "🏠" to "Home|house", "🏨" to "Hotel|stay", "🗽" to "Landmark|nyc",
                "🗼" to "Tower|tokyo", "⛽" to "Fuel|gas", "🧳" to "Luggage|trip",
            ),
        ),
        emojiPack(
            id = "emoji_activity",
            title = "Sports & Games",
            subtitle = "Fitness, arcade, music & winning plays",
            accent = 0xFFA78BFA,
            entries = listOf(
                "⚽" to "Soccer|football", "🏀" to "Basketball|hoops", "🎾" to "Tennis|match",
                "🏐" to "Volleyball|spike", "🏸" to "Badminton|rally", "🏓" to "Ping Pong|paddle",
                "🎮" to "Game Pad|gaming", "🕹️" to "Joystick|arcade", "🎲" to "Dice|roll",
                "♟️" to "Chess|strategy", "🎯" to "Bullseye|goal", "🏆" to "Trophy|win",
                "🥇" to "Gold Medal|first", "🎧" to "Headphones|audio", "🎸" to "Guitar|rock",
                "🎨" to "Palette|art", "🏋️" to "Lift|gym", "🧘" to "Yoga|zen",
            ),
        ),
        emojiPack(
            id = "emoji_objects",
            title = "Tech & Objects",
            subtitle = "Devices, tools, notes & desk gear",
            accent = 0xFF22D3EE,
            entries = listOf(
                "📱" to "Phone|mobile", "💻" to "Laptop|code", "⌨️" to "Keyboard|type",
                "🖱️" to "Mouse|pointer", "📷" to "Camera|photo", "🎥" to "Video|film",
                "🔋" to "Battery|power", "🔌" to "Plug|charge", "💡" to "Idea|bulb",
                "🔒" to "Lock|secure", "🔑" to "Key|access", "📎" to "Paperclip|attach",
                "📌" to "Pin|bookmark", "📝" to "Memo|note", "📚" to "Books|study",
                "📦" to "Box|package", "🛠️" to "Tools|fix", "⏱️" to "Timer|clock",
            ),
        ),
        emojiPack(
            id = "emoji_symbols",
            title = "Symbols & Badges",
            subtitle = "Checks, alerts, arrows & quick markers",
            accent = 0xFF10B981,
            entries = listOf(
                "✅" to "Check|done ok", "❌" to "Cross|no cancel", "⚠️" to "Warning|alert",
                "🔥" to "Fire|lit hot", "✨" to "Sparkles|magic", "💯" to "100|perfect",
                "⭐" to "Star|favorite", "🌟" to "Glow Star|shine", "💥" to "Boom|bang",
                "⚡" to "Bolt|fast", "❗" to "Exclaim|urgent", "❓" to "Question|why",
                "➕" to "Plus|add", "➡️" to "Right|next", "⬅️" to "Left|prev",
                "🔄" to "Repeat|sync", "♻️" to "Recycle|eco", "🎉" to "Confetti|party",
            ),
        ),
        emojiPack(
            id = "emoji_weather",
            title = "Weather & Cosmos",
            subtitle = "Sun, rain, moons, clouds & galaxies",
            accent = 0xFF818CF8,
            entries = listOf(
                "☀️" to "Sun|sunny", "🌤️" to "Partly Sunny|warm", "⛅" to "Cloud Sun|mild",
                "☁️" to "Cloud|overcast", "🌧️" to "Rain|shower", "⛈️" to "Storm|thunder",
                "🌨️" to "Snow|winter", "❄️" to "Snowflake|ice", "🌈" to "Rainbow|color",
                "🌪️" to "Tornado|wind", "🌫️" to "Fog|mist", "🌙" to "Crescent|night",
                "🌕" to "Full Moon|lunar", "🪐" to "Saturn|planet", "☄️" to "Comet|space",
                "🌌" to "Milky Way|stars", "🌊" to "Wave|ocean", "🌋" to "Volcano|lava",
            ),
        ),
        emojiPack(
            id = "emoji_tropical",
            title = "Tropical & Island",
            subtitle = "Palms, coconuts, reefs & sunny beach vibes",
            accent = 0xFF2DD4BF,
            entries = listOf(
                "🌴" to "Palm Tree|island", "🥥" to "Coconut|beach", "🍍" to "Pineapple|fruit",
                "🥭" to "Mango|sweet", "🍉" to "Watermelon|summer", "hibiscus" to "Hibiscus|flower",
                "🌺" to "Hibiscus|tropical", "🦩" to "Flamingo|pink", "🦜" to "Parrot|bird",
                "🐠" to "Tropical Fish|reef", "🐙" to "Octopus|sea", "🐚" to "Shell|shore",
                "🏄" to "Surf|waves", "🍹" to "Mocktail|drink", "🏝️" to "Island|holiday",
                "🌅" to "Sunrise|bali", "🪁" to "Kite|breeze", "🩴" to "Sandals|casual",
            ).filterNot { it.first == "hibiscus" },
        ),
        emojiPack(
            id = "emoji_moods_extra",
            title = "Moods & Drama",
            subtitle = "Side-eye, melting, dramatic & chaotic reactions",
            accent = 0xFFE879F9,
            entries = listOf(
                "🫠" to "Melting|hot embarrassed", "🥹" to "Holding Tears|touched", "🫣" to "Peeking|shy",
                "🫢" to "Gasp|omg", "🫨" to "Shaking|shock", "🫡" to "Salute|yes",
                "🤪" to "Zany|goofy", "🥴" to "Woozy|dizzy", "🙄" to "Eye Roll|bruh",
                "😒" to "Unamused|side eye", "😤" to "Triumph|hmpf", "🥺" to "Pleading|please",
                "😬" to "Grimace|awkward", "🤐" to "Zip Mouth|secret", "🤡" to "Clown|meme",
                "👻" to "Ghost|boo", "💀" to "Skull|dead funny", "🫥" to "Dotted|invisible",
            ),
        ),
        emojiPack(
            id = "emoji_music_night",
            title = "Music & Nightlife",
            subtitle = "Vinyl, synth, stage lights & midnight jams",
            accent = 0xFFC084FC,
            entries = listOf(
                "🎵" to "Music Note|song", "🎶" to "Notes|melody", "🎤" to "Mic|karaoke",
                "🎧" to "Headphones|chill", "🎷" to "Sax|jazz", "🎹" to "Keys|piano",
                "🥁" to "Drums|beat", "🎺" to "Trumpet|brass", "🎻" to "Violin|classic",
                "🪩" to "Disco|dance", "🎙️" to "Studio Mic|podcast", "📻" to "Radio|retro",
                "🌃" to "Night City|neon", "🎆" to "Fireworks|show", "🎇" to "Sparkler|glow",
                "🕯️" to "Candle|cozy", "🏮" to "Lantern|night", "🎬" to "Clapper|film",
            ),
        ),
    )

    // ─── 10 STICKER PACKS (Static PNG + Animated GIF) ────────────────────────
    val STICKER_PACKS: List<ExpressionPack> = listOf(
        stickerPack(
            id = "sticker_reactions",
            title = "Quick Reactions",
            subtitle = "Crisp static PNG stickers for instant replies",
            accent = 0xFF38BDF8,
            animated = false,
            starter = true,
            entries = listOf(
                StickerSpec("👍", "NICE!", 0xFF0F2942, 0xFF38BDF8, keywords = "good yes ok"),
                StickerSpec("🔥", "LIT!", 0xFF3B1510, 0xFFFB923C, keywords = "fire awesome hot"),
                StickerSpec("😂", "HAHA!", 0xFF3A2D0C, 0xFFFBBF24, keywords = "lol laugh funny"),
                StickerSpec("❤️", "LOVE IT", 0xFF3B1222, 0xFFF43F5E, keywords = "heart cute"),
                StickerSpec("🙏", "THANKS!", 0xFF0D2E27, 0xFF34D399, keywords = "thank you"),
                StickerSpec("💯", "100%", 0xFF281942, 0xFFA78BFA, keywords = "facts true"),
                StickerSpec("🫡", "ON IT!", 0xFF102A3A, 0xFF22D3EE, keywords = "yes sir ok"),
                StickerSpec("✨", "SO GOOD", 0xFF1E1B4B, 0xFF818CF8, keywords = "amazing magic"),
            ),
        ),
        stickerPack(
            id = "sticker_mood_anim",
            title = "Bounce Moods",
            subtitle = "Animated GIF mood stickers with lively motion",
            accent = 0xFFFBBF24,
            animated = true,
            entries = listOf(
                StickerSpec("🥳", "YAY!", 0xFF311B4D, 0xFFFBBF24, StickerMotion.BOUNCE, "party celebrate"),
                StickerSpec("😎", "CHILL", 0xFF0E2B3D, 0xFF38BDF8, StickerMotion.FLOAT, "cool relax"),
                StickerSpec("🤩", "WHOA!", 0xFF3B240E, 0xFFFB923C, StickerMotion.PULSE, "wow star"),
                StickerSpec("😭", "SO SAD", 0xFF172554, 0xFF60A5FA, StickerMotion.WIGGLE, "cry tears"),
                StickerSpec("🤣", "LMAO", 0xFF362D0C, 0xFFFDE047, StickerMotion.BOUNCE, "funny lol"),
                StickerSpec("🤔", "HMMM", 0xFF1E293B, 0xFF94A3B8, StickerMotion.WIGGLE, "think"),
                StickerSpec("😴", "ZZZ...", 0xFF1E1B4B, 0xFFA5B4FC, StickerMotion.FLOAT, "sleep tired"),
                StickerSpec("🤯", "MIND BLOWN", 0xFF3F1326, 0xFFF43F5E, StickerMotion.PULSE, "shock wow"),
            ),
        ),
        stickerPack(
            id = "sticker_neon_vibes",
            title = "Neon Badges",
            subtitle = "Animated pulsing cyber badges & hype stamps",
            accent = 0xFF22D3EE,
            animated = true,
            entries = listOf(
                StickerSpec("⚡", "FAST!", 0xFF091A2B, 0xFF22D3EE, StickerMotion.PULSE, "speed bolt"),
                StickerSpec("🚀", "SHIP IT", 0xFF131338, 0xFF818CF8, StickerMotion.FLOAT, "launch deploy"),
                StickerSpec("💎", "LEGEND", 0xFF082F49, 0xFF38BDF8, StickerMotion.SPARKLE, "gem elite"),
                StickerSpec("🎯", "NAILED", 0xFF2D1023, 0xFFF43F5E, StickerMotion.BEAT, "bullseye goal"),
                StickerSpec("🔋", "READY", 0xFF062C22, 0xFF34D399, StickerMotion.PULSE, "power full"),
                StickerSpec("🛡️", "SAFE", 0xFF0F2942, 0xFF60A5FA, StickerMotion.FLOAT, "protect lock"),
                StickerSpec("✨", "GLOW UP", 0xFF2A143B, 0xFFE879F9, StickerMotion.SPARKLE, "shine"),
                StickerSpec("🎶", "VIBE", 0xFF1E1B4B, 0xFFA78BFA, StickerMotion.WIGGLE, "music song"),
            ),
        ),
        stickerPack(
            id = "sticker_pets",
            title = "Cozy Pets",
            subtitle = "Static pet stamps for sweet everyday chats",
            accent = 0xFF34D399,
            animated = false,
            entries = listOf(
                StickerSpec("🐱", "MEOW!", 0xFF292138, 0xFFF9A8D4, keywords = "cat cute"),
                StickerSpec("🐶", "WOOF!", 0xFF2F2418, 0xFFFBBF24, keywords = "dog puppy"),
                StickerSpec("🐼", "COZY", 0xFF18222B, 0xFFCBD5E1, keywords = "panda chill"),
                StickerSpec("🦊", "CLEVER", 0xFF3B1E10, 0xFFFB923C, keywords = "fox smart"),
                StickerSpec("🐧", "WADDLE", 0xFF0F2338, 0xFF7DD3FC, keywords = "penguin cold"),
                StickerSpec("🐸", "RIBBIT", 0xFF0E2F20, 0xFF4ADE80, keywords = "frog hop"),
                StickerSpec("🦉", "NIGHT OWL", 0xFF1E1B4B, 0xFF93C5FD, keywords = "owl late"),
                StickerSpec("🐰", "HUGS!", 0xFF38192A, 0xFFF472B6, keywords = "bunny cute"),
            ),
        ),
        stickerPack(
            id = "sticker_celebrate",
            title = "Party Sparks",
            subtitle = "Animated birthday, win & celebration stickers",
            accent = 0xFFF43F5E,
            animated = true,
            entries = listOf(
                StickerSpec("🎉", "CONGRATS!", 0xFF361229, 0xFFF43F5E, StickerMotion.BOUNCE, "party yay"),
                StickerSpec("🎂", "HBD!", 0xFF3B1C24, 0xFFF9A8D4, StickerMotion.SPARKLE, "birthday cake"),
                StickerSpec("🏆", "CHAMP!", 0xFF33260B, 0xFFFBBF24, StickerMotion.PULSE, "win trophy"),
                StickerSpec("🥂", "CHEERS!", 0xFF2F2212, 0xFFFDE047, StickerMotion.WIGGLE, "toast drink"),
                StickerSpec("🎁", "FOR YOU", 0xFF24133D, 0xFFC084FC, StickerMotion.BOUNCE, "gift present"),
                StickerSpec("🎈", "WOOHOO!", 0xFF0D283D, 0xFF38BDF8, StickerMotion.FLOAT, "balloon fun"),
                StickerSpec("🌟", "STAR!", 0xFF2D250C, 0xFFFCD34D, StickerMotion.SPIN, "gold shine"),
                StickerSpec("💐", "BLOSSOM", 0xFF0D2E25, 0xFF34D399, StickerMotion.FLOAT, "flowers"),
            ),
        ),
        stickerPack(
            id = "sticker_work",
            title = "Office & Study",
            subtitle = "Static productivity & team reply stickers",
            accent = 0xFF60A5FA,
            animated = false,
            entries = listOf(
                StickerSpec("✅", "APPROVED", 0xFF082E22, 0xFF34D399, keywords = "done check"),
                StickerSpec("📌", "NOTED!", 0xFF1E293B, 0xFF38BDF8, keywords = "saved pin"),
                StickerSpec("💻", "CODING", 0xFF0F172A, 0xFF818CF8, keywords = "dev work"),
                StickerSpec("⏰", "BRB!", 0xFF36240D, 0xFFFBBF24, keywords = "soon wait"),
                StickerSpec("📎", "ATTACHED", 0xFF172554, 0xFF60A5FA, keywords = "file doc"),
                StickerSpec("💡", "IDEA!", 0xFF312A0D, 0xFFFDE047, keywords = "smart tip"),
                StickerSpec("📈", "STONKS", 0xFF0B2F23, 0xFF4ADE80, keywords = "growth chart"),
                StickerSpec("🤝", "DEAL!", 0xFF1E2235, 0xFFA5B4FC, keywords = "agree team"),
            ),
        ),
        stickerPack(
            id = "sticker_kawaii_anim",
            title = "Wiggle Kawaii",
            subtitle = "Playful animated wiggle & beat heart stickers",
            accent = 0xFFF472B6,
            animated = true,
            entries = listOf(
                StickerSpec("💖", "UWU", 0xFF3D122C, 0xFFF472B6, StickerMotion.BEAT, "cute love"),
                StickerSpec("🌸", "SWEET!", 0xFF3B1528, 0xFFF9A8D4, StickerMotion.SPIN, "flower pink"),
                StickerSpec("🧸", "HUG ME", 0xFF362315, 0xFFFDBA74, StickerMotion.WIGGLE, "bear soft"),
                StickerSpec("🍓", "BERRY!", 0xFF3A121D, 0xFFFB7185, StickerMotion.BOUNCE, "fruit sweet"),
                StickerSpec("🦋", "MAGIC", 0xFF162044, 0xFF7DD3FC, StickerMotion.FLOAT, "flutter"),
                StickerSpec("🌈", "HAPPY!", 0xFF19243A, 0xFFFBBF24, StickerMotion.PULSE, "rainbow joy"),
                StickerSpec("🧁", "YUMMY!", 0xFF2F173B, 0xFFE879F9, StickerMotion.WIGGLE, "cupcake"),
                StickerSpec("🫶", "BESTIE", 0xFF3D1528, 0xFFFB7185, StickerMotion.BEAT, "friend love"),
            ),
        ),
        stickerPack(
            id = "sticker_gaming",
            title = "Arcade Loot",
            subtitle = "Static GG, combo & level-up gamer stickers",
            accent = 0xFFA78BFA,
            animated = false,
            entries = listOf(
                StickerSpec("🎮", "GG WP", 0xFF1E1B4B, 0xFFA78BFA, keywords = "good game"),
                StickerSpec("👑", "MVP", 0xFF35280B, 0xFFFBBF24, keywords = "king win"),
                StickerSpec("⚔️", "CLUTCH", 0xFF2D1220, 0xFFF43F5E, keywords = "fight boss"),
                StickerSpec("🧩", "COMBO", 0xFF0C2A3B, 0xFF38BDF8, keywords = "puzzle match"),
                StickerSpec("🎲", "RNG!", 0xFF1B2335, 0xFF60A5FA, keywords = "luck roll"),
                StickerSpec("🥇", "#1", 0xFF33260C, 0xFFFCD34D, keywords = "first gold"),
                StickerSpec("🕹️", "PLAY?", 0xFF132D24, 0xFF34D399, keywords = "arcade join"),
                StickerSpec("💥", "POW!", 0xFF3B1A12, 0xFFFB923C, keywords = "hit crit"),
            ),
        ),
        stickerPack(
            id = "sticker_coffee",
            title = "Cafe & Chill",
            subtitle = "Static warm brew, snack & weekend stickers",
            accent = 0xFFFB923C,
            animated = false,
            entries = listOf(
                StickerSpec("☕", "MORNING", 0xFF2F1F14, 0xFFFDBA74, keywords = "coffee gm"),
                StickerSpec("🧋", "BOBA?", 0xFF2B1D36, 0xFFE879F9, keywords = "tea milk"),
                StickerSpec("🍕", "PIZZA!", 0xFF3B1910, 0xFFFB923C, keywords = "food dinner"),
                StickerSpec("🍜", "RAMEN", 0xFF34220E, 0xFFFBBF24, keywords = "noodle soup"),
                StickerSpec("🥐", "SNACK", 0xFF2E2216, 0xFFFCD34D, keywords = "bread cafe"),
                StickerSpec("🍵", "MATCHA", 0xFF102B20, 0xFF4ADE80, keywords = "green tea"),
                StickerSpec("🍩", "TREAT", 0xFF381629, 0xFFF472B6, keywords = "donut sweet"),
                StickerSpec("🛋️", "CHILL", 0xFF182436, 0xFF7DD3FC, keywords = "relax sofa"),
            ),
        ),
        stickerPack(
            id = "sticker_retro_anim",
            title = "Retro Pulse",
            subtitle = "Animated spin & sparkle retro pop stickers",
            accent = 0xFF818CF8,
            animated = true,
            entries = listOf(
                StickerSpec("🪩", "DISCO!", 0xFF1F1642, 0xFFC084FC, StickerMotion.SPIN, "dance retro"),
                StickerSpec("🌟", "SPARK!", 0xFF35280B, 0xFFFDE047, StickerMotion.SPARKLE, "glow star"),
                StickerSpec("💫", "ZOOM!", 0xFF0C263B, 0xFF38BDF8, StickerMotion.SPIN, "fast swirl"),
                StickerSpec("❤️", "HEARTBEAT", 0xFF3A1021, 0xFFF43F5E, StickerMotion.BEAT, "pulse love"),
                StickerSpec("🎵", "JAMMING", 0xFF162247, 0xFF60A5FA, StickerMotion.BOUNCE, "audio tune"),
                StickerSpec("☀️", "BRIGHT!", 0xFF38230B, 0xFFFBBF24, StickerMotion.SPIN, "sunshine"),
                StickerSpec("🌙", "GOODNIGHT", 0xFF141838, 0xFFA5B4FC, StickerMotion.FLOAT, "moon sleep"),
                StickerSpec("✨", "CLASSIC", 0xFF0C2D27, 0xFF34D399, StickerMotion.SPARKLE, "retro shine"),
            ),
        ),
        stickerPack(
            id = "sticker_nanobanana_cats",
            title = "Nano Cats & Pals",
            subtitle = "Animated GIF Nano Banana mascot stickers",
            accent = 0xFF38BDF8,
            animated = true,
            entries = listOf(
                StickerSpec("🐱", "HIYA!", 0xFF0D2338, 0xFF38BDF8, StickerMotion.WIGGLE, "cat wave nano banana cute", R.drawable.img_sticker_cat_wave),
                StickerSpec("🐼", "CHILL", 0xFF14242F, 0xFF7DD3FC, StickerMotion.FLOAT, "panda chill sunglasses nano", R.drawable.img_sticker_panda_chill),
                StickerSpec("🐱", "OKAY!", 0xFF1C2038, 0xFFF472B6, StickerMotion.BOUNCE, "cat happy ok nano", R.drawable.img_sticker_cat_wave),
                StickerSpec("🐼", "NO WORRIES", 0xFF102A26, 0xFF34D399, StickerMotion.PULSE, "panda relax calm nano", R.drawable.img_sticker_panda_chill),
                StickerSpec("🐾", "MEOW~", 0xFF28193B, 0xFFC084FC, StickerMotion.WIGGLE, "paw kitty"),
                StickerSpec("🐟", "SNACK!", 0xFF0E293D, 0xFF22D3EE, StickerMotion.BOUNCE, "fish treat"),
                StickerSpec("💤", "NAP TIME", 0xFF171E38, 0xFFA5B4FC, StickerMotion.FLOAT, "sleep cozy"),
                StickerSpec("🫶", "PURRFECT", 0xFF38162A, 0xFFFB7185, StickerMotion.BEAT, "love cute"),
            ),
        ),
        stickerPack(
            id = "sticker_nanobanana_snacks",
            title = "Nano Cafe GIF",
            subtitle = "Animated GIF Nano Banana boba & cozy vibes",
            accent = 0xFFFBBF24,
            animated = true,
            entries = listOf(
                StickerSpec("🧋", "BOBA TIME", 0xFF2D1D3B, 0xFFE879F9, StickerMotion.BOUNCE, "boba tea nano banana drink", R.drawable.img_sticker_boba_joy),
                StickerSpec("🧋", "YUMMM!", 0xFF36220E, 0xFFFBBF24, StickerMotion.WIGGLE, "sweet milk tea nano", R.drawable.img_sticker_boba_joy),
                StickerSpec("🐼", "COZY SIP", 0xFF1A282B, 0xFF4ADE80, StickerMotion.FLOAT, "panda boba chill nano", R.drawable.img_sticker_panda_chill),
                StickerSpec("🐱", "ORDER?", 0xFF2A192E, 0xFFF9A8D4, StickerMotion.PULSE, "cat cafe nano", R.drawable.img_sticker_cat_wave),
                StickerSpec("☕", "ESPRESSO", 0xFF2E1E13, 0xFFFDBA74, StickerMotion.PULSE, "coffee wake"),
                StickerSpec("🥐", "FRESH!", 0xFF332612, 0xFFFCD34D, StickerMotion.SPARKLE, "bakery pastry"),
                StickerSpec("🍰", "TREAT", 0xFF3B1528, 0xFFF472B6, StickerMotion.BEAT, "cake sweet"),
                StickerSpec("🍵", "MATCHA", 0xFF0E2C22, 0xFF34D399, StickerMotion.FLOAT, "green tea"),
            ),
        ),
        stickerPack(
            id = "sticker_nanobanana_cyber",
            title = "Nano Cyber GIF",
            subtitle = "Animated GIF Nano Banana rocket & neon hype",
            accent = 0xFF22D3EE,
            animated = true,
            entries = listOf(
                StickerSpec("🚀", "LAUNCH!", 0xFF0C1536, 0xFF22D3EE, StickerMotion.FLOAT, "rocket cyber nano banana", R.drawable.img_sticker_cyber_rocket),
                StickerSpec("🚀", "TO MOON", 0xFF151238, 0xFF818CF8, StickerMotion.BOUNCE, "rocket hype nano", R.drawable.img_sticker_cyber_rocket),
                StickerSpec("🔥", "TURBO!", 0xFF38160E, 0xFFFB923C, StickerMotion.PULSE, "fire flame nano speed", R.drawable.img_sticker_fire_hype),
                StickerSpec("🔥", "GG LIT", 0xFF2E1220, 0xFFF43F5E, StickerMotion.BEAT, "hype fire nano", R.drawable.img_sticker_fire_hype),
                StickerSpec("⚡", "BOOST", 0xFF0A2438, 0xFF38BDF8, StickerMotion.PULSE, "fast power"),
                StickerSpec("🛰️", "ONLINE", 0xFF13293D, 0xFF60A5FA, StickerMotion.SPIN, "sync signal"),
                StickerSpec("💎", "EPIC", 0xFF0B2E36, 0xFF2DD4BF, StickerMotion.SPARKLE, "rare gem"),
                StickerSpec("🤖", "BEEP!", 0xFF1B1F38, 0xFFA78BFA, StickerMotion.WIGGLE, "bot tech"),
            ),
        ),
        stickerPack(
            id = "sticker_nanobanana_hype",
            title = "Nano Daily Hype",
            subtitle = "Animated GIF mix of all Nano Banana stickers",
            accent = 0xFFFB923C,
            animated = true,
            entries = listOf(
                StickerSpec("🔥", "ON FIRE!", 0xFF3D170E, 0xFFFB923C, StickerMotion.BOUNCE, "fire hype lit nano", R.drawable.img_sticker_fire_hype),
                StickerSpec("🐱", "GOOD VIBES", 0xFF102B3D, 0xFF38BDF8, StickerMotion.WIGGLE, "cat wave happy nano", R.drawable.img_sticker_cat_wave),
                StickerSpec("🧋", "CHEERS!", 0xFF331B3D, 0xFFE879F9, StickerMotion.PULSE, "boba toast nano", R.drawable.img_sticker_boba_joy),
                StickerSpec("🚀", "SHIPPED!", 0xFF12183B, 0xFF22D3EE, StickerMotion.SPARKLE, "rocket done nano", R.drawable.img_sticker_cyber_rocket),
                StickerSpec("🐼", "SO CHILL", 0xFF0F2B23, 0xFF4ADE80, StickerMotion.FLOAT, "panda cool nano", R.drawable.img_sticker_panda_chill),
                StickerSpec("🥳", "BOOM!", 0xFF381629, 0xFFF43F5E, StickerMotion.BEAT, "party win"),
                StickerSpec("💯", "SLAY!", 0xFF2B1A40, 0xFFC084FC, StickerMotion.PULSE, "perfect 100"),
                StickerSpec("🌟", "LEGIT!", 0xFF36280B, 0xFFFBBF24, StickerMotion.SPARKLE, "star gold"),
            ),
        ),
    )

    // ─── 10 EMOTICON (KAOMOJI) PACKS ──────────────────────────────────────────
    val EMOTICON_PACKS: List<ExpressionPack> = listOf(
        emoticonPack(
            id = "emoticon_happy",
            title = "Happy & Cheer",
            subtitle = "Classic warm smiles & joyful kaomoji",
            accent = 0xFFFBBF24,
            starter = true,
            entries = listOf(
                "(^_^)" to "Smile", "(≧◡≦)" to "Overjoyed", "(｡◕‿◕｡)" to "Sweet",
                "(^▽^)" to "Cheer", "(o^▽^o)" to "Glad", "(´｡• ᵕ •｡`)" to "Soft Smile",
                "ヽ(^o^)ノ" to "Yay", "(*^▽^*)" to "Happy", "(⌒‿⌒)" to "Warm",
                "(￣▽￣)" to "Chilled", "( ´ ▽ ` )" to "Relaxed", "(✧ω✧)" to "Excited",
            ),
        ),
        emoticonPack(
            id = "emoticon_love",
            title = "Love & Warmth",
            subtitle = "Hearts, blushes, hugs & cute affection",
            accent = 0xFFF43F5E,
            entries = listOf(
                "(♥‿♥)" to "Heart Eyes", "(づ｡◕‿‿◕｡)づ" to "Big Hug", "(♡˙︶˙♡)" to "Adore",
                "(⁄ ⁄•⁄ω⁄•⁄ ⁄)" to "Shy Blush", "( ˘ ³˘)♥" to "Kiss", "(´ ε ` )♡" to "Blow Kiss",
                "(灬º‿º灬)♡" to "Love It", "⊂(・▽・⊂)" to "Hug Me", "(♡°▽°♡)" to "Swoon",
                "(◕‿◕)♡" to "Sweetheart", "(*˘︶˘*).｡.:*♡" to "Dreamy", "(ɔˆз(ˆ⌣ˆc)" to "Cuddle",
            ),
        ),
        emoticonPack(
            id = "emoticon_shrug",
            title = "Shrugs & Sass",
            subtitle = "Meh, dunno, smug & side-eye classics",
            accent = 0xFF38BDF8,
            entries = listOf(
                "¯\\_(ツ)_/¯" to "Shrug", "(¬_¬)" to "Side Eye", "(ಠ_ಠ)" to "Disapprove",
                "( ͡° ͜ʖ ͡°)" to "Lenny", "(￣ー￣)" to "Smug", "(ー_ー;)" to "Awkward",
                "(；一_一)" to "Unimpressed", "┐(￣ヘ￣)┌" to "Dunno", "(¬‿¬)" to "Sly",
                "(︶︹︺)" to "Meh", "╮(╯▽╰)╭" to "Oh Well", "(・_・;)" to "Sweat",
            ),
        ),
        emoticonPack(
            id = "emoticon_sad",
            title = "Sad & Sighs",
            subtitle = "Tears, sympathy, oops & moody sighs",
            accent = 0xFF60A5FA,
            entries = listOf(
                "(╥_╥)" to "Crying", "(T_T)" to "Tears", "(;﹏;)" to "Sob",
                "(｡•́︿•̀｡)" to "Pout", "(ಥ﹏ಥ)" to "Upset", "(╯︵╰,)" to "Down",
                "(；′⌒`)" to "Hurt", "(´-ω-`)" to "Sigh", "(._.)" to "Sorry",
                "(>_<)" to "Oops", "(x_x)" to "Defeated", "(-_-;)" to "Tired",
            ),
        ),
        emoticonPack(
            id = "emoticon_cats",
            title = "Cats & Cute",
            subtitle = "Playful neko, paws & tiny animals",
            accent = 0xFFF472B6,
            entries = listOf(
                "(=^･ω･^=)" to "Neko", "(=①ω①=)" to "Kitten", "(^=˃ᆺ˂)" to "Meow",
                "ฅ^•ﻌ•^ฅ" to "Paws", "(=ↀωↀ=)" to "Cat Stare", "ʕ•ᴥ•ʔ" to "Bear",
                "(ᵔᴥᵔ)" to "Puppy", "(・(エ)・)" to "Koala", "(=^･^=)" to "Purr",
                "ヾ(=`ω´=)ノ”" to "Grumpy Cat", "(^・x・^)" to "Bunny", "V●ᴥ●V" to "Doggo",
            ),
        ),
        emoticonPack(
            id = "emoticon_table",
            title = "Table Flip & Rage",
            subtitle = "Dramatic flips, anger & un-flips",
            accent = 0xFFFB923C,
            entries = listOf(
                "(╯°□°)╯︵ ┻━┻" to "Table Flip", "┬─┬ ノ( ゜-゜ノ)" to "Put Back",
                "┻━┻ ︵ヽ(`Д´)ﾉ︵ ┻━┻" to "Double Flip", "(╬ Ò﹏Ó)" to "Angry",
                "(ง •̀_•́)ง" to "Fight Me", "(ノಠ益ಠ)ノ彡┻━┻" to "Rage Flip",
                "(>_<)!" to "Argh", "(＃`Д´)" to "Shout", "(メ` ﾛ ´)" to "Furious",
                "┌∩┐(◣_◢)┌∩┐" to "Nope", "ᕙ(⇀‸↼‶)ᕗ" to "Buff", "(｀へ´)" to "Hmph",
            ),
        ),
        emoticonPack(
            id = "emoticon_sleepy",
            title = "Sleepy & Cozy",
            subtitle = "Yawns, naps, blankets & calm nights",
            accent = 0xFFA5B4FC,
            entries = listOf(
                "(－_－) zzZ" to "Asleep", "(∪｡∪)｡｡｡zzz" to "Nap Time", "(=_=)" to "Sleepy",
                "(￣o￣) . z Z" to "Doze", "( ´Д`)y━･~~" to "Break", "(￣ω￣;)" to "Drowsy",
                "(つω`｡)" to "Rub Eyes", "( ˘ω˘ )ｽﾔｧ" to "Peaceful", "(〜￣▽￣)〜" to "Vibing",
                "(_ _).oO" to "Dreaming", "( ˇωˇ )" to "Cozy", "(っ- ‸ - ς)" to "Bedtime",
            ),
        ),
        emoticonPack(
            id = "emoticon_hype",
            title = "Hype & Party",
            subtitle = "Confetti, dancing, music & cheering",
            accent = 0xFF34D399,
            entries = listOf(
                "\\(^o^)/" to "Hooray", "♪~ ᕕ(ᐛ)ᕗ" to "Strut", "┏(＾0＾)┛" to "Dance",
                "ヽ(⌐■_■)ノ♪♬" to "DJ Vibe", "ヾ(＠＾▽＾＠)ﾉ" to "Party", "(*•̀ᴗ•́*)و ̑̑" to "You Got It",
                "＼(￣▽￣)／" to "Victory", "(ﾉ◕ヮ◕)ﾉ*:･ﾟ✧" to "Magic Yay", "└(＾＾)┐" to "Groove",
                "ƪ(˘⌣˘)ʃ" to "Sway", "┌(・。・)┘♪" to "Jam", "☆*:.｡.o(≧▽≦)o.｡.:*☆" to "Epic",
            ),
        ),
        emoticonPack(
            id = "emoticon_sparkle",
            title = "Magic & Stars",
            subtitle = "Sparkling stars, blessings & aesthetic",
            accent = 0xFFE879F9,
            entries = listOf(
                "*:･ﾟ✧" to "Sparkle", "✧･ﾟ: *✧･ﾟ:*" to "Shimmer", "(ﾉ´ヮ`)ﾉ*: ･ﾟ" to "Cast Spell",
                "(☆▽☆)" to "Starry", "(✦ ‿ ✦)" to "Glow", "｡ﾟ( ﾟ^∀^ﾟ)ﾟ｡" to "Shine Laugh",
                "☆彡" to "Shooting Star", "✩°｡⋆⸜(ू˙꒳​˙ )" to "Float", "(｡･ω･｡)ﾉ♡" to "Bless",
                "✦✧✦" to "Stars", "ﾟ+*:;;:* *:;;:*+ﾟ" to "Glitter", "(✿◠‿◠)" to "Bloom",
            ),
        ),
        emoticonPack(
            id = "emoticon_work",
            title = "Focus & Coding",
            subtitle = "Typing, salutes, coffee & shipping fast",
            accent = 0xFF22D3EE,
            entries = listOf(
                "(⌐■_■)" to "Deal With It", "φ(．．;)" to "Writing", "（ ^_^）o自自o（^_^ ）" to "Coffee",
                "( •_•)O*¯`·.¸.·´¯`°Q(•_• )" to "Ping Pong", "( ﾟдﾟ)b" to "Nice Job",
                "d=(´▽｀)=b" to "Double Up", "(￣^￣)ゞ" to "Salute", "ヽ(`д´；)/" to "Bug!",
                "( •̀ᄇ• ́)ﻭ✧" to "Focus", "┬┴┬┴┤(･_├┬┴┬┴" to "Peek", "┏(｀ー´)┛" to "Deploy",
                "( •_•)>⌐■-■" to "Debug",
            ),
        ),
        emoticonPack(
            id = "emoticon_anime",
            title = "Anime Reactions",
            subtitle = "Dramatic sparks, shock & hyped manga faces",
            accent = 0xFFE879F9,
            entries = listOf(
                "(๑˃ᴗ˂)ﻭ" to "Yes!", "(ง ื▿ ื)ว" to "Let's Go", "(⊙_⊙;)" to "Shocked",
                "Σ(°△°|||)" to "Whoa!", "(°ロ°) !" to "Gasp", "(｡•̀ᴗ-)✧" to "Wink",
                "ᕙ(⇀‸↼‶)ᕗ" to "Stronk", "(ﾉ´ з `)ノ" to "Cheer Kiss", "(´･_･`)" to "Oops",
                "( ≧Д≦)" to "Nooo", "(✧Д✧)→" to "Notice Me", "(☆▽☆)ﾉ" to "Senpai",
            ),
        ),
        emoticonPack(
            id = "emoticon_polite",
            title = "Polite & Thanks",
            subtitle = "Bows, gratitude, greetings & warm welcomes",
            accent = 0xFF2DD4BF,
            entries = listOf(
                "m(_ _)m" to "Deep Bow", "(シ_ _)シ" to "Respect", "(*ᴗˬᴗ)⁾⁾" to "Thank You",
                "(｡•́‿•̀｡)ﾉ" to "Hello", "(*^▽^)/*☆" to "Welcome", "( ´ ▽ ` )ﾉ" to "See Ya",
                "(´｡• ᵕ •｡`) ♡" to "So Kind", "٩(ˊᗜˋ*)و" to "Appreciate", "(o^ ^o)" to "Gladly",
                "(=´∀｀)人(´∀｀=)" to "Besties", "(´• ω •`)ﾉ" to "Bye", "( ˘ ³˘)" to "Warmly",
            ),
        ),
        emoticonPack(
            id = "emoticon_wild",
            title = "Wild & Mini Pets",
            subtitle = "Frogs, bunnies, birds, ducks & bears",
            accent = 0xFF4ADE80,
            entries = listOf(
                "⊂(・(ェ)・)⊃" to "Bear Hug", "(((*°▽°*)八(*°▽°*)))" to "Squad",
                "（・⊝・）" to "Bird", "°˖✧(⁰▿⁰)✧˖°" to "Bunny Glow", "くコ:彡" to "Squid",
                "ଘ(੭ˊᵕˋ)੭" to "Angel", "( •ө• )" to "Duck", "≧(•‿•)≦" to "Frog",
                "ʕ•́ᴥ•̀ʔっ" to "Bear Care", "(ᵔ.ᵔ)" to "Hamster", "Ƹ̵̡Ӝ̵̨̄Ʒ" to "Butterfly",
                "~(˘▾˘~)" to "Wiggle",
            ),
        ),
    )

    val ALL_PACKS: List<ExpressionPack> = EMOJI_PACKS + STICKER_PACKS + EMOTICON_PACKS

    fun packsFor(category: ExpressionCategory): List<ExpressionPack> = when (category) {
        ExpressionCategory.EMOJI -> EMOJI_PACKS
        ExpressionCategory.STICKER -> STICKER_PACKS
        ExpressionCategory.EMOTICON -> EMOTICON_PACKS
    }

    fun findPack(packId: String): ExpressionPack? = ALL_PACKS.firstOrNull { it.id == packId }

    fun findItem(itemId: String): ExpressionItem? {
        for (pack in ALL_PACKS) {
            val found = pack.items.firstOrNull { it.id == itemId }
            if (found != null) return found
        }
        return null
    }
}
