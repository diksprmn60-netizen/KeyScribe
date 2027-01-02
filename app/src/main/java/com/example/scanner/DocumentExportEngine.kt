package com.example.scanner

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ScanExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val subtitle: String,
) {
    PDF("PDF", "pdf", "application/pdf", "Searchable OCR + layout"),
    DOCX("DOCX", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "Word doc with tables"),
    MARKDOWN("MD", "md", "text/markdown", "Structured layout & tables"),
    CSV("CSV", "csv", "text/csv", "Extracted tables & charts"),
    TXT("TXT", "txt", "text/plain", "Plain extracted text"),
    JPG("JPG", "jpg", "image/jpeg", "Page image(s) · ZIP if multi"),
}

enum class ExportCompression(
    val label: String,
    val maxSidePx: Int,
    val jpegQuality: Int,
    val kbPerPageEstimate: Int,
) {
    HIGH("High", 1800, 88, 340),
    BALANCED("Balanced", 1400, 72, 165),
    COMPACT("Compact", 1024, 52, 80),
}

data class ExportRequest(
    val fileBaseName: String,
    val categoryTag: ScanCategoryTag,
    val format: ScanExportFormat,
    val compression: ExportCompression,
    val password: String? = null,
    val saveEncryptedLocally: Boolean = false,
    val includeStructuredSummary: Boolean = true,
)

data class ExportOutput(
    val file: File,
    val mimeType: String,
    val displayFileName: String,
    val encryptedVaultPath: String? = null,
)

/**
 * Pure Kotlin, offline, watermark-free multi-format exporter for PDF, DOCX, TXT, and JPG.
 */
object DocumentExportEngine {

    fun estimateSizeBytes(
        pageCount: Int,
        format: ScanExportFormat,
        compression: ExportCompression,
    ): Long {
        val count = pageCount.coerceAtLeast(1).toLong()
        return when (format) {
            ScanExportFormat.PDF -> count * compression.kbPerPageEstimate * 1024L + 8_192L
            ScanExportFormat.JPG -> count * compression.kbPerPageEstimate * 1024L
            ScanExportFormat.DOCX -> count * 7_600L + 4_096L
            ScanExportFormat.MARKDOWN -> count * 3_200L
            ScanExportFormat.CSV -> count * 2_400L
            ScanExportFormat.TXT -> count * 2_048L
        }
    }

