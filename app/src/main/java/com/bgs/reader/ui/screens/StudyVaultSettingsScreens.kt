package com.bgs.reader.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bgs.reader.BuildConfig
import com.bgs.reader.data.model.AppThemeMode
import com.bgs.reader.data.model.BookmarkEntry
import com.bgs.reader.data.model.ColorThemePreset
import com.bgs.reader.data.model.HighlightCategory
import com.bgs.reader.data.model.ReaderColorFilter
import com.bgs.reader.data.model.StudyNoteEntry
import com.bgs.reader.data.preferences.UserSettings
import com.bgs.reader.engine.PdfEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyScreen(
    bookmarks: List<BookmarkEntry>,
    notes: List<StudyNoteEntry>,
    onRemoveBookmark: (String) -> Unit,
    onRemoveNote: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedCategory by remember { mutableStateOf<HighlightCategory?>(null) }

    // Study Timer (default 25 min Pomodoro)
    var timerSeconds by remember { mutableIntStateOf(25 * 60) }
    var timerRunning by remember { mutableStateOf(false) }

    LaunchedEffect(timerRunning) {
        while (timerRunning && timerSeconds > 0) {
            delay(1000L)
            timerSeconds--
        }
        if (timerSeconds == 0) timerRunning = false
    }

    val exportNotesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val md = buildString {
                    append("# BGS Reader — Study Revision Sheet\n\n")
                    append("## Bookmarks\n")
                    bookmarks.forEach { append("- **${it.fileName}** (Page ${it.pageIndex + 1}): ${it.label}\n") }
                    append("\n## Study Notes\n")
                    notes.forEach { append("- **[${it.category.label}] ${it.fileName}** (Page ${it.pageIndex + 1}): ${it.content}\n") }
                }
                context.contentResolver.openOutputStream(uri)?.use { it.write(md.toByteArray()) }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Study & Productivity Hub") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { exportNotesLauncher.launch("BGS_Revision_Notes.md") }) {
                        Icon(Icons.Default.Download, contentDescription = "Export Notes")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Focus Study Timer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        val mins = timerSeconds / 60
                        val secs = timerSeconds % 60
                        Text(
                            "%02d:%02d".format(mins, secs),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { timerRunning = !timerRunning }) {
                                Icon(if (timerRunning) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                                Text(if (timerRunning) "Pause" else "Start")
                            }
                            OutlinedButton(onClick = { timerRunning = false; timerSeconds = 25 * 60 }) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Text("25m")
                            }
                        }
                    }
                }
            }

            item {
                Text("Study Notes (${notes.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("All") }
                        )
                    }
                    items(HighlightCategory.entries) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
            }

            val visibleNotes = notes.filter { selectedCategory == null || it.category == selectedCategory }
            items(visibleNotes, key = { it.id }) { note ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${note.category.label} • ${note.fileName} (P.${note.pageIndex + 1})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(note.content, style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(onClick = { onRemoveNote(note.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Note")
                        }
                    }
                }
            }

            item {
                Text("Bookmarks (${bookmarks.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(bookmarks, key = { it.id }) { bm ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bm.fileName, fontWeight = FontWeight.SemiBold)
                            Text("Page ${bm.pageIndex + 1} • ${bm.label}", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { onRemoveBookmark(bm.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove Bookmark")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    settings: UserSettings,
    onOpenPdf: (Uri) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val vaultDir = remember { File(context.filesDir, "secure_vault").apply { mkdirs() } }
    var vaultFiles by remember { mutableStateOf(vaultDir.listFiles()?.toList().orEmpty()) }
    var unlocked by remember { mutableStateOf(settings.pinCode.isBlank()) }
    var pinAttempt by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = PdfEngine.getFileName(context, uri)
            val dst = File(vaultDir, name)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dst).use { output -> input.copyTo(output) }
            }
            vaultFiles = vaultDir.listFiles()?.toList().orEmpty()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Private Document Vault") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (unlocked) {
                        IconButton(onClick = { importLauncher.launch(arrayOf("application/pdf")) }) {
                            Icon(Icons.Default.Add, contentDescription = "Add to Vault")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            if (!unlocked) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(48.dp))
                    Text("Enter Vault PIN", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = pinAttempt,
                        onValueChange = { pinAttempt = it; pinError = false },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        isError = pinError,
                        label = { Text("PIN") }
                    )
                    Button(onClick = {
                        if (pinAttempt == settings.pinCode) unlocked = true else pinError = true
                    }) {
                        Text("Unlock Vault")
                    }
                }
            } else if (vaultFiles.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Vault is empty", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = { importLauncher.launch(arrayOf("application/pdf")) }) {
                        Text("Import Sensitive PDF")
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(vaultFiles, key = { it.absolutePath }) { f ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPdf(Uri.fromFile(f)) }
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(f.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                IconButton(onClick = {
                                    f.delete()
                                    vaultFiles = vaultDir.listFiles()?.toList().orEmpty()
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Secure Delete")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onClearRecent: () -> Unit,
    onClearCache: () -> Unit,
    onResetAll: () -> Unit,
    onBack: () -> Unit
) {
    var pinInput by remember(settings.pinCode) { mutableStateOf(settings.pinCode) }
    var statusMsg by remember { mutableStateOf("") }
    val customPalette = remember {
        listOf(0xFF2563EB, 0xFF059669, 0xFF7C3AED, 0xFFE11D48, 0xFFD97706, 0xFF0891B2)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings & Personalisation") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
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
            if (statusMsg.isNotBlank()) {
                Text(statusMsg, color = MaterialTheme.colorScheme.primary)
            }

            Text("Theme Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AppThemeMode.entries) { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                        label = { Text(mode.label) }
                    )
                }
            }

            Text("Color Theme Preset", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ColorThemePreset.entries) { preset ->
                    FilterChip(
                        selected = settings.colorPreset == preset,
                        onClick = { onUpdateSettings { it.copy(colorPreset = preset) } },
                        label = { Text(preset.label) }
                    )
                }
            }

            if (settings.colorPreset == ColorThemePreset.CUSTOM) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    customPalette.forEach { argb ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (settings.customAccentArgb == argb) 3.dp else 1.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape
                                )
                                .clickable { onUpdateSettings { it.copy(customAccentArgb = argb) } }
                        )
                    }
                }
            }

            Text("Default PDF Invert / Color Filter", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReaderColorFilter.entries) { filter ->
                    FilterChip(
                        selected = settings.readerColorFilter == filter,
                        onClick = { onUpdateSettings { it.copy(readerColorFilter = filter) } },
                        label = { Text(filter.label) }
                    )
                }
            }

            Text("TTS Speed: ${"%.2f".format(settings.ttsSpeed)}x")
            Slider(
                value = settings.ttsSpeed,
                onValueChange = { v -> onUpdateSettings { it.copy(ttsSpeed = v) } },
                valueRange = 0.5f..2.0f
            )

            SwitchRow("Keep screen awake while reading", settings.keepScreenAwake) { v ->
                onUpdateSettings { it.copy(keepScreenAwake = v) }
            }
            SwitchRow("Low-RAM mode (4 GB RAM optimization)", settings.lowRamMode) { v ->
                onUpdateSettings { it.copy(lowRamMode = v) }
            }
            SwitchRow("High-contrast UI", settings.highContrastUi) { v ->
                onUpdateSettings { it.copy(highContrastUi = v) }
            }
            SwitchRow("Reduced motion", settings.reducedMotion) { v ->
                onUpdateSettings { it.copy(reducedMotion = v) }
            }

            Text("Security & App Lock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            SwitchRow("Enable App Lock", settings.appLockEnabled) { v ->
                onUpdateSettings { it.copy(appLockEnabled = v) }
            }
            OutlinedTextField(
                value = pinInput,
                onValueChange = { pinInput = it },
                label = { Text("Vault & App PIN") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(onClick = {
                onUpdateSettings { it.copy(pinCode = pinInput) }
                statusMsg = "PIN updated"
            }) { Text("Save PIN") }

            Text("Storage & Maintenance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onClearCache(); statusMsg = "Cache cleared" }, modifier = Modifier.weight(1f)) {
                    Text("Clear Cache")
                }
                OutlinedButton(onClick = { onClearRecent(); statusMsg = "History cleared" }, modifier = Modifier.weight(1f)) {
                    Text("Clear History")
                }
            }
            OutlinedButton(onClick = { onResetAll(); statusMsg = "Settings reset" }, modifier = Modifier.fillMaxWidth()) {
                Text("Reset All Settings")
            }

            Text(
                "BGS Reader v${BuildConfig.VERSION_NAME} • Offline PDF Suite",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
