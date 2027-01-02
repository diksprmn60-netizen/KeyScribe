package com.example.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentLayoutAnalyzerTest {

    @Test
    fun offlineAnalyzerDetectsHeadingAndTableFromOcrBoxes() {
        val lines = listOf(
            // Large heading
            OcrLineBox("SALES REPORT", left = 0.2f, top = 0.05f, right = 0.8f, bottom = 0.11f),
            // Table header row (2 separated columns)
            OcrLineBox("Item", left = 0.1f, top = 0.20f, right = 0.28f, bottom = 0.23f),
            OcrLineBox("Total", left = 0.60f, top = 0.20f, right = 0.78f, bottom = 0.23f),
            // Table data row 1
            OcrLineBox("Widget", left = 0.1f, top = 0.25f, right = 0.30f, bottom = 0.28f),
            OcrLineBox("120", left = 0.60f, top = 0.25f, right = 0.72f, bottom = 0.28f),
            // Table data row 2
            OcrLineBox("Gadget", left = 0.1f, top = 0.30f, right = 0.30f, bottom = 0.33f),
            OcrLineBox("240", left = 0.60f, top = 0.30f, right = 0.72f, bottom = 0.33f),
        )

        val analysis = DocumentLayoutAnalyzer.analyzeOffline(lines)
        assertEquals(LayoutSource.OFFLINE_HEURISTIC, analysis.source)
        assertTrue(analysis.blocks.any { it.type == LayoutBlockType.HEADING && it.text == "SALES REPORT" })
        assertEquals(1, analysis.tables.size)
        val table = analysis.tables.first()
        assertEquals(listOf("Item", "Total"), table.headers)
        assertEquals(2, table.rows.size)
        assertEquals(listOf("Widget", "120"), table.rows[0])
    }

    @Test
    fun markdownAndCsvRenderTablesAndChartsCleanly() {
        val layout = PageLayoutAnalysis(
            source = LayoutSource.FIREBASE_AI_STRUCTURED,
            columnCount = 1,
            blocks = listOf(
                LayoutBlock(LayoutBlockType.HEADING, "Quarterly Summary", fontScale = 1.6f, isBold = true),
                LayoutBlock(LayoutBlockType.PARAGRAPH, "Growth remained steady."),
            ),
            tables = listOf(
                DetectedTable(
                    title = "Revenue",
                    headers = listOf("Quarter", "USD"),
                    rows = listOf(listOf("Q1", "100"), listOf("Q2", "150")),
                )
            ),
            charts = listOf(
                DetectedChart(
                    title = "Sales Trend",
                    chartType = "bar",
                    series = listOf(ChartSeries("Units", listOf("Q1", "Q2"), listOf(10.0, 15.0))),
                )
            ),
        )
        val page = ScannedPage(
            rawPath = "/tmp/raw.jpg",
            processedPath = "/tmp/proc.jpg",
            layoutAnalysis = layout,
        )

        val md = DocumentLayoutAnalyzer.toMarkdown("Report", listOf(page))
        assertTrue(md.contains("## Quarterly Summary"))
        assertTrue(md.contains("| Quarter | USD |"))
        assertTrue(md.contains("Sales Trend"))

        val csv = DocumentLayoutAnalyzer.toCsv(listOf(page))
        assertTrue(csv.contains("Quarter,USD"))
        assertTrue(csv.contains("Q1,100"))
        assertTrue(csv.contains("Units,Q2,15.0"))
    }
}