    suspend fun export(
        context: Context,
        pages: List<ScannedPage>,
        savedSignatures: List<SavedSignature>,
        request: ExportRequest,
    ): Result<ExportOutput> = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No pages to export."))
        }
        val cleanBase = SmartNamingHelper.sanitizeFileBase(request.fileBaseName)
        val outDir = ScanImageProcessor.scansDir(context)

        try {
            val output = when (request.format) {
                ScanExportFormat.PDF -> {
                    val fileName = "$cleanBase.pdf"
                    val outFile = File(outDir, fileName)
                    val inputs = pages.mapNotNull { page ->
                        val bmp = ScanImageProcessor.renderExportBitmap(
                            page = page,
                            maxSide = request.compression.maxSidePx,
                            savedSignatures = savedSignatures,
                        ) ?: return@mapNotNull null
                        try {
                            val jpegOut = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.JPEG, request.compression.jpegQuality, jpegOut)
                            val safeLines = SmartNamingHelper.filterRedactedOcrLines(
                                lines = page.ocrLines,
                                redactions = page.redactions,
                            )
                            PdfPageInput(
                                jpegBytes = jpegOut.toByteArray(),
                                imageWidthPx = bmp.width,
                                imageHeightPx = bmp.height,
                                safeOcrLines = safeLines,
                                layoutAnalysis = page.layoutAnalysis ?: DocumentLayoutAnalyzer.analyzeOffline(safeLines),
                            )
                        } finally {
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                    }
                    if (inputs.isEmpty()) {
                        return@withContext Result.failure(IllegalStateException("Could not decode scanned pages."))
                    }
                    FileOutputStream(outFile).use { fos ->
                        PdfSecurityAndWriter.writePdf(
                            pages = inputs,
                            output = fos,
                            userPassword = request.password?.takeIf { it.isNotEmpty() },
                            documentTitle = cleanBase,
                            includeStructuredSummary = request.includeStructuredSummary,
                        )
                    }
                    ExportOutput(outFile, ScanExportFormat.PDF.mimeType, fileName)
                }

                ScanExportFormat.DOCX -> {
                    val fileName = "$cleanBase.docx"
                    val outFile = File(outDir, fileName)
                    val pageTexts = pages.map { SmartNamingHelper.filterRedactedPageText(it) }
                    val layouts = pages.map {
                        it.layoutAnalysis ?: DocumentLayoutAnalyzer.analyzeOffline(
                            SmartNamingHelper.filterRedactedOcrLines(it.ocrLines, it.redactions)
                        )
                    }
                    FileOutputStream(outFile).use { fos ->
                        writeDocx(
                            title = "$cleanBase · ${request.categoryTag.label}",
                            pageTexts = pageTexts,
                            layouts = layouts,
                            output = fos,
                        )
                    }
                    ExportOutput(outFile, ScanExportFormat.DOCX.mimeType, fileName)
                }

                ScanExportFormat.MARKDOWN -> {
                    val fileName = "$cleanBase.md"
                    val outFile = File(outDir, fileName)
                    val content = DocumentLayoutAnalyzer.toMarkdown(cleanBase, pages)
                    outFile.writeText(content, Charsets.UTF_8)
                    ExportOutput(outFile, ScanExportFormat.MARKDOWN.mimeType, fileName)
                }

                ScanExportFormat.CSV -> {
                    val fileName = "$cleanBase.csv"
                    val outFile = File(outDir, fileName)
                    val content = DocumentLayoutAnalyzer.toCsv(pages)
                    outFile.writeText(content, Charsets.UTF_8)
                    ExportOutput(outFile, ScanExportFormat.CSV.mimeType, fileName)
                }

                ScanExportFormat.TXT -> {
                    val fileName = "$cleanBase.txt"
                    val outFile = File(outDir, fileName)
                    val content = buildTxtContent(cleanBase, pages)
                    outFile.writeText(content, Charsets.UTF_8)
                    ExportOutput(outFile, ScanExportFormat.TXT.mimeType, fileName)
                }

                ScanExportFormat.JPG -> {
                    if (pages.size == 1) {
                        val fileName = "$cleanBase.jpg"
                        val outFile = File(outDir, fileName)
                        val bmp = ScanImageProcessor.renderExportBitmap(
                            page = pages.first(),
                            maxSide = request.compression.maxSidePx,
                            savedSignatures = savedSignatures,
                        ) ?: return@withContext Result.failure(IllegalStateException("Could not decode scanned page."))
                        try {
                            FileOutputStream(outFile).use { fos ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, request.compression.jpegQuality, fos)
                            }
                        } finally {
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                        ExportOutput(outFile, ScanExportFormat.JPG.mimeType, fileName)
                    } else {
                        val fileName = "${cleanBase}_pages.zip"
                        val outFile = File(outDir, fileName)
                        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
                            pages.forEachIndexed { idx, page ->
                                val bmp = ScanImageProcessor.renderExportBitmap(
                                    page = page,
                                    maxSide = request.compression.maxSidePx,
                                    savedSignatures = savedSignatures,
                                ) ?: return@forEachIndexed
                                try {
                                    zip.putNextEntry(ZipEntry("${cleanBase}_p${idx + 1}.jpg"))
                                    bmp.compress(Bitmap.CompressFormat.JPEG, request.compression.jpegQuality, zip)
                                    zip.closeEntry()
                                } finally {
                                    if (!bmp.isRecycled) bmp.recycle()
                                }
                            }
                        }
                        ExportOutput(outFile, "application/zip", fileName)
                    }
                }
            }

            val encryptedPath = if (request.saveEncryptedLocally) {
                EncryptedScanVault.saveEncryptedCopy(
                    context = context,
                    sourceFile = output.file,
                    displayName = output.displayFileName,
                ).getOrNull()?.absolutePath
            } else {
                null
            }

            Result.success(output.copy(encryptedVaultPath = encryptedPath))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun buildTxtContent(title: String, pages: List<ScannedPage>): String {
        val sb = StringBuilder()
        sb.append(title).append("\n")
        pages.forEachIndexed { idx, page ->
            if (pages.size > 1) {
                sb.append("\n--- Page ${idx + 1} ---\n")
            } else {
                sb.append("\n")
            }
            val safeText = SmartNamingHelper.filterRedactedPageText(page)
            sb.append(safeText.ifBlank { "[No readable text on this page]" }).append("\n")
        }
        return sb.toString().trim()
    }

    /**
     * Writes a valid Office Open XML (.docx) ZIP archive using pure JDK ZipOutputStream.
     */
    internal fun writeDocx(
        title: String,
        pageTexts: List<String>,
        output: java.io.OutputStream,
        layouts: List<PageLayoutAnalysis?> = emptyList(),
    ) {
        val contentTypes = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            </Types>
        """.trimIndent()

        val rootRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
            </Relationships>
        """.trimIndent()

        val docRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"/>
        """.trimIndent()

        val bodyXml = buildString {
            // Bold title paragraph
            append("<w:p><w:r><w:rPr><w:b/><w:sz w:val=\"28\"/></w:rPr><w:t xml:space=\"preserve\">")
            append(escapeXml(title))
            append("</w:t></w:r></w:p>")
            pageTexts.forEachIndexed { idx, pageText ->
                if (idx > 0) {
                    append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
                }
                if (pageTexts.size > 1) {
                    append("<w:p><w:r><w:rPr><w:b/><w:sz w:val=\"22\"/></w:rPr><w:t>Page ${idx + 1}</w:t></w:r></w:p>")
                }
                val layout = layouts.getOrNull(idx)
                if (layout != null && (layout.blocks.isNotEmpty() || layout.tables.isNotEmpty() || layout.charts.isNotEmpty())) {
                    layout.blocks.forEach { block ->
                        val jc = when (block.alignment) {
                            LayoutAlignment.CENTER -> "center"
                            LayoutAlignment.RIGHT -> "right"
                            LayoutAlignment.LEFT -> "left"
                        }
                        val sz = (block.fontScale * 22f).toInt().coerceIn(16, 40)
                        val boldTag = if (block.isBold || block.type == LayoutBlockType.HEADING) "<w:b/>" else ""
                        val prefix = if (block.type == LayoutBlockType.LIST_ITEM) "• " else ""
                        append("<w:p><w:pPr><w:jc w:val=\"$jc\"/></w:pPr><w:r><w:rPr>$boldTag<w:sz w:val=\"$sz\"/></w:rPr><w:t xml:space=\"preserve\">")
                        append(escapeXml(prefix + block.text))
                        append("</w:t></w:r></w:p>")
                    }
                    layout.tables.forEach { table ->
                        if (table.title.isNotBlank()) {
                            append("<w:p><w:r><w:rPr><w:b/><w:sz w:val=\"22\"/></w:rPr><w:t xml:space=\"preserve\">")
                            append(escapeXml(table.title))
                            append("</w:t></w:r></w:p>")
                        }
                        append("<w:tbl><w:tblPr><w:tblBorders>")
                        append("<w:top w:val=\"single\" w:sz=\"4\" w:color=\"94A3B8\"/>")
                        append("<w:left w:val=\"single\" w:sz=\"4\" w:color=\"94A3B8\"/>")
                        append("<w:bottom w:val=\"single\" w:sz=\"4\" w:color=\"94A3B8\"/>")
                        append("<w:right w:val=\"single\" w:sz=\"4\" w:color=\"94A3B8\"/>")
                        append("<w:insideH w:val=\"single\" w:sz=\"4\" w:color=\"CBD5E1\"/>")
                        append("<w:insideV w:val=\"single\" w:sz=\"4\" w:color=\"CBD5E1\"/>")
                        append("</w:tblBorders></w:tblPr>")
                        val allRows = buildList {
                            if (table.headers.isNotEmpty()) add(true to table.headers)
                            table.rows.forEach { add(false to it) }
                        }
                        allRows.forEach { (isHeader, row) ->
                            append("<w:tr>")
                            row.forEach { cell ->
                                val bTag = if (isHeader) "<w:b/>" else ""
                                append("<w:tc><w:p><w:r><w:rPr>$bTag</w:rPr><w:t xml:space=\"preserve\">")
                                append(escapeXml(cell))
                                append("</w:t></w:r></w:p></w:tc>")
                            }
                            append("</w:tr>")
                        }
                        append("</w:tbl><w:p/>")
                    }
                    layout.charts.forEach { chart ->
                        append("<w:p><w:r><w:rPr><w:b/><w:sz w:val=\"22\"/></w:rPr><w:t xml:space=\"preserve\">")
                        append(escapeXml("Chart (${chart.chartType}): ${chart.title}"))
                        append("</w:t></w:r></w:p>")
                        if (chart.summary.isNotBlank()) {
                            append("<w:p><w:r><w:t xml:space=\"preserve\">${escapeXml(chart.summary)}</w:t></w:r></w:p>")
                        }
                        chart.series.forEach { s ->
                            val data = s.labels.zip(s.values).joinToString(", ") { (l, v) -> "$l: $v" }
                            append("<w:p><w:r><w:t xml:space=\"preserve\">${escapeXml("${s.name} — $data")}</w:t></w:r></w:p>")
                        }
                    }
                } else {
                    val lines = pageText.lines()
                    if (lines.all { it.isBlank() }) {
                        append("<w:p><w:r><w:t>[Scanned page - no readable text]</w:t></w:r></w:p>")
                    } else {
                        lines.forEach { line ->
                            append("<w:p><w:r><w:t xml:space=\"preserve\">")
                            append(escapeXml(line))
                            append("</w:t></w:r></w:p>")
                        }
                    }
                }
            }
            append("<w:sectPr/>")
        }

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>$bodyXml</w:body>
            </w:document>
        """.trimIndent()

        ZipOutputStream(output).use { zip ->
            fun put(entryName: String, xml: String) {
                zip.putNextEntry(ZipEntry(entryName))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", contentTypes)
            put("_rels/.rels", rootRels)
            put("word/_rels/document.xml.rels", docRels)
            put("word/document.xml", documentXml)
        }
    }

    internal fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\t', '\n', '\r' -> append(ch)
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }
}
