package com.example.scanner

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ScanCategoryTag(val label: String) {
    RECEIPT("Receipt"),
    INVOICE("Invoice"),
    NOTES("Notes"),
    ID_DOC("ID"),
    CONTRACT("Contract"),
    BOOK("Book"),
}

data class SmartNameSuggestion(
    val suggestedBaseName: String,
    val candidateNames: List<String>,
    val suggestedCategory: ScanCategoryTag,
    val detectedDate: String?,
    val detectedReference: String?,
)

/**
 * Pure offline helpers for:
 * 1) Smart filename suggestions from detected dates, invoice/receipt numbers, or headings.
 * 2) Category tag classification.
 * 3) Redaction-safe OCR filtering so masked content never leaks into PDF/DOCX/TXT text layers.
 */
object SmartNamingHelper {
    private val ISO_DATE_REGEX = Regex("\\b(20\\d{2})[-/.](0?[1-9]|1[0-2])[-/.](0?[1-9]|[12]\\d|3[01])\\b")
    private val DMY_DATE_REGEX = Regex("\\b(0?[1-9]|[12]\\d|3[01])[-/.](0?[1-9]|1[0-2])[-/.](20\\d{2})\\b")
    private val REF_REGEX = Regex(
        "(?i)\\b(?:invoice|inv|receipt|order|ref|bill|no\\.?)\\b[ \\t]*(?:#|no\\.?)?[ \\t]*[:#\\-]?[ \\t]*((?=[A-Z0-9\\-/]*\\d)[A-Z0-9][A-Z0-9\\-/]{2,18})\\b"
    )
    private val INVALID_FILENAME_CHARS = Regex("[^a-zA-Z0-9_\\- ]")

    fun suggestFromText(
        rawText: String,
        fallbackTimestampMs: Long = System.currentTimeMillis(),
    ): SmartNameSuggestion {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(fallbackTimestampMs))
        val cleanText = rawText.trim()
        val detectedDate = extractDate(cleanText)
        val detectedRef = REF_REGEX.find(cleanText)?.groupValues?.getOrNull(1)
            ?.let(::sanitizeSegment)
            ?.takeIf { it.length >= 3 }
        val category = detectCategory(cleanText)
        val topHeading = cleanText.lines()
            .map { it.trim() }
            .firstOrNull { line ->
                line.length in 4..44 && line.count { it.isLetter() } >= 3
            }
            ?.let(::sanitizeSegment)

        val datePart = detectedDate ?: today
        val candidates = linkedSetOf<String>()
        if (detectedRef != null) {
            candidates.add("${category.label}_${detectedRef}_$datePart")
        }
        if (topHeading != null) {
            candidates.add("${topHeading}_$datePart")
        }
        candidates.add("${category.label}_$datePart")
        candidates.add("Scan_$datePart")

        val list = candidates.map { sanitizeFileBase(it) }.distinct()
        return SmartNameSuggestion(
            suggestedBaseName = list.first(),
            candidateNames = list.take(4),
            suggestedCategory = category,
            detectedDate = detectedDate,
            detectedReference = detectedRef,
        )
    }

    fun sanitizeFileBase(input: String): String {
        val cleaned = input
            .trim()
            .replace(Regex("[/\\\\]+"), "_")
            .replace(INVALID_FILENAME_CHARS, "")
            .replace(Regex("\\s+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_', '-', '.')
            .take(64)
        return cleaned.ifBlank { "KeyScribe_Scan" }
    }

    fun detectCategory(text: String): ScanCategoryTag {
        val lower = text.lowercase(Locale.US)
        return when {
            listOf("invoice", "bill to", "due date", "amount due", "tax invoice", "faktur").any { it in lower } ->
                ScanCategoryTag.INVOICE
            listOf("receipt", "subtotal", "grand total", "change due", "cashier", "struk", "nota").any { it in lower } ->
                ScanCategoryTag.RECEIPT
            listOf("agreement", "contract", "hereby", "party of the", "signature", "terms and conditions", "perjanjian").any { it in lower } ->
                ScanCategoryTag.CONTRACT
            listOf("passport", "driver license", "national id", "identity card", "date of birth", "ktp", "sim").any { it in lower } ->
                ScanCategoryTag.ID_DOC
            listOf("chapter ", "isbn", "page ", "table of contents").any { it in lower } ->
                ScanCategoryTag.BOOK
            else -> ScanCategoryTag.NOTES
        }
    }

    private fun extractDate(text: String): String? {
        ISO_DATE_REGEX.find(text)?.let { m ->
            val y = m.groupValues[1]
            val mo = m.groupValues[2].padStart(2, '0')
            val d = m.groupValues[3].padStart(2, '0')
            return "$y-$mo-$d"
        }
        DMY_DATE_REGEX.find(text)?.let { m ->
            val d = m.groupValues[1].padStart(2, '0')
            val mo = m.groupValues[2].padStart(2, '0')
            val y = m.groupValues[3]
            return "$y-$mo-$d"
        }
        return null
    }

    private fun sanitizeSegment(raw: String): String =
        raw.replace(INVALID_FILENAME_CHARS, "")
            .replace(Regex("\\s+"), "_")
            .trim('_', '-')
            .take(28)

    /**
     * Excludes any OCR line overlapping a user-drawn RedactionRect so sensitive masked
     * fields cannot leak inside hidden selectable PDF, DOCX, or TXT layers.
     */
    fun filterRedactedOcrLines(
        lines: List<OcrLineBox>,
        redactions: List<RedactionRect>,
    ): List<OcrLineBox> {
        if (redactions.isEmpty()) return lines
        val normRedactions = redactions.map { it.normalized() }
        return lines.filter { line ->
            normRedactions.none { r -> r.intersects(line) }
        }
    }

    fun filterRedactedPageText(
        page: ScannedPage,
    ): String {
        if (page.redactions.isEmpty()) {
            return page.recognizedText.ifBlank {
                page.ocrLines.joinToString("\n") { it.text }
            }.trim()
        }
        // When redactions exist, strictly derive exported text ONLY from non-redacted line boxes.
        if (page.ocrLines.isNotEmpty()) {
            return filterRedactedOcrLines(page.ocrLines, page.redactions)
                .joinToString("\n") { it.text }
                .trim()
        }
        // If no bounding boxes exist on a redacted page, omit the unpositioned text safely rather than leaking secrets.
        return ""
    }
}
