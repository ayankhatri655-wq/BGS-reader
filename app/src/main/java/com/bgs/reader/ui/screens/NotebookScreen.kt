package com.bgs.reader.ui.screens

import android.graphics.Bitmap
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bgs.reader.data.model.NormPoint
import com.bgs.reader.data.model.NotebookPage
import com.bgs.reader.data.model.PaperColor
import com.bgs.reader.data.model.PaperTemplate
import com.bgs.reader.data.model.PenTool
import com.bgs.reader.data.model.StrokeItem
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pages = remember {
        mutableStateListOf(
            NotebookPage(id = UUID.randomUUID().toString(), template = PaperTemplate.RULED, paperColor = PaperColor.CREAM)
        )
    }
    var pageIdx by remember { mutableIntStateOf(0) }
    var activeTool by remember { mutableStateOf(PenTool.BALLPOINT) }
    var activeColorArgb by remember { mutableStateOf(0xFF0F172AL) }
    var strokeWidth by remember { mutableFloatStateOf(5f) }
    var statusMsg by remember { mutableStateOf("") }

    val activeLivePoints = remember { mutableStateListOf<NormPoint>() }
    val laserPoints = remember { mutableStateListOf<NormPoint>() }

    // Auto-fade laser pointer trail
    LaunchedEffect(laserPoints.size) {
        if (laserPoints.isNotEmpty()) {
            delay(1400L)
            laserPoints.clear()
        }
    }

    val palette = remember {
        listOf(0xFF0F172AL, 0xFF1D4ED8L, 0xFFDC2626L, 0xFF059669L, 0xFFD97706L, 0xFF7C3AEDL, 0xFFFFFFFFL)
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { outUri: Uri? ->
        if (outUri != null) {
            scope.launch {
                statusMsg = "Exporting notebook to PDF..."
                runCatching {
                    val tempPdf = File(context.cacheDir, "bgs_temp/notebook_${System.currentTimeMillis()}.pdf")
                    tempPdf.parentFile?.mkdirs()
                    exportNotebookToPdf(pages.toList(), tempPdf)
                    context.contentResolver.openOutputStream(outUri)?.use { os ->
                        tempPdf.inputStream().use { it.copyTo(os) }
                    }
                }.onSuccess {
                    statusMsg = "Notebook exported as PDF!"
                }.onFailure {
                    statusMsg = "Export failed: ${it.message}"
                }
            }
        }
    }

    val currentPage = pages[pageIdx.coerceIn(0, pages.lastIndex)]

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("BGS Notebook", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Page ${pageIdx + 1} of ${pages.size}", style = MaterialTheme.typography.labelSmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = {
                        if (currentPage.strokes.isNotEmpty()) {
                            pages[pageIdx] = currentPage.copy(strokes = currentPage.strokes.dropLast(1))
                        }
                    }) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }

                    IconButton(onClick = {
                        pages.add(
                            NotebookPage(
                                id = UUID.randomUUID().toString(),
                                template = currentPage.template,
                                paperColor = currentPage.paperColor
                            )
                        )
                        pageIdx = pages.lastIndex
                    }) { Icon(Icons.Default.Add, contentDescription = "Add Page") }

                    IconButton(onClick = {
                        if (pages.size > 1) {
                            pages.removeAt(pageIdx)
                            pageIdx = pageIdx.coerceAtMost(pages.lastIndex)
                        } else {
                            pages[0] = currentPage.copy(strokes = emptyList())
                        }
                    }) { Icon(Icons.Default.Delete, contentDescription = "Clear/Delete Page") }

                    IconButton(onClick = { exportPdfLauncher.launch("BGS_Notebook.pdf") }) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (statusMsg.isNotBlank()) {
                Text(statusMsg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }

            // Pen & Shape Toolbar
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(PenTool.entries) { tool ->
                    FilterChip(
                        selected = activeTool == tool,
                        onClick = { activeTool = tool },
                        label = { Text(tool.label) }
                    )
                }
            }

            // Paper Templates & Colors
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                items(PaperTemplate.entries) { tpl ->
                    FilterChip(
                        selected = currentPage.template == tpl,
                        onClick = { pages[pageIdx] = currentPage.copy(template = tpl) },
                        label = { Text(tpl.label) }
                    )
                }
                items(PaperColor.entries) { pc ->
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(pc.argb))
                            .border(
                                width = if (currentPage.paperColor == pc) 2.5.dp else 1.dp,
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape
                            )
                            .clickable { pages[pageIdx] = currentPage.copy(paperColor = pc) }
                    )
                }
            }

            // Ink Color Swatches + Thickness Slider
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                palette.forEach { argb ->
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (activeColorArgb == argb) 3.dp else 1.dp,
                                color = MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { activeColorArgb = argb }
                    )
                }
                Slider(
                    value = strokeWidth,
                    onValueChange = { strokeWidth = it },
                    valueRange = 2f..18f,
                    modifier = Modifier.weight(1f)
                )
            }

            // Interactive Stylus / Finger Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    .background(Color(currentPage.paperColor.argb))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(pageIdx, activeTool, activeColorArgb, strokeWidth) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val pt = NormPoint(
                                        (start.x / size.width).coerceIn(0f, 1f),
                                        (start.y / size.height).coerceIn(0f, 1f)
                                    )
                                    if (activeTool == PenTool.LASER) {
                                        laserPoints.clear()
                                        laserPoints.add(pt)
                                    } else {
                                        activeLivePoints.clear()
                                        activeLivePoints.add(pt)
                                    }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val pt = NormPoint(
                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                        (change.position.y / size.height).coerceIn(0f, 1f)
                                    )
                                    if (activeTool == PenTool.LASER) {
                                        laserPoints.add(pt)
                                    } else if (activeTool == PenTool.ERASER) {
                                        // Erase strokes touching finger/stylus
                                        val remaining = currentPage.strokes.filterNot { stroke ->
                                            stroke.points.any { p -> abs(p.x - pt.x) < 0.03f && abs(p.y - pt.y) < 0.03f }
                                        }
                                        if (remaining.size != currentPage.strokes.size) {
                                            pages[pageIdx] = currentPage.copy(strokes = remaining)
                                        }
                                    } else {
                                        activeLivePoints.add(pt)
                                    }
                                },
                                onDragEnd = {
                                    if (activeTool != PenTool.LASER && activeTool != PenTool.ERASER && activeLivePoints.size >= 2) {
                                        val newStroke = StrokeItem(
                                            id = UUID.randomUUID().toString(),
                                            tool = activeTool,
                                            colorArgb = activeColorArgb,
                                            widthPx = strokeWidth,
                                            points = activeLivePoints.toList()
                                        )
                                        pages[pageIdx] = pages[pageIdx].let { p ->
                                            p.copy(strokes = p.strokes + newStroke)
                                        }
                                    }
                                    activeLivePoints.clear()
                                }
                            )
                        }
                ) {
                    drawPaperTemplate(currentPage.template, Color(currentPage.paperColor.lineArgb))
                    currentPage.strokes.forEach { drawStrokeItem(it) }
                    if (activeLivePoints.size >= 2 && activeTool != PenTool.ERASER) {
                        drawStrokeItem(
                            StrokeItem(
                                id = "live",
                                tool = activeTool,
                                colorArgb = activeColorArgb,
                                widthPx = strokeWidth,
                                points = activeLivePoints.toList()
                            )
                        )
                    }
                    if (laserPoints.size >= 2) {
                        val path = Path().apply {
                            moveTo(laserPoints.first().x * size.width, laserPoints.first().y * size.height)
                            laserPoints.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) }
                        }
                        drawPath(path, color = Color(0xFFEF4444), style = Stroke(width = 8f, cap = StrokeCap.Round))
                    }
                }
            }

            // Page Switcher Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (pageIdx > 0) pageIdx-- }, enabled = pageIdx > 0) {
                    Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Prev Page")
                }
                Text("Page ${pageIdx + 1} / ${pages.size}", fontWeight = FontWeight.Medium)
                IconButton(onClick = { if (pageIdx < pages.lastIndex) pageIdx++ }, enabled = pageIdx < pages.lastIndex) {
                    Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next Page")
                }
            }
        }
    }
}

