package com.bgs.reader.data.model

enum class PaperTemplate(val label: String) {
    BLANK("Blank"),
    RULED("Ruled"),
    GRID("Grid"),
    DOTTED("Dotted"),
    CORNELL("Cornell"),
    PLANNER("Planner")
}

enum class PaperColor(val label: String, val argb: Long, val lineArgb: Long) {
    WHITE("White", 0xFFFFFFFF, 0xFFCBD5E1),
    CREAM("Warm Cream", 0xFFFEF9E7, 0xFFD6C7A9),
    MINT("Soft Mint", 0xFFECFDF5, 0xFFA7F3D0),
    SKY("Soft Sky", 0xFFF0F9FF, 0xFFBAE6FD),
    DARK("Dark Slate", 0xFF1E293B, 0xFF334155),
    AMOLED("AMOLED Black", 0xFF000000, 0xFF27272A)
}

enum class PenTool(val label: String) {
    BALLPOINT("Pen"),
    FOUNTAIN("Fountain"),
    HIGHLIGHTER("Highlighter"),
    LASER("Laser"),
    LINE("Line"),
    RECTANGLE("Rect"),
    CIRCLE("Circle"),
    ERASER("Eraser")
}

data class StrokeItem(
    val id: String,
    val tool: PenTool,
    val colorArgb: Long,
    val widthPx: Float,
    val points: List<NormPoint>
)

data class NotebookPage(
    val id: String,
    val template: PaperTemplate = PaperTemplate.RULED,
    val paperColor: PaperColor = PaperColor.WHITE,
    val strokes: List<StrokeItem> = emptyList(),
    val textNote: String = ""
)

data class NotebookDocument(
    val id: String,
    val title: String,
    val coverColorArgb: Long = 0xFF1E293B,
    val pages: List<NotebookPage> = listOf(NotebookPage(id = "p1")),
    val updatedAt: Long = System.currentTimeMillis()
)
