package com.example.scanner

import kotlin.math.abs

/**
 * Pure-Kotlin offline geometric layout analyzer that recovers headings, multi-column flow,
 * text alignment, and table-like rows directly from ML Kit OCR line boxes, plus clean
 * Markdown and CSV renderers for both offline and Firebase AI structured analyses.
 */
object DocumentLayoutAnalyzer {

    fun analyzeOffline(ocrLines: List<OcrLineBox>): PageLayoutAnalysis {
        val cleanLines = ocrLines
            .filter { it.text.isNotBlank() }
            .sortedWith(compareBy({ it.top }, { it.left }))
        if (cleanLines.isEmpty()) {
            return PageLayoutAnalysis(source = LayoutSource.OFFLINE_HEURISTIC)
        }

        val heights = cleanLines.map { (it.bottom - it.top).coerceAtLeast(0.008f) }.sorted()
        val medianHeight = heights[heights.size / 2]

        // 1. Cluster lines into visual horizontal rows using vertical overlap
        val rows = mutableListOf<MutableList<OcrLineBox>>()
        for (line in cleanLines) {
            val lineCenterY = (line.top + line.bottom) * 0.5f
            val match = rows.firstOrNull { row ->
                val ref = row.first()
                val refH = (ref.bottom - ref.top).coerceAtLeast(0.01f)
                val refCenterY = (ref.top + ref.bottom) * 0.5f
                abs(lineCenterY - refCenterY) <= refH * 0.55f
            }
            if (match != null) {
                match.add(line)
            } else {
                rows.add(mutableListOf(line))
            }
        }
        rows.forEach { it.sortBy { box -> box.left } }

        // 2. Detect multi-column layout via consistent mid-page horizontal gap across rows
        val splitRows = rows.count { row ->
            row.size >= 2 && (row[1].left - row[0].right) >= 0.08f
        }
        val columnCount = if (splitRows >= 2) 2 else 1

        // 3. Extract contiguous multi-cell rows (>= 2 aligned cells across >= 2 consecutive rows) as tables
        val tables = mutableListOf<DetectedTable>()
        val tableRowIndices = mutableSetOf<Int>()
        var i = 0
        while (i < rows.size) {
            val cells = splitRowIntoCells(rows[i])
            if (cells.size >= 2) {
                val runStart = i
                val runRows = mutableListOf<List<String>>()
                while (i < rows.size) {
                    val curCells = splitRowIntoCells(rows[i])
                    if (curCells.size >= 2) {
                        runRows.add(curCells)
                        i++
                    } else {
                        break
                    }
                }
                if (runRows.size >= 2) {
                    val maxCols = runRows.maxOf { it.size }
                    val padded = runRows.map { r ->
                        if (r.size < maxCols) r + List(maxCols - r.size) { "" } else r
                    }
                    val firstRowBoxes = rows[runStart]
                    val lastRowBoxes = rows[i - 1]
                    val hasHeaderHint = padded.first().all { cell ->
                        cell.isNotBlank() && cell.none { it.isDigit() }
                    }
                    val headers = if (hasHeaderHint && padded.size >= 2) padded.first() else emptyList()
                    val dataRows = if (headers.isNotEmpty()) padded.drop(1) else padded
                    tables.add(
                        DetectedTable(
                            title = "Table ${tables.size + 1}",
                            headers = headers,
                            rows = dataRows,
                            left = firstRowBoxes.minOf { it.left },
                            top = firstRowBoxes.minOf { it.top },
                            right = lastRowBoxes.maxOf { it.right },
                            bottom = lastRowBoxes.maxOf { it.bottom },
                        )
                    )
                    for (idx in runStart until i) tableRowIndices.add(idx)
                }
            } else {
                i++
            }
        }

        // 4. Classify remaining rows as headings, list items, captions, or paragraphs
        val blocks = mutableListOf<LayoutBlock>()
        rows.forEachIndexed { rowIdx, row ->
            if (rowIdx in tableRowIndices) return@forEachIndexed
            val mergedText = row.joinToString(" ") { it.text.trim() }.trim()
            if (mergedText.isEmpty()) return@forEachIndexed
            val left = row.minOf { it.left }
            val right = row.maxOf { it.right }
            val top = row.minOf { it.top }
            val bottom = row.maxOf { it.bottom }
            val lineH = (bottom - top).coerceAtLeast(0.008f)
            val centerX = (left + right) * 0.5f

            val alignment = when {
                abs(centerX - 0.5f) < 0.08f && (right - left) < 0.72f -> LayoutAlignment.CENTER
                left > 0.58f -> LayoutAlignment.RIGHT
                else -> LayoutAlignment.LEFT
            }
            val columnIndex = if (columnCount == 2 && left >= 0.48f) 1 else 0
            val scale = (lineH / medianHeight).coerceIn(0.7f, 2.4f)
            val isHeading = scale >= 1.28f ||
                (mergedText.length <= 42 && mergedText == mergedText.uppercase() && mergedText.any { it.isLetter() })
            val isList = Regex("^([-*•]|\\d+[.)])\\s+").containsMatchIn(mergedText)
            val isCaption = scale <= 0.80f && mergedText.length <= 64

            val type = when {
                isHeading -> LayoutBlockType.HEADING
                isList -> LayoutBlockType.LIST_ITEM
                isCaption -> LayoutBlockType.CAPTION
                else -> LayoutBlockType.PARAGRAPH
            }
            blocks.add(
                LayoutBlock(
                    type = type,
                    text = mergedText,
                    columnIndex = columnIndex,
                    alignment = alignment,
                    fontScale = scale,
                    isBold = isHeading,
                    left = left,
                    top = top,
                    right = right,
                    bottom = bottom,
                )
            )
        }

        val summary = buildString {
            append("${blocks.size} blocks")
            if (columnCount > 1) append(" · ${columnCount}-col")
            if (tables.isNotEmpty()) append(" · ${tables.size} table${if (tables.size == 1) "" else "s"}")
        }

        return PageLayoutAnalysis(
            source = LayoutSource.OFFLINE_HEURISTIC,
            columnCount = columnCount,
            blocks = blocks,
            tables = tables,
            charts = emptyList(),
            summaryNote = summary,
        )
    }

