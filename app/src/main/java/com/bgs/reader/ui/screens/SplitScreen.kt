package com.bgs.reader.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bgs.reader.data.preferences.UserSettings
import com.bgs.reader.engine.PdfBitmapCache
import com.bgs.reader.engine.PdfEngine
import com.bgs.reader.ui.theme.readerPageColorFilter
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitScreen(
    settings: UserSettings,
    bitmapCache: PdfBitmapCache,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var leftFile by remember { mutableStateOf<File?>(null) }
    var leftName by remember { mutableStateOf("Left PDF") }
    var leftPages by remember { mutableIntStateOf(0) }
    var leftIdx by remember { mutableIntStateOf(0) }

    var rightFile by remember { mutableStateOf<File?>(null) }
    var rightName by remember { mutableStateOf("Right PDF") }
    var rightPages by remember { mutableIntStateOf(0) }
    var rightIdx by remember { mutableIntStateOf(0) }

    val pickLeft = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                leftName = PdfEngine.getFileName(context, uri)
                val f = PdfEngine.copyUriToTempFile(context, uri, "split_l")
                leftPages = PdfEngine.getPageCount(f)
                leftIdx = 0
                leftFile = f
            }
        }
    }

    val pickRight = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                rightName = PdfEngine.getFileName(context, uri)
                val f = PdfEngine.copyUriToTempFile(context, uri, "split_r")
                rightPages = PdfEngine.getPageCount(f)
                rightIdx = 0
                rightFile = f
            }
        }
    }

    val colorFilter = remember(settings.readerColorFilter) { readerPageColorFilter(settings.readerColorFilter) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Side-by-Side PDF Comparison") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                }
            )
        }
    ) { padding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            SplitPane(
                title = leftName,
                file = leftFile,
                pageIndex = leftIdx,
                pageCount = leftPages,
                cache = bitmapCache,
                colorFilter = colorFilter,
                onPick = { pickLeft.launch(arrayOf("application/pdf")) },
                onPrev = { if (leftIdx > 0) leftIdx-- },
                onNext = { if (leftIdx < leftPages - 1) leftIdx++ },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            VerticalDivider()
            SplitPane(
                title = rightName,
                file = rightFile,
                pageIndex = rightIdx,
                pageCount = rightPages,
                cache = bitmapCache,
                colorFilter = colorFilter,
                onPick = { pickRight.launch(arrayOf("application/pdf")) },
                onPrev = { if (rightIdx > 0) rightIdx-- },
                onNext = { if (rightIdx < rightPages - 1) rightIdx++ },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
    }
}

@Composable
private fun SplitPane(
    title: String,
    file: File?,
    pageIndex: Int,
    pageCount: Int,
    cache: PdfBitmapCache,
    colorFilter: androidx.compose.ui.graphics.ColorFilter?,
    onPick: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    var bmp by remember(file?.absolutePath, pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(file?.absolutePath, pageIndex) {
        if (file != null) {
            bmp = PdfEngine.renderPageBitmap(file, pageIndex, 640, cache)
        }
    }

    Column(modifier = modifier.padding(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = onPick) { Icon(Icons.Default.FolderOpen, contentDescription = "Open") }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.LightGray.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            val currentBmp = bmp
            if (file == null) {
                Button(onClick = onPick) { Text("Open PDF") }
            } else if (currentBmp != null) {
                Image(
                    bitmap = currentBmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize().aspectRatio(currentBmp.width.toFloat() / currentBmp.height.coerceAtLeast(1))
                )
            }
        }

        if (pageCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrev, enabled = pageIndex > 0) {
                    Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Prev")
                }
                Text("${pageIndex + 1}/$pageCount", style = MaterialTheme.typography.labelSmall)
                IconButton(onClick = onNext, enabled = pageIndex < pageCount - 1) {
                    Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next")
                }
            }
        }
    }
}
