package com.example.expression

enum class ExpressionCategory(val label: String, val shortLabel: String) {
    EMOJI("Emoji", "Emoji"),
    STICKER("Stickers", "Stick"),
    EMOTICON("Emoticons", "Kaomoji"),
}

enum class StickerMotion {
    NONE,
    BOUNCE,
    PULSE,
    WIGGLE,
    FLOAT,
    SPIN,
    SPARKLE,
    BEAT,
}

data class ExpressionItem(
    val id: String,
    val packId: String,
    val category: ExpressionCategory,
    /** Unicode emoji, kaomoji string, or short sticker caption */
    val display: String,
    val label: String,
    val keywords: String = "",
    val animated: Boolean = false,
    val motion: StickerMotion = StickerMotion.NONE,
    val bgColorHex: Long = 0xFF1E293B,
    val accentColorHex: Long = 0xFF38BDF8,
    /** Big symbol/glyph drawn inside sticker card & exported PNG/GIF */
    val stickerSymbol: String = "",
    /** Non-blank for user-imported stickers/custom emoji backed by local PNG/GIF files */
    val customFilePath: String = "",
    /** Optional Unicode fallback when inserting custom image emoji into plain-text fields */
    val fallbackEmoji: String = "",
    val mimeType: String = "",
    /** Optional bundled drawable resource ID for Nano Banana or die-cut sticker artwork */
    val drawableResId: Int = 0,
    /** True for transparent die-cut character stickers (Telegram/WhatsApp/LINE style, no box frame) */
    val isDieCut: Boolean = false,
) {
    val isCustomMedia: Boolean
        get() = customFilePath.isNotBlank()

    val hasBundledArt: Boolean
        get() = drawableResId != 0
}

data class ExpressionPack(
    val id: String,
    val category: ExpressionCategory,
    val title: String,
    val subtitle: String,
    val version: String = "1.0.0",
    val isAnimated: Boolean = false,
    val isStarter: Boolean = false,
    val isCustom: Boolean = false,
    val accentColorHex: Long = 0xFF38BDF8,
    val items: List<ExpressionItem>,
) {
    val previewGlyph: String
        get() = items.firstOrNull()?.let {
            if (category == ExpressionCategory.STICKER && it.stickerSymbol.isNotBlank()) it.stickerSymbol else it.display
        } ?: "✨"

    val estimatedSizeLabel: String
        get() = when {
            isCustom -> "${items.size} custom"
            category == ExpressionCategory.STICKER && isAnimated -> "~${(items.size * 42).coerceAtLeast(180)} KB"
            category == ExpressionCategory.STICKER -> "~${(items.size * 16).coerceAtLeast(80)} KB"
            else -> "~${(items.size * 2).coerceAtLeast(12)} KB"
        }
}

data class ExpressionPackState(
    val pack: ExpressionPack,
    val isDownloaded: Boolean,
    val isHidden: Boolean,
    val sizeBytes: Long,
    val installedVersion: String,
    val isBusy: Boolean = false,
)
