package com.bgs.reader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.bgs.updater.AppUpdateManager
import com.bgs.updater.UpdateConfig
import com.bgs.reader.data.preferences.SettingsRepository
import com.bgs.reader.data.preferences.UserSettings
import com.bgs.reader.engine.PdfBitmapCache
import com.bgs.reader.ui.screens.ConverterScreen
import com.bgs.reader.ui.screens.HomeScreen
import com.bgs.reader.ui.screens.NotebookScreen
import com.bgs.reader.ui.screens.NupScreen
import com.bgs.reader.ui.screens.ReaderScreen
import com.bgs.reader.ui.screens.ScannerScreen
import com.bgs.reader.ui.screens.SettingsScreen
import com.bgs.reader.ui.screens.SplitScreen
import com.bgs.reader.ui.screens.StudyScreen
import com.bgs.reader.ui.screens.ToolsScreen
import com.bgs.reader.ui.screens.VaultScreen
import com.bgs.reader.ui.theme.BgsReaderTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var settingsRepo: SettingsRepository
    private lateinit var bitmapCache: PdfBitmapCache

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppUpdateManager.checkOnFreshLaunch(
            this,
            this,
            UpdateConfig("ayankhatri655-wq", "BGS-reader", "BGS Reader")
        )
        settingsRepo = SettingsRepository(applicationContext)
        bitmapCache = PdfBitmapCache(applicationContext)

        val incomingUri: Uri? = if (intent?.action == Intent.ACTION_VIEW) intent.data else null

        setContent {
            val settings by settingsRepo.settingsFlow.collectAsState(initial = UserSettings())
            val recentDocs by settingsRepo.recentDocsFlow.collectAsState(initial = emptyList())
            val bookmarks by settingsRepo.bookmarksFlow.collectAsState(initial = emptyList())
            val studyNotes by settingsRepo.studyNotesFlow.collectAsState(initial = emptyList())
            val scope = rememberCoroutineScope()

            var unlocked by remember(settings.appLockEnabled, settings.pinCode) {
                mutableStateOf(!settings.appLockEnabled || settings.pinCode.isBlank())
            }
            var pinAttempt by remember { mutableStateOf("") }
            var pinError by remember { mutableStateOf(false) }

            BgsReaderTheme(settings = settings) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (!unlocked) {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = "Locked", tint = MaterialTheme.colorScheme.primary)
                                Text("BGS Reader Locked", style = MaterialTheme.typography.titleLarge)
                                OutlinedTextField(
                                    value = pinAttempt,
                                    onValueChange = { pinAttempt = it; pinError = false },
                                    label = { Text("Enter PIN") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    isError = pinError,
                                    singleLine = true
                                )
                                Button(onClick = {
                                    if (pinAttempt == settings.pinCode) unlocked = true else pinError = true
                                }) {
                                    Text("Unlock")
                                }
                            }
                        }
                    } else {
                        val navController = rememberNavController()
                        val encodeUri: (Uri) -> String = { uri ->
                            android.util.Base64.encodeToString(
                                uri.toString().toByteArray(Charsets.UTF_8),
                                android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP
                            )
                        }
                        val decodeUri: (String) -> Uri = { encoded ->
                            val raw = String(
                                android.util.Base64.decode(encoded, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP),
                                Charsets.UTF_8
                            )
                            Uri.parse(raw)
                        }
                        val startDest = remember(incomingUri) {
                            if (incomingUri != null) "reader/${encodeUri(incomingUri)}" else "home"
                        }

                        NavHost(navController = navController, startDestination = startDest) {
                            composable("home") {
                                HomeScreen(
                                    recentDocs = recentDocs,
                                    onOpenPdf = { uri ->
                                        navController.navigate("reader/${encodeUri(uri)}")
                                    },
                                    onToggleFavourite = { uriStr ->
                                        scope.launch { settingsRepo.toggleFavourite(uriStr) }
                                    },
                                    onNavigate = { route ->
                                        navController.navigate(route)
                                    }
                                )
                            }

                            composable(
                                route = "reader/{uri}",
                                arguments = listOf(navArgument("uri") { type = NavType.StringType })
                            ) { backStackEntry ->
                                val encoded = backStackEntry.arguments?.getString("uri") ?: ""
                                val uri = runCatching { decodeUri(encoded) }.getOrElse { Uri.EMPTY }
                                ReaderScreen(
                                    pdfUri = uri,
                                    settings = settings,
                                    bitmapCache = bitmapCache,
                                    onUpdateFilter = { f -> scope.launch { settingsRepo.updateSettings { it.copy(readerColorFilter = f) } } },
                                    onUpdateLayout = { l -> scope.launch { settingsRepo.updateSettings { it.copy(layoutMode = l) } } },
                                    onRecordRecent = { entry -> scope.launch { settingsRepo.upsertRecentDoc(entry) } },
                                    onAddBookmark = { bm -> scope.launch { settingsRepo.addBookmark(bm) } },
                                    onAddStudyNote = { note -> scope.launch { settingsRepo.addStudyNote(note) } },
                                    onBack = {
                                        if (!navController.popBackStack()) {
                                            navController.navigate("home") { popUpTo(0) }
                                        }
                                    }
                                )
                            }

                            composable("nup") {
                                NupScreen(onBack = { navController.popBackStack() })
                            }

                            composable("tools") {
                                ToolsScreen(onBack = { navController.popBackStack() })
                            }

                            composable("converter") {
                                ConverterScreen(onBack = { navController.popBackStack() })
                            }

                            composable("notebook") {
                                NotebookScreen(onBack = { navController.popBackStack() })
                            }

                            composable("split") {
                                SplitScreen(
                                    settings = settings,
                                    bitmapCache = bitmapCache,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable("scanner") {
                                ScannerScreen(onBack = { navController.popBackStack() })
                            }

                            composable("study") {
                                StudyScreen(
                                    bookmarks = bookmarks,
                                    notes = studyNotes,
                                    onRemoveBookmark = { id -> scope.launch { settingsRepo.removeBookmark(id) } },
                                    onRemoveNote = { id -> scope.launch { settingsRepo.removeStudyNote(id) } },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable("vault") {
                                VaultScreen(
                                    settings = settings,
                                    onOpenPdf = { uri ->
                                        navController.navigate("reader/${encodeUri(uri)}")
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable("settings") {
                                SettingsScreen(
                                    settings = settings,
                                    onUpdateSettings = { transform ->
                                        scope.launch { settingsRepo.updateSettings(transform) }
                                    },
                                    onClearRecent = { scope.launch { settingsRepo.clearRecentDocs() } },
                                    onClearCache = {
                                        bitmapCache.clear()
                                        cacheDir.deleteRecursively()
                                    },
                                    onResetAll = { scope.launch { settingsRepo.resetAllSettings() } },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
