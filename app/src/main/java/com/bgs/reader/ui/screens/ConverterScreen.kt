package com.bgs.reader.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bgs.reader.engine.PdfEngine
import com.bgs.reader.engine.PdfPrintAdapter
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConverterScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var status by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var pendingTempFile by remember { mutableStateOf<File?>(null) }
    var textToPdfInput by remember { mutableStateOf("") }
    var htmlOrUrlInput by remember { mutableStateOf("") }
    var selectedImageFormat by remember { mutableStateOf(Bitmap.CompressFormat.PNG) }
    var fromPdfAction by remember { mutableStateOf("") }

    val saveResultPdf = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { outUri: Uri? ->
        val temp = pendingTempFile ?: return@rememberLauncherForActivityResult
        if (outUri != null) {
            scope.launch {
                context.contentResolver.openOutputStream(outUri)?.use { os ->
                    temp.inputStream().use { it.copyTo(os) }
                }
                status = "Saved converted PDF!"
            }
        }
    }

    val saveResultTxt = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { outUri: Uri? ->
        val temp = pendingTempFile ?: return@rememberLauncherForActivityResult
        if (outUri != null) {
            scope.launch {
                context.contentResolver.openOutputStream(outUri)?.use { os ->
                    temp.inputStream().use { it.copyTo(os) }
                }
                status = "Exported TXT file!"
            }
        }
    }

    val saveResultHtml = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { outUri: Uri? ->
        val temp = pendingTempFile ?: return@rememberLauncherForActivityResult
        if (outUri != null) {
            scope.launch {
                context.contentResolver.openOutputStream(outUri)?.use { os ->
                    temp.inputStream().use { it.copyTo(os) }
                }
                status = "Exported HTML file!"
            }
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
                    val out = File(context.cacheDir, "bgs_temp/conv_img_${System.currentTimeMillis()}.pdf")
                    out.parentFile?.mkdirs()
                    PdfEngine.imagesToPdf(context, uris, out)
                    pendingTempFile = out
                }.onSuccess {
                    status = "Ready! Choose save location."
                    saveResultPdf.launch("BGS_Images.pdf")
                }.onFailure { status = "Conversion failed: ${it.message}" }
                isBusy = false
            }
        }
    }

    val txtFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                status = "Converting TXT file to PDF..."
                runCatching {
                    val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                    val out = File(context.cacheDir, "bgs_temp/conv_txt_${System.currentTimeMillis()}.pdf")
                    out.parentFile?.mkdirs()
                    PdfEngine.textToPdf(content, out)
                    pendingTempFile = out
                }.onSuccess {
                    status = "Ready! Choose save location."
                    saveResultPdf.launch("BGS_TextFile.pdf")
                }.onFailure { status = "Conversion failed: ${it.message}" }
                isBusy = false
            }
        }
    }

    val fromPdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                runCatching {
                    val src = PdfEngine.copyUriToTempFile(context, uri, "conv_src")
                    when (fromPdfAction) {
                        "images" -> {
                            val dir = File(context.getExternalFilesDir(null), "BGS_Converted_${System.currentTimeMillis()}")
                            val imgs = PdfEngine.pdfToImages(src, dir, "page", selectedImageFormat)
                            status = "Exported ${imgs.size} image(s) to ${dir.name}"
                        }
                        "txt" -> {
                            val txt = PdfEngine.extractTextAll(src)
                            val out = File(context.cacheDir, "bgs_temp/conv_${System.currentTimeMillis()}.txt")
                            out.parentFile?.mkdirs()
                            out.writeText(txt)
                            pendingTempFile = out
                            saveResultTxt.launch("BGS_Extracted.txt")
                        }
                        "html" -> {
                            val out = File(context.cacheDir, "bgs_temp/conv_${System.currentTimeMillis()}.html")
                            out.parentFile?.mkdirs()
                            PdfEngine.pdfToHtml(src, out)
                            pendingTempFile = out
                            saveResultHtml.launch("BGS_Converted.html")
                        }
                    }
                }.onFailure { status = "Conversion failed: ${it.message}" }
                isBusy = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PDF Converter") },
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

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Convert to PDF", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { imagesToPdfPicker.launch(arrayOf("image/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("JPG/PNG/WebP → PDF")
                        }
                        OutlinedButton(
                            onClick = { txtFilePicker.launch(arrayOf("text/plain")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("TXT File → PDF")
                        }
                    }
                    OutlinedTextField(
                        value = textToPdfInput,
                        onValueChange = { textToPdfInput = it },
                        label = { Text("Paste or type text to convert to PDF") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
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
                        Text("Text → PDF")
                    }

                    OutlinedTextField(
                        value = htmlOrUrlInput,
                        onValueChange = { htmlOrUrlInput = it },
                        label = { Text("Webpage URL or HTML snippet → Print/Save PDF") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedButton(
                        onClick = {
                            val raw = htmlOrUrlInput.trim()
                            if (raw.isNotEmpty()) {
                                val webView = WebView(context)
                                webView.webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        val pm = context.getSystemService(android.content.Context.PRINT_SERVICE) as? android.print.PrintManager
                                        val adapter = webView.createPrintDocumentAdapter("BGS_Webpage")
                                        pm?.print("BGS Webpage to PDF", adapter, android.print.PrintAttributes.Builder().build())
                                    }
                                }
                                if (raw.startsWith("http://") || raw.startsWith("https://")) {
                                    webView.loadUrl(raw)
                                } else {
                                    webView.loadDataWithBaseURL(null, raw, "text/html", "UTF-8", null)
                                }
                                status = "Opening Android Print / Save as PDF dialog..."
                            }
                        },
                        enabled = htmlOrUrlInput.isNotBlank()
                    ) {
                        Text("HTML / Webpage → PDF")
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Convert from PDF", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Image Export Format", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            Bitmap.CompressFormat.PNG to "PNG",
                            Bitmap.CompressFormat.JPEG to "JPG",
                            Bitmap.CompressFormat.WEBP_LOSSY to "WebP"
                        ).forEach { (fmt, label) ->
                            FilterChip(
                                selected = selectedImageFormat == fmt,
                                onClick = { selectedImageFormat = fmt },
                                label = { Text(label) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { fromPdfAction = "images"; fromPdfPicker.launch(arrayOf("application/pdf")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("PDF → Images")
                        }
                        OutlinedButton(
                            onClick = { fromPdfAction = "txt"; fromPdfPicker.launch(arrayOf("application/pdf")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("PDF → TXT")
                        }
                    }
                    OutlinedButton(
                        onClick = { fromPdfAction = "html"; fromPdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("PDF → HTML")
                    }
                }
            }
        }
    }
}
