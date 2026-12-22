package com.bgs.reader.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Print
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bgs.reader.data.model.NupArrangement
import com.bgs.reader.data.model.NupConfig
import com.bgs.reader.data.model.PaperSize
import com.bgs.reader.engine.PdfEngine
import com.bgs.reader.engine.PdfPrintAdapter
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceFile by remember { mutableStateOf<File?>(null) }
    var sourceName by remember { mutableStateOf("No PDF selected") }
    var config by remember { mutableStateOf(NupConfig()) }
    var isProcessing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var generatedNupFile by remember { mutableStateOf<File?>(null) }

    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                sourceName = PdfEngine.getFileName(context, uri)
                sourceFile = PdfEngine.copyUriToTempFile(context, uri, "nup_src")
                statusMessage = "Loaded $sourceName"
            }
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { outUri: Uri? ->
        val src = sourceFile ?: return@rememberLauncherForActivityResult
        if (outUri != null) {
            scope.launch {
                isProcessing = true
                statusMessage = "Generating N-up PDF..."
                runCatching {
                    val tempOut = File(context.cacheDir, "bgs_temp/nup_out_${System.currentTimeMillis()}.pdf")
                    tempOut.parentFile?.mkdirs()
                    PdfEngine.createNupPdf(src, tempOut, config)
                    context.contentResolver.openOutputStream(outUri)?.use { os ->
                        tempOut.inputStream().use { it.copyTo(os) }
                    }
                    generatedNupFile = tempOut
                }.onSuccess {
                    statusMessage = "Saved N-up PDF successfully!"
                }.onFailure {
                    statusMessage = "Error: ${it.message}"
                }
                isProcessing = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Multiple Pages per Sheet (N-up)") },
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
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Source PDF", style = MaterialTheme.typography.labelMedium)
                        Text(sourceName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = { pickPdf.launch(arrayOf("application/pdf")) }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(Modifier.padding(4.dp))
                        Text("Select")
                    }
                }
            }

            // Live Schematic Sheet Preview
            val previewRatio = if (config.landscapeSheet) 1.414f else 0.707f
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Sheet Layout Preview (${config.paperSize.label})", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(8.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .aspectRatio(previewRatio)
                    ) {
                        drawRect(Color.White)
                        drawRect(Color.Gray, style = Stroke(width = 2f))
                        val (cols, rows) = when (config.pagesPerSheet) {
                            2 -> if (config.landscapeSheet) 2 to 1 else 1 to 2
                            4 -> 2 to 2
                            6 -> if (config.landscapeSheet) 3 to 2 else 2 to 3
                            8 -> if (config.landscapeSheet) 4 to 2 else 2 to 4
                            9 -> 3 to 3
                            16 -> 4 to 4
                            else -> config.customCols.coerceAtLeast(1) to config.customRows.coerceAtLeast(1)
                        }
                        val margin = config.marginPt.coerceIn(4f, 40f)
                        val gap = config.spacingPt.coerceIn(2f, 24f)
                        val cellW = (size.width - 2 * margin - (cols - 1) * gap) / cols
                        val cellH = (size.height - 2 * margin - (rows - 1) * gap) / rows
                        for (r in 0 until rows) {
                            for (c in 0 until cols) {
                                val x = margin + c * (cellW + gap)
                                val y = margin + r * (cellH + gap)
                                drawRect(
                                    color = Color(0xFFE2E8F0),
                                    topLeft = Offset(x, y),
                                    size = Size(cellW.coerceAtLeast(2f), cellH.coerceAtLeast(2f))
                                )
                                if (config.drawBorders) {
                                    drawRect(
                                        color = Color(0xFF475569),
                                        topLeft = Offset(x, y),
                                        size = Size(cellW.coerceAtLeast(2f), cellH.coerceAtLeast(2f)),
                                        style = Stroke(width = 1.5f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text("Pages Per Sheet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(2, 4, 6, 8, 9, 16).forEach { count ->
                    FilterChip(
                        selected = config.pagesPerSheet == count,
                        onClick = { config = config.copy(pagesPerSheet = count) },
                        label = { Text("$count") }
                    )
                }
            }

            Text("Paper Size & Orientation", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PaperSize.entries.forEach { size ->
                    FilterChip(
                        selected = config.paperSize == size,
                        onClick = { config = config.copy(paperSize = size) },
                        label = { Text(size.label) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !config.landscapeSheet,
                    onClick = { config = config.copy(landscapeSheet = false) },
                    label = { Text("Portrait") }
                )
                FilterChip(
                    selected = config.landscapeSheet,
                    onClick = { config = config.copy(landscapeSheet = true) },
                    label = { Text("Landscape") }
                )
                FilterChip(
                    selected = config.arrangement == NupArrangement.HORIZONTAL,
                    onClick = {
                        config = config.copy(
                            arrangement = if (config.arrangement == NupArrangement.HORIZONTAL)
                                NupArrangement.VERTICAL else NupArrangement.HORIZONTAL
                        )
                    },
                    label = { Text(config.arrangement.label) }
                )
            }

            OutlinedTextField(
                value = config.pageRange,
                onValueChange = { config = config.copy(pageRange = it) },
                label = { Text("Page range (blank = all, e.g. 1-4, 7, 10-12)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Text("Margin: ${config.marginPt.toInt()} pt")
            Slider(value = config.marginPt, onValueChange = { config = config.copy(marginPt = it) }, valueRange = 0f..50f)

            Text("Spacing: ${config.spacingPt.toInt()} pt")
            Slider(value = config.spacingPt, onValueChange = { config = config.copy(spacingPt = it) }, valueRange = 0f..36f)

            SwitchRow("Draw borders around pages", config.drawBorders) { config = config.copy(drawBorders = it) }
            SwitchRow("Add sheet page numbers", config.addPageNumbers) { config = config.copy(addPageNumbers = it) }
            SwitchRow("Left-to-Right page order", config.leftToRight) { config = config.copy(leftToRight = it) }
            SwitchRow("Preserve original proportions", config.preserveProportions) { config = config.copy(preserveProportions = it) }

            if (isProcessing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (statusMessage.isNotBlank()) {
                Text(statusMessage, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { savePdfLauncher.launch("BGS_Nup_${config.pagesPerSheet}up.pdf") },
                    enabled = sourceFile != null && !isProcessing,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text("Save PDF")
                }
                OutlinedButton(
                    onClick = {
                        val src = sourceFile ?: return@OutlinedButton
                        scope.launch {
                            isProcessing = true
                            val out = generatedNupFile ?: File(context.cacheDir, "bgs_temp/nup_print.pdf").also { f ->
                                f.parentFile?.mkdirs()
                                PdfEngine.createNupPdf(src, f, config)
                                generatedNupFile = f
                            }
                            isProcessing = false
                            PdfPrintAdapter.printPdf(context, out, "BGS Reader N-up")
                        }
                    },
                    enabled = sourceFile != null && !isProcessing,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text("Print")
                }
            }
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
