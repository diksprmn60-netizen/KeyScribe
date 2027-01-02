package com.example.scanner

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.roundToInt

/**
 * Pure Kotlin, zero-dependency Searchable PDF 1.4/1.5 writer supporting:
 * - Embedded JPEG images with zero watermarks
 * - Invisible positioned OCR text layer (3 Tr) for search, highlight & copy
 * - Standards-compliant AES-128-CBC Standard Security Handler (V=4, R=4, /CFM /AESV2)
 *   compatible with Adobe Acrobat, Chrome, Apple Preview, and Google Drive.
 */
data class PdfPageInput(
    val jpegBytes: ByteArray,
    val imageWidthPx: Int,
    val imageHeightPx: Int,
    val safeOcrLines: List<OcrLineBox>,
    val layoutAnalysis: PageLayoutAnalysis? = null,
)

object PdfSecurityAndWriter {
    // Standard PDF password padding bytes (ISO 32000-1 Table 28)
    private val PDF_PADDING = byteArrayOf(
        0x28, 0xBF.toByte(), 0x4E, 0x5E, 0x4E, 0x75, 0x8A.toByte(), 0x41,
        0x64, 0x00, 0x4E, 0x56, 0xFF.toByte(), 0xFA.toByte(), 0x01, 0x08,
        0x2E, 0x2E, 0x00, 0xB6.toByte(), 0xD0.toByte(), 0x68, 0x3E, 0x80.toByte(),
        0x2F, 0x0C, 0xA9.toByte(), 0xFE.toByte(), 0x64, 0x53, 0x69, 0x7A,
    )

    // Allow print + high-res print + copy + accessibility extraction while locking edits if password set
    private const val PERMISSIONS_FLAG: Int = -1324 // 0xFFFFFAD4 (bits 3, 5, 10, 12)

