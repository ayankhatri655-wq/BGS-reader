package com.bgs.reader.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bgs.reader.engine.PdfEngine
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var status by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var pendingTempFile by remember { mutableStateOf<File?>(null) }

    var passwordInput by remember { mutableStateOf("") }
    var watermarkInput by remember { mutableStateOf("CONFIDENTIAL") }
    var batesPrefix by remember { mutableStateOf("BGS-") }
    var pageRangeInput by remember { mutableStateOf("1-2") }
    var textToPdfInput by remember { mutableStateOf("") }
    var compressQuality by remember { mutableFloatStateOf(70f) }

    val saveResultPdf = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { outUri: Uri? ->
        val temp = pendingTempFile ?: return@rememberLauncherForActivityResult
        if (outUri != null) {
            scope.launch {
                context.contentResolver.openOutputStream(outUri)?.use { os ->
                    temp.inputStream().use { it.copyTo(os) }
                }
                status = "Saved output PDF!"
            }
        }
    }

    val mergePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.size >= 2) {
            scope.launch {
                isBusy = true
                status = "Merging ${uris.size} PDFs..."
                runCatching {
                    val files = uris.mapIndexed { idx, u -> PdfEngine.copyUriToTempFile(context, u, "merge_$idx") }
                    val out = File(context.cacheDir, "bgs_temp/merged_${System.currentTimeMillis()}.pdf")
                    PdfEngine.mergePdfs(files, out)
                    pendingTempFile = out
                }.onSuccess {
                    status = "Merged! Choose where to save."
                    saveResultPdf.launch("BGS_Merged.pdf")
                }.onFailure { status = "Merge failed: ${it.message}" }
                isBusy = false
            }
        } else if (uris.isNotEmpty()) {
            status = "Select at least 2 PDFs to merge."
        }
    }

    val imagesToPdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isBusy = true
                status = "Converting ${uris.size} image(s) to PDF..."
                runCatching {
                    val out = File(context.cacheDir, "bgs_temp/img2pdf_${System.currentTimeMillis()}.pdf")
                    out.parentFile?.mkdirs()
                    PdfEngine.imagesToPdf(context, uris, out)
                    pendingTempFile = out
                }.onSuccess {
                    status = "Converted! Save your PDF."
                    saveResultPdf.launch("BGS_Images.pdf")
                }.onFailure { status = "Failed: ${it.message}" }
                isBusy = false
            }
        }
    }

    var activeSingleOp by remember { mutableStateOf("") }
    val singlePdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                runCatching {
                    val src = PdfEngine.copyUriToTempFile(context, uri, "tool_src")
                    val out = File(context.cacheDir, "bgs_temp/tool_out_${System.currentTimeMillis()}.pdf")
                    when (activeSingleOp) {
                        "extract" -> {
                            val total = PdfEngine.getPageCount(src)
                            val indices = PdfEngine.parsePageRange(pageRangeInput, total)
                            PdfEngine.extractOrReorderPages(src, out, indices)
                            pendingTempFile = out
                            saveResultPdf.launch("BGS_Extracted.pdf")
                        }
                        "split" -> {
                            val dir = File(context.getExternalFilesDir(null), "BGS_Splits")
                            val parts = PdfEngine.splitPdf(src, dir, "split_${System.currentTimeMillis()}", 1)
                            status = "Split into ${parts.size} files in ${dir.absolutePath}"
                        }
                        "encrypt" -> {
                            PdfEngine.encryptPdf(src, out, passwordInput.ifBlank { "1234" })
                            pendingTempFile = out
                            saveResultPdf.launch("BGS_Protected.pdf")
                        }
                        "decrypt" -> {
                            PdfEngine.decryptPdf(src, out, passwordInput)
                            pendingTempFile = out
                            saveResultPdf.launch("BGS_Unlocked.pdf")
                        }
                        "watermark" -> {
                            PdfEngine.addWatermarkAndBates(
                                src, out,
                                watermarkText = watermarkInput,
                                headerText = "BGS Reader",
                                footerText = null,
                                addPageNumbers = true,
                                batesPrefix = batesPrefix.ifBlank { null }
                            )
                            pendingTempFile = out
                            saveResultPdf.launch("BGS_Stamped.pdf")
                        }
                        "compress" -> {
                            PdfEngine.compressPdf(src, out, compressQuality.toInt())
                            pendingTempFile = out
                            saveResultPdf.launch("BGS_Compressed.pdf")
                        }
                        "strip_meta" -> {
                            PdfEngine.updateMetadata(src, out, "", "", "", "", removeAll = true)
                            pendingTempFile = out
                            saveResultPdf.launch("BGS_CleanMeta.pdf")
                        }
                        "pdf_to_img" -> {
                            val dir = File(context.getExternalFilesDir(null), "BGS_Images_${System.currentTimeMillis()}")
                            val imgs = PdfEngine.pdfToImages(src, dir, "page", Bitmap.CompressFormat.PNG)
                            status = "Exported ${imgs.size} PNGs to ${dir.name}"
                        }
                        "pdf_to_html" -> {
                            val htmlOut = File(context.getExternalFilesDir(null), "BGS_Export_${System.currentTimeMillis()}.html")
                            PdfEngine.pdfToHtml(src, htmlOut)
                            status = "Exported HTML to ${htmlOut.name}"
                        }
                    }
                }.onFailure { status = "Operation failed: ${it.message}" }
                isBusy = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PDF Organiser, Security & Converter") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (status.isNotBlank()) {
                Text(status, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
            }

            ToolSection("Organise PDFs") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { mergePicker.launch(arrayOf("application/pdf")) }, modifier = Modifier.weight(1f)) {
                        Text("Merge PDFs")
                    }
                    OutlinedButton(
                        onClick = { activeSingleOp = "split"; singlePdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Split All Pages")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pageRangeInput,
                    onValueChange = { pageRangeInput = it },
                    label = { Text("Pages to extract (e.g. 1-3, 5)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = { activeSingleOp = "extract"; singlePdfPicker.launch(arrayOf("application/pdf")) }) {
                    Text("Extract Selected Pages")
                }
            }

            ToolSection("Security, Watermark & Bates") {
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text("PDF Password (for Encrypt / Unlock)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { activeSingleOp = "encrypt"; singlePdfPicker.launch(arrayOf("application/pdf")) }, modifier = Modifier.weight(1f)) {
                        Text("Encrypt PDF")
                    }
                    OutlinedButton(onClick = { activeSingleOp = "decrypt"; singlePdfPicker.launch(arrayOf("application/pdf")) }, modifier = Modifier.weight(1f)) {
                        Text("Remove Lock")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = watermarkInput,
                    onValueChange = { watermarkInput = it },
                    label = { Text("Watermark Text") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = batesPrefix,
                    onValueChange = { batesPrefix = it },
                    label = { Text("Bates Prefix (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { activeSingleOp = "watermark"; singlePdfPicker.launch(arrayOf("application/pdf")) }, modifier = Modifier.weight(1f)) {
                        Text("Watermark + Bates")
                    }
                    OutlinedButton(onClick = { activeSingleOp = "strip_meta"; singlePdfPicker.launch(arrayOf("application/pdf")) }, modifier = Modifier.weight(1f)) {
                        Text("Strip Metadata")
                    }
                }
            }

            ToolSection("Compress & Convert") {
                Text("Compression Quality: ${compressQuality.toInt()}%")
                Slider(value = compressQuality, onValueChange = { compressQuality = it }, valueRange = 25f..95f)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { activeSingleOp = "compress"; singlePdfPicker.launch(arrayOf("application/pdf")) }, modifier = Modifier.weight(1f)) {
                        Text("Compress PDF")
                    }
                    OutlinedButton(onClick = { imagesToPdfPicker.launch(arrayOf("image/*")) }, modifier = Modifier.weight(1f)) {
                        Text("Images → PDF")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { activeSingleOp = "pdf_to_img"; singlePdfPicker.launch(arrayOf("application/pdf")) }, modifier = Modifier.weight(1f)) {
                        Text("PDF → PNGs")
                    }
                    OutlinedButton(onClick = { activeSingleOp = "pdf_to_html"; singlePdfPicker.launch(arrayOf("application/pdf")) }, modifier = Modifier.weight(1f)) {
                        Text("PDF → HTML")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = textToPdfInput,
                    onValueChange = { textToPdfInput = it },
                    label = { Text("Quick Text to PDF") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        scope.launch {
                            val out = File(context.cacheDir, "bgs_temp/text_${System.currentTimeMillis()}.pdf")
                            out.parentFile?.mkdirs()
                            PdfEngine.textToPdf(textToPdfInput, out)
                            pendingTempFile = out
                            saveResultPdf.launch("BGS_Text.pdf")
                        }
                    },
                    enabled = textToPdfInput.isNotBlank()
                ) {
                    Text("Convert Text → PDF")
                }
            }
        }
    }
}

@Composable
private fun ToolSection(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}
