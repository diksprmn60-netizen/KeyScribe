package com.example

import com.example.scanner.DocumentExportEngine
import com.example.scanner.ExportCompression
import com.example.scanner.OcrLineBox
import com.example.scanner.PdfPageInput
import com.example.scanner.PdfSecurityAndWriter
import com.example.scanner.RedactionRect
import com.example.scanner.ScanExportFormat
import com.example.scanner.ScannedPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class DocumentExportTest {

    @Test
    fun docxExportProducesValidOoxmlArchiveWithEscapedXml() {
        val out = ByteArrayOutputStream()
        DocumentExportEngine.writeDocx(
            title = "Q4 Report & <Notes>",
            pageTexts = listOf("Amount < 500 & \"Approved\" 'OK'", "Second page line"),
            output = out,
        )

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                entry = zip.nextEntry
            }
        }

        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("_rels/.rels"))
        assertTrue(entries.containsKey("word/_rels/document.xml.rels"))
        assertTrue(entries.containsKey("word/document.xml"))

        val docXml = entries.getValue("word/document.xml")
        assertTrue(docXml.contains("Q4 Report &amp; &lt;Notes&gt;"))
        assertTrue(docXml.contains("Amount &lt; 500 &amp; &quot;Approved&quot; &apos;OK&apos;"))
        assertTrue(docXml.contains("w:type=\"page\""))
        assertTrue(docXml.contains("Second page line"))
    }

    @Test
    fun txtExportRespectsRedactions() {
        val page = ScannedPage(
            rawPath = "/tmp/raw.jpg",
            processedPath = "/tmp/proc.jpg",
            recognizedText = "Header Line\nSecret PIN 4321\nFooter Line",
            ocrLines = listOf(
                OcrLineBox("Header Line", 0.1f, 0.1f, 0.8f, 0.2f),
                OcrLineBox("Secret PIN 4321", 0.1f, 0.4f, 0.8f, 0.5f),
                OcrLineBox("Footer Line", 0.1f, 0.8f, 0.8f, 0.9f),
            ),
            redactions = listOf(RedactionRect(0.05f, 0.35f, 0.9f, 0.55f)),
        )

        val txt = DocumentExportEngine.buildTxtContent("My_Doc", listOf(page))
        assertTrue(txt.contains("Header Line"))
        assertTrue(txt.contains("Footer Line"))
        assertFalse(txt.contains("4321"))
    }

    @Test
    fun unencryptedPdfContainsSearchableInvisibleTextLayerAndNoEncryptDict() {
        val dummyJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        val out = ByteArrayOutputStream()
        PdfSecurityAndWriter.writePdf(
            pages = listOf(
                PdfPageInput(
                    jpegBytes = dummyJpeg,
                    imageWidthPx = 800,
                    imageHeightPx = 1000,
                    safeOcrLines = listOf(
                        OcrLineBox("Invoice Total 199.00", 0.1f, 0.2f, 0.7f, 0.26f),
                    ),
                )
            ),
            output = out,
            userPassword = null,
            documentTitle = "Test_Scan",
        )

        val pdfText = out.toByteArray().toString(Charsets.ISO_8859_1)
        assertTrue(pdfText.startsWith("%PDF-1.5"))
        assertTrue(pdfText.contains("/DCTDecode"))
        assertTrue(pdfText.contains("3 Tr"))
        assertTrue(pdfText.contains("(Invoice Total 199.00) Tj"))
        assertFalse(pdfText.contains("/Encrypt"))
        assertTrue(pdfText.contains("xref\n"))
        assertTrue(pdfText.contains("%%EOF"))
    }

    @Test
    fun passwordLockedPdfIncludesAesV2EncryptDictionaryAndHidesPlainText() {
        val dummyJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        val out = ByteArrayOutputStream()
        PdfSecurityAndWriter.writePdf(
            pages = listOf(
                PdfPageInput(
                    jpegBytes = dummyJpeg,
                    imageWidthPx = 800,
                    imageHeightPx = 1000,
                    safeOcrLines = listOf(
                        OcrLineBox("Confidential Contract", 0.1f, 0.2f, 0.8f, 0.28f),
                    ),
                )
            ),
            output = out,
            userPassword = "strong-password-1",
            documentTitle = "Locked_Contract",
        )

        val pdfText = out.toByteArray().toString(Charsets.ISO_8859_1)
        assertTrue(pdfText.startsWith("%PDF-1.5"))
        assertTrue(pdfText.contains("/Encrypt "))
        assertTrue(pdfText.contains("/V 4 /R 4 /Length 128"))
        assertTrue(pdfText.contains("/CFM /AESV2"))
        // Plain OCR string must NOT appear unencrypted in content stream
        assertFalse(pdfText.contains("Confidential Contract"))
        assertFalse(pdfText.contains("Locked_Contract"))
    }

    @Test
    fun estimatedSizeIsStrictlyOrderedAcrossCompressionLevels() {
        val high = DocumentExportEngine.estimateSizeBytes(3, ScanExportFormat.PDF, ExportCompression.HIGH)
        val balanced = DocumentExportEngine.estimateSizeBytes(3, ScanExportFormat.PDF, ExportCompression.BALANCED)
        val compact = DocumentExportEngine.estimateSizeBytes(3, ScanExportFormat.PDF, ExportCompression.COMPACT)
        assertTrue(high > balanced)
        assertTrue(balanced > compact)

        val docx = DocumentExportEngine.estimateSizeBytes(3, ScanExportFormat.DOCX, ExportCompression.HIGH)
        val txt = DocumentExportEngine.estimateSizeBytes(3, ScanExportFormat.TXT, ExportCompression.HIGH)
        assertTrue(balanced > docx)
        assertTrue(docx > txt)
        assertEquals(txt, DocumentExportEngine.estimateSizeBytes(3, ScanExportFormat.TXT, ExportCompression.COMPACT))
    }
}