    fun writePdf(
        pages: List<PdfPageInput>,
        output: OutputStream,
        userPassword: String? = null,
        documentTitle: String = "KeyScribe Scan",
        includeStructuredSummary: Boolean = false,
    ) {
        val objects = ArrayList<PdfObject>()
        fun addObj(builder: (objNum: Int) -> PdfObject): Int {
            val num = objects.size + 1
            objects.add(builder(num))
            return num
        }

        val secureRandom = SecureRandom()
        val fileId = ByteArray(16).also { secureRandom.nextBytes(it) }
        val trimmedPassword = userPassword?.takeIf { it.isNotEmpty() }
        val encryptor = trimmedPassword?.let { pw ->
            PdfAes128Encryptor.create(
                userPassword = pw,
                ownerPassword = pw,
                fileId = fileId,
                permissions = PERMISSIONS_FLAG,
            )
        }

        // Object 1: Catalog (placeholder, updated once Pages obj exists)
        val catalogObjNum = addObj { PdfObject(it, "") }
        // Object 2: Pages root (placeholder)
        val pagesObjNum = addObj { PdfObject(it, "") }
        // Object 3: Helvetica font for invisible searchable OCR text layer
        val fontObjNum = addObj {
            PdfObject(it, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        }
        // Object 4: Info dict
        val infoObjNum = addObj {
            val titleBytes = documentTitle.toByteArray(Charsets.ISO_8859_1)
            val titleLiteral = if (encryptor != null) {
                hexString(encryptor.encryptBytes(it, 0, titleBytes))
            } else {
                escapePdfLiteral(documentTitle)
            }
            PdfObject(it, "<< /Title $titleLiteral /Producer (KeyScribe Offline Scanner) >>")
        }

        val pageObjNums = mutableListOf<Int>()

        pages.forEachIndexed { idx, page ->
            val isLandscape = page.imageWidthPx > page.imageHeightPx
            val pageW = if (isLandscape) 842 else 595 // A4 points (72 DPI)
            val pageH = if (isLandscape) 595 else 842
            val margin = 12f
            val availW = pageW - margin * 2f
            val availH = pageH - margin * 2f
            val scale = minOf(availW / page.imageWidthPx.coerceAtLeast(1), availH / page.imageHeightPx.coerceAtLeast(1))
            val drawW = page.imageWidthPx * scale
            val drawH = page.imageHeightPx * scale
            val drawX = (pageW - drawW) / 2f
            val drawY = (pageH - drawH) / 2f

            val imgObjNum = addObj { num ->
                val rawStream = page.jpegBytes
                val payload = encryptor?.encryptBytes(num, 0, rawStream) ?: rawStream
                val dict = "<< /Type /XObject /Subtype /Image /Width ${page.imageWidthPx} " +
                    "/Height ${page.imageHeightPx} /ColorSpace /DeviceRGB /BitsPerComponent 8 " +
                    "/Filter /DCTDecode /Length ${payload.size} >>"
                PdfObject(num, dict, payload)
            }

            val contentText = buildPageContentStream(
                imageName = "/Im${idx + 1}",
                drawX = drawX,
                drawY = drawY,
                drawW = drawW,
                drawH = drawH,
                ocrLines = page.safeOcrLines,
            )
            val contentObjNum = addObj { num ->
                val rawStream = contentText.toByteArray(Charsets.ISO_8859_1)
                val payload = encryptor?.encryptBytes(num, 0, rawStream) ?: rawStream
                PdfObject(num, "<< /Length ${payload.size} >>", payload)
            }

            val pageObjNum = addObj { num ->
                PdfObject(
                    num,
                    "<< /Type /Page /Parent $pagesObjNum 0 R /MediaBox [0 0 $pageW $pageH] " +
                        "/Resources << /Font << /F1 $fontObjNum 0 R >> /XObject << /Im${idx + 1} $imgObjNum 0 R >> >> " +
                        "/Contents $contentObjNum 0 R >>",
                )
            }
            pageObjNums.add(pageObjNum)

            val analysis = page.layoutAnalysis
            if (includeStructuredSummary && analysis != null && analysis.hasStructuredData) {
                val summaryStream = buildStructuredLayoutContentStream(
                    pageTitle = "Structured Layout · Page ${idx + 1} (${analysis.source.badge})",
                    analysis = analysis,
                    pageW = 595f,
                    pageH = 842f,
                )
                val summaryContentObjNum = addObj { num ->
                    val rawStream = summaryStream.toByteArray(Charsets.ISO_8859_1)
                    val payload = encryptor?.encryptBytes(num, 0, rawStream) ?: rawStream
                    PdfObject(num, "<< /Length ${payload.size} >>", payload)
                }
                val summaryPageObjNum = addObj { num ->
                    PdfObject(
                        num,
                        "<< /Type /Page /Parent $pagesObjNum 0 R /MediaBox [0 0 595 842] " +
                            "/Resources << /Font << /F1 $fontObjNum 0 R >> >> " +
                            "/Contents $summaryContentObjNum 0 R >>",
                    )
                }
                pageObjNums.add(summaryPageObjNum)
            }
        }

        val encryptObjNum = encryptor?.let { enc ->
            addObj { num ->
                PdfObject(
                    num,
                    "<< /Filter /Standard /V 4 /R 4 /Length 128 " +
                        "/CF << /StdCF << /CFM /AESV2 /AuthEvent /DocOpen /Length 16 >> >> " +
                        "/StmF /StdCF /StrF /StdCF " +
                        "/O ${hexString(enc.ownerHash)} " +
                        "/U ${hexString(enc.userHash)} " +
                        "/P ${enc.permissions} >>",
                )
            }
        }

        // Fill Catalog & Pages root now that child IDs are known
        objects[catalogObjNum - 1] = PdfObject(
            catalogObjNum,
            "<< /Type /Catalog /Pages $pagesObjNum 0 R >>",
        )
        val kids = pageObjNums.joinToString(" ") { "$it 0 R" }
        objects[pagesObjNum - 1] = PdfObject(
            pagesObjNum,
            "<< /Type /Pages /Kids [$kids] /Count ${pageObjNums.size} >>",
        )

        // Write binary PDF with accurate byte-offset xref table
        val out = CountingOutputStream(output)
        out.writeAscii("%PDF-1.5\n%\u00E2\u00E3\u00CF\u00D3\n")
        val offsets = LongArray(objects.size + 1)
        objects.forEach { obj ->
            offsets[obj.number] = out.bytesWritten
            out.writeAscii("${obj.number} 0 obj\n${obj.dict}")
            if (obj.stream != null) {
                out.writeAscii("\nstream\n")
                out.write(obj.stream)
                out.writeAscii("\nendstream")
            }
            out.writeAscii("\nendobj\n")
        }

        val xrefOffset = out.bytesWritten
        out.writeAscii("xref\n0 ${objects.size + 1}\n")
        out.writeAscii("0000000000 65535 f \n")
        for (i in 1..objects.size) {
            out.writeAscii(String.format(java.util.Locale.US, "%010d 00000 n \n", offsets[i]))
        }

        val idHex = hexString(fileId)
        val encryptRef = if (encryptObjNum != null) " /Encrypt $encryptObjNum 0 R" else ""
        out.writeAscii(
            "trailer\n<< /Size ${objects.size + 1} /Root $catalogObjNum 0 R /Info $infoObjNum 0 R" +
                "$encryptRef /ID [$idHex $idHex] >>\nstartxref\n$xrefOffset\n%%EOF\n"
        )
        out.flush()
    }

    internal fun buildPageContentStream(
        imageName: String,
        drawX: Float,
        drawY: Float,
        drawW: Float,
        drawH: Float,
        ocrLines: List<OcrLineBox>,
    ): String {
        val sb = StringBuilder()
        // 1. Draw scanned page bitmap
        sb.append("q\n")
        sb.append(String.format(java.util.Locale.US, "%.2f 0 0 %.2f %.2f %.2f cm\n", drawW, drawH, drawX, drawY))
        sb.append("$imageName Do\n")
        sb.append("Q\n")

        // 2. Embed invisible searchable OCR text layer (3 Tr) aligned to line bounding boxes
        val safeLines = ocrLines.filter { it.text.isNotBlank() }
        if (safeLines.isNotEmpty()) {
            sb.append("BT\n3 Tr\n")
            safeLines.forEach { line ->
                val asciiText = toPdfAsciiSafe(line.text)
                if (asciiText.isEmpty()) return@forEach
                val lineLeft = drawX + line.left.coerceIn(0f, 1f) * drawW
                val lineBottom = drawY + (1f - line.bottom.coerceIn(0f, 1f)) * drawH
                val boxH = ((line.bottom - line.top).coerceAtLeast(0.012f)) * drawH
                val fontSize = (boxH * 0.85f).coerceIn(5f, 44f)
                val boxW = ((line.right - line.left).coerceAtLeast(0.02f)) * drawW
                // Stretch/condense horizontally so selection highlights match scanned words closely
                val approxTextWidth = (asciiText.length * fontSize * 0.52f).coerceAtLeast(1f)
                val horizScalePct = ((boxW / approxTextWidth) * 100f).coerceIn(45f, 220f)
                sb.append(String.format(java.util.Locale.US, "/F1 %.2f Tf\n", fontSize))
                sb.append(String.format(java.util.Locale.US, "%.1f Tz\n", horizScalePct))
                sb.append(String.format(java.util.Locale.US, "1 0 0 1 %.2f %.2f Tm\n", lineLeft, lineBottom))
                sb.append(escapePdfLiteral(asciiText)).append(" Tj\n")
            }
            sb.append("ET\n")
        }
        return sb.toString()
    }

    internal fun buildStructuredLayoutContentStream(
        pageTitle: String,
        analysis: PageLayoutAnalysis,
        pageW: Float,
        pageH: Float,
    ): String {
        val sb = StringBuilder()
        val marginX = 40f
        var y = pageH - 46f
        val usableW = pageW - marginX * 2f

        fun drawText(text: String, x: Float, yPos: Float, size: Float) {
            val safe = toPdfAsciiSafe(text)
            if (safe.isEmpty()) return
            sb.append("BT\n0 Tr\n")
            sb.append(String.format(java.util.Locale.US, "/F1 %.1f Tf\n", size))
            sb.append(String.format(java.util.Locale.US, "1 0 0 1 %.1f %.1f Tm\n", x, yPos))
            sb.append(escapePdfLiteral(safe)).append(" Tj\nET\n")
        }

        // Header bar
        sb.append("0.08 0.24 0.42 rg\n")
        sb.append(String.format(java.util.Locale.US, "%.1f %.1f %.1f 28 re f\n", marginX, y - 6f, usableW))
        sb.append("1 1 1 rg\n")
        drawText(pageTitle, marginX + 10f, y + 4f, 12f)
        sb.append("0.1 0.12 0.16 rg\n")
        y -= 32f

        // Headings & blocks (capped safely to fit one clean summary page)
        analysis.blocks.take(18).forEach { block ->
            if (y < 70f) return@forEach
            val fontSize = when (block.type) {
                LayoutBlockType.HEADING -> 12f
                LayoutBlockType.CAPTION -> 8.5f
                else -> 9.5f
            }
            val snippet = block.text.take(92)
            drawText(snippet, marginX, y, fontSize)
            y -= (fontSize + 5f)
        }

        // Tables with crisp vector borders
        analysis.tables.take(3).forEach { table ->
            if (y < 110f) return@forEach
            y -= 8f
            drawText(table.title.ifBlank { "Table" }, marginX, y, 10.5f)
            y -= 14f
            val allRows = buildList {
                if (table.headers.isNotEmpty()) add(table.headers)
                addAll(table.rows.take(8))
            }
            val colCount = allRows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: return@forEach
            val colW = usableW / colCount
            val rowH = 18f
            allRows.forEachIndexed { rIdx, row ->
                if (y < 52f) return@forEachIndexed
                if (rIdx == 0 && table.headers.isNotEmpty()) {
                    sb.append("0.90 0.94 0.98 rg\n")
                    sb.append(String.format(java.util.Locale.US, "%.1f %.1f %.1f %.1f re f\n", marginX, y - 4f, usableW, rowH))
                }
                sb.append("0.65 0.72 0.80 RG 0.5 w\n")
                sb.append(String.format(java.util.Locale.US, "%.1f %.1f %.1f %.1f re S\n", marginX, y - 4f, usableW, rowH))
                sb.append("0.1 0.12 0.16 rg\n")
                for (c in 0 until colCount) {
                    val cellText = row.getOrElse(c) { "" }.take((colW / 5.2f).toInt().coerceAtLeast(4))
                    val cx = marginX + c * colW + 4f
                    if (c > 0) {
                        sb.append(
                            String.format(
                                java.util.Locale.US,
                                "%.1f %.1f m %.1f %.1f l S\n",
                                marginX + c * colW, y - 4f,
                                marginX + c * colW, y - 4f + rowH,
                            )
                        )
                    }
                    drawText(cellText, cx, y + 1f, 8.2f)
                }
                y -= rowH
            }
        }

        // Charts with lightweight horizontal proportional bar preview
        analysis.charts.take(2).forEach { chart ->
            if (y < 95f) return@forEach
            y -= 10f
            drawText("Chart (${chart.chartType}): ${chart.title}", marginX, y, 10.5f)
            y -= 14f
            val firstSeries = chart.series.firstOrNull()
            if (firstSeries != null && firstSeries.values.isNotEmpty()) {
                val maxVal = firstSeries.values.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1.0)
                firstSeries.values.take(6).forEachIndexed { i, v ->
                    if (y < 48f) return@forEachIndexed
                    val label = firstSeries.labels.getOrElse(i) { "${i + 1}" }.take(18)
                    val barW = ((kotlin.math.abs(v) / maxVal) * (usableW - 150f)).toFloat().coerceAtLeast(2f)
                    drawText("$label ($v)", marginX, y, 8.2f)
                    sb.append("0.20 0.56 0.86 rg\n")
                    sb.append(String.format(java.util.Locale.US, "%.1f %.1f %.1f 9 re f\n", marginX + 120f, y - 1f, barW))
                    sb.append("0.1 0.12 0.16 rg\n")
                    y -= 14f
                }
            } else if (chart.summary.isNotBlank()) {
                drawText(chart.summary.take(92), marginX, y, 8.5f)
                y -= 14f
            }
        }
        return sb.toString()
    }

