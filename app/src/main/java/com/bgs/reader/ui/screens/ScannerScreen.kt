package com.bgs.reader.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.bgs.reader.data.model.ScanFilter
import com.bgs.reader.data.model.ScanPageItem
import com.bgs.reader.engine.OcrEngine
import com.bgs.reader.engine.PdfEngine
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
    }

    val scanPages = remember { mutableStateListOf<ScanPageItem>() }
    var selectedFilter by remember { mutableStateOf(ScanFilter.SHADOW_CLEANUP) }
    var autoCropEnabled by remember { mutableStateOf(true) }
    var extractedOcrText by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            val tempDir = File(context.cacheDir, "bgs_scans").apply { mkdirs() }
            val dst = File(tempDir, "scan_${UUID.randomUUID()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dst).use { output -> input.copyTo(output) }
            }
            scanPages.add(ScanPageItem(UUID.randomUUID().toString(), dst.absolutePath, selectedFilter))
        }
    }

    var pendingPdf by remember { mutableStateOf<File?>(null) }
    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { outUri: Uri? ->
        val src = pendingPdf ?: return@rememberLauncherForActivityResult
        if (outUri != null) {
            scope.launch {
                context.contentResolver.openOutputStream(outUri)?.use { os ->
                    src.inputStream().use { it.copyTo(os) }
                }
                status = "Saved searchable scanned PDF!"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Document Scanner & Offline OCR") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { galleryPicker.launch(arrayOf("image/*")) }) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = "Import from Gallery")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hasCameraPerm) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                            cameraProviderFuture.addListener({
                                val provider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val capture = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                    .build()
                                imageCapture = capture
                                runCatching {
                                    provider.unbindAll()
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        capture
                                    )
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        }
                    )

                    // Centered middle camera shutter button
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.92f))
                            .border(4.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            .clickable {
                                val cap = imageCapture ?: return@clickable
                                val dir = File(context.cacheDir, "bgs_scans").apply { mkdirs() }
                                val outFile = File(dir, "cam_${System.currentTimeMillis()}.jpg")
                                val opts = ImageCapture.OutputFileOptions.Builder(outFile).build()
                                cap.takePicture(
                                    opts,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            scope.launch {
                                                if (autoCropEnabled) {
                                                    val croppedFile = File(dir, "crop_${System.currentTimeMillis()}.jpg")
                                                    OcrEngine.applyScanFilter(outFile, croppedFile, ScanFilter.ORIGINAL, 0, autoCrop = true)
                                                    scanPages.add(ScanPageItem(UUID.randomUUID().toString(), croppedFile.absolutePath, selectedFilter))
                                                    status = "Captured & auto-cropped page ${scanPages.size}"
                                                } else {
                                                    scanPages.add(ScanPageItem(UUID.randomUUID().toString(), outFile.absolutePath, selectedFilter))
                                                    status = "Captured page ${scanPages.size}"
                                                }
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            status = "Capture error: ${exception.message}"
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.CameraAlt,
                            contentDescription = "Scan Document",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            } else {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Camera permission is needed to scan pages directly.")
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) {
                                Text("Grant Camera Permission")
                            }
                            OutlinedButton(onClick = { galleryPicker.launch(arrayOf("image/*")) }) {
                                Text("Import Images")
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Crop, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Auto-Crop Document", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
                Switch(checked = autoCropEnabled, onCheckedChange = { autoCropEnabled = it })
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(ScanFilter.entries) { _, filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) }
                    )
                }
            }

            if (scanPages.isNotEmpty()) {
                Text("Scanned Queue (${scanPages.size} pages)", fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(scanPages) { idx, item ->
                        Card {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Page ${idx + 1} (${item.rotationDeg}°)")
                                IconButton(onClick = {
                                    scanPages[idx] = item.copy(rotationDeg = (item.rotationDeg + 90) % 360)
                                }) {
                                    Icon(Icons.Default.RotateRight, contentDescription = "Rotate")
                                }
                                IconButton(onClick = { scanPages.removeAt(idx) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete")
                                }
                            }
                        }
                    }
                }
            }

            if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.primary)

            Button(
                onClick = {
                    scope.launch {
                        isBusy = true
                        status = "Applying filters, auto-crop & offline OCR..."
                        val processed = mutableListOf<Pair<File, String>>()
                        val allText = StringBuilder()
                        scanPages.forEachIndexed { idx, page ->
                            val src = File(page.filePath)
                            val filtered = File(context.cacheDir, "bgs_scans/proc_${idx}_${System.currentTimeMillis()}.jpg")
                            OcrEngine.applyScanFilter(src, filtered, selectedFilter, page.rotationDeg, autoCrop = autoCropEnabled)
                            val text = runCatching { OcrEngine.recognizeTextFromFile(filtered) }.getOrDefault("")
                            processed.add(filtered to text)
                            if (text.isNotBlank()) {
                                allText.append("--- Page ${idx + 1} ---\n").append(text).append("\n\n")
                            }
                        }
                        extractedOcrText = allText.toString()
                        val pdfOut = File(context.cacheDir, "bgs_temp/scanned_${System.currentTimeMillis()}.pdf")
                        pdfOut.parentFile?.mkdirs()
                        PdfEngine.createSearchablePdfFromScans(processed, pdfOut)
                        pendingPdf = pdfOut
                        isBusy = false
                        savePdfLauncher.launch("BGS_Scanned_OCR.pdf")
                    }
                },
                enabled = scanPages.isNotEmpty() && !isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(Modifier.padding(4.dp))
                Text("Export Searchable PDF")
            }

            if (extractedOcrText.isNotBlank()) {
                Card(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("OCR Extracted Text", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(extractedOcrText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
