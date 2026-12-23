package com.bgs.reader.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bgs.reader.data.model.AnnotationItem
import com.bgs.reader.data.model.AnnotationType
import com.bgs.reader.data.model.BookmarkEntry
import com.bgs.reader.data.model.HighlightCategory
import com.bgs.reader.data.model.NormPoint
import com.bgs.reader.data.model.PdfMetadataInfo
import com.bgs.reader.data.model.ReaderColorFilter
import com.bgs.reader.data.model.ReaderLayoutMode
import com.bgs.reader.data.model.RecentDocEntry
import com.bgs.reader.data.model.SearchResult
import com.bgs.reader.data.model.StudyNoteEntry
import com.bgs.reader.data.preferences.UserSettings
import com.bgs.reader.engine.PdfBitmapCache
import com.bgs.reader.engine.PdfEngine
import com.bgs.reader.engine.PdfPrintAdapter
import com.bgs.reader.ui.theme.readerPageColorFilter
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    pdfUri: Uri,
    settings: UserSettings,
    bitmapCache: PdfBitmapCache,
    onUpdateFilter: (ReaderColorFilter) -> Unit,
    onUpdateLayout: (ReaderLayoutMode) -> Unit,
    onRecordRecent: (RecentDocEntry) -> Unit,
    onAddBookmark: (BookmarkEntry) -> Unit,
    onAddStudyNote: (StudyNoteEntry) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fileName = remember(pdfUri) { PdfEngine.getFileName(context, pdfUri) }
    val fileSize = remember(pdfUri) { PdfEngine.getFileSize(context, pdfUri) }

    var workingFile by remember { mutableStateOf<File?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var currentPage by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var needsPassword by remember { mutableStateOf(false) }
    var passwordInput by remember { mutableStateOf("") }

    var isFullscreen by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    var showColorSheet by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var wholeWord by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<SearchResult>>(emptyList()) }

    var showEditToolbar by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf(AnnotationType.FREEHAND) }
    var activeColorArgb by remember { mutableStateOf(0x99FACC15L) }
    var stampText by remember { mutableStateOf("APPROVED") }
    val annotations = remember { mutableStateListOf<AnnotationItem>() }
    val activeStroke = remember { mutableStateListOf<NormPoint>() }

    var showNoteDialog by remember { mutableStateOf(false) }
    var noteText by remember { mutableStateOf("") }
    var noteCategory by remember { mutableStateOf(HighlightCategory.IMPORTANT) }

    var showInfoDialog by remember { mutableStateOf(false) }
    var metadataInfo by remember { mutableStateOf<PdfMetadataInfo?>(null) }
    var wordCount by remember { mutableIntStateOf(0) }

    // Text-to-Speech
    var ttsReady by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.getDefault()
                ttsReady = true
            }
        }
        engine
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                tts.stop()
                tts.shutdown()
            }
        }
    }

    // Keep screen awake if enabled
    DisposableEffect(settings.keepScreenAwake) {
        val window = (context as? Activity)?.window
        if (settings.keepScreenAwake) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    suspend fun loadDocument(password: String?) {
        isLoading = true
        loadError = null
        runCatching {
            val file = PdfEngine.unlockPdfToTempIfNeeded(context, pdfUri, password)
            val count = PdfEngine.getPageCount(file, password)
            workingFile = file
            pageCount = count
            needsPassword = false
            onRecordRecent(
                RecentDocEntry(
                    uriString = pdfUri.toString(),
                    name = fileName,
                    lastPage = currentPage,
                    totalPages = count,
                    sizeBytes = fileSize
                )
            )
        }.onFailure { err ->
            val msg = err.message ?: ""
            if (msg.contains("password", ignoreCase = true) || msg.contains("encrypt", ignoreCase = true)) {
                needsPassword = true
            } else {
                loadError = msg.ifBlank { "Failed to open PDF" }
            }
        }
        isLoading = false
    }

    LaunchedEffect(pdfUri) {
        loadDocument(null)
    }

    val listState = rememberLazyListState()
    LaunchedEffect(listState.firstVisibleItemIndex, pageCount) {
        if (pageCount > 0 && settings.layoutMode == ReaderLayoutMode.CONTINUOUS_VERTICAL) {
            currentPage = listState.firstVisibleItemIndex.coerceIn(0, pageCount - 1)
        }
    }

    val saveAnnotatedLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { outUri ->
        val src = workingFile ?: return@rememberLauncherForActivityResult
        if (outUri != null) {
            scope.launch {
                val outTemp = File(context.cacheDir, "bgs_temp/annotated_${System.currentTimeMillis()}.pdf")
                PdfEngine.saveAnnotationsToPdf(src, outTemp, annotations.toList())
                context.contentResolver.openOutputStream(outUri)?.use { os ->
                    outTemp.inputStream().use { it.copyTo(os) }
                }
            }
        }
    }

    val pageColorFilter = remember(settings.readerColorFilter) {
        readerPageColorFilter(settings.readerColorFilter)
    }

    Scaffold(
        topBar = {
            if (!isFullscreen) {
                TopAppBar(
                    title = {
                        Column {
                            Text(fileName, maxLines = 1, style = MaterialTheme.typography.titleMedium)
                            if (pageCount > 0) {
                                Text("Page ${currentPage + 1} of $pageCount", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSearchBar = !showSearchBar }) {
                            Icon(Icons.Default.Search, contentDescription = "Search")
                        }
                        IconButton(onClick = { showColorSheet = true }) {
                            Icon(Icons.Default.InvertColors, contentDescription = "Theme & Invert Colors")
                        }
                        IconButton(onClick = { showEditToolbar = !showEditToolbar }) {
                            Icon(Icons.Default.Edit, contentDescription = "Annotate")
                        }
                        IconButton(onClick = { isFullscreen = true }) {
                            Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen")
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (!isFullscreen && pageCount > 0) {
                BottomAppBar {
                    IconButton(onClick = {
                        onAddBookmark(
                            BookmarkEntry(
                                id = UUID.randomUUID().toString(),
                                uriString = pdfUri.toString(),
                                fileName = fileName,
                                pageIndex = currentPage,
                                label = "Page ${currentPage + 1}"
                            )
                        )
                    }) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = "Bookmark")
                    }
                    IconButton(onClick = { showNoteDialog = true }) {
                        Icon(Icons.Default.NoteAdd, contentDescription = "Study Note")
                    }
                    IconButton(onClick = {
                        val file = workingFile ?: return@IconButton
                        if (isSpeaking) {
                            tts.stop()
                            isSpeaking = false
                        } else if (ttsReady) {
                            scope.launch {
                                val text = PdfEngine.extractTextPage(file, currentPage)
                                tts.setSpeechRate(settings.ttsSpeed)
                                tts.speak(text.ifBlank { "No readable text on this page" }, TextToSpeech.QUEUE_FLUSH, null, "bgs_tts")
                                isSpeaking = true
                            }
                        }
                    }) {
                        Icon(
                            if (isSpeaking) Icons.Default.Stop else Icons.Default.RecordVoiceOver,
                            contentDescription = "Read Aloud"
                        )
                    }
                    IconButton(onClick = {
                        val next = when (settings.layoutMode) {
                            ReaderLayoutMode.CONTINUOUS_VERTICAL -> ReaderLayoutMode.SINGLE_PAGE
                            ReaderLayoutMode.SINGLE_PAGE -> ReaderLayoutMode.DOUBLE_PAGE
                            ReaderLayoutMode.DOUBLE_PAGE -> ReaderLayoutMode.HORIZONTAL_SWIPE
                            ReaderLayoutMode.HORIZONTAL_SWIPE -> ReaderLayoutMode.CONTINUOUS_VERTICAL
                        }
                        onUpdateLayout(next)
                    }) {
                        Icon(Icons.Default.ViewCarousel, contentDescription = "Switch Layout")
                    }
                    IconButton(onClick = {
                        workingFile?.let { PdfPrintAdapter.printPdf(context, it, fileName) }
                    }) {
                        Icon(Icons.Default.Print, contentDescription = "Print")
                    }
                    IconButton(onClick = {
                        scope.launch {
                            workingFile?.let { f ->
                                metadataInfo = PdfEngine.readMetadata(f)
                                val txt = PdfEngine.extractTextAll(f)
                                wordCount = txt.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.size
                                showInfoDialog = true
                            }
                        }
                    }) {
                        Icon(Icons.Default.Info, contentDescription = "Document Info")
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (pageCount > 0 && !isFullscreen) {
                    LinearProgressIndicator(
                        progress = { (currentPage + 1).toFloat() / pageCount },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (showSearchBar && !isFullscreen) {
                    Card(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Search in PDF...") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        scope.launch {
                                            workingFile?.let { f ->
                                                searchResults = PdfEngine.searchInPdf(f, searchQuery, caseSensitive, wholeWord)
                                            }
                                        }
                                    },
                                    modifier = Modifier.padding(start = 6.dp)
                                ) { Text("Go") }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = caseSensitive, onCheckedChange = { caseSensitive = it })
                                Text("Case", style = MaterialTheme.typography.labelSmall)
                                Checkbox(checked = wholeWord, onCheckedChange = { wholeWord = it })
                                Text("Whole word", style = MaterialTheme.typography.labelSmall)
                            }
                            if (searchResults.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(searchResults) { res ->
                                        FilterChip(
                                            selected = currentPage == res.pageIndex,
                                            onClick = {
                                                currentPage = res.pageIndex
                                                scope.launch { listState.scrollToItem(res.pageIndex) }
                                            },
                                            label = { Text("P.${res.pageIndex + 1} (${res.matchCountOnPage})") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showEditToolbar && !isFullscreen) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(
                            listOf(
                                AnnotationType.FREEHAND to "Draw",
                                AnnotationType.HIGHLIGHT to "Highlight",
                                AnnotationType.UNDERLINE to "Underline",
                                AnnotationType.RECTANGLE to "Rect",
                                AnnotationType.STAMP to "Stamp"
                            )
                        ) { (type, label) ->
                            FilterChip(
                                selected = activeTool == type,
                                onClick = { activeTool = type },
                                label = { Text(label) }
                            )
                        }
                        item {
                            IconButton(onClick = { if (annotations.isNotEmpty()) annotations.removeAt(annotations.lastIndex) }) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                            }
                        }
                        item {
                            IconButton(onClick = { saveAnnotatedLauncher.launch("Edited_$fileName") }) {
                                Icon(Icons.Default.Save, contentDescription = "Save Annotated PDF")
                            }
                        }
                    }
                }

                when {
                    isLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    loadError != null -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Error: $loadError", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    workingFile != null -> {
                        val file = workingFile!!
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .pointerInput(showEditToolbar) {
                                    if (!showEditToolbar) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            zoomScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                            panOffset = if (zoomScale > 1f) panOffset + pan else Offset.Zero
                                        }
                                    }
                                }
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                }
                        ) {
                            if (settings.layoutMode == ReaderLayoutMode.CONTINUOUS_VERTICAL) {
                                LazyColumn(
                                    state = listState,
                                    verticalArrangement = Arrangement.spacedBy(settings.pageSpacingDp.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(pageCount) { pageIdx ->
                                        PdfPageView(
                                            file = file,
                                            pageIndex = pageIdx,
                                            cache = bitmapCache,
                                            colorFilter = pageColorFilter,
                                            annotations = annotations.filter { it.pageIndex == pageIdx },
                                            editEnabled = showEditToolbar,
                                            activeTool = activeTool,
                                            activeColorArgb = activeColorArgb,
                                            stampText = stampText,
                                            activeStroke = if (currentPage == pageIdx) activeStroke else emptyList(),
                                            onAddAnnotation = { annotations.add(it) }
                                        )
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        PdfPageView(
                                            file = file,
                                            pageIndex = currentPage,
                                            cache = bitmapCache,
                                            colorFilter = pageColorFilter,
                                            annotations = annotations.filter { it.pageIndex == currentPage },
                                            editEnabled = showEditToolbar,
                                            activeTool = activeTool,
                                            activeColorArgb = activeColorArgb,
                                            stampText = stampText,
                                            activeStroke = activeStroke,
                                            onAddAnnotation = { annotations.add(it) }
                                        )
                                    }
                                    if (pageCount > 1) {
                                        Slider(
                                            value = currentPage.toFloat(),
                                            onValueChange = { currentPage = it.toInt().coerceIn(0, pageCount - 1) },
                                            valueRange = 0f..(pageCount - 1).toFloat(),
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isFullscreen) {
                IconButton(
                    onClick = { isFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), RoundedCornerShape(50))
                ) {
                    Icon(Icons.Default.FullscreenExit, contentDescription = "Exit Fullscreen")
                }
            }
        }
    }

    if (needsPassword) {
        AlertDialog(
            onDismissRequest = onBack,
            title = { Text("Password Protected PDF") },
            text = {
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text("Enter PDF Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = { scope.launch { loadDocument(passwordInput) } }) {
                    Text("Unlock")
                }
            },
            dismissButton = {
                TextButton(onClick = onBack) { Text("Cancel") }
            }
        )
    }

    if (showColorSheet) {
        ModalBottomSheet(onDismissRequest = { showColorSheet = false }) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Reading Color & Invert Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                ReaderColorFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = settings.readerColorFilter == filter,
                        onClick = {
                            onUpdateFilter(filter)
                            showColorSheet = false
                        },
                        label = { Text(filter.label) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showNoteDialog) {
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("Add Study Note (Page ${currentPage + 1})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(HighlightCategory.entries) { cat ->
                            FilterChip(
                                selected = noteCategory == cat,
                                onClick = { noteCategory = cat },
                                label = { Text(cat.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Write note or key point...") },
                        minLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (noteText.isNotBlank()) {
                            onAddStudyNote(
                                StudyNoteEntry(
                                    id = UUID.randomUUID().toString(),
                                    uriString = pdfUri.toString(),
                                    fileName = fileName,
                                    pageIndex = currentPage,
                                    category = noteCategory,
                                    content = noteText.trim()
                                )
                            )
                            noteText = ""
                        }
                        showNoteDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showInfoDialog && metadataInfo != null) {
        val m = metadataInfo!!
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text("Document Info") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Title: ${m.title.ifBlank { fileName }}")
                    Text("Author: ${m.author.ifBlank { "Unknown" }}")
                    Text("Pages: ${m.pageCount}")
                    Text("Words: $wordCount")
                    Text("Encrypted: ${if (m.isEncrypted) "Yes" else "No"}")
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PdfPageView(
    file: File,
    pageIndex: Int,
    cache: PdfBitmapCache,
    colorFilter: androidx.compose.ui.graphics.ColorFilter?,
    annotations: List<AnnotationItem>,
    editEnabled: Boolean,
    activeTool: AnnotationType,
    activeColorArgb: Long,
    stampText: String,
    activeStroke: List<NormPoint>,
    onAddAnnotation: (AnnotationItem) -> Unit
) {
    var bitmap by remember(file.absolutePath, pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(file.absolutePath, pageIndex) {
        bitmap = PdfEngine.renderPageBitmap(file, pageIndex, 1080, cache)
    }

    val bmp = bitmap
    if (bmp == null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.707f)
                .background(Color.LightGray.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
        }
    } else {
        val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
        val strokePoints = remember { mutableStateListOf<NormPoint>() }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .border(0.5.dp, Color.Gray.copy(alpha = 0.3f))
                .pointerInput(editEnabled, activeTool, pageIndex) {
                    if (editEnabled) {
                        detectDragGestures(
                            onDragStart = { start ->
                                strokePoints.clear()
                                strokePoints.add(NormPoint(start.x / size.width, start.y / size.height))
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                strokePoints.add(
                                    NormPoint(
                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                        (change.position.y / size.height).coerceIn(0f, 1f)
                                    )
                                )
                            },
                            onDragEnd = {
                                if (strokePoints.size >= 2) {
                                    val first = strokePoints.first()
                                    val last = strokePoints.last()
                                    val minX = minOf(first.x, last.x)
                                    val minY = minOf(first.y, last.y)
                                    val w = kotlin.math.abs(last.x - first.x).coerceAtLeast(0.03f)
                                    val h = kotlin.math.abs(last.y - first.y).coerceAtLeast(0.02f)
                                    onAddAnnotation(
                                        AnnotationItem(
                                            id = UUID.randomUUID().toString(),
                                            pageIndex = pageIndex,
                                            type = activeTool,
                                            x = minX,
                                            y = minY,
                                            width = w,
                                            height = h,
                                            text = if (activeTool == AnnotationType.STAMP) stampText else "",
                                            colorArgb = activeColorArgb,
                                            points = strokePoints.toList()
                                        )
                                    )
                                }
                                strokePoints.clear()
                            }
                        )
                    }
                }
        ) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "PDF Page ${pageIndex + 1}",
                contentScale = ContentScale.FillBounds,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                annotations.forEach { ann ->
                    val col = Color(ann.colorArgb)
                    when (ann.type) {
                        AnnotationType.HIGHLIGHT -> {
                            drawRect(
                                color = col.copy(alpha = 0.35f),
                                topLeft = Offset(ann.x * size.width, ann.y * size.height),
                                size = androidx.compose.ui.geometry.Size(ann.width * size.width, ann.height * size.height)
                            )
                        }
                        AnnotationType.UNDERLINE -> {
                            val y = (ann.y + ann.height) * size.height
                            drawLine(
                                color = col,
                                start = Offset(ann.x * size.width, y),
                                end = Offset((ann.x + ann.width) * size.width, y),
                                strokeWidth = 4f
                            )
                        }
                        AnnotationType.RECTANGLE -> {
                            drawRect(
                                color = col,
                                topLeft = Offset(ann.x * size.width, ann.y * size.height),
                                size = androidx.compose.ui.geometry.Size(ann.width * size.width, ann.height * size.height),
                                style = Stroke(width = 4f)
                            )
                        }
                        AnnotationType.FREEHAND, AnnotationType.SIGNATURE -> {
                            if (ann.points.size >= 2) {
                                val path = Path().apply {
                                    moveTo(ann.points.first().x * size.width, ann.points.first().y * size.height)
                                    ann.points.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) }
                                }
                                drawPath(path, color = col, style = Stroke(width = ann.strokeWidth))
                            }
                        }
                        else -> {}
                    }
                }
                if (strokePoints.size >= 2) {
                    val path = Path().apply {
                        moveTo(strokePoints.first().x * size.width, strokePoints.first().y * size.height)
                        strokePoints.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) }
                    }
                    drawPath(path, color = Color(activeColorArgb), style = Stroke(width = 4f))
                }
            }
        }
    }
}