    private fun toPdfAsciiSafe(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch.code in 0x20..0x7E -> sb.append(ch)
                ch.code in 0xA0..0xFF -> sb.append(ch)
                ch == '\t' -> sb.append(' ')
                else -> Unit // Skip unmappable glyphs in WinAnsi Type1 font
            }
        }
        return sb.toString().trim()
    }

    private fun escapePdfLiteral(text: String): String {
        val sb = StringBuilder(text.length + 2)
        sb.append('(')
        for (ch in text) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '(' -> sb.append("\\(")
                ')' -> sb.append("\\)")
                '\r', '\n' -> sb.append(' ')
                else -> if (ch.code in 0x20..0xFF) sb.append(ch) else sb.append(' ')
            }
        }
        sb.append(')')
        return sb.toString()
    }

    private fun hexString(bytes: ByteArray): String = buildString(bytes.size * 2 + 2) {
        append('<')
        bytes.forEach { b ->
            val v = b.toInt() and 0xFF
            append("0123456789ABCDEF"[v ushr 4])
            append("0123456789ABCDEF"[v and 0x0F])
        }
        append('>')
    }

    private data class PdfObject(
        val number: Int,
        val dict: String,
        val stream: ByteArray? = null,
    )

    private class CountingOutputStream(private val delegate: OutputStream) : OutputStream() {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            delegate.write(b)
            bytesWritten += 1
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            delegate.write(b, off, len)
            bytesWritten += len
        }

        fun writeAscii(s: String) {
            write(s.toByteArray(Charsets.ISO_8859_1))
        }
    }

    /**
     * ISO 32000-1 Standard Security Handler Revision 4 (AES-128-CBC / CFM AESV2).
     */
    private class PdfAes128Encryptor(
        private val fileEncryptionKey: ByteArray,
        val ownerHash: ByteArray,
        val userHash: ByteArray,
        val permissions: Int,
    ) {
        private val secureRandom = SecureRandom()

        fun encryptBytes(objNum: Int, genNum: Int, plain: ByteArray): ByteArray {
            val md5 = MessageDigest.getInstance("MD5")
            md5.update(fileEncryptionKey)
            md5.update(byteArrayOf(objNum.toByte(), (objNum ushr 8).toByte(), (objNum ushr 16).toByte()))
            md5.update(byteArrayOf(genNum.toByte(), (genNum ushr 8).toByte()))
            md5.update("sAlT".toByteArray(Charsets.ISO_8859_1))
            val objKey = md5.digest() // 16 bytes for 128-bit AES
            val iv = ByteArray(16).also { secureRandom.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(objKey, "AES"), IvParameterSpec(iv))
            val encrypted = cipher.doFinal(plain)
            return ByteArrayOutputStream(iv.size + encrypted.size).apply {
                write(iv)
                write(encrypted)
            }.toByteArray()
        }

        companion object {
            fun create(
                userPassword: String,
                ownerPassword: String,
                fileId: ByteArray,
                permissions: Int,
            ): PdfAes128Encryptor {
                val uPad = padPassword(userPassword)
                val oPad = padPassword(ownerPassword)

                // Algorithm 3: Compute /O (with RC4 for R=4 header compatibility)
                val ownerMd5 = MessageDigest.getInstance("MD5")
                var oDigest = ownerMd5.digest(oPad)
                repeat(50) { oDigest = MessageDigest.getInstance("MD5").digest(oDigest) }
                val oKey = oDigest.copyOf(16)
                var ownerHash = rc4(oKey, uPad)
                for (i in 1..19) {
                    val iterKey = ByteArray(oKey.size) { idx -> (oKey[idx].toInt() xor i).toByte() }
                    ownerHash = rc4(iterKey, ownerHash)
                }

                // Algorithm 2: Compute file encryption key
                val keyMd5 = MessageDigest.getInstance("MD5")
                keyMd5.update(uPad)
                keyMd5.update(ownerHash)
                keyMd5.update(
                    byteArrayOf(
                        permissions.toByte(),
                        (permissions ushr 8).toByte(),
                        (permissions ushr 16).toByte(),
                        (permissions ushr 24).toByte(),
                    )
                )
                keyMd5.update(fileId)
                var keyHash = keyMd5.digest()
                repeat(50) {
                    val m = MessageDigest.getInstance("MD5")
                    m.update(keyHash, 0, 16)
                    keyHash = m.digest()
                }
                val fileKey = keyHash.copyOf(16)

                // Algorithm 5: Compute /U
                val uMd5 = MessageDigest.getInstance("MD5")
                uMd5.update(PDF_PADDING)
                uMd5.update(fileId)
                var uHash = rc4(fileKey, uMd5.digest())
                for (i in 1..19) {
                    val iterKey = ByteArray(fileKey.size) { idx -> (fileKey[idx].toInt() xor i).toByte() }
                    uHash = rc4(iterKey, uHash)
                }
                val paddedU = ByteArray(32).also { out ->
                    uHash.copyInto(out, 0, 0, 16)
                }

                return PdfAes128Encryptor(
                    fileEncryptionKey = fileKey,
                    ownerHash = ownerHash,
                    userHash = paddedU,
                    permissions = permissions,
                )
            }

            private fun padPassword(pw: String): ByteArray {
                val raw = pw.toByteArray(Charsets.ISO_8859_1)
                val out = ByteArray(32)
                val copyLen = raw.size.coerceAtMost(32)
                raw.copyInto(out, 0, 0, copyLen)
                if (copyLen < 32) {
                    PDF_PADDING.copyInto(out, copyLen, 0, 32 - copyLen)
                }
                return out
            }

            private fun rc4(key: ByteArray, data: ByteArray): ByteArray {
                val s = IntArray(256) { it }
                var j = 0
                for (i in 0..255) {
                    j = (j + s[i] + (key[i % key.size].toInt() and 0xFF)) and 0xFF
                    val tmp = s[i]; s[i] = s[j]; s[j] = tmp
                }
                var i = 0
                j = 0
                val out = ByteArray(data.size)
                for (k in data.indices) {
                    i = (i + 1) and 0xFF
                    j = (j + s[i]) and 0xFF
                    val tmp = s[i]; s[i] = s[j]; s[j] = tmp
                    val rnd = s[(s[i] + s[j]) and 0xFF]
                    out[k] = (data[k].toInt() xor rnd).toByte()
                }
                return out
            }
        }
    }
}
