package com.bgs.reader.data.model

import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED Black")
}

enum class ColorThemePreset(val label: String, val primary: Color, val secondary: Color) {
    OCEAN_BLUE("Ocean Blue", Color(0xFF1D4ED8), Color(0xFF0284C7)),
    EMERALD("Emerald", Color(0xFF047857), Color(0xFF0D9488)),
    ROYAL_PURPLE("Royal Purple", Color(0xFF6D28D9), Color(0xFF9333EA)),
    CRIMSON("Crimson", Color(0xFFBE123C), Color(0xFFE11D48)),
    AMBER("Amber Gold", Color(0xFFB45309), Color(0xFFD97706)),
    SLATE("Midnight Slate", Color(0xFF334155), Color(0xFF475569)),
    CUSTOM("Custom", Color(0xFF2563EB), Color(0xFF3B82F6))
}

enum class ReaderColorFilter(val label: String) {
    NORMAL("Original"),
    CLASSIC_INVERT("Invert Colors"),
    SMART_DARK_INVERT("Smart Dark Invert"),
    SEPIA("Warm Sepia"),
    HIGH_CONTRAST("High Contrast")
}

enum class ReaderLayoutMode(val label: String) {
    CONTINUOUS_VERTICAL("Continuous Scroll"),
    SINGLE_PAGE("Single Page"),
    DOUBLE_PAGE("Double Page"),
    HORIZONTAL_SWIPE("Horizontal Swipe")
}

enum class FitMode(val label: String) {
    FIT_WIDTH("Fit to Width"),
    FIT_PAGE("Fit to Page")
}

enum class PaperSize(val label: String, val widthPt: Float, val heightPt: Float) {
    A3("A3", 841.89f, 1190.55f),
    A4("A4", 595.28f, 841.89f),
    A5("A5", 419.53f, 595.28f),
    LETTER("Letter", 612f, 792f),
    LEGAL("Legal", 612f, 1008f)
}

enum class NupArrangement(val label: String) {
    HORIZONTAL("Horizontal"),
    VERTICAL("Vertical")
}

data class NupConfig(
    val pagesPerSheet: Int = 4,
    val customCols: Int = 2,
    val customRows: Int = 2,
    val landscapeSheet: Boolean = false,
    val arrangement: NupArrangement = NupArrangement.HORIZONTAL,
    val leftToRight: Boolean = true,
    val marginPt: Float = 18f,
    val spacingPt: Float = 10f,
    val drawBorders: Boolean = true,
    val addPageNumbers: Boolean = true,
    val preserveProportions: Boolean = true,
    val paperSize: PaperSize = PaperSize.A4,
    val pageRange: String = ""
)

enum class HighlightCategory(val label: String, val defaultColor: Long) {
    IMPORTANT("Important", 0x99FACC15),
    EXAM("Exam", 0x99F87171),
    REVISION("Revision", 0x994ADE80),
    DOUBT("Doubt", 0x9960A5FA)
}

enum class AnnotationType {
    TEXT,
    HIGHLIGHT,
    UNDERLINE,
    STRIKETHROUGH,
    FREEHAND,
    RECTANGLE,
    CIRCLE,
    ARROW,
    LINE,
    STICKY_NOTE,
    STAMP,
    SIGNATURE
}

data class NormPoint(val x: Float, val y: Float)

data class AnnotationItem(
    val id: String,
    val pageIndex: Int,
    val type: AnnotationType,
    val x: Float,
    val y: Float,
    val width: Float = 0.2f,
    val height: Float = 0.05f,
    val text: String = "",
    val colorArgb: Long = 0x99FACC15,
    val strokeWidth: Float = 4f,
    val fontSizeSp: Float = 14f,
    val category: HighlightCategory? = null,
    val points: List<NormPoint> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class SearchResult(
    val pageIndex: Int,
    val snippet: String,
    val matchCountOnPage: Int
)

data class BookmarkEntry(
    val id: String,
    val uriString: String,
    val fileName: String,
    val pageIndex: Int,
    val label: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class StudyNoteEntry(
    val id: String,
    val uriString: String,
    val fileName: String,
    val pageIndex: Int,
    val category: HighlightCategory,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class RecentDocEntry(
    val uriString: String,
    val name: String,
    val lastPage: Int = 0,
    val totalPages: Int = 0,
    val sizeBytes: Long = 0L,
    val lastOpened: Long = System.currentTimeMillis(),
    val isFavourite: Boolean = false,
    val tags: List<String> = emptyList()
)

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"),
    GRAYSCALE("Grayscale"),
    BLACK_AND_WHITE("B&W"),
    COLOR_ENHANCE("Enhanced"),
    SHADOW_CLEANUP("Clean")
}

data class ScanPageItem(
    val id: String,
    val filePath: String,
    val filter: ScanFilter = ScanFilter.ORIGINAL,
    val rotationDeg: Int = 0
)

data class PdfMetadataInfo(
    val title: String = "",
    val author: String = "",
    val subject: String = "",
    val keywords: String = "",
    val creator: String = "",
    val producer: String = "",
    val pageCount: Int = 0,
    val isEncrypted: Boolean = false,
    val fileSizeBytes: Long = 0L
)