private fun DrawScope.drawPaperTemplate(template: PaperTemplate, lineColor: Color) {
    when (template) {
        PaperTemplate.BLANK -> Unit
        PaperTemplate.RULED -> {
            val step = size.height / 24f
            var y = step * 2
            while (y < size.height) {
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
                y += step
            }
        }
        PaperTemplate.GRID -> {
            val step = size.width / 18f
            var x = step
            while (x < size.width) {
                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }
        PaperTemplate.DOTTED -> {
            val step = size.width / 18f
            var x = step
            while (x < size.width) {
                var y = step
                while (y < size.height) {
                    drawCircle(lineColor, radius = 2.2f, center = Offset(x, y))
                    y += step
                }
                x += step
            }
        }
        PaperTemplate.CORNELL -> {
            val cueX = size.width * 0.28f
            val summaryY = size.height * 0.82f
            drawLine(Color(0xFFEF4444).copy(alpha = 0.5f), Offset(cueX, 0f), Offset(cueX, summaryY), strokeWidth = 2.5f)
            drawLine(lineColor, Offset(0f, summaryY), Offset(size.width, summaryY), strokeWidth = 2.5f)
            val step = size.height / 24f
            var y = step * 2
            while (y < summaryY) {
                drawLine(lineColor, Offset(cueX, y), Offset(size.width, y), strokeWidth = 1.2f)
                y += step
            }
        }
        PaperTemplate.PLANNER -> {
            val cols = 2
            val rows = 4
            val cw = size.width / cols
            val ch = size.height / rows
            for (c in 1 until cols) drawLine(lineColor, Offset(c * cw, 0f), Offset(c * cw, size.height), 2f)
            for (r in 1 until rows) drawLine(lineColor, Offset(0f, r * ch), Offset(size.width, r * ch), 2f)
        }
    }
}

private fun DrawScope.drawStrokeItem(stroke: StrokeItem) {
    if (stroke.points.size < 2) return
    val baseColor = Color(stroke.colorArgb)
    val first = stroke.points.first()
    val last = stroke.points.last()

    when (stroke.tool) {
        PenTool.LINE -> {
            drawLine(
                color = baseColor,
                start = Offset(first.x * size.width, first.y * size.height),
                end = Offset(last.x * size.width, last.y * size.height),
                strokeWidth = stroke.widthPx,
                cap = StrokeCap.Round
            )
        }
        PenTool.RECTANGLE -> {
            val left = minOf(first.x, last.x) * size.width
            val top = minOf(first.y, last.y) * size.height
            val w = abs(last.x - first.x) * size.width
            val h = abs(last.y - first.y) * size.height
            drawRect(color = baseColor, topLeft = Offset(left, top), size = Size(w, h), style = Stroke(width = stroke.widthPx))
        }
        PenTool.CIRCLE -> {
            val left = minOf(first.x, last.x) * size.width
            val top = minOf(first.y, last.y) * size.height
            val w = abs(last.x - first.x) * size.width
            val h = abs(last.y - first.y) * size.height
            drawOval(color = baseColor, topLeft = Offset(left, top), size = Size(w, h), style = Stroke(width = stroke.widthPx))
        }
        PenTool.HIGHLIGHTER -> {
            val path = Path().apply {
                moveTo(first.x * size.width, first.y * size.height)
                stroke.points.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) }
            }
            drawPath(
                path,
                color = baseColor.copy(alpha = 0.35f),
                style = Stroke(width = stroke.widthPx * 3.2f, cap = StrokeCap.Square, join = StrokeJoin.Round)
            )
        }
        else -> {
            val path = Path().apply {
                moveTo(first.x * size.width, first.y * size.height)
                stroke.points.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) }
            }
            val widthMult = if (stroke.tool == PenTool.FOUNTAIN) 1.35f else 1f
            drawPath(
                path,
                color = baseColor,
                style = Stroke(width = stroke.widthPx * widthMult, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

private suspend fun exportNotebookToPdf(pages: List<NotebookPage>, outFile: File) = withContext(Dispatchers.IO) {
    PDDocument().use { doc ->
        val w = 1080
        val h = 1528
        pages.forEach { page ->
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            canvas.drawColor(page.paperColor.argb.toInt())

            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            page.strokes.forEach { s ->
                if (s.points.size >= 2) {
                    paint.color = s.colorArgb.toInt()
                    paint.alpha = if (s.tool == PenTool.HIGHLIGHTER) 90 else 255
                    paint.strokeWidth = if (s.tool == PenTool.HIGHLIGHTER) s.widthPx * 3f else s.widthPx
                    val path = android.graphics.Path().apply {
                        moveTo(s.points.first().x * w, s.points.first().y * h)
                        s.points.drop(1).forEach { lineTo(it.x * w, it.y * h) }
                    }
                    canvas.drawPath(path, paint)
                }
            }

            val pdPage = PDPage(PDRectangle.A4)
            doc.addPage(pdPage)
            val pdImg = JPEGFactory.createFromImage(doc, bmp, 0.88f)
            bmp.recycle()
            PDPageContentStream(doc, pdPage).use { cs ->
                cs.drawImage(pdImg, 0f, 0f, PDRectangle.A4.width, PDRectangle.A4.height)
            }
        }
        doc.save(outFile)
    }
}
