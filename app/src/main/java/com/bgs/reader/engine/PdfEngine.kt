package com.bgs.reader.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.bgs.reader.data.model.AnnotationItem
import com.bgs.reader.data.model.AnnotationType
import com.bgs.reader.data.model.NupArrangement
import com.bgs.reader.data.model.NupConfig
import com.bgs.reader.data.model.PdfMetadataInfo
import com.bgs.reader.data.model.SearchResult
import com.tom_roush.harmony.awt.geom.AffineTransform
import com.tom_roush.pdfbox.multipdf.LayerUtility
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object PdfEngine {

    // PdfRenderer wraps native PDFium which is not thread-safe across concurrent opens/renders.
    private val rendererMutex = Mutex()

    fun getFileName(context: Context, uri: Uri): String {
        if (uri.scheme == "file") {
            return uri.lastPathSegment ?: "document.pdf"
        }
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx) ?: "document.pdf"
            }
        }
        return uri.lastPathSegment ?: "document.pdf"
    }

    fun getFileSize(context: Context, uri: Uri): Long {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).length() } ?: 0L
        }
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0) return cursor.getLong(idx)
            }
        }
        return 0L
    }

    suspend fun copyUriToTempFile(context: Context, uri: Uri, prefix: String = "doc"): File = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "bgs_temp").apply { mkdirs() }
        val outFile = File(tempDir, "${prefix}_${System.currentTimeMillis()}.pdf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output, bufferSize = 16 * 1024)
            }
        } ?: error("Unable to open input stream for $uri")
        outFile
    }

    suspend fun unlockPdfToTempIfNeeded(
        context: Context,
        uri: Uri,
        password: String?
    ): File = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "bgs_temp").apply { mkdirs() }
        val rawFile = copyUriToTempFile(context, uri, "src")
        if (password.isNullOrEmpty()) return@withContext rawFile

        val unlockedFile = File(tempDir, "unlocked_${System.currentTimeMillis()}.pdf")
        PDDocument.load(rawFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            doc.save(unlockedFile)
        }
        rawFile.delete()
        unlockedFile
    }

    suspend fun renderPageBitmap(
        file: File,
        pageIndex: Int,
        targetWidthPx: Int,
        cache: PdfBitmapCache? = null
    ): Bitmap? = withContext(Dispatchers.IO) {
        val safeWidth = targetWidthPx.coerceIn(120, 1800)
        val cacheKey = "${file.absolutePath}_${file.lastModified()}_${pageIndex}_$safeWidth"
        cache?.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }

        rendererMutex.withLock {
            runCatching {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                pfd.use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@withContext null
                        renderer.openPage(pageIndex).use { page ->
                            val ratio = page.height.toFloat() / max(1, page.width)
                            val targetHeight = max(1, (safeWidth * ratio).toInt())
                            val bitmap = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
                            val canvas = Canvas(bitmap)
                            canvas.drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            cache?.put(cacheKey, bitmap)
                            bitmap
                        }
                    }
                }
            }.getOrNull()
        }
    }

    suspend fun getPageCount(file: File, password: String? = null): Int = withContext(Dispatchers.IO) {
        rendererMutex.withLock {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { it.pageCount }
                }
            }.getOrElse {
                PDDocument.load(file, password ?: "").use { it.numberOfPages }
            }
        }
    }

    suspend fun readMetadata(file: File, password: String? = null): PdfMetadataInfo = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val info = doc.documentInformation
            PdfMetadataInfo(
                title = info.title ?: "",
                author = info.author ?: "",
                subject = info.subject ?: "",
                keywords = info.keywords ?: "",
                creator = info.creator ?: "",
                producer = info.producer ?: "",
                pageCount = doc.numberOfPages,
                isEncrypted = doc.isEncrypted,
                fileSizeBytes = file.length()
            )
        }
    }

    suspend fun updateMetadata(
        inputFile: File,
        outputFile: File,
        title: String,
        author: String,
        subject: String,
        keywords: String,
        removeAll: Boolean = false
    ) = withContext(Dispatchers.IO) {
        PDDocument.load(inputFile).use { doc ->
            val info = doc.documentInformation
            if (removeAll) {
                info.title = ""
                info.author = ""
                info.subject = ""
                info.keywords = ""
                info.creator = ""
                info.producer = ""
            } else {
                info.title = title
                info.author = author
                info.subject = subject
                info.keywords = keywords
            }
            doc.documentInformation = info
            doc.save(outputFile)
        }
    }

    suspend fun extractTextAll(file: File, password: String? = null): String = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            PDFTextStripper().getText(doc)
        }
    }

    suspend fun extractTextPage(file: File, pageIndex: Int, password: String? = null): String = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val stripper = PDFTextStripper().apply {
                startPage = pageIndex + 1
                endPage = pageIndex + 1
            }
            stripper.getText(doc)
        }
    }

    suspend fun searchInPdf(
        file: File,
        query: String,
        caseSensitive: Boolean,
        wholeWord: Boolean,
        password: String? = null
    ): List<SearchResult> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val results = mutableListOf<SearchResult>()
        val escaped = Regex.escape(query)
        val pattern = if (wholeWord) "\\b$escaped\\b" else escaped
        val regex = if (caseSensitive) Regex(pattern) else Regex(pattern, RegexOption.IGNORE_CASE)

        PDDocument.load(file, password ?: "").use { doc ->
            val stripper = PDFTextStripper()
            for (i in 0 until doc.numberOfPages) {
                stripper.startPage = i + 1
                stripper.endPage = i + 1
                val text = stripper.getText(doc)
                val matches = regex.findAll(text).toList()
                if (matches.isNotEmpty()) {
                    val first = matches.first().range
                    val start = max(0, first.first - 32)
                    val end = min(text.length, first.last + 48)
                    val snippet = text.substring(start, end).replace('\n', ' ').trim()
                    results.add(SearchResult(i, snippet, matches.size))
                }
            }
        }
        results
    }

    fun parsePageRange(rangeSpec: String, totalPages: Int): List<Int> {
        if (rangeSpec.isBlank()) return (0 until totalPages).toList()
        val result = linkedSetOf<Int>()
        rangeSpec.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
            if (part.contains("-")) {
                val bounds = part.split("-")
                val start = bounds.getOrNull(0)?.trim()?.toIntOrNull()?.minus(1) ?: 0
                val end = bounds.getOrNull(1)?.trim()?.toIntOrNull()?.minus(1) ?: (totalPages - 1)
                for (p in start.coerceIn(0, totalPages - 1)..end.coerceIn(0, totalPages - 1)) {
                    result.add(p)
                }
            } else {
                part.toIntOrNull()?.minus(1)?.let { p ->
                    if (p in 0 until totalPages) result.add(p)
                }
            }
        }
        return if (result.isEmpty()) (0 until totalPages).toList() else result.toList()
    }

    /**
     * Real vector N-up imposition using PDFBox LayerUtility.
     * Supports 2, 4, 6, 8, 9, 16 or custom grid, portrait/landscape, LTR/RTL, margins, spacing, borders, page numbers.
     */
    suspend fun createNupPdf(
        inputFile: File,
        outputFile: File,
        config: NupConfig
    ) = withContext(Dispatchers.IO) {
        PDDocument.load(inputFile).use { srcDoc ->
            val selectedPages = parsePageRange(config.pageRange, srcDoc.numberOfPages)
            val (cols, rows) = resolveGrid(config)
            val perSheet = max(1, cols * rows)

            val sheetW = if (config.landscapeSheet) config.paperSize.heightPt else config.paperSize.widthPt
            val sheetH = if (config.landscapeSheet) config.paperSize.widthPt else config.paperSize.heightPt

            PDDocument().use { outDoc ->
                val layerUtility = LayerUtility(outDoc)
                val usableW = sheetW - 2f * config.marginPt - (cols - 1) * config.spacingPt
                val usableH = sheetH - 2f * config.marginPt - (rows - 1) * config.spacingPt - (if (config.addPageNumbers) 14f else 0f)
                val cellW = max(10f, usableW / cols)
                val cellH = max(10f, usableH / rows)

                val chunks = selectedPages.chunked(perSheet)
                chunks.forEachIndexed { sheetIdx, pageIndices ->
                    val outPage = PDPage(PDRectangle(sheetW, sheetH))
                    outDoc.addPage(outPage)

                    PDPageContentStream(outDoc, outPage).use { cs ->
                        pageIndices.forEachIndexed { slotIdx, srcPageIdx ->
                            val (c, r) = if (config.arrangement == NupArrangement.HORIZONTAL) {
                                val rawCol = slotIdx % cols
                                val col = if (config.leftToRight) rawCol else (cols - 1 - rawCol)
                                val row = slotIdx / cols
                                col to row
                            } else {
                                val rawCol = slotIdx / rows
                                val col = if (config.leftToRight) rawCol else (cols - 1 - rawCol)
                                val row = slotIdx % rows
                                col to row
                            }

                            val cellX = config.marginPt + c * (cellW + config.spacingPt)
                            val bottomOffset = if (config.addPageNumbers) 14f else 0f
                            val cellY = sheetH - config.marginPt - (r + 1) * cellH - r * config.spacingPt - bottomOffset + bottomOffset

                            val srcPage = srcDoc.getPage(srcPageIdx)
                            val srcBox = srcPage.cropBox ?: srcPage.mediaBox
                            val srcW = max(1f, srcBox.width)
                            val srcH = max(1f, srcBox.height)

                            val (scaleX, scaleY) = if (config.preserveProportions) {
                                val s = min(cellW / srcW, cellH / srcH)
                                s to s
                            } else {
                                (cellW / srcW) to (cellH / srcH)
                            }

                            val drawnW = srcW * scaleX
                            val drawnH = srcH * scaleY
                            val offsetX = cellX + (cellW - drawnW) / 2f
                            val offsetY = cellY + (cellH - drawnH) / 2f

                            val form = layerUtility.importPageAsForm(srcDoc, srcPage)
                            cs.saveGraphicsState()
                            val matrix = AffineTransform.getTranslateInstance(offsetX.toDouble(), offsetY.toDouble())
                            matrix.scale(scaleX.toDouble(), scaleY.toDouble())
                            cs.transform(com.tom_roush.pdfbox.util.Matrix(matrix))
                            cs.drawForm(form)
                            cs.restoreGraphicsState()

                            if (config.drawBorders) {
                                cs.setLineWidth(0.75f)
                                cs.setStrokingColor(140, 140, 140)
                                cs.addRect(cellX, cellY, cellW, cellH)
                                cs.stroke()
                            }
                        }

                        if (config.addPageNumbers) {
                            cs.beginText()
                            cs.setFont(PDType1Font.HELVETICA, 9f)
                            cs.setNonStrokingColor(90, 90, 90)
                            val label = "Sheet ${sheetIdx + 1} / ${chunks.size}"
                            cs.newLineAtOffset(sheetW / 2f - 28f, 10f)
                            cs.showText(label)
                            cs.endText()
                        }
                    }
                }
                outDoc.save(outputFile)
            }
        }
    }

    private fun resolveGrid(config: NupConfig): Pair<Int, Int> = when (config.pagesPerSheet) {
        2 -> if (config.landscapeSheet) 2 to 1 else 1 to 2
        4 -> 2 to 2
        6 -> if (config.landscapeSheet) 3 to 2 else 2 to 3
        8 -> if (config.landscapeSheet) 4 to 2 else 2 to 4
        9 -> 3 to 3
        16 -> 4 to 4
        else -> {
            if (config.customCols > 0 && config.customRows > 0) {
                config.customCols to config.customRows
            } else {
                val c = ceil(sqrt(config.pagesPerSheet.toDouble())).toInt().coerceAtLeast(1)
                val r = ceil(config.pagesPerSheet.toDouble() / c).toInt().coerceAtLeast(1)
                c to r
            }
        }
    }

    suspend fun mergePdfs(inputFiles: List<File>, outputFile: File) = withContext(Dispatchers.IO) {
        val merger = PDFMergerUtility()
        merger.destinationFileName = outputFile.absolutePath
        inputFiles.forEach { merger.addSource(it) }
        merger.mergeDocuments(com.tom_roush.pdfbox.io.MemoryUsageSetting.setupTempFileOnly())
    }

    suspend fun extractOrReorderPages(
        inputFile: File,
        outputFile: File,
        pageIndicesZeroBased: List<Int>,
        rotationsByIndex: Map<Int, Int> = emptyMap()
    ) = withContext(Dispatchers.IO) {
        PDDocument.load(inputFile).use { srcDoc ->
            PDDocument().use { outDoc ->
                pageIndicesZeroBased.forEach { idx ->
                    if (idx in 0 until srcDoc.numberOfPages) {
                        val imported = outDoc.importPage(srcDoc.getPage(idx))
                        val extraRot = rotationsByIndex[idx] ?: 0
                        if (extraRot != 0) {
                            imported.rotation = (imported.rotation + extraRot) % 360
                        }
                    }
                }
                outDoc.save(outputFile)
            }
        }
    }

    suspend fun splitPdf(
        inputFile: File,
        outputDir: File,
        baseName: String,
        pagesPerChunk: Int = 1
    ): List<File> = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val created = mutableListOf<File>()
        PDDocument.load(inputFile).use { srcDoc ->
            val total = srcDoc.numberOfPages
            val step = max(1, pagesPerChunk)
            var part = 1
            for (start in 0 until total step step) {
                val end = min(total, start + step)
                val outFile = File(outputDir, "${baseName}_part${part}.pdf")
                PDDocument().use { chunkDoc ->
                    for (i in start until end) {
                        chunkDoc.importPage(srcDoc.getPage(i))
                    }
                    chunkDoc.save(outFile)
                }
                created.add(outFile)
                part++
            }
        }
        created
    }

    suspend fun encryptPdf(
        inputFile: File,
        outputFile: File,
        userPassword: String,
        ownerPassword: String = userPassword
    ) = withContext(Dispatchers.IO) {
        PDDocument.load(inputFile).use { doc ->
            val ap = AccessPermission()
            val policy = StandardProtectionPolicy(ownerPassword, userPassword, ap).apply {
                encryptionKeyLength = 128
            }
            doc.protect(policy)
            doc.save(outputFile)
        }
    }

    suspend fun decryptPdf(
        inputFile: File,
        outputFile: File,
        password: String
    ) = withContext(Dispatchers.IO) {
        PDDocument.load(inputFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            doc.save(outputFile)
        }
    }

    suspend fun addWatermarkAndBates(
        inputFile: File,
        outputFile: File,
        watermarkText: String?,
        headerText: String?,
        footerText: String?,
        addPageNumbers: Boolean,
        batesPrefix: String?
    ) = withContext(Dispatchers.IO) {
        PDDocument.load(inputFile).use { doc ->
            val total = doc.numberOfPages
            for (i in 0 until total) {
                val page = doc.getPage(i)
                val box = page.mediaBox
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    if (!watermarkText.isNullOrBlank()) {
                        val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.22f }
                        cs.setGraphicsStateParameters(gs)
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA_BOLD, 44f)
                        cs.setNonStrokingColor(180, 30, 30)
                        val cx = box.width / 2f
                        val cy = box.height / 2f
                        val m = com.tom_roush.pdfbox.util.Matrix.getRotateInstance(Math.toRadians(40.0), cx - 120f, cy - 40f)
                        cs.setTextMatrix(m)
                        cs.showText(watermarkText)
                        cs.endText()
                    }
                    val solid = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 1.0f }
                    cs.setGraphicsStateParameters(solid)
                    if (!headerText.isNullOrBlank()) {
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 10f)
                        cs.setNonStrokingColor(70, 70, 70)
                        cs.newLineAtOffset(36f, box.height - 24f)
                        cs.showText(headerText)
                        cs.endText()
                    }
                    if (!footerText.isNullOrBlank()) {
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 10f)
                        cs.setNonStrokingColor(70, 70, 70)
                        cs.newLineAtOffset(36f, 18f)
                        cs.showText(footerText)
                        cs.endText()
                    }
                    if (addPageNumbers) {
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 10f)
                        cs.setNonStrokingColor(70, 70, 70)
                        cs.newLineAtOffset(box.width / 2f - 20f, 18f)
                        cs.showText("${i + 1} / $total")
                        cs.endText()
                    }
                    if (!batesPrefix.isNullOrBlank()) {
                        val bates = "$batesPrefix${(i + 1).toString().padStart(5, '0')}"
                        cs.beginText()
                        cs.setFont(PDType1Font.COURIER_BOLD, 9f)
                        cs.setNonStrokingColor(40, 40, 40)
                        cs.newLineAtOffset(box.width - 120f, 18f)
                        cs.showText(bates)
                        cs.endText()
                    }
                }
            }
            doc.save(outputFile)
        }
    }

    suspend fun saveAnnotationsToPdf(
        inputFile: File,
        outputFile: File,
        annotations: List<AnnotationItem>
    ) = withContext(Dispatchers.IO) {
        if (annotations.isEmpty()) {
            inputFile.copyTo(outputFile, overwrite = true)
            return@withContext
        }
        val byPage = annotations.groupBy { it.pageIndex }
        PDDocument.load(inputFile).use { doc ->
            byPage.forEach { (pageIdx, items) ->
                if (pageIdx in 0 until doc.numberOfPages) {
                    val page = doc.getPage(pageIdx)
                    val box = page.mediaBox
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        items.forEach { item ->
                            val px = item.x * box.width
                            val py = (1f - item.y) * box.height
                            val pw = item.width * box.width
                            val ph = item.height * box.height
                            val r = ((item.colorArgb shr 16) and 0xFF).toInt()
                            val g = ((item.colorArgb shr 8) and 0xFF).toInt()
                            val b = (item.colorArgb and 0xFF).toInt()

                            when (item.type) {
                                AnnotationType.HIGHLIGHT -> {
                                    val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.35f }
                                    cs.setGraphicsStateParameters(gs)
                                    cs.setNonStrokingColor(r, g, b)
                                    cs.addRect(px, py - ph, pw, ph)
                                    cs.fill()
                                }
                                AnnotationType.UNDERLINE, AnnotationType.STRIKETHROUGH, AnnotationType.LINE -> {
                                    cs.setStrokingColor(r, g, b)
                                    cs.setLineWidth(2f)
                                    val lineY = if (item.type == AnnotationType.STRIKETHROUGH) py - ph / 2f else py - ph
                                    cs.moveTo(px, lineY)
                                    cs.lineTo(px + pw, lineY)
                                    cs.stroke()
                                }
                                AnnotationType.RECTANGLE -> {
                                    cs.setStrokingColor(r, g, b)
                                    cs.setLineWidth(2f)
                                    cs.addRect(px, py - ph, pw, ph)
                                    cs.stroke()
                                }
                                AnnotationType.FREEHAND, AnnotationType.SIGNATURE -> {
                                    if (item.points.size >= 2) {
                                        cs.setStrokingColor(r, g, b)
                                        cs.setLineWidth(item.strokeWidth.coerceIn(1f, 8f))
                                        val first = item.points.first()
                                        cs.moveTo(first.x * box.width, (1f - first.y) * box.height)
                                        for (pt in item.points.drop(1)) {
                                            cs.lineTo(pt.x * box.width, (1f - pt.y) * box.height)
                                        }
                                        cs.stroke()
                                    }
                                }
                                AnnotationType.TEXT, AnnotationType.STICKY_NOTE, AnnotationType.STAMP -> {
                                    val solid = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 1.0f }
                                    cs.setGraphicsStateParameters(solid)
                                    cs.beginText()
                                    cs.setFont(PDType1Font.HELVETICA_BOLD, item.fontSizeSp.coerceIn(8f, 36f))
                                    cs.setNonStrokingColor(r, g, b)
                                    cs.newLineAtOffset(px, py)
                                    cs.showText(item.text.replace('\n', ' '))
                                    cs.endText()
                                }
                                else -> {}
                            }
                        }
                    }
                }
            }
            doc.save(outputFile)
        }
    }

    /**
     * Memory-safe PDF compression by re-encoding rendered pages at controlled JPEG quality.
     */
    suspend fun compressPdf(
        inputFile: File,
        outputFile: File,
        jpegQuality: Int = 72
    ) = withContext(Dispatchers.IO) {
        rendererMutex.withLock {
            val pfd = ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    PDDocument().use { outDoc ->
                        for (i in 0 until renderer.pageCount) {
                            renderer.openPage(i).use { page ->
                                val scale = 1.5f
                                val w = (page.width * scale).toInt().coerceIn(300, 1800)
                                val h = (page.height * scale).toInt().coerceIn(300, 2500)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                Canvas(bmp).drawColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                val baos = ByteArrayOutputStream()
                                bmp.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(25, 95), baos)
                                bmp.recycle()
                                val compressedBmp = BitmapFactory.decodeByteArray(baos.toByteArray(), 0, baos.size())
                                val pdPage = PDPage(PDRectangle(page.width.toFloat(), page.height.toFloat()))
                                outDoc.addPage(pdPage)
                                val pdImage = JPEGFactory.createFromImage(outDoc, compressedBmp, jpegQuality / 100f)
                                compressedBmp.recycle()
                                PDPageContentStream(outDoc, pdPage).use { cs ->
                                    cs.drawImage(pdImage, 0f, 0f, page.width.toFloat(), page.height.toFloat())
                                }
                            }
                        }
                        outDoc.save(outputFile)
                    }
                }
            }
        }
    }

    suspend fun imagesToPdf(
        context: Context,
        imageUris: List<Uri>,
        outputFile: File
    ) = withContext(Dispatchers.IO) {
        PDDocument().use { doc ->
            imageUris.forEach { uri ->
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    val bmp = BitmapFactory.decodeStream(stream, null, opts) ?: return@use
                    val pageW = 595f
                    val pageH = pageW * (bmp.height.toFloat() / max(1, bmp.width))
                    val page = PDPage(PDRectangle(pageW, pageH))
                    doc.addPage(page)
                    val pdImg = LosslessFactory.createFromImage(doc, bmp)
                    bmp.recycle()
                    PDPageContentStream(doc, page).use { cs ->
                        cs.drawImage(pdImg, 0f, 0f, pageW, pageH)
                    }
                }
            }
            doc.save(outputFile)
        }
    }

    suspend fun textToPdf(
        text: String,
        outputFile: File
    ) = withContext(Dispatchers.IO) {
        PDDocument().use { doc ->
            val margin = 44f
            val pageW = PDRectangle.A4.width
            val pageH = PDRectangle.A4.height
            val maxCharsPerLine = 82
            val wrappedLines = mutableListOf<String>()
            text.lines().forEach { rawLine ->
                if (rawLine.length <= maxCharsPerLine) {
                    wrappedLines.add(rawLine)
                } else {
                    rawLine.chunked(maxCharsPerLine).forEach { wrappedLines.add(it) }
                }
            }
            val linesPerPage = 46
            wrappedLines.chunked(linesPerPage).ifEmpty { listOf(listOf("")) }.forEach { pageLines ->
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 11f)
                    cs.setLeading(15f)
                    cs.newLineAtOffset(margin, pageH - margin)
                    pageLines.forEach { line ->
                        cs.showText(line.filter { it.code in 32..126 })
                        cs.newLine()
                    }
                    cs.endText()
                }
            }
            doc.save(outputFile)
        }
    }

    suspend fun pdfToImages(
        inputFile: File,
        outputDir: File,
        baseName: String,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG
    ): List<File> = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val ext = when (format) {
            Bitmap.CompressFormat.JPEG -> "jpg"
            Bitmap.CompressFormat.WEBP_LOSSY, Bitmap.CompressFormat.WEBP_LOSSLESS -> "webp"
            else -> "png"
        }
        val outFiles = mutableListOf<File>()
        rendererMutex.withLock {
            ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val w = (page.width * 2).coerceIn(400, 1800)
                            val h = (page.height * 2).coerceIn(400, 2600)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val file = File(outputDir, "${baseName}_page_${i + 1}.$ext")
                            FileOutputStream(file).use { fos ->
                                bmp.compress(format, 90, fos)
                            }
                            bmp.recycle()
                            outFiles.add(file)
                        }
                    }
                }
            }
        }
        outFiles
    }

    suspend fun pdfToHtml(inputFile: File, outputFile: File) = withContext(Dispatchers.IO) {
        val text = extractTextAll(inputFile)
        val escaped = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .lines()
            .joinToString("\n") { "<p>${it.ifBlank { "&nbsp;" }}</p>" }
        val html = """
            <!DOCTYPE html>
            <html>
            <head><meta charset="utf-8"><title>Exported PDF</title>
            <style>body{font-family:sans-serif;max-width:800px;margin:24px auto;line-height:1.6;padding:0 16px;}</style>
            </head>
            <body>$escaped</body>
            </html>
        """.trimIndent()
        outputFile.writeText(html)
    }

    suspend fun createSearchablePdfFromScans(
        pages: List<Pair<File, String>>,
        outputFile: File
    ) = withContext(Dispatchers.IO) {
        PDDocument().use { doc ->
            pages.forEach { (imgFile, ocrText) ->
                val bmp = BitmapFactory.decodeFile(imgFile.absolutePath) ?: return@forEach
                val pageW = 595f
                val pageH = pageW * (bmp.height.toFloat() / max(1, bmp.width))
                val page = PDPage(PDRectangle(pageW, pageH))
                doc.addPage(page)
                val pdImage = JPEGFactory.createFromImage(doc, bmp, 0.85f)
                bmp.recycle()
                PDPageContentStream(doc, page).use { cs ->
                    cs.drawImage(pdImage, 0f, 0f, pageW, pageH)
                    if (ocrText.isNotBlank()) {
                        val invisible = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.01f }
                        cs.setGraphicsStateParameters(invisible)
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 8f)
                        cs.newLineAtOffset(12f, pageH - 20f)
                        ocrText.lines().take(60).forEach { line ->
                            cs.showText(line.filter { it.code in 32..126 }.take(100))
                            cs.newLineAtOffset(0f, -10f)
                        }
                        cs.endText()
                    }
                }
            }
            doc.save(outputFile)
        }
    }
}
