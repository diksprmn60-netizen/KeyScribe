package com.example

import com.example.scanner.OcrLineBox
import com.example.scanner.RedactionRect
import com.example.scanner.ScanCategoryTag
import com.example.scanner.ScannedPage
import com.example.scanner.SmartNamingHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartNamingHelperTest {

    @Test
    fun detectsInvoiceReferenceIsoDateAndCategory() {
        val text = """
            TAX INVOICE
            Invoice #: INV-2026-884
            Issue Date: 2026-11-18
            Amount Due: $420.00
        """.trimIndent()

        val suggestion = SmartNamingHelper.suggestFromText(text)
        assertEquals(ScanCategoryTag.INVOICE, suggestion.suggestedCategory)
        assertEquals("2026-11-18", suggestion.detectedDate)
        assertEquals("INV-2026-884", suggestion.detectedReference)
        assertTrue(suggestion.suggestedBaseName.contains("INV-2026-884"))
        assertTrue(suggestion.suggestedBaseName.contains("2026-11-18"))
    }

    @Test
    fun detectsDmyDateAndReceiptCategory() {
        val text = """
            Coffee Roasters
            Receipt #R-1094
            Date: 07/04/2026
            Subtotal: 12.50
            Grand Total: 14.00
        """.trimIndent()

        val suggestion = SmartNamingHelper.suggestFromText(text)
        assertEquals(ScanCategoryTag.RECEIPT, suggestion.suggestedCategory)
        assertEquals("2026-04-07", suggestion.detectedDate)
        assertTrue(suggestion.candidateNames.isNotEmpty())
    }

    @Test
    fun detectsContractIdBookAndNotesCategories() {
        assertEquals(
            ScanCategoryTag.CONTRACT,
            SmartNamingHelper.detectCategory("This Service Agreement is hereby entered by both parties."),
        )
        assertEquals(
            ScanCategoryTag.ID_DOC,
            SmartNamingHelper.detectCategory("National ID Card - Date of Birth 1995-01-01"),
        )
        assertEquals(
            ScanCategoryTag.BOOK,
            SmartNamingHelper.detectCategory("Chapter 4: Modern Scanners - Page 112"),
        )
        assertEquals(
            ScanCategoryTag.NOTES,
            SmartNamingHelper.detectCategory("Quick grocery list: apples, oat milk, bread"),
        )
    }

    @Test
    fun sanitizeFileBaseRemovesUnsafeCharactersAndHandlesBlank() {
        assertEquals("My_Report_2026", SmartNamingHelper.sanitizeFileBase("  My/Report: *2026?!  "))
        assertEquals("KeyScribe_Scan", SmartNamingHelper.sanitizeFileBase("///..."))
    }

    @Test
    fun redactionStripsOverlappingOcrLinesAndPreservesSafeLines() {
        val lines = listOf(
            OcrLineBox("PUBLIC HEADER", left = 0.1f, top = 0.05f, right = 0.9f, bottom = 0.12f),
            OcrLineBox("SSN 123-45-6789", left = 0.1f, top = 0.40f, right = 0.6f, bottom = 0.47f),
            OcrLineBox("THANK YOU", left = 0.1f, top = 0.80f, right = 0.5f, bottom = 0.88f),
        )
        val redactions = listOf(RedactionRect(left = 0.08f, top = 0.38f, right = 0.65f, bottom = 0.50f))

        val safeLines = SmartNamingHelper.filterRedactedOcrLines(lines, redactions)
        assertEquals(2, safeLines.size)
        assertTrue(safeLines.any { it.text == "PUBLIC HEADER" })
        assertTrue(safeLines.any { it.text == "THANK YOU" })
        assertFalse(safeLines.any { it.text.contains("SSN") })
    }

    @Test
    fun redactionWithoutBoundingBoxesOmitsUnpositionedTextSafely() {
        val page = ScannedPage(
            rawPath = "/tmp/raw.jpg",
            processedPath = "/tmp/proc.jpg",
            recognizedText = "SECRET ACCOUNT 9999-8888",
            ocrLines = emptyList(),
            redactions = listOf(RedactionRect(0.1f, 0.1f, 0.9f, 0.5f)),
        )
        assertEquals("", SmartNamingHelper.filterRedactedPageText(page))
    }
}