    /**
     * Splits a horizontal row either by separated OCR boxes or wide multi-space / pipe / tab delimiters.
     */
    private fun splitRowIntoCells(row: List<OcrLineBox>): List<String> {
        if (row.size >= 2) {
            val cells = mutableListOf<String>()
            val current = StringBuilder(row.first().text.trim())
            for (idx in 1 until row.size) {
                val prev = row[idx - 1]
                val cur = row[idx]
                val gap = cur.left - prev.right
                if (gap >= 0.055f) {
                    cells.add(current.toString().trim())
                    current.clear()
                } else {
                    current.append(' ')
                }
                current.append(cur.text.trim())
            }
            if (current.isNotBlank()) cells.add(current.toString().trim())
            if (cells.size >= 2) return cells
        }
        val single = row.joinToString(" ") { it.text }.trim()
        if ('|' in single) {
            val parts = single.split('|').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 2) return parts
        }
        if ('\t' in single) {
            val parts = single.split('\t').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 2) return parts
        }
        val multiSpace = single.split(Regex("\\s{3,}")).map { it.trim() }.filter { it.isNotEmpty() }
        return if (multiSpace.size >= 2) multiSpace else listOf(single)
    }

    fun toMarkdown(title: String, pages: List<ScannedPage>): String = buildString {
        appendLine("# $title")
        appendLine()
        pages.forEachIndexed { idx, page ->
            if (pages.size > 1) {
                appendLine("## Page ${idx + 1}")
                appendLine()
            }
            val analysis = page.layoutAnalysis ?: analyzeOffline(page.ocrLines)
            val safeBlocks = analysis.blocks
            if (safeBlocks.isEmpty() && analysis.tables.isEmpty() && analysis.charts.isEmpty()) {
                val fallback = SmartNamingHelper.filterRedactedPageText(page)
                if (fallback.isNotBlank()) appendLine(fallback)
                appendLine()
                return@forEachIndexed
            }

            safeBlocks.forEach { block ->
                when (block.type) {
                    LayoutBlockType.HEADING -> {
                        val hashes = if (block.fontScale >= 1.5f) "##" else "###"
                        appendLine("$hashes ${block.text}")
                        appendLine()
                    }
                    LayoutBlockType.LIST_ITEM -> appendLine("- ${block.text.replace(Regex("^([-*•]|\\d+[.)])\\s+"), "")}")
                    LayoutBlockType.CAPTION -> {
                        appendLine("*${block.text}*")
                        appendLine()
                    }
                    LayoutBlockType.PARAGRAPH -> {
                        appendLine(block.text)
                        appendLine()
                    }
                }
            }

            analysis.tables.forEachIndexed { tIdx, table ->
                appendLine("### ${table.title.ifBlank { "Table ${tIdx + 1}" }}")
                appendLine()
                val headerRow = table.headers.ifEmpty {
                    val colCount = table.rows.maxOfOrNull { it.size } ?: 0
                    (1..colCount).map { "Col $it" }
                }
                if (headerRow.isNotEmpty()) {
                    appendLine("| ${headerRow.joinToString(" | ")} |")
                    appendLine("| ${headerRow.joinToString(" | ") { "---" }} |")
                }
                table.rows.forEach { row ->
                    val padded = if (row.size < headerRow.size) row + List(headerRow.size - row.size) { "" } else row
                    appendLine("| ${padded.joinToString(" | ")} |")
                }
                appendLine()
            }

            analysis.charts.forEachIndexed { cIdx, chart ->
                appendLine("### Chart ${cIdx + 1}: ${chart.title} (${chart.chartType})")
                if (chart.summary.isNotBlank()) appendLine(chart.summary)
                if (chart.xLabel.isNotBlank() || chart.yLabel.isNotBlank()) {
                    appendLine("- Axes: X=`${chart.xLabel}`, Y=`${chart.yLabel}`")
                }
                chart.series.forEach { s ->
                    val pairs = s.labels.zip(s.values).joinToString(", ") { (lbl, v) -> "$lbl: $v" }
                    val valsOnly = if (pairs.isBlank()) s.values.joinToString(", ") else pairs
                    appendLine("- **${s.name}**: $valsOnly")
                }
                appendLine()
            }
        }
    }.trim()

    fun toCsv(pages: List<ScannedPage>): String = buildString {
        var wroteSection = false
        pages.forEachIndexed { pageIdx, page ->
            val analysis = page.layoutAnalysis ?: analyzeOffline(page.ocrLines)
            analysis.tables.forEachIndexed { tIdx, table ->
                if (wroteSection) appendLine()
                wroteSection = true
                appendLine("# Page ${pageIdx + 1} - ${table.title.ifBlank { "Table ${tIdx + 1}" }}")
                if (table.headers.isNotEmpty()) {
                    appendLine(table.headers.joinToString(",") { csvEscape(it) })
                }
                table.rows.forEach { row ->
                    appendLine(row.joinToString(",") { csvEscape(it) })
                }
            }
            analysis.charts.forEachIndexed { cIdx, chart ->
                if (wroteSection) appendLine()
                wroteSection = true
                appendLine("# Page ${pageIdx + 1} - Chart ${cIdx + 1}: ${chart.title} (${chart.chartType})")
                appendLine("Series,Label,Value")
                chart.series.forEach { s ->
                    val maxLen = maxOf(s.labels.size, s.values.size)
                    for (k in 0 until maxLen) {
                        val lbl = s.labels.getOrElse(k) { "${k + 1}" }
                        val valStr = s.values.getOrNull(k)?.toString().orEmpty()
                        appendLine("${csvEscape(s.name)},${csvEscape(lbl)},${csvEscape(valStr)}")
                    }
                }
            }
        }
        if (!wroteSection) {
            appendLine("Page,Line")
            pages.forEachIndexed { idx, page ->
                val text = SmartNamingHelper.filterRedactedPageText(page)
                text.lines().filter { it.isNotBlank() }.forEach { line ->
                    appendLine("${idx + 1},${csvEscape(line)}")
                }
            }
        }
    }.trim()

    private fun csvEscape(value: String): String {
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuote) "\"${value.replace("\"", "\"\"")}\"" else value
    }
}
