package com.example.scanner

enum class LayoutSource(val badge: String) {
    OFFLINE_HEURISTIC("Offline Layout"),
    FIREBASE_AI_STRUCTURED("AI Layout"),
}

enum class LayoutBlockType(val label: String) {
    HEADING("Heading"),
    PARAGRAPH("Paragraph"),
    LIST_ITEM("List"),
    CAPTION("Caption"),
}

enum class LayoutAlignment(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
}

data class LayoutBlock(
    val type: LayoutBlockType,
    val text: String,
    val columnIndex: Int = 0,
    val alignment: LayoutAlignment = LayoutAlignment.LEFT,
    val fontScale: Float = 1.0f,
    val isBold: Boolean = false,
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 0f,
)

data class DetectedTable(
    val title: String = "",
    val headers: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
)

data class ChartSeries(
    val name: String,
    val labels: List<String> = emptyList(),
    val values: List<Double> = emptyList(),
)

data class DetectedChart(
    val title: String,
    val chartType: String = "bar",
    val xLabel: String = "",
    val yLabel: String = "",
    val series: List<ChartSeries> = emptyList(),
    val summary: String = "",
)

data class PageLayoutAnalysis(
    val source: LayoutSource,
    val columnCount: Int = 1,
    val blocks: List<LayoutBlock> = emptyList(),
    val tables: List<DetectedTable> = emptyList(),
    val charts: List<DetectedChart> = emptyList(),
    val summaryNote: String = "",
) {
    val hasStructuredData: Boolean
        get() = tables.isNotEmpty() || charts.isNotEmpty() || blocks.any { it.type == LayoutBlockType.HEADING }
}
