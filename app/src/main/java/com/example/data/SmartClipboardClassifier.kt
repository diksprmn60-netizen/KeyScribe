package com.example.data

import java.util.Locale

enum class SmartSnippetKind(val label: String) {
    LINK("Link"),
    EMAIL("Email"),
    PHONE("Phone"),
    CODE("Code"),
    TEXT("Text"),
}

enum class ClipManagerFilter(val label: String) {
    ALL("All"),
    TEXT("Text"),
    LINKS("Links"),
    EMAILS("Email"),
    PHONES("Phone"),
    CODE("Code"),
    IMAGE("Img"),
    VIDEO("Vid"),
    FILE("File"),
}

/**
 * Pure Kotlin helper for smart clipboard snippet classification, domain extraction,
 * relative timestamps, filtering, and smart titles — no Android framework or DB migration needed.
 */
object SmartClipboardClassifier {

    private val URL_REGEX = Regex(
        """^(https?://|www\.)[^\s]+$""",
        RegexOption.IGNORE_CASE,
    )
    private val EMAIL_REGEX = Regex(
        """^[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}$""",
    )
    private val PHONE_REGEX = Regex(
        """^\+?[\d][\d\s\-().]{6,18}\d$""",
    )
    private val CODE_HINT_REGEX = Regex(
        """(\{[\s\S]*\}|;\s*$|\b(fun |val |var |class |def |const |let |function |SELECT |INSERT |UPDATE |git |npm |./gradlew|docker |curl )\b|=>|==|!=|</?[a-zA-Z][^>]*>)""",
    )

    fun classify(rawText: String): SmartSnippetKind {
        val text = rawText.trim()
        if (text.isEmpty()) return SmartSnippetKind.TEXT
        if (!text.contains('\n') && URL_REGEX.matches(text)) return SmartSnippetKind.LINK
        if (!text.contains('\n') && EMAIL_REGEX.matches(text)) return SmartSnippetKind.EMAIL
        if (!text.contains('\n') && PHONE_REGEX.matches(text)) {
            val digitCount = text.count { it.isDigit() }
            if (digitCount in 7..15) return SmartSnippetKind.PHONE
        }
        if (CODE_HINT_REGEX.containsMatchIn(text)) return SmartSnippetKind.CODE
        return SmartSnippetKind.TEXT
    }

    fun extractDomain(rawUrl: String): String {
        val cleaned = rawUrl.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("HTTPS://")
            .removePrefix("HTTP://")
            .removePrefix("www.")
        val host = cleaned.substringBefore('/').substringBefore('?').substringBefore('#').trim()
        return host.take(28)
    }

    fun smartTitle(rawText: String, kind: SmartSnippetKind = classify(rawText)): String {
        val clean = rawText.trim()
        if (clean.isEmpty()) return "Text Snippet"
        return when (kind) {
            SmartSnippetKind.LINK -> extractDomain(clean).ifBlank { "Link Snippet" }
            SmartSnippetKind.EMAIL -> clean.take(36)
            SmartSnippetKind.PHONE -> clean.take(24)
            SmartSnippetKind.CODE -> clean.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(36) ?: "Code Snippet"
            SmartSnippetKind.TEXT -> clean.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(36) ?: "Text Snippet"
        }
    }

    fun formatRelativeAge(createdAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val deltaSec = ((nowMs - createdAtMs).coerceAtLeast(0L)) / 1000L
        return when {
            deltaSec < 45L -> "now"
            deltaSec < 3600L -> "${deltaSec / 60L}m"
            deltaSec < 86_400L -> "${deltaSec / 3600L}h"
            deltaSec < 7L * 86_400L -> "${deltaSec / 86_400L}d"
            else -> "${deltaSec / (7L * 86_400L)}w"
        }
    }

    fun matchesFilter(
        item: ClipboardItemEntity,
        filter: ClipManagerFilter,
        query: String,
    ): Boolean {
        val typeOk = when (filter) {
            ClipManagerFilter.ALL -> true
            ClipManagerFilter.TEXT -> item.itemType == ClipboardItemType.TEXT.name
            ClipManagerFilter.LINKS -> item.itemType == ClipboardItemType.TEXT.name &&
                classify(item.textContent) == SmartSnippetKind.LINK
            ClipManagerFilter.EMAILS -> item.itemType == ClipboardItemType.TEXT.name &&
                classify(item.textContent) == SmartSnippetKind.EMAIL
            ClipManagerFilter.PHONES -> item.itemType == ClipboardItemType.TEXT.name &&
                classify(item.textContent) == SmartSnippetKind.PHONE
            ClipManagerFilter.CODE -> item.itemType == ClipboardItemType.TEXT.name &&
                classify(item.textContent) == SmartSnippetKind.CODE
            ClipManagerFilter.IMAGE -> item.itemType == ClipboardItemType.IMAGE.name
            ClipManagerFilter.VIDEO -> item.itemType == ClipboardItemType.VIDEO.name
            ClipManagerFilter.FILE -> item.itemType == ClipboardItemType.FILE.name
        }
        if (!typeOk) return false
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return true
        if (item.title.lowercase(Locale.ROOT).contains(q)) return true
        if (item.textContent.lowercase(Locale.ROOT).contains(q)) return true
        if (item.itemType == ClipboardItemType.TEXT.name) {
            val kindLabel = classify(item.textContent).label.lowercase(Locale.ROOT)
            if (kindLabel.contains(q)) return true
        }
        return false
    }

    /**
     * Returns only the smart filter pills relevant to the user's saved clips so the
     * keyboard filter strip stays compact and uncluttered.
     */
    fun availableFilters(items: List<ClipboardItemEntity>): List<ClipManagerFilter> {
        val hasLinks = items.any { it.itemType == ClipboardItemType.TEXT.name && classify(it.textContent) == SmartSnippetKind.LINK }
        val hasEmails = items.any { it.itemType == ClipboardItemType.TEXT.name && classify(it.textContent) == SmartSnippetKind.EMAIL }
        val hasPhones = items.any { it.itemType == ClipboardItemType.TEXT.name && classify(it.textContent) == SmartSnippetKind.PHONE }
        val hasCode = items.any { it.itemType == ClipboardItemType.TEXT.name && classify(it.textContent) == SmartSnippetKind.CODE }
        return buildList {
            add(ClipManagerFilter.ALL)
            if (hasLinks) add(ClipManagerFilter.LINKS)
            if (hasEmails) add(ClipManagerFilter.EMAILS)
            if (hasPhones) add(ClipManagerFilter.PHONES)
            if (hasCode) add(ClipManagerFilter.CODE)
            add(ClipManagerFilter.TEXT)
            add(ClipManagerFilter.IMAGE)
            add(ClipManagerFilter.VIDEO)
            add(ClipManagerFilter.FILE)
        }
    }
}
